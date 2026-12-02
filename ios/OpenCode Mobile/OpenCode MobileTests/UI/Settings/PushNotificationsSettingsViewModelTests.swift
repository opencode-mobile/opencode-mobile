import Foundation
import Testing
@testable import OpenCode_Mobile

@MainActor
final class FakePushSettingsService: PushNotificationSettingsServing {
    var isEnabled = true
    var isAvailable = true
    var relayOrigin: String? = "https://relay.example.com"
    /// Reads of the saved registration, the server or the permission.
    private(set) var asked = 0
    var record: PushRegistrationRecord?
    var serverProtocol: ServerProtocol? = .v2
    var offers: Bool? = true
    var authorizationStatus: PushAuthorization = .authorized
    var authorizationAfterRequest: PushAuthorization = .authorized
    var outcome: PushRegistrationOutcome = .registered(.everything, .core)
    var pluginAnswer: Bool? = false
    var setupStarts = true
    /// What the plugin setup's wait ends with; nil leaves no setup running.
    var setupOutcome: PushRegistrationOutcome? = .registered(.everything, .plugin)
    var settingUp = false
    private(set) var requestedAuthorization = 0
    private(set) var setLevels: [PushNotificationLevel] = []
    private(set) var setupLevels: [PushNotificationLevel] = []

    func savedRegistration(profileID _: String) async -> PushRegistrationRecord? {
        asked += 1
        return record
    }

    func serverProtocol(profileID _: String) async -> ServerProtocol? {
        asked += 1
        return serverProtocol
    }

    func offersPush(profileID _: String) async -> Bool? {
        asked += 1
        return offers
    }

    func authorization() async -> PushAuthorization {
        asked += 1
        return authorizationStatus
    }

    func requestAuthorization() async -> PushAuthorization {
        requestedAuthorization += 1
        authorizationStatus = authorizationAfterRequest
        return authorizationAfterRequest
    }

    func setLevel(_ level: PushNotificationLevel, profileID _: String) async -> PushRegistrationOutcome {
        setLevels.append(level)
        return outcome
    }

    func pluginAnswers(profileID _: String) async -> Bool? { pluginAnswer }

    func startPluginSetup(profileID _: String, level: PushNotificationLevel) async -> Bool {
        setupLevels.append(level)
        settingUp = setupStarts
        return setupStarts
    }

    func isSettingUpPlugin(profileID _: String) -> Bool { settingUp }

    func pluginSetupOutcome(profileID _: String) async -> PushRegistrationOutcome? {
        defer { settingUp = false }
        return settingUp ? setupOutcome : nil
    }
}

@MainActor
struct PushNotificationsSettingsViewModelTests {
    let service = FakePushSettingsService()

    func model() -> PushNotificationsSettingsViewModel {
        PushNotificationsSettingsViewModel(profileID: "profile-1", service: service)
    }

    static func record(level: PushNotificationLevel, accepted: Bool) -> PushRegistrationRecord {
        PushRegistrationRecord(profileID: "profile-1", ref: PushCrypto.newRef(), level: level, accepted: accepted)
    }

    @Test func defaultsToOff() async {
        let model = model()
        await model.load()
        #expect(model.state.level == .off)
        #expect(model.state.status == .none)
        #expect(model.state.levelsEnabled)
    }

    @Test func switchedOff_hidesTheSectionAndAsksNothing() async {
        service.isEnabled = false
        service.record = Self.record(level: .needsMe, accepted: true)
        service.authorizationStatus = .notDetermined
        let model = model()
        #expect(!model.isVisible)
        await model.load()
        await model.select(.everything)
        await model.select(.off)
        #expect(!model.isVisible)
        #expect(model.state == PushNotificationsSettingsState())
        #expect(service.asked == 0)
        #expect(service.requestedAuthorization == 0)
        #expect(service.setLevels.isEmpty)
    }

    @Test func switchingOn_showsTheSectionWithoutARestart() async {
        service.isEnabled = false
        service.record = Self.record(level: .needsMe, accepted: true)
        let model = model()
        await model.load()
        #expect(!model.isVisible)

        service.isEnabled = true
        #expect(model.isVisible)
        await model.load()
        #expect(model.state.level == .needsMe)
        #expect(model.state.status == .none)
        #expect(model.state.levelsEnabled)

        service.isEnabled = false
        await model.select(.everything)
        #expect(!model.isVisible)
        #expect(service.setLevels.isEmpty)
    }

    @Test func unavailableBuild_disablesTheChoice() async {
        service.isAvailable = false
        let model = model()
        await model.load()
        #expect(model.state.status == .unavailableInBuild)
        #expect(!model.state.levelsEnabled)
        await model.select(.everything)
        #expect(service.setLevels.isEmpty)
    }

    @Test func v1Profile_requiresV2() async {
        service.serverProtocol = .v1
        let model = model()
        await model.load()
        #expect(model.state.status == .requiresV2)
        #expect(!model.state.levelsEnabled)
    }

    @Test func serverWithoutPushOrPlugin_needsThePlugin() async {
        service.offers = false
        service.pluginAnswer = false
        let model = model()
        await model.load()
        #expect(model.state.status == .pluginNeeded)
        #expect(model.state.offersPluginSetup)
        #expect(model.state.levelsEnabled)
    }

    @Test func serverWithoutCorePushButWithThePlugin_isReady() async {
        service.offers = false
        service.pluginAnswer = true
        let model = model()
        await model.load()
        #expect(model.state.status == .none)
    }

    @Test func savedChoiceTheServerRefused_needsThePlugin() async {
        service.record = Self.record(level: .needsMe, accepted: false)
        let model = model()
        await model.load()
        #expect(model.state.level == .needsMe)
        #expect(model.state.status == .pluginNeeded)
        #expect(model.state.levelsEnabled)
    }

    @Test func registeredThroughThePlugin_saysSo() async {
        var record = Self.record(level: .everything, accepted: true)
        record.path = .plugin
        service.record = record
        let model = model()
        await model.load()
        #expect(model.state.status == .usingPlugin)
        #expect(model.state.levelsEnabled)
    }

    @Test func savedChoiceWithPermissionDenied_linksToSettings() async {
        service.record = Self.record(level: .everything, accepted: true)
        service.authorizationStatus = .denied
        let model = model()
        await model.load()
        #expect(model.state.status == .permissionDenied)
        #expect(model.state.offersSystemSettings)
    }

    @Test func turningOn_asksForPermissionThenRegisters() async {
        service.authorizationStatus = .notDetermined
        service.outcome = .registered(.needsMe, .core)
        let model = model()
        await model.load()
        await model.select(.needsMe)
        #expect(service.requestedAuthorization == 1)
        #expect(service.setLevels == [.needsMe])
        #expect(model.state.level == .needsMe)
        #expect(model.state.status == .none)
        #expect(!model.state.isWorking)
    }

    @Test func deniedPermission_keepsTheLevelAndRegistersNothing() async {
        service.authorizationStatus = .notDetermined
        service.authorizationAfterRequest = .denied
        let model = model()
        await model.load()
        await model.select(.everything)
        #expect(service.setLevels.isEmpty)
        #expect(model.state.level == .off)
        #expect(model.state.status == .permissionDenied)
    }

    @Test func pluginNeeded_keepsTheChoice() async {
        service.outcome = .pluginNeeded
        let model = model()
        await model.load()
        await model.select(.everything)
        #expect(model.state.level == .everything)
        #expect(model.state.status == .pluginNeeded)
    }

    @Test func registeringThroughThePlugin_saysSo() async {
        service.outcome = .registered(.needsMe, .plugin)
        let model = model()
        await model.load()
        await model.select(.needsMe)
        #expect(model.state.status == .usingPlugin)
    }

    @Test func setUp_sendsThePromptThenRegistersOnceThePluginLoads() async {
        service.outcome = .pluginNeeded
        service.setupOutcome = .registered(.everything, .plugin)
        let model = model()
        await model.load()
        await model.select(.everything)
        #expect(model.state.offersPluginSetup)
        await model.setUpPlugin()
        #expect(service.setupLevels == [.everything])
        #expect(model.state.level == .everything)
        #expect(model.state.status == .usingPlugin)
    }

    @Test func setUp_timingOutNeedsThePluginAgain() async {
        service.outcome = .pluginNeeded
        service.setupOutcome = .pluginNeeded
        let model = model()
        await model.load()
        await model.select(.needsMe)
        await model.setUpPlugin()
        #expect(model.state.status == .pluginNeeded)
        #expect(model.state.level == .needsMe)
    }

    @Test func setUp_thatCannotStartTheSessionFails() async {
        service.outcome = .pluginNeeded
        service.setupStarts = false
        let model = model()
        await model.load()
        await model.select(.everything)
        await model.setUpPlugin()
        #expect(model.state.status == .failed)
    }

    @Test func reopeningDuringSetup_showsTheWaitThenTheResult() async {
        service.record = Self.record(level: .everything, accepted: false)
        service.settingUp = true
        service.setupOutcome = .registered(.everything, .plugin)
        let model = model()
        await model.load()
        #expect(model.state.status == .usingPlugin)
        #expect(!PushNotificationsSettingsState(status: .pluginInstalling, isLoaded: true).levelsEnabled)
    }

    @Test func setUp_doesNothingOncePushIsSwitchedOff() async {
        service.outcome = .pluginNeeded
        let model = model()
        await model.load()
        await model.select(.everything)
        #expect(model.state.offersPluginSetup)
        service.isEnabled = false
        await model.setUpPlugin()
        #expect(service.setupLevels.isEmpty)
    }

    @Test func setUp_isOfferedOnlyWhenThePluginIsNeeded() async {
        let model = model()
        await model.load()
        await model.setUpPlugin()
        #expect(service.setupLevels.isEmpty)
    }

    @Test func failure_keepsTheChosenLevelForALaterRetry() async {
        service.record = Self.record(level: .needsMe, accepted: true)
        service.outcome = .failed
        let model = model()
        await model.load()
        await model.select(.everything)
        // Kept and sent again on the next foreground, as on Android (#1176).
        #expect(model.state.level == .everything)
        #expect(model.state.status == .failed)
        #expect(model.state.levelsEnabled)
    }

    @Test func savedChoiceThatFailedToSend_saysItWillRetry() async {
        var record = Self.record(level: .everything, accepted: false)
        record.failure = .failed
        service.record = record
        let model = model()
        await model.load()
        #expect(model.state.level == .everything)
        #expect(model.state.status == .failed)
        #expect(!model.state.offersPluginSetup)
    }

    @Test func pluginNote_namesTheRelayToAllowWhenTheBuildHasOne() async {
        service.offers = false
        service.pluginAnswer = false
        let model = model()
        await model.load()
        #expect(model.state.relayOrigin == "https://relay.example.com")
        let note = PushNotificationsSection.notice(for: model.state)?.resolved ?? ""
        #expect(note.contains("OPENCODE_EXPERIMENTAL_PUSH_RELAYS=https://relay.example.com"))
        #expect(model.state.offersPluginSetup)

        let withoutRelay = PushNotificationsSection.pluginNeeded(relayOrigin: nil).resolved
        #expect(!withoutRelay.contains("OPENCODE_EXPERIMENTAL_PUSH_RELAYS"))
        #expect(!withoutRelay.isEmpty)
    }

    @Test func turningOff_needsNoPermission() async {
        service.record = Self.record(level: .needsMe, accepted: true)
        service.authorizationStatus = .denied
        service.outcome = .off
        let model = model()
        await model.load()
        await model.select(.off)
        #expect(service.requestedAuthorization == 0)
        #expect(service.setLevels == [.off])
        #expect(model.state.level == .off)
        #expect(model.state.status == .none)
    }

    @Test func everyStatusHasANote() {
        for status in [PushNotificationsStatus.unavailableInBuild, .requiresV2, .pluginNeeded, .pluginInstalling, .usingPlugin, .permissionDenied, .failed] {
            #expect(PushNotificationsSection.notice(for: PushNotificationsSettingsState(status: status)) != nil)
        }
        #expect(PushNotificationsSection.notice(for: PushNotificationsSettingsState(status: .none)) == nil)
    }
}
