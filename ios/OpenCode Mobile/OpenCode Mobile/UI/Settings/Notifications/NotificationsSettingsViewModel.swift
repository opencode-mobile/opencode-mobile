import FactoryKit
import Foundation
import Observation

/// Where a server sits on the Notifications screen (#1273).
enum NotificationsServerSection: Equatable {
    /// Can send push, or couldn't be reached to tell.
    case ready
    /// A v2 server older than 2.4.5, or one that doesn't offer push.
    case updateNeeded
    /// A v1 server: push is a v2 API.
    case requiresV2
}

/// The pill on a server's card.
enum NotificationsServerPill: Equatable {
    case on
    case off
    /// A level other than Off while notifications are off for the app in system settings.
    case blocked
    case saving
    case updateNeeded
    case notSupported
}

/// One message at the bottom of the Notifications screen.
enum NotificationsSettingsMessage: Equatable {
    case copied
    /// Check again found the server still too old; `version` is nil when it didn't report one.
    case stillOld(name: String, version: String?)
}

/// An opencode release, compared by its first three numbers. Text after them (a pre-release or
/// build suffix) is ignored, so 2.4.5-beta.1 counts as 2.4.5.
struct OpencodeVersion: Comparable {
    let parts: [Int]

    /// The first release with push for this app.
    static let push = OpencodeVersion(parts: [2, 4, 5])

    init(parts: [Int]) {
        self.parts = parts
    }

    /// Nil when `text` doesn't start with a number, such as an empty or "dev" version.
    init?(_ text: String) {
        var trimmed = Substring(text.trimmingCharacters(in: .whitespaces))
        if trimmed.first == "v" || trimmed.first == "V" { trimmed = trimmed.dropFirst() }
        let core = trimmed.prefix { $0.isNumber || $0 == "." }
        let numbers = core.split(separator: ".", omittingEmptySubsequences: false).prefix(3).map { Int($0) }
        guard !numbers.isEmpty, numbers.allSatisfy({ $0 != nil }) else { return nil }
        parts = numbers.compactMap { $0 }
    }

    static func < (lhs: OpencodeVersion, rhs: OpencodeVersion) -> Bool {
        for index in 0 ..< 3 {
            let left = index < lhs.parts.count ? lhs.parts[index] : 0
            let right = index < rhs.parts.count ? rhs.parts[index] : 0
            if left != right { return left < right }
        }
        return false
    }

    static func == (lhs: OpencodeVersion, rhs: OpencodeVersion) -> Bool {
        !(lhs < rhs) && !(rhs < lhs)
    }
}

/// A saved server on the Notifications screen: its level choice (the per-profile Screen Model,
/// as in Edit server before #1273) and what its health probe said.
@MainActor
@Observable
final class NotificationsServerRow: Identifiable {
    let id: String
    let name: String
    let hostLabel: String
    let isActive: Bool
    let levels: PushNotificationsSettingsViewModel
    /// Nil until the server has been probed.
    fileprivate(set) var server: PushServerInfo?
    /// Check again is probing this server.
    fileprivate(set) var isChecking = false

    init(profile: ConnectionProfile, isActive: Bool, levels: PushNotificationsSettingsViewModel) {
        id = profile.id
        name = profile.displayName
        hostLabel = ConnectionProfileIdentity.hostLabel(profile.baseURL)
        self.isActive = isActive
        self.levels = levels
    }

    var level: PushNotificationLevel { levels.state.level }

    /// The version the server reported, when it reported one.
    var version: String? {
        guard let version = server?.version?.trimmingCharacters(in: .whitespaces), !version.isEmpty else { return nil }
        return version
    }

    var section: NotificationsServerSection {
        Self.section(server: server, status: levels.state.status)
    }

    /// Ready but not reached: the card says the choice is sent when the server can be reached.
    var showsRetryLater: Bool {
        guard section == .ready else { return false }
        return server?.reachable == false || levels.state.status == .failed
    }

    func pill(permissionDenied: Bool) -> NotificationsServerPill {
        switch section {
        case .requiresV2: return .notSupported
        case .updateNeeded: return .updateNeeded
        case .ready: break
        }
        if levels.state.isSaving { return .saving }
        if level == .off { return .off }
        return permissionDenied ? .blocked : .on
    }

    /// Server answers first: a v1 server can't take push whatever is saved, and a server that
    /// doesn't offer push needs an update. A release older than 2.4.5 needs one too, even when it
    /// answers the push route. A server with no readable version stays Ready.
    static func section(server: PushServerInfo?, status: PushNotificationsStatus) -> NotificationsServerSection {
        if status == .requiresV2 || server?.serverProtocol == .v1 { return .requiresV2 }
        if status == .serverUpdateNeeded { return .updateNeeded }
        guard let server, server.serverProtocol == .v2 else { return .ready }
        if server.offersPush == false || isBeforePush(server.version) { return .updateNeeded }
        return .ready
    }

    /// True for a release older than 2.4.5: it may answer the push route but refuses this app's
    /// relay. False for an unreadable version and for 0.x, which local development builds report
    /// (same rule as Android).
    static func isBeforePush(_ version: String?) -> Bool {
        guard let version = version.flatMap(OpencodeVersion.init), (version.parts.first ?? 0) > 0 else { return false }
        return version < .push
    }
}

/// Screen Model of the Notifications screen in Settings (#1273): every saved server with its own
/// level, sorted by whether it can send push, with a summary for the Settings row.
///
/// Loading shows the saved levels at once, then probes every server in parallel, once each:
/// protocol, opencode version and push support come from one health probe.
@MainActor
@Observable
final class NotificationsSettingsViewModel {
    private(set) var rows: [NotificationsServerRow] = []
    private(set) var isAvailable = true
    private(set) var authorization: PushAuthorization = .authorized
    /// Saved levels are shown.
    private(set) var isLoaded = false
    /// Every server has answered or failed to.
    private(set) var isProbed = false
    /// The last load listed every saved server, not one alone.
    private(set) var listsAll = false
    private(set) var message: NotificationsSettingsMessage?

    @ObservationIgnored private let service: any PushNotificationSettingsServing
    @ObservationIgnored private let listProfiles: () async -> [ConnectionProfile]
    @ObservationIgnored private let activeProfileID: () -> String?

    init(
        service: any PushNotificationSettingsServing,
        listProfiles: @escaping () async -> [ConnectionProfile],
        activeProfileID: @escaping () -> String?
    ) {
        self.service = service
        self.listProfiles = listProfiles
        self.activeProfileID = activeProfileID
    }

    /// The app's own wiring.
    static func live() -> NotificationsSettingsViewModel {
        let coordinator = Container.shared.connectionSessionCoordinator()
        return NotificationsSettingsViewModel(
            service: Container.shared.pushNotificationService(),
            listProfiles: { await coordinator.listProfiles() },
            activeProfileID: { coordinator.currentProfile()?.id }
        )
    }

    /// A saved server with its level and probe answers, for a fixed state.
    struct FixedServer {
        let profile: ConnectionProfile
        let level: PushNotificationLevel
        let server: PushServerInfo
    }

    /// Loaded and probed with `servers`, without asking `service`: previews and snapshots.
    static func fixed(
        servers: [FixedServer],
        activeProfileID: String?,
        authorization: PushAuthorization = .authorized,
        service: any PushNotificationSettingsServing
    ) -> NotificationsSettingsViewModel {
        let model = NotificationsSettingsViewModel(
            service: service,
            listProfiles: { servers.map(\.profile) },
            activeProfileID: { activeProfileID }
        )
        model.isAvailable = service.isAvailable
        model.authorization = authorization
        model.rows = servers.map { fixed in
            var state = PushNotificationsSettingsViewModel.loadedState(
                record: PushRegistrationRecord(profileID: fixed.profile.id, ref: "fixed-\(fixed.profile.id)", level: fixed.level, accepted: true),
                server: fixed.server
            )
            if !service.isAvailable {
                state = PushNotificationsSettingsState(level: .off, status: .unavailableInBuild, isLoaded: true)
            } else if state.status == .none, state.level != .off, authorization == .denied {
                state.status = .permissionDenied
            }
            let row = NotificationsServerRow(
                profile: fixed.profile,
                isActive: fixed.profile.id == activeProfileID,
                levels: PushNotificationsSettingsViewModel(profileID: fixed.profile.id, service: service, loaded: state)
            )
            row.server = fixed.server
            return row
        }
        model.isLoaded = true
        model.isProbed = true
        model.listsAll = true
        return model
    }

    // MARK: Derived state

    var permissionDenied: Bool { isAvailable && authorization == .denied }

    var readyRows: [NotificationsServerRow] { rows.filter { $0.section == .ready } }

    /// Too-old servers, then v1 servers, each in Servers order.
    var setupRows: [NotificationsServerRow] {
        rows.filter { $0.section == .updateNeeded } + rows.filter { $0.section == .requiresV2 }
    }

    /// Servers that can deliver: Ready with a level other than Off. A too-old server's kept level
    /// doesn't count until it is updated (same rule as Android).
    var onCount: Int { rows.filter { $0.section == .ready && $0.level != .off }.count }

    var updateCount: Int { rows.filter { $0.section == .updateNeeded }.count }

    /// The Settings row's subtitle.
    var rowSummary: OpenCodeText {
        NotificationsSummary.row(
            isAvailable: isAvailable,
            total: rows.count,
            on: onCount,
            permissionDenied: permissionDenied,
            updates: isProbed ? updateCount : 0
        )
    }

    /// The screen's top bar subtitle; nil with no servers.
    var screenSummary: OpenCodeText? {
        rows.isEmpty ? nil : NotificationsSummary.levels(total: rows.count, on: onCount)
    }

    func row(id: String) -> NotificationsServerRow? {
        rows.first { $0.id == id }
    }

    // MARK: Actions

    /// Lists the saved servers with their saved levels, then probes them. With `onlyProfileID`,
    /// lists and probes that server alone (the Edit server row).
    func load(onlyProfileID: String? = nil) async {
        isAvailable = service.isAvailable
        isProbed = false
        listsAll = onlyProfileID == nil
        let activeID = activeProfileID()
        var profiles = await listProfiles()
        if let onlyProfileID { profiles = profiles.filter { $0.id == onlyProfileID } }
        let existing = Dictionary(rows.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
        rows = profiles.map { profile in
            if let row = existing[profile.id], row.isActive == (profile.id == activeID), row.name == profile.displayName {
                return row
            }
            return NotificationsServerRow(
                profile: profile,
                isActive: profile.id == activeID,
                levels: PushNotificationsSettingsViewModel(profileID: profile.id, service: service)
            )
        }
        if isAvailable {
            authorization = await service.authorization()
        }
        for row in rows where !row.levels.state.isLoaded {
            await row.levels.load(record: await service.savedRegistration(profileID: row.id), server: PushServerInfo())
        }
        isLoaded = true
        guard isAvailable else {
            isProbed = true
            return
        }
        await withTaskGroup(of: Void.self) { group in
            for row in rows {
                group.addTask { await self.probe(row) }
            }
        }
        guard !Task.isCancelled else { return }
        isProbed = true
    }

    /// Loads every server unless that is done, otherwise reads the permission again: Settings
    /// and the screen share one model, so opening the screen doesn't probe twice.
    func loadIfNeeded() async {
        if isProbed, listsAll {
            await refreshAuthorization()
        } else {
            await load()
        }
    }

    /// Reads the permission again, such as when the app comes back from system settings.
    func refreshAuthorization() async {
        guard service.isAvailable else { return }
        authorization = await service.authorization()
    }

    /// Applies `level` to one server at once, as the level rows always have, prompting for the
    /// permission the first time.
    func select(_ level: PushNotificationLevel, profileID: String) async {
        guard let row = row(id: profileID) else { return }
        await row.levels.select(level)
        await refreshAuthorization()
    }

    /// Probes one server again after its opencode was updated. It moves to Ready when it now
    /// offers push; otherwise a message says what it still runs.
    func checkAgain(profileID: String) async {
        guard let row = row(id: profileID), !row.isChecking else { return }
        row.isChecking = true
        await probe(row, resendingKeptChoice: true)
        row.isChecking = false
        guard !Task.isCancelled else { return }
        if row.section == .updateNeeded {
            message = .stillOld(name: row.name, version: row.version)
        }
    }

    /// The upgrade command was copied to the pasteboard.
    func commandCopied() {
        message = .copied
    }

    func dismissMessage() {
        message = nil
    }

    /// `resendingKeptChoice`: Check again sends a kept choice the server couldn't take before, so
    /// an updated server moves to Ready without another tap (as on Android).
    private func probe(_ row: NotificationsServerRow, resendingKeptChoice: Bool = false) async {
        let server = await service.serverInfo(profileID: row.id)
        guard !Task.isCancelled else { return }
        var record = await service.savedRegistration(profileID: row.id)
        if resendingKeptChoice, server.offersPush == true, !NotificationsServerRow.isBeforePush(server.version),
           let kept = record, kept.level != .off, kept.pendingReason != nil {
            _ = await service.setLevel(kept.level, profileID: row.id)
            guard !Task.isCancelled else { return }
            record = await service.savedRegistration(profileID: row.id)
        }
        row.server = server
        await row.levels.load(record: record, server: server)
    }
}

/// The summary lines of the Settings row and the Notifications screen (#1273).
enum NotificationsSummary {
    static func row(isAvailable: Bool, total: Int, on: Int, permissionDenied: Bool, updates: Int) -> OpenCodeText {
        guard isAvailable else { return "push.settings.status.unavailable" }
        guard total > 0 else { return "push.settings.summary.no_servers" }
        if permissionDenied, on > 0 { return "push.settings.summary.system_off" }
        let levels = levels(total: total, on: on)
        guard updates > 0 else { return levels }
        let needing = OpenCodeText(LocalizedStringResource(
            "push.settings.summary.needs_update",
            defaultValue: "\(updates) needs an update"
        ))
        return PushNotificationsText.joined(levels.resolved, needing.resolved)
    }

    /// "On for 1 of 4 servers", or "Off for all servers".
    static func levels(total: Int, on: Int) -> OpenCodeText {
        guard on > 0 else { return "push.settings.summary.off_all" }
        // The on count is text so the plural follows the server count.
        let onText = on.formatted()
        return OpenCodeText(LocalizedStringResource(
            "push.settings.summary.on",
            defaultValue: "On for \(onText) of \(total) servers"
        ))
    }
}
