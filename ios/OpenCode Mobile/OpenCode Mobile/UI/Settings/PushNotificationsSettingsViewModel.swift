import Foundation
import Observation

/// What the Notifications section says under the level choice.
enum PushNotificationsStatus: Equatable {
    case none
    /// Debug, Lab and builds without Firebase or a relay.
    case unavailableInBuild
    /// A v1 server: push is a v2 API.
    case requiresV2
    /// `GET /api/experimental/push` answered 404.
    case notOffered
    /// The server refused the relay's callback URL. The choice is kept and retried.
    case relayNotAllowed
    /// Notifications are off for the app in iOS Settings.
    case permissionDenied
    /// Offline, a timeout, or the relay or server failing. Nothing changed.
    case failed
}

struct PushNotificationsSettingsState: Equatable {
    var level: PushNotificationLevel = .off
    var status: PushNotificationsStatus = .none
    /// A change is being sent.
    var isWorking = false
    var isLoaded = false

    /// The level rows can't be used in these states.
    var levelsEnabled: Bool {
        guard isLoaded, !isWorking else { return false }
        switch status {
        case .unavailableInBuild, .requiresV2, .notOffered: return false
        case .none, .relayNotAllowed, .permissionDenied, .failed: return true
        }
    }

    /// iOS Settings is the only way back from a denied permission.
    var offersSystemSettings: Bool { status == .permissionDenied }
}

/// Screen Model of a Connection Profile's Notifications section (#1171): Off, Needs me or
/// Everything, and why the choice can't take effect when it can't.
@MainActor
@Observable
final class PushNotificationsSettingsViewModel {
    private(set) var state = PushNotificationsSettingsState()

    @ObservationIgnored private let profileID: String
    @ObservationIgnored private let service: any PushNotificationSettingsServing

    init(profileID: String, service: any PushNotificationSettingsServing) {
        self.profileID = profileID
        self.service = service
    }

    /// False while push is switched off: the section isn't shown and nothing is asked or sent.
    var isVisible: Bool { service.isEnabled }

    func load() async {
        guard isVisible else {
            state = PushNotificationsSettingsState()
            return
        }
        guard service.isAvailable else {
            state = PushNotificationsSettingsState(level: .off, status: .unavailableInBuild, isLoaded: true)
            return
        }
        let record = await service.savedRegistration(profileID: profileID)
        var next = PushNotificationsSettingsState(level: record?.level ?? .off, isLoaded: true)
        if await service.serverProtocol(profileID: profileID) == .v1 {
            next.status = .requiresV2
        } else if let record, record.level != .off, !record.accepted {
            next.status = .relayNotAllowed
        } else if next.level != .off, await service.authorization() == .denied {
            next.status = .permissionDenied
        } else if record == nil, await service.offersPush(profileID: profileID) == false {
            next.status = .notOffered
        }
        state = next
    }

    func select(_ level: PushNotificationLevel) async {
        guard isVisible, state.levelsEnabled else { return }
        if level == state.level, state.status == .none { return }
        if level != .off {
            var authorization = await service.authorization()
            if authorization == .notDetermined {
                authorization = await service.requestAuthorization()
            }
            guard authorization == .authorized else {
                state.status = .permissionDenied
                return
            }
        }
        state.isWorking = true
        let outcome = await service.setLevel(level, profileID: profileID)
        state.isWorking = false
        apply(outcome, chosen: level)
    }

    private func apply(_ outcome: PushRegistrationOutcome, chosen: PushNotificationLevel) {
        switch outcome {
        case .off:
            state.level = .off
            state.status = .none
        case let .registered(level):
            state.level = level
            state.status = .none
        case .relayNotAllowed:
            // Kept so a later retry can succeed.
            state.level = chosen
            state.status = .relayNotAllowed
        case .requiresV2:
            state.status = .requiresV2
        case .notOffered:
            state.status = .notOffered
        case .unavailable:
            state.status = .unavailableInBuild
        case .failed:
            state.status = .failed
        }
    }
}
