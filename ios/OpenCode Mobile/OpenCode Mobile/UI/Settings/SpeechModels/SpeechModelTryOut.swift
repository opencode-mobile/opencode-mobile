import Foundation
import Observation

/// Try it from Speech models: the normal dictation card with its own recordings, run with the active model. Nothing
/// is inserted anywhere; the review's primary ("Back to models") ends it, as does a try with nothing heard.
@MainActor
@Observable
final class SpeechModelTryOut {
    let tag: String
    private(set) var state = ComposerDictationState()
    /// Set once the try-out is over; the host closes its sheet.
    private(set) var ended = false

    @ObservationIgnored let region = ComposerDictation(host: "speech_models")
    @ObservationIgnored let driver: ComposerDictationDriver

    init(tag: String, driver: ComposerDictationDriver? = nil) {
        self.tag = tag
        self.driver = driver ?? ComposerDictationDriver()
        region.onChange = { [weak self] in self?.regionChanged() }
        region.onLevelChange = { [weak self] dictation in self?.state.dictation = dictation }
        // The review's primary is "Back to models": the recordings stay here.
        region.onInsert = { [weak self] _ in self?.end() }
    }

    var cardState: OpenCodeDictationCardState? {
        guard var card = state.dictation?.cardState else { return nil }
        card.tryOutTag = tag
        return card
    }

    func start() async {
        await driver.begin(region)
        // No model to try after all (removed meanwhile): nothing opened.
        if state.dictation == nil { end() }
    }

    func perform(_ action: OpenCodeDictationCardAction) {
        if action == .unavailableAction {
            Task { await driver.begin(region) }
            return
        }
        region.perform(action)
    }

    func end() {
        guard !ended else { return }
        driver.stop()
        region.discardAll(reason: "tryout")
        ended = true
    }

    private func regionChanged() {
        state = region.state
        driver.apply(DictationSessionDemand(state.dictation), to: region)
        // Nothing heard and nothing kept: back to the models.
        if state.dictation == nil { end() }
    }
}
