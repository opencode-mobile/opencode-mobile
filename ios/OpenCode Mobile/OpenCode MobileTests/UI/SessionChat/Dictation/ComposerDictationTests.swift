import Foundation
import Testing
@testable import OpenCode_Mobile

@MainActor
struct ComposerDictationTests {
    /// A clock the test moves by hand.
    private final class Clock {
        var now = Date(timeIntervalSinceReferenceDate: 1_000)
        func advance(_ seconds: Double) { now = now.addingTimeInterval(seconds) }
    }

    private let clock = Clock()

    private func makeRegion() -> (ComposerDictation, inserted: () -> [String]) {
        let region = ComposerDictation(host: "test", now: { [clock] in clock.now })
        var inserted: [String] = []
        region.onInsert = { inserted.append($0) }
        return (region, { inserted })
    }

    private var dictation: (ComposerDictation) -> ComposerDictationUiState? { { $0.state.dictation } }

    /// The take the session is listening for.
    private func listeningTake(_ region: ComposerDictation) -> Int? {
        if case let .listen(id) = region.state.dictation?.sessionDemand { return id }
        return nil
    }

    /// Speaks `text` into the current take, taps Done and lets the session deliver it.
    private func record(_ text: String, seconds: Double = 2, in region: ComposerDictation) {
        region.partial(committed: text, volatile: "")
        clock.advance(seconds)
        region.done()
        guard case let .finish(id) = region.state.dictation?.sessionDemand else {
            Issue.record("Done did not ask the session to finish")
            return
        }
        region.takeFinished(takeID: id, text: text)
    }

    private func texts(_ region: ComposerDictation) -> [String] {
        region.state.dictation?.recordings.map(\.text) ?? []
    }

    @Test(arguments: ["", "Run the tests"])
    func sendWaitsForFinalWordsAndOnlySendsOnce(preview: String) throws {
        let (region, inserted) = makeRegion()
        var sent: [String] = []
        region.onSend = { sent.append($0) }
        region.begin(languageLabel: "English", onDevice: true)
        let id = try #require(listeningTake(region))
        region.partial(committed: preview, volatile: "")
        region.perform(.send)
        region.perform(.send)
        #expect(region.state.dictation?.sessionDemand == .finish(takeID: id))
        #expect(sent.isEmpty)
        region.takeFinished(takeID: id, text: "Run the tests on both platforms.")
        region.takeFinished(takeID: id, text: "duplicate")
        #expect(sent == ["Run the tests on both platforms."])
        #expect(inserted().isEmpty)
        #expect(region.state.dictation == nil)
    }

    @Test func previewIsKeptWhenWordsAreOnlyAdded() {
        #expect(DictationPreview.isKept("", in: "Run the tests"))
        #expect(DictationPreview.isKept("run the tests", in: "Run the tests."))
        #expect(DictationPreview.isKept("Run the tests", in: "Run the tests, on both platforms."))
        #expect(DictationPreview.isKept("テストを", in: "テストを実行して"))
        #expect(!DictationPreview.isKept("Test iOS", in: "Test Android"))
        #expect(!DictationPreview.isKept("You can", in: "You cannot"))
        #expect(!DictationPreview.isKept("You can", in: "You can't"))
        #expect(!DictationPreview.isKept("Run the tests", in: "Run the"))
    }

    @Test func aHostWithoutSendIgnoresSendAndShowsNoWarning() throws {
        let (region, inserted) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        let id = try #require(listeningTake(region))
        region.partial(committed: "Run the", volatile: "")
        region.perform(.send)
        #expect(region.state.dictation?.phase == .recording)
        region.done()
        region.takeFailed(takeID: id, message: nil, permissionDenied: false)
        #expect(texts(region) == ["Run the"])
        #expect(region.state.dictation?.warning == nil)
        #expect(inserted().isEmpty)
    }

    @Test func reviewInsteadKeepsFinalTextAndSendIncludesAllRecordings() throws {
        let (region, _) = makeRegion()
        var sent: [String] = []
        region.onSend = { sent.append($0) }
        region.begin(languageLabel: "English", onDevice: true)
        record("First", in: region)
        region.recordMore()
        let id = try #require(listeningTake(region))
        region.perform(.send)
        region.perform(.reviewInstead)
        #expect(region.state.dictation?.sessionDemand == .finish(takeID: id))
        region.takeFinished(takeID: id, text: "Second")
        #expect(sent.isEmpty)
        region.select(try #require(region.state.dictation?.recordings.first?.id))
        region.perform(.send)
        #expect(sent == ["First Second"])
    }

    @Test func correctionsAndFailuresRequireReview() throws {
        let (region, _) = makeRegion()
        var sent: [String] = []
        region.onSend = { sent.append($0) }
        region.begin(languageLabel: "English", onDevice: true)
        let id = try #require(listeningTake(region))
        region.partial(committed: "Test ", volatile: "iOS")
        region.send()
        region.partial(committed: "Test Android", volatile: "")
        region.takeFinished(takeID: id, text: "Test Android")
        #expect(region.state.dictation?.warning == .changed)
        region.recordMore()
        let second = try #require(listeningTake(region))
        region.send()
        region.partial(committed: "and", volatile: " iOS")
        region.takeFailed(takeID: second, message: nil, permissionDenied: false)
        region.takeFinished(takeID: second, text: "late")
        #expect(region.state.dictation?.warning == .incomplete)
        #expect(texts(region) == ["Test Android", "and iOS"])
        #expect(sent.isEmpty)
        // Editing the review keeps the warning: only a new take clears it.
        region.select(try #require(region.state.dictation?.recordings.first?.id))
        region.deleteSelected()
        #expect(texts(region) == ["and iOS"])
        #expect(region.state.dictation?.warning == .incomplete)
    }

    @Test func emptyOrInterruptedTakeCannotSendPriorRecordings() throws {
        let (region, _) = makeRegion()
        var sent: [String] = []
        region.onSend = { sent.append($0) }
        region.begin(languageLabel: "English", onDevice: true)
        record("First", in: region)
        region.recordMore()
        let id = try #require(listeningTake(region))
        region.send()
        region.takeFinished(takeID: id, text: " ")
        region.recordMore()
        let next = try #require(listeningTake(region))
        region.send()
        region.cancelForBackground()
        region.takeFinished(takeID: next, text: "late")
        #expect(sent.isEmpty)
        #expect(texts(region) == ["First"])
    }

    // MARK: - Recording

    @Test func begin_startsATakeAndAsksTheSessionToListen() {
        let (region, _) = makeRegion()

        region.begin(languageLabel: "English", onDevice: true)

        #expect(region.state.dictation?.phase == .recording)
        #expect(region.state.dictation?.take?.startedAt == clock.now)
        #expect(listeningTake(region) != nil)
    }

    @Test func done_transcribesThenAppendsARecordingWithTheFrozenDuration() {
        let (region, _) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        region.partial(committed: "Run the tests", volatile: " now")
        clock.advance(7)

        region.done()

        #expect(region.state.dictation?.phase == .transcribing)
        #expect(region.state.dictation?.take?.durationSeconds == 7)
        #expect(region.state.dictation?.take?.level == 0)
        guard case let .finish(id) = region.state.dictation?.sessionDemand else {
            Issue.record("expected finish")
            return
        }
        // Transcription time does not count.
        clock.advance(3)
        region.takeFinished(takeID: id, text: "  Run the tests now ")

        #expect(region.state.dictation?.phase == .review)
        #expect(region.state.dictation?.take == nil)
        #expect(region.state.dictation?.recordings.map(\.text) == ["Run the tests now"])
        #expect(region.state.dictation?.recordings.first?.durationSeconds == 7)
        #expect(region.state.dictation?.sessionDemand == .idle)
    }

    @Test func partialsAndDoneAreIgnoredOutsideRecording() {
        let (region, _) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        record("one", in: region)

        region.partial(committed: "late", volatile: "")
        region.done()

        #expect(region.state.dictation?.phase == .review)
        #expect(region.state.dictation?.take == nil)
    }

    @Test func staleTakeResultIsIgnored() {
        let (region, _) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        region.done()

        region.takeFinished(takeID: 999, text: "stale")

        #expect(region.state.dictation?.phase == .transcribing)
    }

    @Test func emptyFinalText_closesWithNoSpeechAndNoUndo() {
        let (region, _) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)

        record("", in: region)

        #expect(region.state.dictation == nil)
        #expect(region.state.notice?.kind == .noSpeech)
        #expect(region.state.notice?.detail == nil)
        #expect(region.state.notice?.canUndo == false)
    }

    @Test func emptyRerecord_keepsTheOriginalInPlace() {
        let (region, _) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        record("one", in: region)
        region.recordMore()
        record("two", in: region)
        let first = region.state.dictation?.recordings.first?.id ?? 0
        region.select(first)
        region.rerecord()

        record("", in: region)

        #expect(texts(region) == ["one", "two"])
        #expect(region.state.dictation?.phase == .review)
        #expect(region.state.notice?.kind == .noSpeech)
        #expect(region.state.notice?.detail == .originalKept)
    }

    @Test func cancelRecording_firstTakeClosesTheCard() {
        let (region, _) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        region.partial(committed: "half", volatile: "")

        region.perform(.cancelRecording)

        #expect(region.state.dictation == nil)
        #expect(region.state.notice == nil)
    }

    @Test func cancelRecording_moreReturnsToReview() {
        let (region, _) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        record("one", in: region)
        region.recordMore()

        region.perform(.cancelRecording)

        #expect(region.state.dictation?.phase == .review)
        #expect(texts(region) == ["one"])
        #expect(region.state.dictation?.selectedId == nil)
        #expect(region.state.notice == nil)
    }

    @Test func cancelRecording_rerecordReselectsTheOriginalWithNotice() {
        let (region, _) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        record("one", in: region)
        let id = region.state.dictation?.recordings.first?.id ?? 0
        region.select(id)
        region.rerecord()
        #expect(region.state.dictation?.take?.replacesId == id)
        #expect(region.state.dictation?.selectedId == nil)

        region.perform(.cancelRecording)

        #expect(region.state.dictation?.selectedId == id)
        #expect(texts(region) == ["one"])
        #expect(region.state.notice?.kind == .originalKept)
        #expect(region.state.notice?.canUndo == false)
    }

    @Test func rerecord_replacesOnlyTheSelectedRecordingInPlace() {
        let (region, _) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        record("one", in: region)
        region.recordMore()
        record("two", in: region)
        region.recordMore()
        record("three", in: region)
        let second = region.state.dictation?.recordings[1].id ?? 0
        region.select(second)

        region.rerecord()
        record("TWO", in: region)

        #expect(texts(region) == ["one", "TWO", "three"])
        #expect(region.state.dictation?.selectedId == nil)
    }

    // MARK: - Failures

    @Test func takeFailed_keepsTheTextHeardSoFar() {
        let (region, _) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        region.partial(committed: "Run the ", volatile: "tests")
        let id = listeningTake(region) ?? 0

        region.takeFailed(takeID: id, message: "Busy", permissionDenied: false)

        #expect(region.state.dictation?.phase == .review)
        #expect(texts(region) == ["Run the tests"])
    }

    @Test func takeFailed_withNothingShowsWhyItStopped() {
        let (region, _) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        let id = listeningTake(region) ?? 0

        region.takeFailed(takeID: id, message: nil, permissionDenied: false)
        #expect(region.state.dictation?.phase == .unavailable(.recognizerError(message: nil)))

        region.begin(languageLabel: "English", onDevice: true)
        region.takeFailed(takeID: listeningTake(region) ?? 0, message: nil, permissionDenied: true)
        #expect(region.state.dictation?.phase == .unavailable(.permissionDenied))
    }

    @Test func takeFailed_withEarlierRecordingsKeepsTheReview() {
        let (region, _) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        record("one", in: region)
        region.recordMore()

        region.takeFailed(takeID: listeningTake(region) ?? 0, message: "Busy", permissionDenied: false)

        #expect(region.state.dictation?.phase == .review)
        #expect(texts(region) == ["one"])
    }

    // MARK: - Review

    @Test func select_togglesAndPrimaryLabelFollowsTheCount() {
        let (region, _) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        record("one", in: region)
        let first = region.state.dictation?.recordings.first?.id ?? 0

        region.select(first)
        #expect(region.state.dictation?.selectedId == first)
        // One recording: Insert, not Insert all.
        #expect(region.state.dictation?.cardState.primaryTitle == "dictation.insert")

        region.select(first)
        #expect(region.state.dictation?.selectedId == nil)

        region.recordMore()
        record("two", in: region)
        region.select(first)
        #expect(region.state.dictation?.cardState.primaryTitle == "dictation.insert_all")
        #expect(region.state.dictation?.cardState.reviewLabel == "1 of 2")

        region.clearSelection()
        #expect(region.state.dictation?.selectedId == nil)
        #expect(region.state.dictation?.cardState.reviewLabel == "2 recordings")
    }

    @Test func delete_removesTheSelectionAndUndoRestoresItAtTheSameIndex() {
        let (region, _) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        for text in ["one", "two", "three"] {
            if region.state.dictation?.phase == .review { region.recordMore() }
            record(text, in: region)
        }
        region.select(region.state.dictation?.recordings[1].id ?? 0)

        region.deleteSelected()
        #expect(texts(region) == ["one", "three"])
        #expect(region.state.notice?.kind == .deleted)
        #expect(region.state.notice?.detail == .text("two"))
        #expect(region.state.notice?.canUndo == true)

        region.undoNotice()
        #expect(texts(region) == ["one", "two", "three"])
        #expect(region.state.notice == nil)
    }

    @Test func deleteLast_closesAndUndoReopensTheReview() {
        let (region, _) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        record("one", in: region)
        region.select(region.state.dictation?.recordings.first?.id ?? 0)

        region.deleteSelected()
        #expect(region.state.dictation == nil)

        region.undoNotice()
        #expect(region.state.dictation?.phase == .review)
        #expect(region.state.dictation?.languageLabel == "English")
        #expect(texts(region) == ["one"])
    }

    @Test func clear_removesEverythingAndListensAgain_undoPutsTheOldOnesFirst() {
        let (region, _) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        record("one", in: region)
        region.recordMore()
        record("two", in: region)

        region.clear()
        #expect(region.state.dictation?.phase == .recording)
        #expect(texts(region).isEmpty)
        #expect(region.state.notice?.kind == .cleared)
        #expect(region.state.notice?.detail == .recordingCount(2))

        record("three", in: region)
        region.undoNotice()

        #expect(texts(region) == ["one", "two", "three"])
    }

    /// Review with "one" and "two", then Clear: a take is listening.
    private func clearedTwo() -> ComposerDictation {
        let (region, _) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        record("one", in: region)
        region.recordMore()
        record("two", in: region)
        region.clear()
        return region
    }

    @Test func clear_thenAnEmptyTake_givesTheRecordingsBackWithNoSpeech() {
        let region = clearedTwo()

        record("", in: region)

        #expect(region.state.dictation?.phase == .review)
        #expect(texts(region) == ["one", "two"])
        #expect(region.state.notice?.kind == .noSpeech)
        #expect(region.state.notice?.canUndo == false)
    }

    @Test func clear_thenCancel_givesTheRecordingsBack() {
        let region = clearedTwo()

        region.cancelTake()

        #expect(region.state.dictation?.phase == .review)
        #expect(texts(region) == ["one", "two"])
        // Nothing is left for Undo to restore, so it can't put them back twice.
        #expect(region.state.notice == nil)
        region.undoNotice()
        #expect(texts(region) == ["one", "two"])
    }

    @Test func clear_thenAFailedTakeThatHeardNothing_givesTheRecordingsBack() throws {
        let region = clearedTwo()
        let take = try #require(listeningTake(region))

        region.takeFailed(takeID: take, message: nil, permissionDenied: false)

        #expect(region.state.dictation?.phase == .review)
        #expect(texts(region) == ["one", "two"])
    }

    @Test func clear_thenBackground_givesTheRecordingsBack() {
        let region = clearedTwo()

        region.cancelForBackground()

        #expect(texts(region) == ["one", "two"])
    }

    @Test func clear_undoWhileTheTakeRuns_thenAnEmptyTake_keepsOneCopy() {
        let region = clearedTwo()

        region.undoNotice()
        #expect(region.state.dictation?.phase == .recording)
        #expect(texts(region) == ["one", "two"])
        record("", in: region)

        #expect(texts(region) == ["one", "two"])
        #expect(region.state.notice?.kind == .noSpeech)
    }

    @Test func clear_undoWhileTheTakeRuns_thenSpeech_appendsAfterThem() {
        let region = clearedTwo()

        region.undoNotice()
        record("three", in: region)

        #expect(texts(region) == ["one", "two", "three"])
    }

    @Test func clear_isNotAvailableWithASelection() {
        let (region, _) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        record("one", in: region)
        region.select(region.state.dictation?.recordings.first?.id ?? 0)
        #expect(region.state.dictation?.cardState.showsClear == false)

        region.clear()

        #expect(texts(region) == ["one"])
        #expect(region.state.dictation?.phase == .review)
    }

    @Test func discard_closesAndUndoRestoresTheReview() {
        let (region, _) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        record("one", in: region)

        region.discard()
        #expect(region.state.dictation == nil)
        #expect(region.state.notice?.kind == .discarded)
        #expect(region.state.notice?.detail == .recordingCount(1))

        region.undoNotice()
        #expect(region.state.dictation?.phase == .review)
        #expect(texts(region) == ["one"])
    }

    @Test func newTake_dropsTheNoticeAndItsUndo() {
        let (region, _) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        record("one", in: region)
        region.recordMore()
        record("two", in: region)
        region.clear()
        record("three", in: region)

        region.recordMore()
        #expect(region.state.notice == nil)
        region.undoNotice()

        #expect(texts(region) == ["three"])
    }

    @Test func insert_joinsRecordingsWithSingleSpacesAndCloses() {
        let (region, inserted) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        record("one", in: region)
        region.recordMore()
        record("two", in: region)
        region.select(region.state.dictation?.recordings.first?.id ?? 0)

        // Insert all, even with a selection.
        region.insert()

        #expect(inserted() == ["one two"])
        #expect(region.state.dictation == nil)
        #expect(region.state.notice == nil)
    }

    // MARK: - Automatic cancel

    @Test func background_cancelsOnlyTheActiveTake() {
        let (region, _) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        record("one", in: region)
        region.select(region.state.dictation?.recordings.first?.id ?? 0)
        region.rerecord()

        region.cancelForBackground()

        #expect(region.state.dictation?.phase == .review)
        #expect(texts(region) == ["one"])
        // Going away is not a user cancel: no "original kept" notice.
        #expect(region.state.notice == nil)
        #expect(region.state.dictation?.sessionDemand == .idle)
    }

    @Test func background_duringTheFirstTakeClosesTheCard() {
        let (region, _) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)

        region.cancelForBackground()

        #expect(region.state.dictation == nil)
    }

    @Test func background_keepsAReviewUntouched() {
        let (region, _) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        record("one", in: region)
        let before = region.state.dictation

        region.cancelForBackground()

        #expect(region.state.dictation == before)
    }

    @Test func discardAll_dropsTheReviewAndTheUndo() {
        let (region, inserted) = makeRegion()
        region.begin(languageLabel: "English", onDevice: true)
        record("one", in: region)
        region.recordMore()
        record("two", in: region)
        region.select(region.state.dictation?.recordings.first?.id ?? 0)
        region.deleteSelected()

        region.discardAll(reason: "lockout")

        #expect(region.state.dictation == nil)
        #expect(region.state.notice == nil)
        region.undoNotice()
        #expect(region.state.dictation == nil)
        #expect(inserted().isEmpty)
    }

    // MARK: - Unavailable

    @Test func modelDownload_updatesOnlyAModelCard() {
        let (region, _) = makeRegion()

        region.modelDownload(.modelDownloading(progress: 0.3))
        #expect(region.state.dictation == nil)

        region.beginUnavailable(.modelNotInstalled, languageLabel: "English")
        region.modelDownload(.modelDownloading(progress: 0.3))
        #expect(region.state.dictation?.phase == .unavailable(.modelDownloading(progress: 0.3)))
        #expect(region.state.dictation?.languageLabel == "English")

        region.begin(languageLabel: "English", onDevice: true)
        region.modelDownload(.modelDownloadFailed)
        #expect(region.state.dictation?.phase == .recording)
    }

    @Test func close_dismissesAnUnavailableCard() {
        let (region, _) = makeRegion()
        region.beginUnavailable(.permissionDenied)

        region.perform(.close)

        #expect(region.state.dictation == nil)
    }

    // MARK: - Insertion

    @Test func splice_addsASeparatingSpaceOnlyAfterText() {
        #expect(DictationInsertion.splice("big", into: "Hello there", at: 5) == ("Hello big there", 9))
        #expect(DictationInsertion.splice("big", into: "Hello ", at: 6) == ("Hello big", 9))
        #expect(DictationInsertion.splice("big", into: "", at: 0) == ("big", 3))
        #expect(DictationInsertion.splice("big", into: "Hi\n", at: 3) == ("Hi\nbig", 6))
        #expect(DictationInsertion.splice("big", into: "Hi", at: 99) == ("Hi big", 6))
    }
}
