import SwiftUI

/// Push settings that answer from fixed values and never touch Firebase, a relay or a server:
/// previews and snapshot evidence for the Notifications screen (#1273).
@MainActor
final class FixedPushSettingsService: PushNotificationSettingsServing {
    let isAvailable: Bool
    private var levels: [String: PushNotificationLevel]
    private let servers: [String: PushServerInfo]
    private var permission: PushAuthorization

    init(
        isAvailable: Bool = true,
        levels: [String: PushNotificationLevel] = [:],
        servers: [String: PushServerInfo] = [:],
        authorization: PushAuthorization = .authorized
    ) {
        self.isAvailable = isAvailable
        self.levels = levels
        self.servers = servers
        permission = authorization
    }

    func savedRegistration(profileID: String) async -> PushRegistrationRecord? {
        levels[profileID].map { PushRegistrationRecord(profileID: profileID, ref: "fixed-\(profileID)", level: $0, accepted: true) }
    }

    func serverProtocol(profileID: String) async -> ServerProtocol? { servers[profileID]?.serverProtocol }

    func offersPush(profileID: String) async -> Bool? { servers[profileID]?.offersPush }

    func serverInfo(profileID: String) async -> PushServerInfo { servers[profileID] ?? PushServerInfo(reachable: false) }

    func authorization() async -> PushAuthorization { permission }

    func requestAuthorization() async -> PushAuthorization { permission }

    func setLevel(_ level: PushNotificationLevel, profileID: String) async -> PushRegistrationOutcome {
        levels[profileID] = level
        return level == .off ? .off : .registered(level)
    }
}

/// Saved servers in every Notifications state, with placeholder addresses.
enum NotificationsSettingsSnapshotMocks {
    static let studioID = "snapshot-studio"
    static let homeID = "snapshot-home"
    static let buildID = "snapshot-build"
    static let laptopID = "snapshot-laptop"

    /// Studio Mac (active, Needs me), Home server (Off), Build box (too old) and Laptop (v1).
    static let mixed: [NotificationsSettingsViewModel.FixedServer] = [
        server(studioID, "Studio Mac", "http://studio.tail1234.ts.net:4096", .needsMe, PushServerInfo(serverProtocol: .v2, version: "2.4.7", offersPush: true)),
        server(homeID, "Home server", "http://192.168.1.2:4096", .off, PushServerInfo(serverProtocol: .v2, version: "2.4.6", offersPush: true)),
        server(buildID, "Build box", "https://build.example.com", .off, PushServerInfo(serverProtocol: .v2, version: "2.3.1", offersPush: false)),
        server(laptopID, "Laptop", "http://10.0.0.1:4096", .off, PushServerInfo(serverProtocol: .v1, version: "1.2.0")),
    ]

    static func model(
        authorization: PushAuthorization = .authorized,
        isAvailable: Bool = true
    ) -> NotificationsSettingsViewModel {
        NotificationsSettingsViewModel.fixed(
            servers: mixed,
            activeProfileID: studioID,
            authorization: authorization,
            service: FixedPushSettingsService(
                isAvailable: isAvailable,
                levels: Dictionary(uniqueKeysWithValues: mixed.map { ($0.profile.id, $0.level) }),
                servers: Dictionary(uniqueKeysWithValues: mixed.map { ($0.profile.id, $0.server) }),
                authorization: authorization
            )
        )
    }

    private static func server(
        _ id: String,
        _ name: String,
        _ url: String,
        _ level: PushNotificationLevel,
        _ info: PushServerInfo
    ) -> NotificationsSettingsViewModel.FixedServer {
        NotificationsSettingsViewModel.FixedServer(
            profile: ConnectionProfile(baseURL: url, username: "opencode", password: "test-password", serverProtocol: info.serverProtocol, id: id, name: name),
            level: level,
            server: info
        )
    }
}

/// The Notifications screen from a fixed state, for on-demand snapshot evidence. No network.
struct NotificationsSettingsSnapshotHost: View {
    let model: NotificationsSettingsViewModel

    init(model: NotificationsSettingsViewModel = NotificationsSettingsSnapshotMocks.model()) {
        self.model = model
    }

    var body: some View {
        NavigationStack {
            NotificationsSettingsView(model: model, loadsOnAppear: false)
        }
        .frame(width: 393, height: 1100)
    }
}

/// The Edit server Notifications row from a fixed state, for on-demand snapshot evidence.
struct NotificationsEditServerRowSnapshotHost: View {
    let model: NotificationsSettingsViewModel
    let profileID: String

    init(
        model: NotificationsSettingsViewModel = NotificationsSettingsSnapshotMocks.model(),
        profileID: String = NotificationsSettingsSnapshotMocks.studioID
    ) {
        self.model = model
        self.profileID = profileID
    }

    var body: some View {
        NotificationsEditServerRow(profileID: profileID, model: model, loads: false, action: {})
            .padding(20)
            .frame(width: 393)
            .background(OpenCodeColors.backgroundBase)
    }
}

#Preview("Notifications · mixed") {
    NotificationsSettingsSnapshotHost()
        .openCodeTheme()
}

#Preview("Notifications · permission denied") {
    NotificationsSettingsSnapshotHost(model: NotificationsSettingsSnapshotMocks.model(authorization: .denied))
        .openCodeTheme()
}

#Preview("Notifications · unavailable") {
    NotificationsSettingsSnapshotHost(model: NotificationsSettingsSnapshotMocks.model(isAvailable: false))
        .openCodeTheme()
}

#Preview("Notifications · dark") {
    NotificationsSettingsSnapshotHost()
        .openCodeTheme()
        .preferredColorScheme(.dark)
}

#Preview("Edit server row") {
    VStack(spacing: 12) {
        NotificationsEditServerRowSnapshotHost()
        NotificationsEditServerRowSnapshotHost(profileID: NotificationsSettingsSnapshotMocks.buildID)
        NotificationsEditServerRowSnapshotHost(profileID: NotificationsSettingsSnapshotMocks.laptopID)
    }
    .openCodeTheme()
}
