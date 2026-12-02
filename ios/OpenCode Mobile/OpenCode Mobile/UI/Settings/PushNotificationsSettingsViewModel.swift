import Foundation
import Observation

/// What the Notifications section says under the level choice.
enum PushNotificationsStatus: Equatable {
    case none
    /// Debug, Lab and builds without Firebase or a relay.
    case unavailableInBuild
    /// A v1 server: push is a v2 API.
    case requiresV2
    /// Core push is missing or refuses the relay, and the notifications plugin doesn't answer.
    /// The choice is kept; Set Up installs the plugin.
    case pluginNeeded
    /// The setup prompt was sent; waiting for the plugin's `info` to answer.
    case pluginInstalling
    /// Registered through the notifications plugin instead of core push.
    case usingPlugin
    /// Notifications are off for the app in iOS Settings.
    case permissionDenied
    /// Offline, a timeout, or the relay or server failing. The choice is kept and sent again
    /// when the app next comes to the foreground.
    case failed
}

struct PushNotificationsSettingsState: Equatable {
    var level: PushNotificationLevel = .off
    var status: PushNotificationsStatus = .none
    /// This build's relay origin, for the note that a server owner can allow it instead of
    /// installing the plugin. Nil when the build has no relay.
    var relayOrigin: String?
    /// A change is being sent.
    var isWorking = false
    var isLoaded = false

    /// The level rows can't be used in these states.
    var levelsEnabled: Bool {
        guard isLoaded, !isWorking else { return false }
        switch status {
        case .unavailableInBuild, .requiresV2, .pluginInstalling: return false
        case .none, .pluginNeeded, .usingPlugin, .permissionDenied, .failed: return true
        }
    }

    /// iOS Settings is the only way back from a denied permission.
    var offersSystemSettings: Bool { status == .permissionDenied }

    /// Set Up opens a session that installs the plugin.
    var offersPluginSetup: Bool { status == .pluginNeeded && !isWorking }
}

/// Screen Model of a Connection Profile's Notifications section (#1171): Off, Needs me or
/// Everything, which path the server uses (core push or the notifications plugin), and why the
/// choice can't take effect when it can't.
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
        next.relayOrigin = service.relayOrigin
        if await service.serverProtocol(profileID: profileID) == .v1 {
            next.status = .requiresV2
        } else if service.isSettingUpPlugin(profileID: profileID) {
            next.status = .pluginInstalling
        } else if let record, record.level != .off, let reason = record.pendingReason {
            next.status = reason == .failed ? .failed : .pluginNeeded
        } else if next.level != .off, await service.authorization() == .denied {
            next.status = .permissionDenied
        } else if let record, record.accepted, record.path == .plugin {
            next.status = .usingPlugin
        } else if record == nil, await service.offersPush(profileID: profileID) == false,
                  await service.pluginAnswers(profileID: profileID) == false {
            next.status = .pluginNeeded
        }
        state = next
        if next.status == .pluginInstalling {
            await finishPluginSetup(chosen: next.level)
        }
    }

    func select(_ level: PushNotificationLevel) async {
        guard isVisible, state.levelsEnabled else { return }
        if level == state.level, state.status == .none || state.status == .usingPlugin { return }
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

    /// Set Up: sends the install prompt in a new session (which the app then shows), and waits
    /// for the plugin to load before registering the kept choice.
    func setUpPlugin() async {
        guard isVisible, state.offersPluginSetup else { return }
        let chosen = state.level
        state.status = .pluginInstalling
        guard await service.startPluginSetup(profileID: profileID, level: chosen) else {
            state.status = .failed
            return
        }
        await finishPluginSetup(chosen: chosen)
    }

    private func finishPluginSetup(chosen: PushNotificationLevel) async {
        guard let outcome = await service.pluginSetupOutcome(profileID: profileID) else { return }
        apply(outcome, chosen: chosen)
    }

    private func apply(_ outcome: PushRegistrationOutcome, chosen: PushNotificationLevel) {
        switch outcome {
        case .off:
            state.level = .off
            state.status = .none
        case let .registered(level, path):
            state.level = level
            state.status = path == .plugin ? .usingPlugin : .none
        case .pluginNeeded:
            // Kept so a later retry, or the plugin setup, can succeed.
            state.level = chosen
            state.status = .pluginNeeded
        case .requiresV2:
            state.status = .requiresV2
        case .unavailable:
            state.status = .unavailableInBuild
        case .failed:
            // Kept: the next refresh sends it, as on Android.
            if chosen != .off { state.level = chosen }
            state.status = .failed
        }
    }
}
