import Foundation
import Testing
import UIKit
@testable import OpenCode_Mobile

@MainActor
struct FeedbackViewModelTests {
    @Test func kindSwitch_changesPlaceholder() {
        let model = makeModel()
        #expect(model.uiState.kind == .bug)
        #expect(model.uiState.placeholder.resolved == "What happened? What did you expect?")

        model.selectKind(.feedback)

        #expect(model.uiState.placeholder.resolved == "What would make OpenCode better for you?")
        #expect(FeedbackKind.feedback.label == "Idea")
    }

    @Test func capturedScreenshot_isOffByDefaultAndAttachedOnlyWhenAdded() {
        let model = makeModel(screen: .sessionChat, screenshot: Self.screenshotData)
        #expect(model.uiState.screenshot == nil)
        #expect(model.uiState.screenshotPreview == nil)

        model.addScreenshot()
        #expect(model.uiState.screenshot?.imageData == Self.screenshotData)
        #expect(model.uiState.screenshotPreview != nil)
        #expect(model.uiState.photoPickerRequested == false)

        model.removeScreenshot()
        #expect(model.uiState.screenshot == nil)

        model.addScreenshot()
        #expect(model.uiState.screenshot?.imageData == Self.screenshotData)
    }

    @Test func addScreenshotWithoutCapture_requestsThePhotoPicker() {
        let model = makeModel(screen: .settings)
        #expect(model.uiState.screenshot == nil)

        model.addScreenshot()
        #expect(model.uiState.photoPickerRequested)

        model.attachPickedScreenshot(Self.screenshotData)
        #expect(model.uiState.photoPickerRequested == false)
        #expect(model.uiState.screenshot != nil)
    }

    @Test func hideParts_addsAndUndoesBoxes() {
        let model = makeModel(screenshot: Self.screenshotData)
        model.addScreenshot()

        model.openHideParts()
        model.hidePart(at: CGPoint(x: 0.5, y: 0.5))
        model.hidePart(at: CGPoint(x: 0.2, y: 0.8))

        #expect(model.uiState.isHidingParts)
        #expect(model.uiState.hiddenAreaCount == 2)
        model.undoHiddenPart()
        #expect(model.uiState.hiddenAreaCount == 1)
        model.closeHideParts()
        #expect(model.uiState.isHidingParts == false)
    }

    @Test func logs_defaultOnFor15MinutesAndCanBeRemovedAddedAndPreviewed() {
        let buffer = DiagnosticLogBuffer(persistDelayMilliseconds: nil)
        buffer.append(area: .sse, level: .warning, message: "stream idle")
        let model = makeModel(logBuffer: buffer)
        #expect(model.uiState.includeLogs)
        #expect(model.uiState.logsChipTitle == "Logs · 15 min")

        model.setLogWindow(.fiveMinutes)
        #expect(model.uiState.logsChipTitle == "Logs · 5 min")

        model.openLogPreview()
        #expect(model.uiState.logPreview?.map(\.message) == ["stream idle"])
        model.closeLogPreview()
        #expect(model.uiState.logPreview == nil)

        model.removeLogs()
        #expect(model.uiState.includeLogs == false)
        model.addLogs()
        #expect(model.uiState.includeLogs)
    }

    @Test func message_isCappedAt5000Characters() {
        let model = makeModel()

        model.updateMessage(String(repeating: "a", count: 5_010), cursor: 5_010)

        #expect(model.uiState.message.count == 5_000)
        #expect(model.uiState.cursor == 5_000)
    }

    @Test func sendIsDisabledForAnEmptyMessage() async {
        let submitter = RecordingSubmitter(result: .sent(reference: "X"))
        let model = makeModel(submitter: submitter)
        model.updateMessage("   ", cursor: 3)

        #expect(model.uiState.canSend == false)
        await model.send()

        #expect(submitter.submissions.isEmpty)
        #expect(model.uiState.phase == .editing)
    }

    @Test func sendSuccess_showsReferenceAndStartsCooldown() async throws {
        let submitter = RecordingSubmitter(result: .sent(reference: "1F0DE9"))
        let cooldown = MemoryCooldownStore()
        let clock = TestClock()
        let model = makeModel(screenshot: Self.screenshotData, submitter: submitter, cooldown: cooldown, clock: clock)
        model.addScreenshot()
        model.updateMessage("  Approval card missing.  ", cursor: 0)

        await model.send()

        #expect(model.uiState.phase == .sent(reference: "1F0DE9"))
        #expect(cooldown.lastSentAt() == clock.now)
        let submission = try #require(submitter.submissions.first)
        #expect(submission.message == "Approval card missing.")
        #expect(submission.reportID == "1f0de9c2-7a41-4b8e-9d3f-0c5e6a7b8c9d")
        #expect(submission.metadata.screen == .settings)
        #expect(submission.attachments.map(\.name) == ["screenshot.jpg", "logs.jsonl.gz"])
    }

    @Test func cooldown_blocksASecondReportWithoutAnyRequest() async {
        let submitter = RecordingSubmitter(result: .sent(reference: "1F0DE9"))
        let clock = TestClock()
        let cooldown = MemoryCooldownStore(lastSent: clock.now.addingTimeInterval(-20))
        let model = makeModel(submitter: submitter, cooldown: cooldown, clock: clock)
        model.updateMessage("Another one", cursor: 11)

        await model.send()

        #expect(model.uiState.phase == .failed(.rateLimited(seconds: 40)))
        #expect(model.uiState.errorBanner?.message.resolved == "You just sent a report. Try again in 40 s.")
        #expect(model.uiState.errorBanner?.action == nil)
        #expect(submitter.submissions.isEmpty)

        clock.now = clock.now.addingTimeInterval(41)
        await model.send()
        #expect(model.uiState.phase == .sent(reference: "1F0DE9"))
    }

    @Test func offline_keepsTheDraftAndRetryReusesTheReportID() async {
        let submitter = RecordingSubmitter(result: .offline)
        let model = makeModel(submitter: submitter, reportIDs: ["first-id", "second-id"])
        model.updateMessage("Keep me", cursor: 7)

        await model.send()

        #expect(model.uiState.phase == .failed(.offline))
        #expect(model.uiState.errorBanner?.action == .tryAgain)
        #expect(model.uiState.message == "Keep me")

        submitter.result = .sent(reference: "ABC123")
        await model.retry()
        #expect(model.uiState.phase == .sent(reference: "ABC123"))
        #expect(submitter.submissions.map(\.reportID) == ["first-id", "first-id"])
    }

    @Test(arguments: [
        (FeedbackSubmitResult.rateLimited(retryAfterSeconds: 60), FeedbackSendError.rateLimited(seconds: 60)),
        (.unverified, .unverified),
        (.failed(message: "boom"), .failed),
    ])
    func failures_mapToBanners(result: FeedbackSubmitResult, expected: FeedbackSendError) async {
        let model = makeModel(submitter: RecordingSubmitter(result: result))
        model.updateMessage("Report", cursor: 6)

        await model.send()

        #expect(model.uiState.phase == .failed(expected))
        #expect(model.uiState.message == "Report")
    }

    @Test func unverified_shareInsteadOpensTheShareSheet() async {
        let model = makeModel(submitter: RecordingSubmitter(result: .unverified))
        model.updateMessage("Share me", cursor: 8)
        await model.send()
        #expect(model.uiState.errorBanner?.action == .shareInstead)

        await model.shareInstead()

        #expect(model.uiState.sharePayload?.text.contains("Share me") == true)
        model.dismissShare()
        #expect(model.uiState.sharePayload == nil)
    }

    @Test func debugShareInstead_opensTheShareSheetWithoutCooldown() async {
        let cooldown = MemoryCooldownStore()
        let model = makeModel(submitter: ShareFeedbackSubmitter(), cooldown: cooldown)
        model.updateMessage("Debug report", cursor: 12)

        await model.send()

        #expect(model.uiState.phase == .editing)
        #expect(model.uiState.sharePayload?.text.contains("Debug report") == true)
        #expect(model.uiState.sharePayload?.files.map(\.name) == ["logs.jsonl.gz"])
        #expect(cooldown.lastSentAt() == nil)
    }

    /// Records `text` as one finished take and leaves the card in Review.
    private func record(_ text: String, in model: FeedbackViewModel) {
        let region = model.dictationRegion
        if model.uiState.dictation == nil {
            region.begin(languageLabel: "English", onDevice: true)
        }
        region.partial(committed: text, volatile: "")
        model.dictation(.done)
        guard case let .finish(takeID) = model.uiState.dictation?.sessionDemand else {
            Issue.record("Done did not ask the session to finish")
            return
        }
        region.takeFinished(takeID: takeID, text: text)
    }

    @Test func dictationInsert_joinsRecordingsAndSplicesAtTheCursor() {
        let model = makeModel()
        model.updateMessage("Hello world", cursor: 5)

        record("there", in: model)
        model.dictation(.recordMore)
        record("again", in: model)
        model.dictation(.insert)

        #expect(model.uiState.message == "Hello there again world")
        #expect(model.uiState.cursor == 17)
        #expect(model.uiState.selectionRevision == 1)
        #expect(model.uiState.dictation == nil)
    }

    @Test func dictation_takesOverTheSheetWithTheListeningTitleWhileRecording() {
        let model = makeModel()
        #expect(model.uiState.sheetTitle.resolved == "Report a problem")
        #expect(model.uiState.dictationTakesOverCompose == false)

        model.dictationRegion.begin(languageLabel: "English", onDevice: true)
        #expect(model.uiState.sheetTitle.resolved == "Listening")
        #expect(model.uiState.dictationTakesOverCompose == true)

        model.dictation(.done)
        #expect(model.uiState.dictation?.phase == .transcribing)
        #expect(model.uiState.sheetTitle.resolved == "Listening")

        model.dictation(.close)
        #expect(model.uiState.sheetTitle.resolved == "Report a problem")
        #expect(model.uiState.dictationTakesOverCompose == false)
    }

    @Test func dictationReview_takesOverWithTheReportTitle() {
        let model = makeModel()

        record("there", in: model)

        #expect(model.uiState.dictation?.phase == .review)
        #expect(model.uiState.dictationTakesOverCompose == true)
        #expect(model.uiState.sheetTitle.resolved == "Report a problem")
    }

    @Test func dictationUnavailable_takesOverWithoutTheListeningTitle() {
        let model = makeModel()

        model.dictationRegion.beginUnavailable(.permissionDenied)

        #expect(model.uiState.dictationTakesOverCompose == true)
        #expect(model.uiState.sheetTitle.resolved == "Report a problem")
    }

    @Test func dictationBackground_keepsTheReviewAndSheetCloseDiscardsIt() {
        let model = makeModel()
        record("there", in: model)
        model.dictation(.recordMore)

        model.cancelDictationForBackground()
        #expect(model.uiState.dictation?.phase == .review)
        #expect(model.uiState.dictation?.recordings.map(\.text) == ["there"])

        model.discardDictation()
        #expect(model.uiState.dictation == nil)
        #expect(model.uiState.dictationNotice == nil)
    }

    @Test func dictationDelete_publishesTheNoticeAndUndoRestores() {
        let model = makeModel()
        record("there", in: model)
        model.dictation(.select(model.uiState.dictation?.recordings.first?.id ?? 0))

        model.dictation(.deleteSelected)
        #expect(model.uiState.dictation == nil)
        #expect(model.uiState.dictationNotice?.kind == .deleted)

        model.undoDictationNotice()
        #expect(model.uiState.dictation?.recordings.map(\.text) == ["there"])
        #expect(model.uiState.dictationNotice == nil)
    }

    @Test func send_discardsTheDictation() async {
        let model = makeModel()
        model.updateMessage("Report", cursor: 6)
        record("there", in: model)

        await model.send()

        #expect(model.uiState.dictation == nil)
    }

    @Test func errorCopy_matchesTheContract() {
        #expect(FeedbackSendError.offline.message.resolved == "You're offline. Your report is kept here — try again when you're connected.")
        #expect(FeedbackSendError.unverified.message.resolved == "Couldn't verify this copy of the app. Reports can only be sent from an App Store, TestFlight or Play install.")
        #expect(FeedbackSendError.failed.message.resolved == "Couldn't send the report.")
        #expect(FeedbackErrorAction.tryAgain.title.resolved == "Try Again")
        #expect(FeedbackErrorAction.shareInstead.title.resolved == "Share Instead")
        #expect(FeedbackKind.bug.sentMessage.resolved == "The team will look into it.")
        #expect(FeedbackKind.feedback.sentMessage.resolved == "Thanks for the idea.")
        #expect(FeedbackKind.feedback.badgeLabel.resolved == "Idea")
    }

    @Test func copy_comesFromTheStringCatalog() {
        #expect(FeedbackSendError.offline.message == "feedback.error.offline")
        #expect(FeedbackSheetPage.hideParts.title == "feedback.title.hide_parts")
        #expect(FeedbackSendError.rateLimited(seconds: 1).message.resolved == "You just sent a report. Try again in 1 s.")
    }

    // MARK: - GitHub issue (#1151)

    static let reportID = "1f0de9c2-7a41-4b8e-9d3f-0c5e6a7b8c9d"
    static let issue = FeedbackPublicIssue(
        number: 1142,
        url: URL(string: "https://github.com/opencode-mobile/opencode-mobile/issues/1142")!
    )

    @Test func send_pollsUntilTheIssueIsPostedThenStops() async {
        let submitter = RecordingSubmitter(
            result: .sent(reference: "1F0DE9"),
            statuses: [.pending, .pending, .posted(Self.issue), .pending]
        )
        let model = makeModel(submitter: submitter)
        model.updateMessage("Crash", cursor: 5)

        await model.send()
        #expect(model.uiState.issue != nil)
        await settleIssue(model)

        #expect(model.uiState.issue == .posted(Self.issue))
        #expect(model.uiState.issue?.link == Self.issue.url)
        #expect(submitter.statusRequests == Array(repeating: Self.reportID, count: 3))
    }

    @Test func send_fallsBackToTheSearchAfterTenPendingReads() async {
        let submitter = RecordingSubmitter(result: .sent(reference: "1F0DE9"))
        let model = makeModel(submitter: submitter)
        model.updateMessage("Crash", cursor: 5)

        await model.send()
        await settleIssue(model)

        let search = FeedbackGitHubLinks.search(reportID: Self.reportID)
        #expect(model.uiState.issue == .notYet(search: search))
        #expect(model.uiState.issue?.link == search)
        #expect(submitter.statusRequests.count == 10)
    }

    @Test func send_fallsBackAtOnceWhenThereIsNoPublicIssue() async {
        let submitter = RecordingSubmitter(result: .sent(reference: "1F0DE9"), statuses: [.unavailable])
        let model = makeModel(submitter: submitter)
        model.updateMessage("Crash", cursor: 5)

        await model.send()
        await settleIssue(model)

        #expect(model.uiState.issue == .notYet(search: FeedbackGitHubLinks.search(reportID: Self.reportID)))
        #expect(submitter.statusRequests.count == 1)
    }

    @Test func stopIssuePolling_cancelsTheWait() async {
        let submitter = RecordingSubmitter(result: .sent(reference: "1F0DE9"))
        let model = makeModel(submitter: submitter, sleep: { _ in try await Task.sleep(for: .seconds(3_600)) })
        model.updateMessage("Crash", cursor: 5)

        await model.send()
        for _ in 0 ..< 10 {
            await Task.yield()
        }
        model.stopIssuePolling()
        for _ in 0 ..< 100 {
            await Task.yield()
        }

        // Each read waits first, so the cancelled wait means no read at all.
        #expect(model.uiState.issue == FeedbackIssueState.posting)
        #expect(submitter.statusRequests.isEmpty)
    }

    @Test func sendFinishingAfterTheSheetClosed_doesNotPoll() async {
        let submitter = RecordingSubmitter(result: .sent(reference: "1F0DE9"))
        let model = makeModel(submitter: submitter)
        model.updateMessage("Crash", cursor: 5)
        model.stopIssuePolling()

        await model.send()
        for _ in 0 ..< 100 {
            await Task.yield()
        }

        #expect(model.uiState.phase == .sent(reference: "1F0DE9"))
        #expect(submitter.statusRequests.isEmpty)
    }

    @Test func failedSend_doesNotPoll() async {
        let submitter = RecordingSubmitter(result: .offline)
        let model = makeModel(submitter: submitter)
        model.updateMessage("Crash", cursor: 5)

        await model.send()

        #expect(model.uiState.issue == nil)
        #expect(submitter.statusRequests.isEmpty)
    }

    @Test func githubDraftURL_followsTheKindAndMessage() throws {
        let model = makeModel()
        model.updateMessage("Approval card missing", cursor: 21)
        let bug = try #require(URLComponents(url: model.githubDraftURL, resolvingAgainstBaseURL: false))
        #expect(bug.queryItems?.first { $0.name == "template" }?.value == "bug_report.yml")
        #expect(bug.queryItems?.first { $0.name == "title" }?.value == "Approval card missing")

        model.selectKind(.feedback)
        let idea = try #require(URLComponents(url: model.githubDraftURL, resolvingAgainstBaseURL: false))
        #expect(idea.queryItems?.first { $0.name == "template" }?.value == "feature_request.yml")
    }

    // MARK: - Helpers

    static let screenshotData: Data = UIGraphicsImageRenderer(size: CGSize(width: 40, height: 80)).image { context in
        UIColor.white.setFill()
        context.fill(CGRect(x: 0, y: 0, width: 40, height: 80))
    }.jpegData(compressionQuality: 0.9)!

    private func makeModel(
        screen: FeedbackScreen = .settings,
        screenshot: Data? = nil,
        submitter: any FeedbackSubmitter = RecordingSubmitter(result: .sent(reference: "1F0DE9")),
        cooldown: MemoryCooldownStore = MemoryCooldownStore(),
        logBuffer: DiagnosticLogBuffer? = nil,
        clock: TestClock = TestClock(),
        reportIDs: [String] = ["1f0de9c2-7a41-4b8e-9d3f-0c5e6a7b8c9d"],
        sleep: @escaping @Sendable (Duration) async throws -> Void = { _ in }
    ) -> FeedbackViewModel {
        let buffer = logBuffer ?? {
            let buffer = DiagnosticLogBuffer(persistDelayMilliseconds: nil)
            buffer.append(area: .connection, level: .info, message: "health ok")
            return buffer
        }()
        var ids = reportIDs
        return FeedbackViewModel(
            screen: screen,
            capturedScreenshot: screenshot,
            submitter: submitter,
            metadataProvider: FixedMetadataProvider(),
            cooldownStore: cooldown,
            logBuffer: buffer,
            now: { clock.now },
            makeReportID: { ids.isEmpty ? UUID().uuidString.lowercased() : ids.removeFirst() },
            sleep: sleep
        )
    }

    /// Lets the polling task run until the issue state leaves `.posting`. Sleeps are instant in
    /// these tests, so this only waits for task hops.
    private func settleIssue(_ model: FeedbackViewModel) async {
        let deadline = ContinuousClock.now + TestWait.backstop
        while model.uiState.issue == FeedbackIssueState.posting, ContinuousClock.now < deadline {
            await Task.yield()
        }
    }
}

private struct FixedMetadataProvider: FeedbackMetadataProviding {
    func metadata(screen: FeedbackScreen) -> FeedbackMetadata {
        var metadata = FeedbackPayloadBuilderTests.metadata
        metadata.screen = screen
        return metadata
    }
}

private final class TestClock: @unchecked Sendable {
    var now = Date()
}

private final class RecordingSubmitter: FeedbackSubmitter, @unchecked Sendable {
    private let lock = NSLock()
    private var _result: FeedbackSubmitResult
    private var _submissions: [FeedbackSubmission] = []
    /// Answers to `issueStatus`, in order; `.pending` once they run out.
    private var _statuses: [FeedbackIssueStatus]
    private var _statusRequests: [String] = []

    init(result: FeedbackSubmitResult, statuses: [FeedbackIssueStatus] = []) {
        _result = result
        _statuses = statuses
    }

    var statusRequests: [String] {
        lock.withLock { _statusRequests }
    }

    func issueStatus(reportID: String) async -> FeedbackIssueStatus {
        lock.withLock {
            _statusRequests.append(reportID)
            return _statuses.isEmpty ? .pending : _statuses.removeFirst()
        }
    }

    var result: FeedbackSubmitResult {
        get { lock.withLock { _result } }
        set { lock.withLock { _result = newValue } }
    }

    var submissions: [FeedbackSubmission] {
        lock.withLock { _submissions }
    }

    func submit(_ submission: FeedbackSubmission) async -> FeedbackSubmitResult {
        lock.withLock {
            _submissions.append(submission)
            return _result
        }
    }
}

private final class MemoryCooldownStore: FeedbackCooldownStore, @unchecked Sendable {
    private let lock = NSLock()
    private var lastSent: Date?

    init(lastSent: Date? = nil) {
        self.lastSent = lastSent
    }

    func lastSentAt() -> Date? {
        lock.withLock { lastSent }
    }

    func recordSent(at date: Date) {
        lock.withLock { lastSent = date }
    }
}
