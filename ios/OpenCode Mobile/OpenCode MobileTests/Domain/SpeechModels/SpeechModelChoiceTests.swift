import Foundation
import Testing
@testable import OpenCode_Mobile

@MainActor
struct SpeechModelChoiceTests {
    private let v2 = SpeechModelCatalog.parakeetV2
    private let ultra = SpeechModelCatalog.parakeetUltra
    private let redux = SpeechModelCatalog.parakeetRedux
    private let builtIn = SpeechModelCatalog.builtIn

    private func choice(spoken: String = "en", builtIn hasBuiltIn: Bool = true) -> SpeechModelChoice {
        SpeechModelChoice(models: SpeechModelCatalog.downloads + (hasBuiltIn ? [builtIn] : []), spoken: spoken)
    }

    private func phases(_ installed: [SpeechModel], underWay: SpeechModel? = nil) -> (String) -> SpeechModelPhase {
        { id in
            if installed.contains(where: { $0.id == id }) { return .installed }
            if id == underWay?.id { return .downloading(fraction: 0.5, done: 1, total: 2) }
            return .none
        }
    }

    @Test func suggestion_followsTheLanguage() {
        #expect(choice(spoken: "en").suggested == v2)
        #expect(choice(spoken: "de").suggested == ultra)
        #expect(choice(spoken: "uk").suggested == ultra)
        #expect(choice(spoken: "ja").suggested == nil)
        #expect(choice(spoken: "zh").suggested == nil)
    }

    @Test func freshChoice_offersTheSuggestionAndNothingIsActive() {
        var choice = choice()
        choice.settle(phases([]))
        #expect(choice.chosen == v2.id)
        #expect(choice.active == nil)
    }

    @Test func installedSuggestion_becomesActive() {
        var choice = choice()
        choice.settle(phases([v2]))
        #expect(choice.chosen == v2.id)
        #expect(choice.active == v2.id)
    }

    @Test func modelOnThePhoneThatKnowsTheLanguage_winsOverTheSuggestion() {
        var choice = choice(spoken: "de")
        choice.settle(phases([redux]))
        #expect(choice.chosen == redux.id)
        #expect(choice.active == redux.id)
    }

    @Test func pickingAnotherModelWhileOneDownloads_dropsTheUnfinishedOne() {
        var choice = choice()
        choice.settle(phases([]))
        let dropped = choice.pick(ultra.id, phases([], underWay: v2))
        #expect(dropped == v2)
        #expect(choice.chosen == ultra.id)
        #expect(choice.picked)
    }

    @Test func pickingAModelWhileAnotherIsInUse_keepsDictationOnItUntilReady() {
        var choice = choice()
        choice.settle(phases([v2]))
        let dropped = choice.pick(ultra.id, phases([v2]))
        #expect(dropped == nil)
        #expect(choice.chosen == ultra.id)
        #expect(choice.active == v2.id)
        choice.settle(phases([v2, ultra]))
        #expect(choice.active == ultra.id)
    }

    @Test func languageChange_reEvaluatesTheChoiceAndDeletesNothing() {
        var choice = choice()
        choice.settle(phases([v2]))
        choice.setSpoken("de", phases([v2]))
        #expect(choice.chosen == ultra.id)
        // V2 doesn't know German: dictation waits for a model that does, and V2 stays on the phone.
        #expect(choice.active == nil)
        #expect(choice.onPhone(phases([v2])) == [v2])
        choice.setSpoken("en", phases([v2]))
        #expect(choice.chosen == v2.id)
        #expect(choice.active == v2.id)
    }

    @Test func languageWithoutAModel_isTheGap() {
        var choice = choice(spoken: "zh")
        choice.settle(phases([v2]))
        #expect(choice.chosen == nil)
        #expect(choice.active == nil)
    }

    @Test func builtIn_isNeverChosenAutomaticallyButWorksAtOnceWhenPicked() {
        var choice = choice(spoken: "zh")
        choice.settle(phases([]))
        #expect(choice.chosen == nil)
        choice.pick(SpeechModel.builtInID, phases([]))
        #expect(choice.chosen == SpeechModel.builtInID)
        #expect(choice.active == SpeechModel.builtInID)
        #expect(choice.onPhone(phases([])).isEmpty)
    }

    @Test func removingTheModelInUse_switchesToAnotherThatKnowsTheLanguage() {
        var choice = choice()
        choice.settle(phases([v2, ultra]))
        #expect(choice.active == v2.id)
        let next = choice.successor(removing: v2.id, phases([v2, ultra]))
        #expect(next == ultra)
        choice.removed(v2.id, next: next, phases([ultra]))
        #expect(choice.active == ultra.id)
    }

    @Test func removingTheOnlyModel_stopsDictation() {
        var choice = choice()
        choice.settle(phases([v2]))
        #expect(choice.successor(removing: v2.id, phases([v2])) == nil)
        choice.removed(v2.id, next: nil, phases([]))
        #expect(choice.active == nil)
        #expect(choice.chosen == v2.id)
    }

    @Test func foundModel_goesBeforeBuiltInAndLeavesWhenDroppedUnfinished() {
        var choice = choice()
        let found = foundSpeechModel()
        choice.add(found)
        #expect(choice.models.map(\.id) == SpeechModelCatalog.downloads.map(\.id) + [found.id, SpeechModel.builtInID])
        choice.pick(found.id, phases([]))
        choice.pick(v2.id, phases([]))
        #expect(choice.model(found.id) == nil)
    }

    @Test func removingAFoundModel_removesItFromThePicker() {
        var choice = choice()
        let found = foundSpeechModel()
        choice.add(found)
        choice.pick(found.id, phases([found]))
        choice.removed(found.id, next: nil, phases([]))
        #expect(choice.model(found.id) == nil)
        #expect(choice.chosen == v2.id)
    }
}
