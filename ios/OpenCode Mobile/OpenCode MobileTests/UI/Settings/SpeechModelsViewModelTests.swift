import Foundation
import Testing
import VoiceEngineKit
@testable import OpenCode_Mobile

/// Search results set by the test; each call is recorded.
private final class FakeSpeechModelSearch: SpeechModelSearching, @unchecked Sendable {
    private let lock = NSLock()
    private var _queries: [String] = []
    var results: [SpeechModel] = SpeechModelCatalog.downloads
    var fails = false

    var queries: [String] { lock.withLock { _queries } }

    func search(_ query: String) async throws -> [SpeechModel] {
        lock.withLock { _queries.append(query) }
        if fails { throw URLError(.notConnectedToInternet) }
        return results
    }
}

/// A pause the test releases by hand, so the debounce is deterministic.
private actor ManualPause {
    private var waiters: [CheckedContinuation<Void, Error>] = []

    var count: Int { waiters.count }

    func wait() async throws {
        try await withCheckedThrowingContinuation { waiters.append($0) }
        try Task.checkCancellation()
    }

    func releaseAll() {
        let all = waiters
        waiters = []
        all.forEach { $0.resume() }
    }
}

@MainActor
struct SpeechModelsViewModelTests {
    private let v2 = SpeechModelCatalog.parakeetV2
    private let ultra = SpeechModelCatalog.parakeetUltra

    private func model(
        engine: FakeSpeechModelEngine? = nil,
        spoken: String = "en",
        hasBuiltIn: Bool = true,
        search: FakeSpeechModelSearch? = nil,
        pause: ManualPause = ManualPause()
    ) -> SpeechModelsViewModel {
        SpeechModelsViewModel(
            store: makeSpeechModelsStore(engine: engine ?? FakeSpeechModelEngine(), hasBuiltIn: hasBuiltIn, spoken: spoken),
            searcher: search ?? FakeSpeechModelSearch(),
            pause: { _ in try await pause.wait() }
        )
    }

    @Test func card_offersTheSuggestedDownloadWithItsSize() {
        let card = model().state.card
        #expect(card.title == "English dictation")
        #expect(card.subtitle == "Parakeet V2 · Works offline")
        #expect(card.body == .download(button: "Download · \(SpeechModelsText.size(v2.bytes))"))
    }

    @Test func card_followsTheDownload() {
        let engine = FakeSpeechModelEngine()
        let model = model(engine: engine)
        model.download()
        engine.set(v2.id, .downloading(fraction: 0.267, done: 1, total: 4))
        #expect(model.state.card.body == .progress(percent: 26, accessibilityLabel: "Downloading Parakeet V2"))
        engine.set(v2.id, .waitingForWiFi(fraction: 0.5, done: 2, total: 4))
        #expect(model.state.card.body == .waitingForWiFi(percent: 50))
        engine.set(v2.id, .failed(.storageFull))
        #expect(model.state.card.body == .failed(message: "Not enough free storage on this phone."))
        engine.set(v2.id, .installed)
        #expect(model.state.card.body == .ready)
        #expect(model.state.card.subtitle.hasSuffix("· Ready"))
        #expect(model.tryOutTag == "Trying Parakeet V2 · English")
    }

    @Test func card_saysWhichModelDictationUsesUntilTheNewOneIsReady() {
        let engine = FakeSpeechModelEngine()
        engine.set(v2.id, .installed)
        let model = model(engine: engine)
        model.pick(ultra.id)
        #expect(model.state.card.subtitle == "Parakeet Ultra · using Parakeet V2 until ready")
    }

    @Test func gap_offersBuiltInAndSearch() {
        let state = model(spoken: "zh").state
        #expect(state.card.body == .gap(offersBuiltIn: true))
        #expect(state.card.subtitle.hasPrefix("No Chinese model for "))
        #expect(state.modelSubtitle == "Find more models")
        #expect(state.pickerRows.map(\.id) == [SpeechModel.builtInID])
    }

    @Test func gapWithoutBuiltIn_saysSoAndOffersOnlySearch() {
        let state = model(spoken: "zh", hasBuiltIn: false).state
        #expect(state.card.body == .gap(offersBuiltIn: false))
        #expect(state.card.subtitle == SpeechModelsText.noModel("zh"))
        #expect(state.pickerRows.isEmpty)
        #expect(state.pickerNote == SpeechModelsText.noModel("zh"))
    }

    @Test func gapSearch_listsEveryTrustedModelDisabledWithTheReason() async throws {
        let search = FakeSpeechModelSearch()
        search.results = SpeechModelCatalog.downloads + [foundSpeechModel()]
        let model = model(spoken: "zh", hasBuiltIn: false, search: search)
        model.search("")
        try await expectEventually { model.state.search != .searching }
        guard case let .results(sections) = model.state.search else {
            Issue.record("expected results, got \(model.state.search)")
            return
        }
        #expect(sections.map(\.header) == [SpeechModelCatalog.trustedPublisher])
        let rows = sections.flatMap(\.rows)
        #expect(rows.map(\.id) == SpeechModelCatalog.downloads.map(\.id))
        #expect(rows.allSatisfy { !$0.enabled && $0.subtitle.hasSuffix(SpeechModelsText.noSupport("zh")) })
        model.choose(SpeechModelCatalog.parakeetV2.id)
        #expect(model.store.hasNoModel)
    }

    @Test func picker_marksTheSuggestionAndModelsOnThePhone() {
        let engine = FakeSpeechModelEngine()
        engine.set(ultra.id, .installed)
        let rows = model(engine: engine).state.pickerRows
        #expect(rows.map(\.id) == [v2.id, ultra.id, SpeechModelCatalog.parakeetRedux.id, SpeechModel.builtInID])
        #expect(rows[0].tag == "Suggested")
        #expect(rows[1].subtitle.hasSuffix("On this phone"))
        #expect(rows[3].subtitle == "No download, less accurate")
    }

    @Test func storage_listsModelsOnThePhoneWithTheOneInUse() {
        let engine = FakeSpeechModelEngine()
        engine.set(v2.id, .installed)
        engine.set(ultra.id, .installed)
        let state = model(engine: engine).state
        #expect(state.storageRows.map(\.id) == [v2.id, ultra.id])
        #expect(state.storageRows[0].subtitle.hasSuffix("In use"))
        #expect(state.storageSummary?.hasPrefix("2 models · ") == true)
        #expect(model().state.storageSummary == nil)
    }

    @Test func removal_saysWhatItFreesAndWhatDictationDoesNext() async {
        let engine = FakeSpeechModelEngine()
        engine.set(v2.id, .installed)
        engine.set(ultra.id, .installed)
        let model = model(engine: engine)
        let size = SpeechModelsText.size(v2.bytes)
        #expect(model.removal(v2.id)?.title == "Remove Parakeet V2?")
        #expect(model.removal(v2.id)?.message == "Frees \(size). Dictation switches to Parakeet Ultra.")
        #expect(model.removal(ultra.id)?.message == "Frees \(SpeechModelsText.size(ultra.bytes)).")
        await model.remove(v2.id)
        #expect(model.snackbar == "Removed Parakeet V2")
        #expect(model.removal(ultra.id)?.message.hasSuffix("Dictation stops until you download a model.") == true)
    }

    @Test func search_beforeTypingRunsAtOnce() async throws {
        let search = FakeSpeechModelSearch()
        let model = model(search: search)
        model.search("")
        try await expectEventually { model.state.search != .searching }
        #expect(search.queries == [""])
        // Every catalogue model is in the picker already, so the publisher's whole list shows.
        guard case let .results(sections) = model.state.search else {
            Issue.record("expected results")
            return
        }
        #expect(sections.map(\.header) == ["FluidInference"])
        #expect(sections[0].rows.map(\.tag) == ["In picker", "In picker", "In picker"])
    }

    @Test func search_typingWaitsAndANewerQueryCancelsTheOlder() async throws {
        let search = FakeSpeechModelSearch()
        let pause = ManualPause()
        let model = model(search: search, pause: pause)
        model.search("par")
        model.search("parakeet")
        try await expectEventually { await pause.count == 2 }
        #expect(search.queries.isEmpty)
        await pause.releaseAll()
        try await expectEventually { model.state.search != .searching }
        #expect(search.queries == ["parakeet"])
    }

    @Test func search_failureOffersTryAgain() async throws {
        let search = FakeSpeechModelSearch()
        search.fails = true
        let model = model(search: search)
        model.search("")
        try await expectEventually { model.state.search == .failed }
        search.fails = false
        model.retrySearch()
        try await expectEventually { model.state.search != .searching && model.state.search != .failed }
    }

    @Test func search_noMatchesNamesTheQuery() async throws {
        let search = FakeSpeechModelSearch()
        search.results = []
        let pause = ManualPause()
        let model = model(search: search, pause: pause)
        model.search(" whisper ")
        try await expectEventually { await pause.count == 1 }
        await pause.releaseAll()
        try await expectEventually { model.state.search != .searching }
        #expect(model.state.search == .noMatches(query: "whisper"))
    }

    @Test func choosingAResult_selectsItAndTheCardOffersItsDownload() async throws {
        let search = FakeSpeechModelSearch()
        let found = foundSpeechModel()
        let german = foundSpeechModel("example-org/parakeet-de-coreml", languages: .only(["de"]))
        search.results = [found, german]
        let pause = ManualPause()
        let model = model(search: search, pause: pause)
        model.search("demo")
        try await expectEventually { await pause.count == 1 }
        await pause.releaseAll()
        try await expectEventually { model.state.search != .searching }
        guard case let .results(sections) = model.state.search else {
            Issue.record("expected results")
            return
        }
        #expect(sections.map(\.header) == ["Other publishers"])
        let rows = sections[0].rows
        #expect(rows[0].tag == "Not tested")
        #expect(rows[0].title == "Parakeet Demo · example-org")
        #expect(!rows[1].enabled)
        #expect(rows[1].subtitle.hasSuffix("No support for English"))

        model.choose(german.id)
        #expect(model.store.choice.chosen == v2.id)
        model.choose(found.id)
        #expect(model.store.choice.chosen == found.id)
        guard case .download = model.state.card.body else {
            Issue.record("expected the download card")
            return
        }
    }

    @Test func languages_includeTheSpokenOneAndAreSortedByName() {
        let codes = SpeechModelsViewModel.languageCodes(spoken: "sw")
        #expect(codes.contains("sw"))
        #expect(codes.contains("en"))
        let names = codes.map { SpeechModelsText.language($0) }
        #expect(names == names.sorted { $0.localizedStandardCompare($1) == .orderedAscending })
    }
}
