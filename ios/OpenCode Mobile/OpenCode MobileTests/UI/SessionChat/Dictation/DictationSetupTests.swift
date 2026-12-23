import Foundation
import Testing
import VoiceEngineKit
@testable import OpenCode_Mobile

/// First use from the composer: the setup card, the download pill and mic ring, failure, and the ready pill.
@MainActor
struct DictationSetupTests {
    private let v2 = SpeechModelCatalog.parakeetV2

    /// The ready pill's pause, released by the test.
    private final class Pause: @unchecked Sendable {
        private let lock = NSLock()
        private var waiting: [CheckedContinuation<Void, Error>] = []

        var count: Int { lock.withLock { waiting.count } }

        func wait() async throws {
            try await withCheckedThrowingContinuation { continuation in lock.withLock { waiting.append(continuation) } }
        }

        func release() {
            let all = lock.withLock { () -> [CheckedContinuation<Void, Error>] in
                defer { waiting = [] }
                return waiting
            }
            all.forEach { $0.resume() }
        }
    }

    private func make(
        spoken: String = "en",
        hasBuiltIn: Bool = true,
        preferences: SpeechModelPreferences = isolatedSpeechModelPreferences()
    ) -> (DictationSetup, FakeSpeechModelEngine, Pause) {
        let engine = FakeSpeechModelEngine()
        let pause = Pause()
        let store = makeSpeechModelsStore(engine: engine, preferences: preferences, hasBuiltIn: hasBuiltIn, spoken: spoken)
        let setup = DictationSetup(store: store, pause: { _ in try await pause.wait() })
        return (setup, engine, pause)
    }

    @Test func mic_withNoModel_opensTheSetupCard() {
        let (setup, _, _) = make()
        #expect(setup.state.card == nil)
        setup.show()
        #expect(setup.state.card?.body == .download(button: SpeechModelsText.downloadButton(v2.bytes)))
        #expect(setup.state.pill == nil)
    }

    @Test func notNow_closesTheCard() {
        let (setup, _, _) = make()
        setup.show()
        #expect(setup.perform(.notNow) == nil)
        #expect(setup.state.card == nil)
        // A model this phone can download: the next tap offers it again.
        #expect(setup.show() == nil)
        #expect(setup.state.card != nil)
    }

    @Test func speechModels_closesTheCardAndAsksTheHostToOpenTheScreen() {
        let (setup, _, _) = make()
        setup.show()
        #expect(setup.perform(.openModels) == .speechModels)
        #expect(setup.state.card == nil)
    }

    @Test func download_hideShowsThePillAndTheMicRing_tapBringsTheCardBack() {
        let (setup, engine, _) = make()
        setup.show()
        setup.perform(.download)
        engine.set(v2.id, .downloading(fraction: 0.26, done: 26, total: 100))
        #expect(setup.state.card?.body == .progress(percent: 26, accessibilityLabel: "Downloading Parakeet V2"))
        #expect(setup.state.micProgress == 0.26)
        setup.perform(.hide)
        #expect(setup.state.card == nil)
        #expect(setup.state.pill == .downloading(label: "Speech model 26%", fraction: 0.26))
        #expect(setup.tapPill() == nil)
        #expect(setup.state.card != nil)
    }

    @Test func settingUp_pillTurnsWithoutAShare() {
        let (setup, engine, _) = make(spoken: "de")
        setup.store.pick(SpeechModelCatalog.parakeetRedux.id)
        engine.set(SpeechModelCatalog.parakeetRedux.id, .settingUp)
        #expect(setup.state.pill == .downloading(label: "Setting up…", fraction: nil))
    }

    @Test func failure_showsTheFailedCardOrThePillWhenHidden() {
        let (setup, engine, _) = make()
        setup.show()
        setup.perform(.download)
        setup.perform(.hide)
        engine.set(v2.id, .failed(.network))
        #expect(setup.state.pill == .failed)
        #expect(setup.state.pill?.label == "Download interrupted")
        #expect(setup.state.micProgress == nil)
        _ = setup.tapPill()
        #expect(setup.state.card?.body == .failed(message: "Couldn’t download. Check the connection."))
        setup.perform(.download)
        #expect(engine.downloads == [v2.id, v2.id])
    }

    @Test func pillWithoutTheCard_opensSpeechModels() {
        let (setup, engine, _) = make()
        setup.store.download()
        engine.set(v2.id, .downloading(fraction: 0.5, done: 1, total: 2))
        #expect(setup.tapPill() == .speechModels)
    }

    @Test func ready_closesTheCardWithABriefPill() async throws {
        let (setup, engine, pause) = make()
        setup.show()
        setup.perform(.download)
        engine.set(v2.id, .installed)
        setup.follow(setup.store.lastEvent)
        #expect(setup.state.card == nil)
        #expect(setup.state.pill == .ready(label: "Parakeet V2 is ready"))
        #expect(setup.state.micProgress == nil)
        try await expectEventually { pause.count == 1 }
        pause.release()
        try await expectEventually { setup.state.pill == nil }
    }

    @Test func sameEventTwice_showsOnePill() {
        let (setup, engine, _) = make()
        setup.store.download()
        engine.set(v2.id, .installed)
        let event = setup.store.lastEvent
        setup.follow(event)
        #expect(setup.tapPill() == nil)
        setup.follow(event)
        #expect(setup.state.pill == nil)
    }

    @Test func gap_builtInWorksAtOnce() {
        let (setup, _, _) = make(spoken: "zh")
        setup.show()
        #expect(setup.state.card?.body == .gap(offersBuiltIn: true))
        setup.perform(.useBuiltIn)
        #expect(setup.store.activeModel?.isBuiltIn == true)
        #expect(setup.state.card == nil)
        #expect(setup.state.pill == .ready(label: "Dictation ready"))
    }

    @Test func noModelWithoutBuiltIn_offersOnlySearchAndLanguage() {
        let (setup, _, _) = make(spoken: "zh", hasBuiltIn: false)
        setup.show()
        #expect(setup.state.card?.subtitle == SpeechModelsText.noModel("zh"))
        #expect(setup.state.card?.body == .gap(offersBuiltIn: false))
        #expect(setup.state.pill == nil)
        #expect(setup.state.micProgress == nil)
    }

    @Test func noModel_findMoreOpensSearch_changeLanguageOpensSpeechModels() {
        let (setup, _, _) = make(spoken: "zh", hasBuiltIn: false)
        setup.show()
        #expect(setup.perform(.findMore) == .search)
        #expect(setup.state.card == nil)
        let (other, _, _) = make(spoken: "zh", hasBuiltIn: false)
        other.show()
        #expect(other.perform(.changeLanguage) == .speechModels)
        #expect(other.state.card == nil)
    }

    @Test func noModel_afterNotNow_theMicOpensSpeechModelsInsteadOfTheCard() {
        let (setup, _, _) = make(spoken: "zh", hasBuiltIn: false)
        #expect(setup.show() == nil)
        #expect(setup.perform(.notNow) == nil)
        for _ in 0 ..< 3 {
            #expect(setup.show() == .speechModels)
            #expect(setup.state.card == nil)
        }
    }

    @Test func noModel_declinedSurvivesARelaunchButNotAnotherLanguage() {
        let preferences = isolatedSpeechModelPreferences()
        let (first, _, _) = make(spoken: "zh", hasBuiltIn: false, preferences: preferences)
        first.show()
        first.perform(.notNow)
        let (relaunched, _, _) = make(spoken: "zh", hasBuiltIn: false, preferences: preferences)
        #expect(relaunched.show() == .speechModels)
        relaunched.store.setSpoken("ko")
        #expect(relaunched.show() == nil)
        #expect(relaunched.state.card?.body == .gap(offersBuiltIn: false))
    }

    @Test func noModel_aFoundModelForTheLanguageEndsTheDeadEnd() {
        let (setup, _, _) = make(spoken: "zh", hasBuiltIn: false)
        setup.show()
        setup.perform(.notNow)
        setup.store.choose(found: foundSpeechModel("example-org/zh-demo-coreml", languages: .only(["zh"])))
        #expect(setup.show() == nil)
        #expect(setup.state.card?.body == .download(button: SpeechModelsText.downloadButton(foundSpeechModel().bytes)))
    }

    @Test func secondModelDownloading_leavesTheMicAlone() {
        let (setup, engine, _) = make()
        engine.set(v2.id, .installed)
        setup.store.pick(SpeechModelCatalog.parakeetUltra.id)
        setup.store.download()
        engine.set(SpeechModelCatalog.parakeetUltra.id, .downloading(fraction: 0.1, done: 1, total: 10))
        #expect(setup.state.micProgress == nil)
        #expect(setup.state.pill == .downloading(label: "Speech model 10%", fraction: 0.1))
    }

    @Test func invite_showsUntilClosed_andStaysClosedAfterARelaunch() {
        let preferences = isolatedSpeechModelPreferences()
        let (setup, _, _) = make(preferences: preferences)
        #expect(setup.state.pill == .invite)
        setup.dismissInvite()
        #expect(setup.state.pill == nil)
        let (relaunched, _, _) = make(preferences: preferences)
        #expect(relaunched.state.pill == nil)
    }

    @Test func invite_tapOpensTheSetupCard_andNotNowEndsIt() {
        let (setup, _, _) = make()
        #expect(setup.tapPill() == nil)
        #expect(setup.state.card != nil)
        setup.perform(.notNow)
        #expect(setup.state.card == nil)
        #expect(setup.state.pill == nil)
    }

    @Test func invite_needsAModelToOfferAndNoneInUse() {
        #expect(make(spoken: "zh").0.state.pill == nil)
        let (setup, engine, _) = make()
        engine.set(v2.id, .installed)
        #expect(setup.state.pill == nil)
    }
}
