import Foundation
import Testing
import VoiceEngineKit
@testable import OpenCode_Mobile

@MainActor
struct SpeechModelsStoreTests {
    private let v2 = SpeechModelCatalog.parakeetV2
    private let ultra = SpeechModelCatalog.parakeetUltra
    private let redux = SpeechModelCatalog.parakeetRedux

    @Test func download_runsThroughItsPhasesToReady() {
        let engine = FakeSpeechModelEngine()
        let store = makeSpeechModelsStore(engine: engine)
        #expect(!store.isReady)
        store.download()
        #expect(engine.downloads == [v2.id])
        engine.set(v2.id, .downloading(fraction: 0.26, done: 26, total: 100))
        #expect(store.phase(v2.id) == .downloading(fraction: 0.26, done: 26, total: 100))
        #expect(store.chosenIsUnderWay)
        engine.set(v2.id, .installed)
        #expect(store.activeModel == v2)
        #expect(store.lastEvent?.kind == .ready)
        #expect(store.lastEvent?.modelName == "Parakeet V2")
    }

    @Test func cancel_forgetsTheUnfinishedDownload() {
        let engine = FakeSpeechModelEngine()
        let store = makeSpeechModelsStore(engine: engine)
        store.download()
        store.cancel()
        #expect(engine.forgotten == [v2.id])
        #expect(store.phase(v2.id) == .none)
    }

    @Test func failure_isAnEventAndTryAgainDownloadsAgain() {
        let engine = FakeSpeechModelEngine()
        let store = makeSpeechModelsStore(engine: engine)
        store.download()
        engine.set(v2.id, .failed(.network))
        #expect(store.lastEvent?.kind == .failed)
        #expect(store.phase(v2.id) == .failed(.network))
        store.download()
        #expect(engine.downloads == [v2.id, v2.id])
    }

    @Test func settingUp_endsReady() {
        let engine = FakeSpeechModelEngine()
        let store = makeSpeechModelsStore(engine: engine, spoken: "de")
        store.pick(redux.id)
        store.download()
        engine.set(redux.id, .settingUp)
        #expect(store.phase(redux.id) == .settingUp)
        engine.set(redux.id, .installed)
        #expect(store.lastEvent?.kind == .ready)
        #expect(store.activeModel == redux)
    }

    @Test func oneDownloadAtATime_pickingAnotherStopsTheFirst() {
        let engine = FakeSpeechModelEngine()
        let store = makeSpeechModelsStore(engine: engine)
        store.download()
        store.pick(ultra.id)
        #expect(engine.forgotten.contains(v2.id))
        #expect(store.choice.chosen == ultra.id)
    }

    @Test func languageChange_stopsAnUnfinishedDownloadThatNoLongerFits() {
        let engine = FakeSpeechModelEngine()
        let store = makeSpeechModelsStore(engine: engine)
        store.download()
        store.setSpoken("de")
        #expect(engine.forgotten.contains(v2.id))
        #expect(store.choice.chosen == ultra.id)
    }

    @Test func removingTheModelInUse_switchesToTheNextOne() async {
        let engine = FakeSpeechModelEngine()
        engine.set(v2.id, .installed)
        engine.set(ultra.id, .installed)
        let store = makeSpeechModelsStore(engine: engine)
        #expect(store.activeModel == v2)
        #expect(store.successor(removing: v2.id) == ultra)
        await store.remove(v2.id)
        #expect(engine.removed == [v2.id])
        #expect(store.activeModel == ultra)
        #expect(store.onPhone == [ultra])
    }

    @Test func builtIn_cannotBeRemovedAndIsNotInStorage() async {
        let engine = FakeSpeechModelEngine()
        let store = makeSpeechModelsStore(engine: engine, spoken: "zh")
        store.pick(SpeechModel.builtInID)
        #expect(store.isReady)
        await store.remove(SpeechModel.builtInID)
        #expect(engine.removed.isEmpty)
        #expect(store.onPhone.isEmpty)
    }

    @Test func choice_survivesARelaunch() {
        let preferences = isolatedSpeechModelPreferences()
        let engine = FakeSpeechModelEngine()
        engine.set(v2.id, .installed)
        let store = makeSpeechModelsStore(engine: engine, preferences: preferences)
        store.setSpoken("de")
        store.choose(found: foundSpeechModel("example-org/parakeet-de-coreml", languages: .only(["de"])))
        let again = makeSpeechModelsStore(engine: engine, preferences: preferences, spoken: "en")
        #expect(again.choice.spoken == "de")
        #expect(again.choice.chosen == "example-org/parakeet-de-coreml")
        #expect(again.choice.model("example-org/parakeet-de-coreml")?.isUntested == true)
    }

    @Test func clearAll_removesEveryModelAndTheChoice() async {
        let preferences = isolatedSpeechModelPreferences()
        let engine = FakeSpeechModelEngine()
        engine.set(v2.id, .installed)
        let store = makeSpeechModelsStore(engine: engine, preferences: preferences)
        store.setSpoken("de")
        let found = foundSpeechModel("example-org/parakeet-de-coreml", languages: .only(["de"]))
        store.choose(found: found)
        #expect(store.choice.picked)
        await store.clearAll()
        #expect(engine.removedAll)
        // Back to the phone's language ("en" here), with no found models and no choice kept.
        #expect(store.choice.spoken == "en")
        #expect(preferences.load().spoken == "en")
        #expect(preferences.load().found.isEmpty)
        #expect(store.choice.model(found.id) == nil)
        #expect(!store.choice.picked)
        #expect(store.choice.active == nil)
        #expect(store.chosenModel == store.suggestedModel)
        #expect(store.onPhone.isEmpty)
        #expect(!store.isReady)
    }

    @Test func withoutDownloadsOrBuiltIn_theScreenIsHidden() {
        let engine = FakeSpeechModelEngine()
        engine.supportsDownloads = false
        #expect(!makeSpeechModelsStore(engine: engine, hasBuiltIn: false).isAvailable)
        let builtInOnly = makeSpeechModelsStore(engine: engine, hasBuiltIn: true)
        #expect(builtInOnly.isAvailable)
        #expect(builtInOnly.choice.models == [SpeechModelCatalog.builtIn])
    }

    @Test func mobileData_isAskedOfTheEngine() {
        let engine = FakeSpeechModelEngine()
        let store = makeSpeechModelsStore(engine: engine)
        store.useMobileData()
        #expect(engine.mobileDataAllowed)
    }

    @Test func declineSetup_onlyCountsWithNoModel_andIsSavedPerLanguage() {
        let preferences = isolatedSpeechModelPreferences()
        let english = makeSpeechModelsStore(preferences: preferences, hasBuiltIn: false, spoken: "en")
        english.declineSetup()
        #expect(!english.setupDeclined)
        english.setSpoken("zh")
        #expect(english.hasNoModel)
        #expect(!english.setupDeclined)
        english.declineSetup()
        #expect(english.setupDeclined)
        #expect(preferences.load().declinedSetup == ["zh"])
        let relaunched = makeSpeechModelsStore(preferences: preferences, hasBuiltIn: false, spoken: "en")
        #expect(relaunched.choice.spoken == "zh")
        #expect(relaunched.setupDeclined)
    }

    @Test func savedStateFromBeforeDeclinedSetup_stillLoads() throws {
        let preferences = isolatedSpeechModelPreferences()
        let old = #"{"spoken":"zh","picked":false,"found":[]}"#
        preferences.defaults.set(Data(old.utf8), forKey: SpeechModelPreferences.key)
        let store = makeSpeechModelsStore(preferences: preferences, hasBuiltIn: false)
        #expect(store.choice.spoken == "zh")
        #expect(!store.setupDeclined)
    }

    @Test func clearAll_forgetsADeclinedSetup() async {
        let preferences = isolatedSpeechModelPreferences()
        let store = makeSpeechModelsStore(preferences: preferences, hasBuiltIn: false, spoken: "zh")
        store.declineSetup()
        await store.clearAll()
        store.setSpoken("zh")
        #expect(!store.setupDeclined)
    }

    @Test func clearAll_bringsTheInviteBack() async {
        let store = makeSpeechModelsStore(preferences: isolatedSpeechModelPreferences())
        store.dismissInvite(reason: "closed")
        #expect(!store.invitesDictation)
        await store.clearAll()
        #expect(store.invitesDictation)
    }

    @Test func download_endsTheInvite_evenWhenCancelled() {
        let store = makeSpeechModelsStore(preferences: isolatedSpeechModelPreferences())
        #expect(store.invitesDictation)
        store.download()
        store.cancel()
        #expect(!store.invitesDictation)
    }
}
