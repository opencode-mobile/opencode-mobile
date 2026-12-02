import Foundation
import Observation
import UIKit
import UserNotifications

/// Whether the user lets OpenCode post notifications.
enum PushAuthorization: Equatable, Sendable {
    case notDetermined
    case denied
    case authorized
}

/// A notification tap: open this profile and, when known, this session.
struct PushOpenRequest: Equatable, Identifiable, Sendable {
    let id = UUID()
    let profileID: String
    let sessionID: String?
    let directory: String?
    let title: String?

    static func == (lhs: PushOpenRequest, rhs: PushOpenRequest) -> Bool { lhs.id == rhs.id }
}

/// Holds the latest notification tap until Home consumes it.
@MainActor
@Observable
final class PushNavigation {
    static let shared = PushNavigation()

    private(set) var pending: PushOpenRequest?

    func request(_ request: PushOpenRequest) {
        pending = request
    }

    /// Takes the pending tap so it opens once.
    func consume() -> PushOpenRequest? {
        defer { pending = nil }
        return pending
    }
}

/// What the Notifications setting needs from push. The Screen Model talks to this, not to
/// Firebase, the relay or the notification center.
@MainActor
protocol PushNotificationSettingsServing: AnyObject {
    /// Whether push is switched on; when it isn't the setting is hidden and nothing is asked.
    var isEnabled: Bool { get }
    var isAvailable: Bool { get }
    func savedRegistration(profileID: String) async -> PushRegistrationRecord?
    func serverProtocol(profileID: String) async -> ServerProtocol?
    /// True when the server offers push, false on 404, nil when it couldn't be asked.
    func offersPush(profileID: String) async -> Bool?
    func authorization() async -> PushAuthorization
    func requestAuthorization() async -> PushAuthorization
    func setLevel(_ level: PushNotificationLevel, profileID: String) async -> PushRegistrationOutcome
    /// Whether the notifications plugin's `info` answers; nil when the server couldn't be asked.
    func pluginAnswers(profileID: String) async -> Bool?
    /// Opens a new session on the profile with the plugin install prompt, shows it, and starts
    /// waiting for the plugin. False when the session or the prompt couldn't be created.
    func startPluginSetup(profileID: String, level: PushNotificationLevel) async -> Bool
    func isSettingUpPlugin(profileID: String) -> Bool
    /// The running setup's result once the wait ends; nil when none is running.
    func pluginSetupOutcome(profileID: String) async -> PushRegistrationOutcome?
}

/// Push notifications for OpenCode Mobile (#1171): registration per Connection Profile, the
/// notification categories, actions answered in the background with the profile's stored
/// credentials, taps that open the session, silent clears, and reconciling with the server when
/// the app opens. Unavailable (and silent) in builds without Firebase or a relay.
@MainActor
final class PushNotificationService: PushNotificationSettingsServing {
    private let messaging: any PushMessaging
    private let registration: PushRegistration
    private let keys: any PushKeyStore
    private let ledger: any PushLedgerStore
    private let profileStore: any ConnectionProfileStore
    private let probing: any ConnectionProbing
    private let activeProfileID: () -> String?
    private let focusedSessionID: () -> String?
    private let center: UNUserNotificationCenter
    private let enabled: () -> Bool
    private var tokenTask: Task<Void, Never>?
    private var started = false
    private let pluginWaiter: PushPluginWaiter
    /// Plugin setups waiting for `info`, by profile. They outlive the settings screen.
    private var pluginSetups: [String: Task<PushRegistrationOutcome, Never>] = [:]
    /// Permission and question pushes not shown because their session was on screen (#1176).
    private var held = PushHeld<HeldPushNotification>()

    init(
        messaging: any PushMessaging,
        keys: any PushKeyStore = KeychainPushKeyStore(),
        ledger: any PushLedgerStore = KeychainPushLedgerStore(),
        tombstones: any PushTombstoneStore = KeychainPushTombstoneStore(),
        registrationStore: any PushRegistrationStore = UserDefaultsPushRegistrationStore(),
        profileStore: any ConnectionProfileStore,
        probing: any ConnectionProbing,
        activeProfileID: @escaping () -> String?,
        focusedSessionID: @escaping () -> String?,
        center: UNUserNotificationCenter = .current(),
        enabled: @escaping () -> Bool = { true },
        pluginWaiter: PushPluginWaiter = PushPluginWaiter()
    ) {
        self.pluginWaiter = pluginWaiter
        self.messaging = messaging
        self.keys = keys
        self.ledger = ledger
        self.profileStore = profileStore
        self.probing = probing
        self.activeProfileID = activeProfileID
        self.focusedSessionID = focusedSessionID
        self.center = center
        self.enabled = enabled
        let relay = messaging.isAvailable
            ? PushBuildConfiguration.relayOrigin().flatMap { origin in
                RelayClient(origin: origin, appCheckToken: { [messaging] in try await messaging.appCheckToken() })
            }
            : nil
        registration = PushRegistration(
            relay: relay,
            keys: keys,
            store: registrationStore,
            ledger: ledger,
            tombstones: tombstones,
            token: { [messaging] in try await messaging.token() },
            deviceName: UIDevice.current.model
        )
    }

    /// Whether push is switched on (the `push_notifications` feature flag). Read on every call,
    /// so a change applies without a restart.
    var isEnabled: Bool { enabled() }

    /// The one gate for new work: no registration, refresh or APNs registration without it.
    /// Pushes for what was registered earlier are still shown, answered, cleared and forgotten.
    var isAvailable: Bool { registration.isAvailable && isEnabled }

    // MARK: Lifecycle

    /// At launch: categories and, when push is available, the APNs registration (no prompt).
    /// A phone that registered before push was switched off still registers with APNs, so the
    /// pushes its servers keep sending arrive.
    func start(application: UIApplication) {
        guard !started else { return }
        started = true
        Task { await registerCategories() }
        guard registration.isAvailable else { return }
        if isAvailable {
            application.registerForRemoteNotifications()
        } else {
            Task {
                if await hasSavedRegistration() { application.registerForRemoteNotifications() }
            }
        }
        tokenTask = Task { [weak self, messaging] in
            for await _ in messaging.tokenChanges() {
                await self?.refreshAll(tokenChanged: true)
            }
        }
    }

    private func hasSavedRegistration() async -> Bool {
        for profile in await profileStore.listProfiles() {
            if await registration.record(profileID: profile.id) != nil { return true }
        }
        return false
    }

    func didRegister(deviceToken: Data) {
        messaging.setAPNsToken(deviceToken)
    }

    /// Foreground: re-register what is due, tell servers about devices that were forgotten while
    /// they couldn't be reached, and drop notifications the server no longer has.
    func appBecameActive() async {
        guard registration.isAvailable else { return }
        await refreshAll(tokenChanged: false)
        let profiles = await profileStore.listProfiles()
        let probing = probing
        await registration.retryForgottenDeletes { profileID in
            guard let profile = profiles.first(where: { $0.id == profileID }) else { return nil }
            return await PushReplyAddress.connection(for: profile, probing: probing)
        }
        await reconcile()
    }

    func refreshAll(tokenChanged: Bool) async {
        guard isAvailable else { return }
        for profile in await profileStore.listProfiles() {
            guard await registration.record(profileID: profile.id) != nil,
                  let connection = await connection(for: profile)
            else { continue }
            _ = await registration.refresh(connection: connection, tokenChanged: tokenChanged)
        }
    }

    // MARK: Settings

    func savedRegistration(profileID: String) async -> PushRegistrationRecord? {
        await registration.record(profileID: profileID)
    }

    func serverProtocol(profileID: String) async -> ServerProtocol? {
        guard let profile = await profile(id: profileID) else { return nil }
        return await connection(for: profile)?.serverProtocol
    }

    func offersPush(profileID: String) async -> Bool? {
        guard let profile = await profile(id: profileID),
              let connection = await connection(for: profile), connection.serverProtocol == .v2
        else { return nil }
        return try? await PushRemotes.make(connection: connection).offersPush()
    }

    func authorization() async -> PushAuthorization {
        switch await center.notificationSettings().authorizationStatus {
        case .notDetermined: .notDetermined
        case .denied: .denied
        default: .authorized
        }
    }

    func requestAuthorization() async -> PushAuthorization {
        let granted = (try? await center.requestAuthorization(options: [.alert, .sound, .badge])) ?? false
        return granted ? .authorized : await authorization()
    }

    func setLevel(_ level: PushNotificationLevel, profileID: String) async -> PushRegistrationOutcome {
        guard let profile = await profile(id: profileID) else { return .failed }
        guard let connection = await connection(for: profile) else {
            return level == .off ? .off : .failed
        }
        if level != .off {
            guard isEnabled else { return .unavailable }
            if isAvailable { UIApplication.shared.registerForRemoteNotifications() }
        }
        return await registration.setLevel(level, connection: connection)
    }

    // MARK: Plugin setup

    func pluginAnswers(profileID: String) async -> Bool? {
        guard let profile = await profile(id: profileID),
              let connection = await connection(for: profile)
        else { return nil }
        return await registration.pluginAnswers(connection: connection)
    }

    func startPluginSetup(profileID: String, level: PushNotificationLevel) async -> Bool {
        // Setting up starts new work, so it waits for the same gate as registering.
        guard isAvailable else { return false }
        guard pluginSetups[profileID] == nil else { return true }
        guard let profile = await profile(id: profileID),
              let connection = await connection(for: profile), connection.serverProtocol == .v2
        else { return false }
        let directory = await profileStore.addedWorktrees(profileID: profileID).first
        let session: SessionInfoV2
        do {
            session = try await PushPluginSetupSession.start(connection: connection, directory: directory)
        } catch {
            DiagnosticLog.warning(.connection, "push plugin setup session failed profile=\(profileID)", error: error)
            return false
        }
        DiagnosticLog.info(.connection, "push plugin setup started profile=\(profileID)")
        PushNavigation.shared.request(PushOpenRequest(
            profileID: profileID,
            sessionID: session.id,
            directory: session.directory ?? directory,
            title: session.title
        ))
        let waiter = pluginWaiter
        pluginSetups[profileID] = Task { [weak self] in
            let loaded = await waiter.wait { [weak self] in
                await self?.pluginAnswers(profileID: profileID)
            }
            guard let self else { return .failed }
            defer { self.pluginSetups[profileID] = nil }
            guard loaded else {
                DiagnosticLog.info(.connection, "push plugin did not load in time profile=\(profileID)")
                return .pluginNeeded
            }
            return await self.setLevel(level, profileID: profileID)
        }
        return true
    }

    func isSettingUpPlugin(profileID: String) -> Bool {
        pluginSetups[profileID] != nil
    }

    func pluginSetupOutcome(profileID: String) async -> PushRegistrationOutcome? {
        guard let task = pluginSetups[profileID] else { return nil }
        return await task.value
    }

    /// A removed profile: DELETE its device with the credentials it had, then forget everything.
    func forget(profile: ConnectionProfile) async {
        guard let record = await registration.record(profileID: profile.id) else { return }
        let connection = await connection(for: profile)
        await registration.forget(profileID: profile.id, connection: connection)
        held.forget(ref: record.ref)
        await removeDelivered { $0.ref == record.ref }
    }

    /// Clear All: removes each registered device from its server while the credentials are still
    /// stored, then forgets every registration on this phone.
    func forgetAll() async {
        for profile in await profileStore.listProfiles() {
            await forget(profile: profile)
        }
        await registration.forgetAll()
        held = PushHeld()
        center.removeAllDeliveredNotifications()
    }

    // MARK: Presenting

    /// Hides a push about the session on screen while the app is in front.
    func presentationOptions(for notification: UNNotification) async -> UNNotificationPresentationOptions {
        let visible: UNNotificationPresentationOptions = [.banner, .list, .sound]
        guard let target = PushNotificationTarget.from(userInfo: notification.request.content.userInfo),
              let sessionID = target.sessionID,
              let profileID = await registration.profileID(ref: target.ref)
        else { return visible }
        let onScreen = PushForegroundPolicy.isOnScreen(
            profileID: profileID,
            sessionID: sessionID,
            activeProfileID: activeProfileID(),
            focusedSessionID: focusedSessionID(),
            appActive: UIApplication.shared.applicationState == .active
        )
        guard onScreen else { return visible }
        // Posted after all if the user leaves the session without answering (#1176).
        if let entry = HeldPushNotification.entry(
            for: notification.request,
            target: target,
            profileID: profileID,
            sessionID: sessionID,
            now: Self.nowMs()
        ) {
            held.hold(entry, now: Self.nowMs())
        }
        return []
    }

    /// Session Chat let go of a session, or the app left the foreground: posts what was held for
    /// sessions no longer on screen, unless it was answered meanwhile (#1176).
    func releaseHeld() async {
        let activeProfileID = activeProfileID()
        let focusedSessionID = focusedSessionID()
        let appActive = UIApplication.shared.applicationState == .active
        let leaving = held.release(now: Self.nowMs()) { profileID, sessionID in
            PushForegroundPolicy.isOnScreen(
                profileID: profileID,
                sessionID: sessionID,
                activeProfileID: activeProfileID,
                focusedSessionID: focusedSessionID,
                appActive: appActive
            )
        }
        guard !leaving.isEmpty else { return }
        let ledger = ledger
        let decided = await PushHeld.decide(
            leaving,
            clearTime: { key in ledger.update { $0.clearTime(key: key) } },
            waiting: { [weak self] profileID, replySessionID in
                await self?.waitingIDs(profileID: profileID, replySessionID: replySessionID)
            }
        )
        for entry in decided.post {
            let request = UNNotificationRequest(
                identifier: entry.payload.identifier,
                content: entry.payload.content(),
                trigger: nil
            )
            do {
                try await center.add(request)
            } catch {
                DiagnosticLog.warning(.connection, "push held notification not posted")
            }
        }
        for entry in decided.settled {
            ledger.update { $0.markRemoved(key: entry.key) }
        }
        DiagnosticLog.info(.connection, "push held released posted=\(decided.post.count) settled=\(decided.settled.count)")
    }

    /// The app went to the background: release what is held while the system still lets it run.
    func appEnteredBackground() async {
        let application = UIApplication.shared
        let task = application.beginBackgroundTask(withName: "push.held")
        await releaseHeld()
        if task != .invalid { application.endBackgroundTask(task) }
    }

    /// Permission and form ids waiting in a session, or nil when the server couldn't be asked.
    private func waitingIDs(profileID: String, replySessionID: String) async -> Set<String>? {
        guard let profile = await profile(id: profileID),
              let connection = await PushReplyAddress.connection(for: profile, probing: probing)
        else { return nil }
        let client = SessionStateAPIClient(fixedConnection: connection)
        do {
            let permissions = try await client.pendingPermissions(sessionID: replySessionID).map(\.id)
            let forms = try await client.pendingForms(sessionID: replySessionID).map(\.id)
            return Set(permissions + forms)
        } catch SessionStateAPIError.httpStatus(404, _) {
            // The session is gone, and its requests with it.
            return []
        } catch {
            return nil
        }
    }

    private static func nowMs() -> Int64 {
        Int64(Date().timeIntervalSince1970 * 1000)
    }

    // MARK: Responding

    func handle(response: UNNotificationResponse) async {
        let request = response.notification.request
        guard let target = PushNotificationTarget.from(userInfo: request.content.userInfo) else { return }
        switch response.actionIdentifier {
        case UNNotificationDefaultActionIdentifier:
            await open(target)
        case UNNotificationDismissActionIdentifier:
            return
        default:
            let text = (response as? UNTextInputNotificationResponse)?.userText
            await perform(actionIdentifier: response.actionIdentifier, text: text, target: target, request: request)
        }
    }

    private func open(_ target: PushNotificationTarget) async {
        guard let profileID = await registration.profileID(ref: target.ref) else { return }
        PushNavigation.shared.request(PushOpenRequest(
            profileID: profileID,
            sessionID: target.sessionID,
            directory: target.directory,
            title: target.title
        ))
    }

    private func perform(
        actionIdentifier: String,
        text: String?,
        target: PushNotificationTarget,
        request: UNNotificationRequest
    ) async {
        guard let action = PushNotificationAction(actionIdentifier: actionIdentifier, text: text, target: target),
              let profileID = await registration.profileID(ref: target.ref),
              let profile = await profile(id: profileID),
              let connection = await PushReplyAddress.connection(for: profile, probing: probing)
        else {
            DiagnosticLog.warning(.connection, "push action without a target type=\(target.type)")
            return
        }
        let client = SessionStateAPIClient(fixedConnection: connection)
        let outcome: PushActionOutcome
        do {
            try await action.send(with: client)
            outcome = .done
        } catch {
            outcome = PushActionOutcome(error: error)
        }
        DiagnosticLog.info(.connection, "push action \(action.logName) outcome=\(outcome)")
        switch outcome {
        case .done, .settled:
            ledger.update { $0.markRemoved(key: target.key) }
            center.removeDeliveredNotifications(withIdentifiers: [request.identifier])
        case .failed:
            await showFailure(replacing: request, target: target)
        }
    }

    /// Posts the notification again saying the action failed. It alerts, and keeps its buttons
    /// and target so the user can try again from it; a reconcile can still remove it.
    private func showFailure(replacing request: UNNotificationRequest, target: PushNotificationTarget) async {
        let content = PushFailureNotification.content(
            replacing: request.content,
            target: target,
            failureText: String(localized: "push.action_failed", defaultValue: "Couldn’t send that. Open OpenCode to try again.")
        )
        do {
            try await center.add(UNNotificationRequest(identifier: request.identifier, content: content, trigger: nil))
        } catch {
            DiagnosticLog.warning(.connection, "push failure notice not posted")
        }
    }

    // MARK: Silent pushes and reconcile

    /// A `content-available` push: a clear removes what it names.
    func handleRemoteNotification(_ envelope: PushEnvelope) async -> UIBackgroundFetchResult {
        let decision = PushReceiver.receive(
            envelope,
            keys: keys,
            ledger: ledger,
            nowMs: Int64(Date().timeIntervalSince1970 * 1000)
        )
        guard case let .clear(keys) = decision, !keys.isEmpty else { return .noData }
        // A held push the clear settles is not posted later; release checks the clear time too.
        keys.forEach { held.drop(key: $0) }
        let removing = Set(keys)
        await removeDelivered { removing.contains($0.key) }
        return .newData
    }

    /// Removes permission and form notifications the server no longer has waiting.
    func reconcile() async {
        let delivered = await center.deliveredNotifications()
        let targets = delivered.compactMap { notification -> (String, PushNotificationTarget)? in
            PushNotificationTarget.from(userInfo: notification.request.content.userInfo)
                .map { (notification.request.identifier, $0) }
        }
        var pendingByScope: [String: Set<String>?] = [:]
        var stale: [String] = []
        for (identifier, target) in targets {
            guard let replySessionID = target.replySessionID,
                  let requestID = target.type == "permission" ? target.requestID : target.formID,
                  target.type == "permission" || target.type == "form"
            else { continue }
            let scope = "\(target.ref)|\(target.type)|\(replySessionID)"
            if pendingByScope[scope] == nil {
                pendingByScope[scope] = .some(await pendingIDs(target: target, replySessionID: replySessionID))
            }
            guard let pending = pendingByScope[scope] ?? nil else { continue }
            if !pending.contains(requestID) {
                stale.append(identifier)
                ledger.update { $0.markRemoved(key: target.key) }
            }
        }
        if !stale.isEmpty {
            DiagnosticLog.info(.connection, "push reconcile removed=\(stale.count)")
            center.removeDeliveredNotifications(withIdentifiers: stale)
        }
    }

    /// Ids still waiting in that session, or nil when the server couldn't be asked.
    private func pendingIDs(target: PushNotificationTarget, replySessionID: String) async -> Set<String>? {
        guard let profileID = await registration.profileID(ref: target.ref),
              let profile = await profile(id: profileID),
              let connection = await PushReplyAddress.connection(for: profile, probing: probing)
        else { return nil }
        let client = SessionStateAPIClient(fixedConnection: connection)
        do {
            if target.type == "permission" {
                return Set(try await client.pendingPermissions(sessionID: replySessionID).map(\.id))
            }
            return Set(try await client.pendingForms(sessionID: replySessionID).map(\.id))
        } catch SessionStateAPIError.httpStatus(404, _) {
            // The session is gone, and its requests with it.
            return []
        } catch {
            return nil
        }
    }

    // MARK: Categories

    /// The fixed categories with localised action titles. Per-question categories the extension
    /// added are kept.
    func registerCategories() async {
        let existing = await center.notificationCategories()
        let dynamic = existing.filter { $0.identifier.hasPrefix(PushCategory.formOptionsPrefix) }
        center.setNotificationCategories(dynamic.union(PushNotificationCategories.fixed()))
    }

    // MARK: Helpers

    private func profile(id: String) async -> ConnectionProfile? {
        await profileStore.listProfiles().first { $0.id == id }
    }

    /// The profile's connection with its protocol, probing when it was never detected.
    private func connection(for profile: ConnectionProfile) async -> ServerConnection? {
        guard let connection = ServerConnection(profile: profile) else { return nil }
        if connection.serverProtocol != nil { return connection }
        guard let detected = try? await probing.probe(connection: connection) else { return connection }
        return connection.withProtocol(detected)
    }

    private func removeDelivered(where matches: (PushNotificationTarget) -> Bool) async {
        let delivered = await center.deliveredNotifications()
        let identifiers = delivered.compactMap { notification -> String? in
            guard let target = PushNotificationTarget.from(userInfo: notification.request.content.userInfo),
                  matches(target)
            else { return nil }
            return notification.request.identifier
        }
        if !identifiers.isEmpty {
            center.removeDeliveredNotifications(withIdentifiers: identifiers)
        }
    }
}

/// Where a notification reply, a reconcile or a late DELETE is sent: the profile's v2 server
/// (push only exists there) at the saved address that answers now. A reply can come hours after
/// the app last checked and on another network, so the app's own choice
/// (`ServerAddressProbe.betterAddress`: Tailscale first, credentials to one host only) is made
/// again. Nothing is stored; the active connection keeps its own address.
enum PushReplyAddress {
    /// Nil when the profile's stored address is not a URL.
    static func connection(for profile: ConnectionProfile, probing: any ConnectionProbing) async -> ServerConnection? {
        var target = profile
        // One saved address is the stored one: nothing to choose between.
        if ConnectionProfileIdentity.normalizedAddressList(profile.serverURLs).count > 1,
           let better = await ServerAddressProbe.betterAddress(for: profile, probing: probing) {
            target.baseURL = better.baseURL
        }
        return ServerConnection(profile: target)?.withProtocol(.v2)
    }
}

/// A push skipped because its session was on screen, as it is posted again later (#1176).
struct HeldPushNotification: Equatable, Sendable {
    let identifier: String
    let title: String
    let body: String
    let threadIdentifier: String
    let categoryIdentifier: String
    let targetValue: String

    /// Nil for a push that doesn't wait on an answer (a finished turn): the user saw it happen.
    static func entry(
        for request: UNNotificationRequest,
        target: PushNotificationTarget,
        profileID: String,
        sessionID: String,
        now: Int64
    ) -> PushHeld<HeldPushNotification>.Entry? {
        let requestID: String? = switch target.type {
        case "permission": target.requestID
        case "form": target.formID
        default: nil
        }
        guard let requestID, let replySessionID = target.replySessionID else { return nil }
        let content = request.content
        return PushHeld.Entry(
            key: target.key,
            profileID: profileID,
            sessionID: sessionID,
            time: target.time,
            requestID: requestID,
            replySessionID: replySessionID,
            heldAt: now,
            payload: HeldPushNotification(
                identifier: request.identifier,
                title: content.title,
                body: content.body,
                threadIdentifier: content.threadIdentifier,
                categoryIdentifier: content.categoryIdentifier,
                targetValue: target.userInfoValue
            )
        )
    }

    /// The notification as it was delivered: same text, buttons, thread and target, with a sound.
    func content() -> UNMutableNotificationContent {
        let content = UNMutableNotificationContent()
        content.title = title
        content.body = body
        content.threadIdentifier = threadIdentifier
        content.categoryIdentifier = categoryIdentifier
        content.sound = .default
        content.userInfo = [PushNotificationTarget.userInfoKey: targetValue]
        return content
    }
}

/// The notification that replaces one whose button failed.
enum PushFailureNotification {
    /// `original` with the failure said first. The category (its buttons), thread and target
    /// stay, and it has a sound, so it alerts again and can be answered again.
    static func content(
        replacing original: UNNotificationContent,
        target: PushNotificationTarget,
        failureText: String
    ) -> UNMutableNotificationContent {
        let content = UNMutableNotificationContent()
        content.title = target.title.flatMap { $0.isEmpty ? nil : $0 } ?? original.title
        // A second failure doesn't stack the text.
        let alreadySaid = original.body == failureText || original.body.hasPrefix(failureText + "\n")
        if original.body.isEmpty {
            content.body = failureText
        } else if alreadySaid {
            content.body = original.body
        } else {
            content.body = failureText + "\n" + original.body
        }
        content.categoryIdentifier = original.categoryIdentifier
        content.threadIdentifier = original.threadIdentifier
        content.sound = .default
        content.userInfo = [PushNotificationTarget.userInfoKey: target.userInfoValue]
        return content
    }
}

/// Whether a push is about what the user is looking at right now.
enum PushForegroundPolicy {
    static func isOnScreen(
        profileID: String,
        sessionID: String,
        activeProfileID: String?,
        focusedSessionID: String?,
        appActive: Bool
    ) -> Bool {
        appActive && activeProfileID == profileID && focusedSessionID == sessionID
    }
}

/// What a notification button sends.
enum PushNotificationAction: Equatable {
    case permission(sessionID: String, requestID: String, decision: SessionStateAPIClient.PermissionDecision)
    case form(sessionID: String, formID: String, key: String, answer: FormAnswerV2)
    case prompt(sessionID: String, text: String)

    /// Nil when the button and the target don't fit together (or a reply was empty).
    init?(actionIdentifier: String, text: String?, target: PushNotificationTarget) {
        let typed = text?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        if let decision = PushAction.decision(actionIdentifier) {
            guard target.type == "permission", let sessionID = target.replySessionID, let requestID = target.requestID,
                  let mapped = SessionStateAPIClient.PermissionDecision(rawValue: decision.rawValue)
            else { return nil }
            self = .permission(sessionID: sessionID, requestID: requestID, decision: mapped)
        } else if let index = PushAction.formOptionIndex(actionIdentifier) {
            guard target.type == "form", let sessionID = target.replySessionID, let formID = target.formID,
                  let key = target.fieldKey, target.optionAnswers.indices.contains(index)
            else { return nil }
            let value = target.optionAnswers[index]
            self = .form(sessionID: sessionID, formID: formID, key: key, answer: Self.answer(value, fieldType: target.fieldType))
        } else if actionIdentifier == PushAction.reply {
            guard !typed.isEmpty else { return nil }
            switch target.type {
            case "form":
                guard let sessionID = target.replySessionID, let formID = target.formID, let key = target.fieldKey else { return nil }
                self = .form(sessionID: sessionID, formID: formID, key: key, answer: Self.answer(typed, fieldType: target.fieldType))
            case "turn":
                guard let sessionID = target.sessionID else { return nil }
                self = .prompt(sessionID: sessionID, text: typed)
            default:
                return nil
            }
        } else {
            return nil
        }
    }

    private static func answer(_ value: String, fieldType: String?) -> FormAnswerV2 {
        fieldType == "multiselect" ? .choices([value]) : .text(value)
    }

    /// A reply to a finished turn steers, as the composer does by default and as Android does: it
    /// reaches the agent at once when the session is idle, and at its next step when it runs.
    static let promptDelivery: SessionStateAPIClient.Delivery = .steer

    var logName: String {
        switch self {
        case let .permission(_, _, decision): "permission.\(decision.rawValue)"
        case .form: "form"
        case .prompt: "prompt"
        }
    }

    func send(with client: SessionStateAPIClient) async throws {
        switch self {
        case let .permission(sessionID, requestID, decision):
            try await client.replyToPermission(sessionID: sessionID, requestID: requestID, decision: decision)
        case let .form(sessionID, formID, key, answer):
            try await client.replyToForm(sessionID: sessionID, formID: formID, answer: [key: answer])
        case let .prompt(sessionID, text):
            _ = try await client.prompt(sessionID: sessionID, text: text, delivery: Self.promptDelivery)
        }
    }
}

/// How a button's request ended.
enum PushActionOutcome: Equatable, CustomStringConvertible {
    case done
    /// 404 or 409: answered elsewhere or gone. The notification goes away.
    case settled
    case failed

    init(error: Error) {
        if case let SessionStateAPIError.httpStatus(status, _) = error, status == 404 || status == 409 {
            self = .settled
        } else {
            self = .failed
        }
    }

    var description: String {
        switch self {
        case .done: "done"
        case .settled: "settled"
        case .failed: "failed"
        }
    }
}

/// The fixed notification categories with the app's localised titles. Every action that sends
/// something needs the device unlocked.
enum PushNotificationCategories {
    static func fixed() -> Set<UNNotificationCategory> {
        var categories = Set<UNNotificationCategory>()
        for (identifier, decisions) in PushCategory.allPermissionCategories {
            categories.insert(UNNotificationCategory(
                identifier: identifier,
                actions: decisions.compactMap { action(for: $0) },
                intentIdentifiers: [],
                options: []
            ))
        }
        categories.insert(UNNotificationCategory(
            identifier: PushCategory.formReply,
            actions: [textReply(title: String(localized: "push.action.answer", defaultValue: "Answer"))],
            intentIdentifiers: [],
            options: []
        ))
        categories.insert(UNNotificationCategory(
            identifier: PushCategory.turn,
            actions: [textReply(title: String(localized: "push.action.reply", defaultValue: "Reply"))],
            intentIdentifiers: [],
            options: []
        ))
        return categories
    }

    /// Nil for "Always allow": a notification offers Allow once and Deny only.
    static func action(for decision: PushPermissionDecision) -> UNNotificationAction? {
        switch decision {
        case .once:
            UNNotificationAction(
                identifier: PushAction.allowOnce,
                title: String(localized: "component.composer.allow_once", defaultValue: "Allow once"),
                options: [.authenticationRequired]
            )
        case .always:
            nil
        case .reject:
            UNNotificationAction(
                identifier: PushAction.deny,
                title: String(localized: "component.composer.deny", defaultValue: "Deny"),
                options: [.authenticationRequired, .destructive]
            )
        }
    }

    private static func textReply(title: String) -> UNTextInputNotificationAction {
        UNTextInputNotificationAction(
            identifier: PushAction.reply,
            title: title,
            options: [.authenticationRequired],
            textInputButtonTitle: String(localized: "component.composer.send", defaultValue: "Send"),
            textInputPlaceholder: ""
        )
    }
}
