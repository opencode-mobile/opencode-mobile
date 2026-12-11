import Foundation
import Testing
@testable import OpenCode_Mobile

@MainActor
final class FakePushSettingsService: PushNotificationSettingsServing {
    var isAvailable = true
    /// Reads of the saved registration, the server or the permission.
    private(set) var asked = 0
    var record: PushRegistrationRecord?
    var serverProtocol: ServerProtocol? = .v2
    var offers: Bool? = true
    var authorizationStatus: PushAuthorization = .authorized
    var authorizationAfterRequest: PushAuthorization = .authorized
    /// Nil answers each level as registered (`.off` for off).
    var outcome: PushRegistrationOutcome?
    /// Per-level answers, ahead of `outcome`.
    var outcomes: [PushNotificationLevel: PushRegistrationOutcome] = [:]
    private(set) var requestedAuthorization = 0
    private(set) var setLevels: [PushNotificationLevel] = []

    /// When true, `setLevel` waits until `finishSetLevel()` lets it return.
    var holdsSetLevel = false
    private var heldSetLevels: [CheckedContinuation<Void, Never>] = []
    private var setLevelWaiters: [(count: Int, continuation: CheckedContinuation<Void, Never>)] = []

    /// When true, `requestAuthorization` waits until `answerAuthorization()`.
    var holdsAuthorizationRequest = false
    private var heldAuthorization: CheckedContinuation<Void, Never>?
    private var authorizationWaiter: CheckedContinuation<Void, Never>?

    /// Returns once `setLevel` has been called `count` times.
    func waitForSetLevel(count: Int) async {
        guard setLevels.count < count else { return }
        await withCheckedContinuation { setLevelWaiters.append((count, $0)) }
    }

    /// Lets the oldest held `setLevel` return.
    func finishSetLevel() {
        heldSetLevels.removeFirst().resume()
    }

    /// Returns once the permission prompt is up.
    func waitForAuthorizationRequest() async {
        guard heldAuthorization == nil else { return }
        await withCheckedContinuation { authorizationWaiter = $0 }
    }

    /// Answers the held permission prompt with `authorizationAfterRequest`.
    func answerAuthorization() {
        heldAuthorization?.resume()
        heldAuthorization = nil
    }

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
        if holdsAuthorizationRequest {
            await withCheckedContinuation { continuation in
                heldAuthorization = continuation
                authorizationWaiter?.resume()
                authorizationWaiter = nil
            }
        }
        authorizationStatus = authorizationAfterRequest
        return authorizationAfterRequest
    }

    func setLevel(_ level: PushNotificationLevel, profileID _: String) async -> PushRegistrationOutcome {
        setLevels.append(level)
        let ready = setLevelWaiters.filter { $0.count <= setLevels.count }
        setLevelWaiters.removeAll { $0.count <= setLevels.count }
        if holdsSetLevel {
            await withCheckedContinuation { continuation in
                heldSetLevels.append(continuation)
                ready.forEach { $0.continuation.resume() }
            }
        } else {
            ready.forEach { $0.continuation.resume() }
        }
        return outcomes[level] ?? outcome ?? (level == .off ? .off : .registered(level))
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

    @Test func serverWithoutPush_needsAnUpdate() async {
        service.offers = false
        let model = model()
        await model.load()
        #expect(model.state.status == .serverUpdateNeeded)
        #expect(model.state.levelsEnabled)
        let note = PushNotificationsSection.notice(for: model.state)?.resolved ?? ""
        #expect(note.contains("2.4.5"))
    }

    /// As on Android: a saved choice or a denied permission doesn't hide that the server lacks push.
    @Test func serverWithoutPush_needsAnUpdateEvenWithASavedChoice() async {
        service.offers = false
        service.record = Self.record(level: .needsMe, accepted: true)
        service.authorizationStatus = .denied
        let model = model()
        await model.load()
        #expect(model.state.level == .needsMe)
        #expect(model.state.status == .serverUpdateNeeded)
        #expect(model.state.levelsEnabled)
    }

    @Test func savedChoiceTheServerRefused_needsAnUpdate() async {
        var record = Self.record(level: .needsMe, accepted: false)
        record.failure = .serverUpdateNeeded
        service.record = record
        let model = model()
        await model.load()
        #expect(model.state.level == .needsMe)
        #expect(model.state.status == .serverUpdateNeeded)
        #expect(model.state.levelsEnabled)
    }

    /// Reasons saved by earlier builds (or no reason at all) read as a server update.
    @Test func savedChoiceFromAnEarlierBuild_needsAnUpdate() async throws {
        for failure in [#","failure":"pluginNeeded""#, #","failure":"relayNotAllowed""#, ""] {
            let json = #"{"profileID":"profile-1","ref":"ref-1","level":"needsMe","accepted":false,"platform":"ios","path":"plugin""#
                + failure + "}"
            service.record = try JSONDecoder().decode(PushRegistrationRecord.self, from: Data(json.utf8))
            let model = model()
            await model.load()
            #expect(model.state.status == .serverUpdateNeeded)
            #expect(model.state.level == .needsMe)
        }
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
        #expect(!model.state.isSaving)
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

    @Test func serverUpdateNeeded_keepsTheChoice() async {
        service.outcome = .serverUpdateNeeded
        let model = model()
        await model.load()
        await model.select(.everything)
        #expect(model.state.level == .everything)
        #expect(model.state.status == .serverUpdateNeeded)
        #expect(model.state.levelsEnabled)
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

    // MARK: Instant choice

    @Test func choosing_selectsAtOnceAndKeepsTheRowsUsableWhileSaving() async {
        service.holdsSetLevel = true
        let model = model()
        await model.load()
        let saving = Task { await model.select(.needsMe) }
        await service.waitForSetLevel(count: 1)

        #expect(model.state.level == .needsMe)
        #expect(model.state.isSaving)
        #expect(model.state.levelsEnabled)

        service.finishSetLevel()
        await saving.value
        #expect(model.state.level == .needsMe)
        #expect(model.state.status == .none)
        #expect(!model.state.isSaving)
        #expect(service.setLevels == [.needsMe])
    }

    @Test func latestTapWins_sendsTheLatestChoiceAfterTheRunningSave() async {
        service.holdsSetLevel = true
        let model = model()
        await model.load()
        let first = Task { await model.select(.needsMe) }
        await service.waitForSetLevel(count: 1)

        // Two more taps while the first save runs: the rows follow each at once.
        await model.select(.everything)
        #expect(model.state.level == .everything)
        await model.select(.off)
        #expect(model.state.level == .off)
        #expect(service.setLevels == [.needsMe])

        service.finishSetLevel()
        await service.waitForSetLevel(count: 2)
        // The outcome for the first choice doesn't move the rows back.
        #expect(model.state.level == .off)
        #expect(model.state.isSaving)

        service.finishSetLevel()
        await first.value
        #expect(service.setLevels == [.needsMe, .off])
        #expect(model.state.level == .off)
        #expect(model.state.status == .none)
        #expect(!model.state.isSaving)
    }

    @Test func latestTapWins_onlyTheLatestOutcomeSetsTheStatus() async {
        service.holdsSetLevel = true
        service.outcomes = [.needsMe: .failed, .everything: .registered(.everything)]
        let model = model()
        await model.load()
        let first = Task { await model.select(.needsMe) }
        await service.waitForSetLevel(count: 1)
        await model.select(.everything)

        service.finishSetLevel()
        await service.waitForSetLevel(count: 2)
        #expect(model.state.status == .none)
        service.finishSetLevel()
        await first.value
        #expect(model.state.level == .everything)
        #expect(model.state.status == .none)
    }

    @Test func latestTapWins_noExtraSendWhenTheLatestWasJustSent() async {
        service.holdsSetLevel = true
        let model = model()
        await model.load()
        let first = Task { await model.select(.everything) }
        await service.waitForSetLevel(count: 1)
        await model.select(.needsMe)
        await model.select(.everything)
        #expect(model.state.level == .everything)

        service.finishSetLevel()
        await first.value
        #expect(service.setLevels == [.everything])
        #expect(model.state.level == .everything)
        #expect(!model.state.isSaving)
    }

    @Test func tappingTheChoiceBeingSaved_sendsNothingMore() async {
        service.holdsSetLevel = true
        let model = model()
        await model.load()
        let first = Task { await model.select(.needsMe) }
        await service.waitForSetLevel(count: 1)
        await model.select(.needsMe)

        service.finishSetLevel()
        await first.value
        #expect(service.setLevels == [.needsMe])
    }

    @Test func permissionPrompt_rowMovesBeforeTheAnswer() async {
        service.authorizationStatus = .notDetermined
        service.holdsAuthorizationRequest = true
        let model = model()
        await model.load()
        let choosing = Task { await model.select(.everything) }
        await service.waitForAuthorizationRequest()
        #expect(model.state.level == .everything)
        #expect(service.setLevels.isEmpty)

        service.answerAuthorization()
        await choosing.value
        #expect(service.setLevels == [.everything])
        #expect(model.state.level == .everything)
        #expect(model.state.status == .none)
    }

    @Test func permissionDenied_returnsToTheLevelInEffectAndLinksToSettings() async {
        service.record = Self.record(level: .off, accepted: true)
        service.authorizationStatus = .notDetermined
        service.authorizationAfterRequest = .denied
        service.holdsAuthorizationRequest = true
        let model = model()
        await model.load()
        let choosing = Task { await model.select(.needsMe) }
        await service.waitForAuthorizationRequest()
        #expect(model.state.level == .needsMe)

        service.answerAuthorization()
        await choosing.value
        #expect(service.setLevels.isEmpty)
        #expect(model.state.level == .off)
        #expect(model.state.status == .permissionDenied)
        #expect(model.state.offersSystemSettings)
        #expect(model.state.levelsEnabled)
    }

    @Test func aTapDuringThePermissionPrompt_replacesThatChoice() async {
        service.authorizationStatus = .notDetermined
        service.holdsAuthorizationRequest = true
        let model = model()
        await model.load()
        let prompting = Task { await model.select(.everything) }
        await service.waitForAuthorizationRequest()
        // Off needs no permission and is sent at once.
        await model.select(.off)
        #expect(service.setLevels == [.off])

        service.answerAuthorization()
        await prompting.value
        #expect(service.setLevels == [.off])
        #expect(model.state.level == .off)
    }

    @Test func unavailableOutcome_returnsToTheLevelInEffect() async {
        service.record = Self.record(level: .needsMe, accepted: true)
        service.outcome = .unavailable
        let model = model()
        await model.load()
        await model.select(.everything)
        #expect(model.state.level == .needsMe)
        #expect(model.state.status == .unavailableInBuild)
        #expect(!model.state.levelsEnabled)
    }

    @Test func failedTurningOff_keepsTheEarlierLevel() async {
        service.record = Self.record(level: .needsMe, accepted: true)
        service.outcome = .failed
        let model = model()
        await model.load()
        await model.select(.off)
        #expect(model.state.level == .needsMe)
        #expect(model.state.status == .failed)
    }

    @Test func everyStatusHasANote() {
        for status in [PushNotificationsStatus.unavailableInBuild, .requiresV2, .serverUpdateNeeded, .permissionDenied, .failed] {
            #expect(PushNotificationsSection.notice(for: PushNotificationsSettingsState(status: status)) != nil)
        }
        #expect(PushNotificationsSection.notice(for: PushNotificationsSettingsState(status: .none)) == nil)
    }
}
