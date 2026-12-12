import Foundation
import Observation

/// What the Notifications section says under the level choice.
enum PushNotificationsStatus: Equatable {
    case none
    /// Debug, Lab and builds without Firebase or a relay.
    case unavailableInBuild
    /// A v1 server: push is a v2 API.
    case requiresV2
    /// A v2 server whose opencode is older than 2.4.5: it doesn't offer push or refuses this
    /// app's relay. The choice is kept and sent again once the server is updated.
    case serverUpdateNeeded
    /// Notifications are off for the app in iOS Settings.
    case permissionDenied
    /// Offline, a timeout, or the relay or server failing. The choice is kept and sent again
    /// when the app next comes to the foreground.
    case failed
}

struct PushNotificationsSettingsState: Equatable {
    /// The level the rows show: the user's latest choice, even while it is being sent.
    var level: PushNotificationLevel = .off
    var status: PushNotificationsStatus = .none
    /// A choice is being sent. The rows stay usable.
    var isSaving = false
    var isLoaded = false

    /// The level rows can't be used in these states: no choice could take effect.
    var levelsEnabled: Bool {
        guard isLoaded else { return false }
        switch status {
        case .unavailableInBuild, .requiresV2: return false
        case .none, .serverUpdateNeeded, .permissionDenied, .failed: return true
        }
    }

    /// iOS Settings is the only way back from a denied permission.
    var offersSystemSettings: Bool { status == .permissionDenied }
}

/// Screen Model of a Connection Profile's Notifications section (#1171): Off, Needs me or
/// Everything, and why the choice can't take effect when it can't.
///
/// A choice applies at once: the row is selected on tap and sent in the background. Sends run one
/// at a time; a choice made while one runs is sent after it, and only the latest choice's outcome
/// decides what the section says.
@MainActor
@Observable
final class PushNotificationsSettingsViewModel {
    private(set) var state = PushNotificationsSettingsState()

    @ObservationIgnored private let profileID: String
    @ObservationIgnored private let service: any PushNotificationSettingsServing
    /// The level in effect on this phone: loaded, or what the last send left.
    @ObservationIgnored private var committed: PushNotificationLevel = .off
    /// The latest authorised choice waiting to be sent, with its tap number.
    @ObservationIgnored private var queued: (level: PushNotificationLevel, choice: Int)?
    /// The choice being sent now.
    @ObservationIgnored private var sending: PushNotificationLevel?
    /// Counts taps, so a choice still asking for permission knows a later tap replaced it.
    @ObservationIgnored private var choice = 0
    /// Choices still waiting on the notification permission.
    @ObservationIgnored private var authorizing = 0

    init(profileID: String, service: any PushNotificationSettingsServing) {
        self.profileID = profileID
        self.service = service
    }

    /// Already loaded with `state`, for previews and snapshots built from a fixed state.
    init(profileID: String, service: any PushNotificationSettingsServing, loaded state: PushNotificationsSettingsState) {
        self.profileID = profileID
        self.service = service
        self.state = state
        committed = state.level
    }

    func load() async {
        guard service.isAvailable else {
            loadUnavailable()
            return
        }
        let record = await service.savedRegistration(profileID: profileID)
        let server = await service.serverInfo(profileID: profileID)
        await load(record: record, server: server)
    }

    /// Loads with a saved record and server answers the caller already has, so the Notifications
    /// screen probes each server once (#1273).
    func load(record: PushRegistrationRecord?, server: PushServerInfo) async {
        guard service.isAvailable else {
            loadUnavailable()
            return
        }
        var next = Self.loadedState(record: record, server: server)
        if next.status == .none, next.level != .off, await service.authorization() == .denied {
            next.status = .permissionDenied
        }
        // A choice made meanwhile stands; the next load picks it up.
        guard !state.isSaving, authorizing == 0 else { return }
        committed = next.level
        state = next
    }

    /// What a load shows before the permission is read. Same order as Android: a server without
    /// push needs the update whatever is saved, since nothing can be delivered until then.
    static func loadedState(record: PushRegistrationRecord?, server: PushServerInfo) -> PushNotificationsSettingsState {
        var next = PushNotificationsSettingsState(level: record?.level ?? .off, isLoaded: true)
        if server.serverProtocol == .v1 {
            next.status = .requiresV2
        } else if server.offersPush == false {
            next.status = .serverUpdateNeeded
        } else if let record, record.level != .off, let reason = record.pendingReason {
            next.status = reason == .failed ? .failed : .serverUpdateNeeded
        }
        return next
    }

    private func loadUnavailable() {
        committed = .off
        state = PushNotificationsSettingsState(level: .off, status: .unavailableInBuild, isLoaded: true)
    }

    /// Selects `level` at once and sends it. Returns when this call has nothing left to do: at
    /// once when a send already runs (that send picks the choice up), otherwise after sending.
    func select(_ level: PushNotificationLevel) async {
        guard state.levelsEnabled else { return }
        if level == state.level, state.status == .none || state.isSaving || authorizing > 0 { return }
        choice += 1
        let mine = choice
        state.level = level
        if level != .off {
            authorizing += 1
            var authorization = await service.authorization()
            if authorization == .notDetermined {
                authorization = await service.requestAuthorization()
            }
            authorizing -= 1
            // A later tap replaced this choice while the permission was asked.
            guard mine == choice else { return }
            guard authorization == .authorized else {
                state.level = queued?.level ?? sending ?? committed
                state.status = .permissionDenied
                return
            }
        }
        queued = (level, mine)
        await sendQueued()
    }

    /// Sends queued choices one at a time until none is left. A running send is never cancelled.
    private func sendQueued() async {
        guard sending == nil else { return }
        state.isSaving = true
        var last: (outcome: PushRegistrationOutcome, level: PushNotificationLevel, choice: Int)?
        while let next = queued {
            queued = nil
            // Chosen again after a detour: it was just sent, and its outcome stands for this tap.
            if let sent = last, sent.level == next.level {
                last?.choice = next.choice
                continue
            }
            sending = next.level
            let outcome = await service.setLevel(next.level, profileID: profileID)
            sending = nil
            last = (outcome, next.level, next.choice)
        }
        state.isSaving = false
        if let last { apply(last.outcome, chosen: last.level, choice: last.choice) }
    }

    private func apply(_ outcome: PushRegistrationOutcome, chosen: PushNotificationLevel, choice sent: Int) {
        let level: PushNotificationLevel
        let status: PushNotificationsStatus
        switch outcome {
        case .off:
            level = .off
            status = .none
        case let .registered(registered):
            level = registered
            status = .none
        case .serverUpdateNeeded:
            // Kept so a refresh after the server is updated sends it.
            level = chosen
            status = .serverUpdateNeeded
        case .requiresV2:
            level = committed
            status = .requiresV2
        case .unavailable:
            level = committed
            status = .unavailableInBuild
        case .failed:
            // Kept: the next refresh sends it, as on Android. Turning off that failed leaves
            // the earlier level in place.
            level = chosen == .off ? committed : chosen
            status = .failed
        }
        committed = level
        // A later tap, still waiting on the permission, decides what the section shows.
        guard sent == choice else { return }
        state.level = level
        state.status = status
    }
}
