import Foundation
import Testing
@testable import OpenCode_Mobile

/// Push settings for several servers, each with its own saved level and probe answers.
@MainActor
final class FakeServersPushService: PushNotificationSettingsServing {
    var isAvailable = true
    var levels: [String: PushNotificationLevel] = [:]
    /// Profiles whose saved level the server hasn't taken yet.
    var pending: Set<String> = []
    var servers: [String: PushServerInfo] = [:]
    var authorizationStatus: PushAuthorization = .authorized
    var authorizationAfterRequest: PushAuthorization = .authorized
    private(set) var requestedAuthorization = 0
    private(set) var setLevels: [(profileID: String, level: PushNotificationLevel)] = []
    private(set) var probed: [String] = []

    func savedRegistration(profileID: String) async -> PushRegistrationRecord? {
        levels[profileID].map {
            PushRegistrationRecord(profileID: profileID, ref: "ref-\(profileID)", level: $0, accepted: !pending.contains(profileID))
        }
    }

    func serverProtocol(profileID: String) async -> ServerProtocol? { servers[profileID]?.serverProtocol }

    func offersPush(profileID: String) async -> Bool? { servers[profileID]?.offersPush }

    func serverInfo(profileID: String) async -> PushServerInfo {
        probed.append(profileID)
        return servers[profileID] ?? PushServerInfo(reachable: false)
    }

    func authorization() async -> PushAuthorization { authorizationStatus }

    func requestAuthorization() async -> PushAuthorization {
        requestedAuthorization += 1
        authorizationStatus = authorizationAfterRequest
        return authorizationAfterRequest
    }

    func setLevel(_ level: PushNotificationLevel, profileID: String) async -> PushRegistrationOutcome {
        setLevels.append((profileID, level))
        levels[profileID] = level
        if servers[profileID]?.offersPush == true { pending.remove(profileID) }
        return level == .off ? .off : .registered(level)
    }
}

@MainActor
struct NotificationsSettingsViewModelTests {
    let service = FakeServersPushService()
    let profiles: [ConnectionProfile] = [
        Self.profile("studio", "Studio Mac"),
        Self.profile("home", "Home server"),
        Self.profile("build", "Build box"),
        Self.profile("laptop", "Laptop"),
    ]

    static func profile(_ id: String, _ name: String) -> ConnectionProfile {
        ConnectionProfile(baseURL: "http://192.0.2.1:4096", username: "opencode", password: "test-password", id: id, name: name)
    }

    static let ready = PushServerInfo(serverProtocol: .v2, version: "2.4.7", offersPush: true)

    func model(active: String? = "studio", profiles only: [ConnectionProfile]? = nil) -> NotificationsSettingsViewModel {
        let profiles = only ?? profiles
        return NotificationsSettingsViewModel(
            service: service,
            listProfiles: { profiles },
            activeProfileID: { active }
        )
    }

    /// Studio Mac on Needs me, Home server off, Build box too old, Laptop on v1.
    func seedMixed() {
        service.levels = ["studio": .needsMe, "home": .off]
        service.servers = [
            "studio": Self.ready,
            "home": PushServerInfo(serverProtocol: .v2, version: "2.4.6", offersPush: true),
            "build": PushServerInfo(serverProtocol: .v2, version: "2.3.1", offersPush: false),
            "laptop": PushServerInfo(serverProtocol: .v1, version: "1.2.0"),
        ]
    }

    // MARK: Sections

    @Test func sortsServersIntoReadyAndNeedsSetup() async {
        seedMixed()
        let model = model()
        await model.load()
        #expect(model.readyRows.map(\.id) == ["studio", "home"])
        #expect(model.setupRows.map(\.id) == ["build", "laptop"])
        #expect(model.row(id: "build")?.section == .updateNeeded)
        #expect(model.row(id: "laptop")?.section == .requiresV2)
        #expect(model.row(id: "studio")?.version == "2.4.7")
        #expect(model.row(id: "studio")?.isActive == true)
        #expect(model.row(id: "home")?.isActive == false)
    }

    @Test func probesEachServerOnce() async {
        seedMixed()
        let model = model()
        await model.load()
        #expect(service.probed.sorted() == ["build", "home", "laptop", "studio"])
    }

    @Test func tooOldBeforeV1InNeedsSetup() async {
        seedMixed()
        let model = model(profiles: [Self.profile("laptop", "Laptop"), Self.profile("build", "Build box")])
        await model.load()
        #expect(model.setupRows.map(\.id) == ["build", "laptop"])
    }

    @Test func unreachableServer_staysReadyWithRetryNotice() async {
        service.servers = [:]
        let model = model(profiles: [Self.profile("studio", "Studio Mac")])
        await model.load()
        let row = model.row(id: "studio")
        #expect(row?.section == .ready)
        #expect(row?.showsRetryLater == true)
    }

    @Test func section_olderReleasesNeedAnUpdateEvenWhenOfferingPush() {
        let section = NotificationsServerRow.section
        #expect(section(PushServerInfo(serverProtocol: .v2, version: "2.3.1", offersPush: nil), .none) == .updateNeeded)
        #expect(section(PushServerInfo(serverProtocol: .v2, version: nil, offersPush: nil), .none) == .ready)
        // Before 2.4.5 the push route may answer but refuses this app's relay (same rule as Android).
        #expect(section(PushServerInfo(serverProtocol: .v2, version: "2.3.1", offersPush: true), .none) == .updateNeeded)
        // Local development builds report 0.x: treated as unknown.
        #expect(section(PushServerInfo(serverProtocol: .v2, version: "0.0.0-dev", offersPush: true), .none) == .ready)
        #expect(section(PushServerInfo(serverProtocol: .v2, version: "0.9.1", offersPush: nil), .none) == .ready)
        #expect(section(PushServerInfo(serverProtocol: .v2, version: "2.4.7", offersPush: false), .none) == .updateNeeded)
        #expect(section(PushServerInfo(serverProtocol: .v1), .none) == .requiresV2)
        #expect(section(nil, .none) == .ready)
        #expect(section(Self.ready, .serverUpdateNeeded) == .updateNeeded)
    }

    @Test func versions_compareByTheirFirstThreeNumbers() throws {
        let push = OpencodeVersion.push
        #expect(try #require(OpencodeVersion("2.4.5")) == push)
        #expect(try #require(OpencodeVersion("2.4.5-beta.1")) == push)
        #expect(try #require(OpencodeVersion("v2.4.10")) > push)
        #expect(try #require(OpencodeVersion("2.4.4")) < push)
        #expect(try #require(OpencodeVersion("2.10")) > push)
        #expect(try #require(OpencodeVersion("3")) > push)
        #expect(OpencodeVersion("dev") == nil)
        #expect(OpencodeVersion("") == nil)
    }

    // MARK: Summary

    @Test func summary_countsServersOnAndNeedingAnUpdate() async {
        seedMixed()
        let model = model()
        await model.load()
        #expect(model.rowSummary.resolved == "On for 1 of 4 servers · 1 needs an update")
        #expect(model.screenSummary?.resolved == "On for 1 of 4 servers")
    }

    @Test func summary_doesNotCountATooOldServersKeptLevel() async {
        seedMixed()
        service.levels["build"] = .everything
        let model = model()
        await model.load()
        #expect(model.onCount == 1)
        #expect(model.rowSummary.resolved == "On for 1 of 4 servers · 1 needs an update")
    }

    @Test func summary_wording() {
        let row = NotificationsSummary.row
        #expect(row(true, 4, 0, false, 0).resolved == "Off for all servers")
        #expect(row(true, 1, 1, false, 0).resolved == "On for 1 of 1 server")
        #expect(row(true, 4, 2, false, 2).resolved == "On for 2 of 4 servers · 2 need an update")
        #expect(row(true, 0, 0, false, 0).resolved == "No servers saved")
        #expect(row(false, 4, 1, false, 0).resolved == "Not available in this build")
        #expect(row(true, 4, 1, true, 1).resolved == "Turned off in system settings")
        // Denied with every server off: nothing is blocked.
        #expect(row(true, 4, 0, true, 0).resolved == "Off for all servers")
    }

    @Test func summary_addsTheUpdateCountOnceProbed() async {
        seedMixed()
        let model = model()
        #expect(!model.isLoaded)
        await model.load()
        #expect(model.isProbed)
        #expect(model.updateCount == 1)
    }

    // MARK: Levels

    @Test func choosingALevel_changesThatServerOnly() async {
        seedMixed()
        let model = model()
        await model.load()
        await model.select(.everything, profileID: "home")
        #expect(service.setLevels.map(\.profileID) == ["home"])
        #expect(model.row(id: "home")?.level == .everything)
        #expect(model.row(id: "studio")?.level == .needsMe)
        #expect(model.rowSummary.resolved == "On for 2 of 4 servers · 1 needs an update")
    }

    @Test func firstChoice_asksForThePermission() async {
        seedMixed()
        service.authorizationStatus = .notDetermined
        let model = model()
        await model.load()
        await model.select(.needsMe, profileID: "home")
        #expect(service.requestedAuthorization == 1)
        #expect(model.row(id: "home")?.level == .needsMe)
        #expect(!model.permissionDenied)
    }

    @Test func deniedPrompt_showsTheBannerAndKeepsTheLevel() async {
        seedMixed()
        service.authorizationStatus = .notDetermined
        service.authorizationAfterRequest = .denied
        let model = model()
        await model.load()
        await model.select(.everything, profileID: "home")
        #expect(model.permissionDenied)
        #expect(model.row(id: "home")?.level == .off)
        #expect(service.setLevels.isEmpty)
    }

    @Test func deniedPermission_blocksServersThatAreOn() async {
        seedMixed()
        service.authorizationStatus = .denied
        let model = model()
        await model.load()
        #expect(model.permissionDenied)
        #expect(model.row(id: "studio")?.pill(permissionDenied: true) == .blocked)
        #expect(model.row(id: "home")?.pill(permissionDenied: true) == .off)
        #expect(model.row(id: "build")?.pill(permissionDenied: true) == .updateNeeded)
        #expect(model.row(id: "laptop")?.pill(permissionDenied: true) == .notSupported)
        #expect(model.rowSummary.resolved == "Turned off in system settings")
    }

    @Test func permissionComingBack_clearsTheBanner() async {
        seedMixed()
        service.authorizationStatus = .denied
        let model = model()
        await model.load()
        service.authorizationStatus = .authorized
        await model.refreshAuthorization()
        #expect(!model.permissionDenied)
        #expect(model.row(id: "studio")?.pill(permissionDenied: false) == .on)
    }

    @Test func unavailableBuild_skipsProbesAndDisablesLevels() async {
        seedMixed()
        service.isAvailable = false
        let model = model()
        await model.load()
        #expect(service.probed.isEmpty)
        #expect(!model.isAvailable)
        #expect(model.rows.allSatisfy { !$0.levels.state.levelsEnabled })
        #expect(model.rowSummary.resolved == "Not available in this build")
    }

    // MARK: Check again

    @Test func checkAgain_movesAnUpdatedServerToReady() async {
        seedMixed()
        let model = model()
        await model.load()
        service.servers["build"] = PushServerInfo(serverProtocol: .v2, version: "2.4.7", offersPush: true)
        await model.checkAgain(profileID: "build")
        #expect(model.row(id: "build")?.section == .ready)
        #expect(model.readyRows.map(\.id) == ["studio", "home", "build"])
        #expect(model.row(id: "build")?.isChecking == false)
        #expect(model.message == nil)
        #expect(model.rowSummary.resolved == "On for 1 of 4 servers")
    }

    @Test func checkAgain_saysWhatAStillOldServerRuns() async {
        seedMixed()
        let model = model()
        await model.load()
        await model.checkAgain(profileID: "build")
        #expect(model.row(id: "build")?.section == .updateNeeded)
        #expect(model.message == .stillOld(name: "Build box", version: "2.3.1"))
        #expect(PushNotificationsText.message(.stillOld(name: "Build box", version: "2.3.1")).resolved
            == "Build box still runs opencode 2.3.1")
        model.dismissMessage()
        #expect(model.message == nil)
    }

    @Test func checkAgain_keepsTheSavedLevelOfATooOldServer() async {
        seedMixed()
        service.levels["build"] = .needsMe
        let model = model()
        await model.load()
        #expect(model.row(id: "build")?.level == .needsMe)
        service.servers["build"] = Self.ready
        await model.checkAgain(profileID: "build")
        #expect(model.row(id: "build")?.level == .needsMe)
        #expect(model.row(id: "build")?.pill(permissionDenied: false) == .on)
    }

    @Test func checkAgain_sendsAKeptChoiceSoTheUpdatedServerIsReady() async {
        seedMixed()
        service.levels["build"] = .everything
        service.pending = ["build"]
        let model = model()
        await model.load()
        #expect(model.row(id: "build")?.section == .updateNeeded)
        service.servers["build"] = Self.ready
        await model.checkAgain(profileID: "build")
        #expect(service.setLevels.contains { $0.profileID == "build" && $0.level == .everything })
        #expect(model.row(id: "build")?.section == .ready)
        #expect(model.message == nil)
        #expect(model.onCount == 2)
    }

    @Test func copyingTheCommand_saysCopied() {
        let model = model()
        model.commandCopied()
        #expect(model.message == .copied)
        #expect(PushNotificationsText.message(.copied).resolved == "Copied")
    }

    // MARK: Edit server row

    @Test func editRow_loadsItsServerAlone_thenTheScreenKeepsItsRow() async throws {
        seedMixed()
        let model = model()
        await model.load(onlyProfileID: "build")
        #expect(model.rows.map(\.id) == ["build"])
        #expect(service.probed == ["build"])
        let row = try #require(model.row(id: "build"))
        await model.loadIfNeeded()
        #expect(model.rows.count == 4)
        #expect(model.row(id: "build") === row)
    }

    @Test func editRow_subtitleSaysTheServerState() async {
        seedMixed()
        let model = model()
        await model.load()
        func subtitle(_ id: String) -> String {
            PushNotificationsText.editRowSubtitle(
                row: model.row(id: id),
                isAvailable: model.isAvailable,
                permissionDenied: model.permissionDenied
            ).resolved
        }
        #expect(subtitle("studio") == "Needs me")
        #expect(subtitle("home") == "Off")
        #expect(subtitle("build") == "Update opencode to 2.4.5+")
        #expect(subtitle("laptop") == "Needs opencode v2")
        #expect(PushNotificationsText.editRowSubtitle(row: nil, isAvailable: false, permissionDenied: false).resolved
            == "Not available in this build")
    }

    @Test func versionLine_showsVersionActiveOrHost() {
        #expect(PushNotificationsText.versionLine(version: "2.4.7", hostLabel: "192.0.2.1:4096", isActive: true).resolved
            == "opencode 2.4.7 · Active")
        #expect(PushNotificationsText.versionLine(version: nil, hostLabel: "192.0.2.1:4096", isActive: false).resolved
            == "192.0.2.1:4096")
    }

    @Test func fixedState_matchesALoadedOne() {
        let model = NotificationsSettingsSnapshotMocks.model()
        #expect(model.readyRows.map(\.name) == ["Studio Mac", "Home server"])
        #expect(model.setupRows.map(\.name) == ["Build box", "Laptop"])
        #expect(model.rowSummary.resolved == "On for 1 of 4 servers · 1 needs an update")
    }
}
