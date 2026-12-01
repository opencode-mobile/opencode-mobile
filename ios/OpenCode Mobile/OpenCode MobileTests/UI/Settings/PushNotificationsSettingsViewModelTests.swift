import Foundation
import Testing
@testable import OpenCode_Mobile

@MainActor
final class FakePushSettingsService: PushNotificationSettingsServing {
    var isEnabled = true
    var isAvailable = true
    /// Reads of the saved registration, the server or the permission.
    private(set) var asked = 0
    var record: PushRegistrationRecord?
    var serverProtocol: ServerProtocol? = .v2
    var offers: Bool? = true
    var authorizationStatus: PushAuthorization = .authorized
    var authorizationAfterRequest: PushAuthorization = .authorized
    var outcome: PushRegistrationOutcome = .registered(.everything)
    private(set) var requestedAuthorization = 0
    private(set) var setLevels: [PushNotificationLevel] = []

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

    @Test func serverWithoutPush_isNotOffered() async {
        service.offers = false
        let model = model()
        await model.load()
        #expect(model.state.status == .notOffered)
        #expect(!model.state.levelsEnabled)
    }

    @Test func savedChoiceTheServerRefused_showsTheRelayNote() async {
        service.record = Self.record(level: .needsMe, accepted: false)
        let model = model()
        await model.load()
        #expect(model.state.level == .needsMe)
        #expect(model.state.status == .relayNotAllowed)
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
        service.outcome = .registered(.needsMe)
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

    @Test func relayRefusal_keepsTheChoice() async {
        service.outcome = .relayNotAllowed
        let model = model()
        await model.load()
        await model.select(.everything)
        #expect(model.state.level == .everything)
        #expect(model.state.status == .relayNotAllowed)
    }

    @Test func failure_keepsThePreviousLevel() async {
        service.record = Self.record(level: .needsMe, accepted: true)
        service.outcome = .failed
        let model = model()
        await model.load()
        await model.select(.everything)
        #expect(model.state.level == .needsMe)
        #expect(model.state.status == .failed)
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

    @Test func notOfferedOnRegister_isShown() async {
        service.offers = nil
        service.outcome = .notOffered
        let model = model()
        await model.load()
        await model.select(.everything)
        #expect(model.state.status == .notOffered)
        #expect(model.state.level == .off)
    }

    @Test func everyStatusHasANote() {
        for status in [PushNotificationsStatus.unavailableInBuild, .requiresV2, .notOffered, .relayNotAllowed, .permissionDenied, .failed] {
            #expect(PushNotificationsSection.notice(for: status) != nil)
        }
        #expect(PushNotificationsSection.notice(for: .none) == nil)
    }
}
