import Foundation
import Testing
@testable import OpenCode_Mobile

@MainActor
struct ComposerDictationDriverTests {
    /// A session the test drives: it records calls and finishes when told to.
    private final class FakeSession: ComposerDictationSession {
        var support = DictationSupport.ready(languageLabel: "English", onDevice: true)
        var calls: [String] = []
        var onError: (@MainActor (String?) -> Void)?
        private var finishContinuation: CheckedContinuation<String, Error>?
        /// The next probe waits for `releaseProbe()`.
        var holdNextProbe = false
        private var probeContinuation: CheckedContinuation<Void, Never>?

        var isProbeHeld: Bool { probeContinuation != nil }

        func probe() async -> DictationSupport {
            if holdNextProbe {
                holdNextProbe = false
                await withCheckedContinuation { probeContinuation = $0 }
            }
            return support
        }

        func releaseProbe() {
            probeContinuation?.resume()
            probeContinuation = nil
        }

        func start(
            onPartial: @escaping @MainActor (String, String) -> Void,
            onLevel: @escaping @MainActor (Double) -> Void,
            onError: @escaping @MainActor (String?) -> Void
        ) {
            calls.append("start")
            self.onError = onError
        }

        func finish() async throws -> String {
            calls.append("finish")
            return try await withCheckedThrowingContinuation { finishContinuation = $0 }
        }

        func stop() {
            calls.append("stop")
            finishContinuation?.resume(throwing: CancellationError())
            finishContinuation = nil
        }

        func deliver(_ text: String) {
            finishContinuation?.resume(returning: text)
            finishContinuation = nil
        }

        var isFinishing: Bool { finishContinuation != nil }

        func downloadModel(onProgress: @escaping @MainActor @Sendable (Double) -> Void) async -> Bool { true }
    }

    private func make(
        permission: Bool = true,
        denied: Bool = false
    ) -> (ComposerDictationDriver, FakeSession, ComposerDictation) {
        let session = FakeSession()
        let driver = ComposerDictationDriver(
            session: session,
            requestPermission: { permission },
            permissionDenied: { denied }
        )
        let region = ComposerDictation(host: "test")
        region.onChange = { [weak driver, weak region] in
            guard let driver, let region else { return }
            driver.apply(DictationSessionDemand(region.state.dictation), to: region)
        }
        return (driver, session, region)
    }

    private func waitUntil(_ condition: () -> Bool) async {
        let deadline = ContinuousClock.now + TestWait.backstop
        while !condition(), ContinuousClock.now < deadline {
            await Task.yield()
        }
    }

    @Test func begin_ready_startsListening() async {
        let (driver, session, region) = make()
        var dropped = false

        await driver.begin(region, beforeListening: { dropped = true })

        #expect(dropped)
        #expect(region.state.dictation?.phase == .recording)
        #expect(session.calls == ["start"])
        #expect(driver.support.showsMic)
    }

    @Test func begin_permissionRefused_showsThePermissionCard() async {
        let (driver, session, region) = make(permission: false)

        await driver.begin(region)

        #expect(region.state.dictation?.phase == .unavailable(.permissionDenied))
        #expect(session.calls.isEmpty)
        #expect(driver.support == .permissionDenied)
    }

    @Test func begin_modelMissing_showsTheModelCard() async {
        let (driver, session, region) = make()
        session.support = .modelNotInstalled(languageLabel: "English")

        await driver.begin(region)

        #expect(region.state.dictation?.phase == .unavailable(.modelNotInstalled))
        #expect(region.state.dictation?.languageLabel == "English")
    }

    @Test func modelDownloaded_cancelDuringTheProbe_doesNotReopenOrListen() async {
        let (driver, session, region) = make()
        region.beginUnavailable(.modelNotInstalled, languageLabel: "English")
        session.holdNextProbe = true

        let download = Task { await driver.downloadModel(region) }
        await waitUntil { session.isProbeHeld }
        #expect(session.isProbeHeld)
        region.close()
        session.releaseProbe()
        await download.value

        #expect(region.state.dictation == nil)
        #expect(!session.calls.contains("start"))
    }

    @Test func modelDownloaded_startsListeningAfterTheProbe() async {
        let (driver, session, region) = make()
        region.beginUnavailable(.modelNotInstalled, languageLabel: "English")

        await driver.downloadModel(region)

        #expect(region.state.dictation?.phase == .recording)
        #expect(session.calls == ["start"])
    }

    @Test func reviewInsteadWhileFinishingDrainsTheSessionOnce() async {
        let (driver, session, region) = make()
        var sent: [String] = []
        region.onSend = { sent.append($0) }
        await driver.begin(region)
        region.perform(.send)
        await waitUntil { session.isFinishing }
        region.perform(.reviewInstead)
        session.deliver("Run the tests")
        await waitUntil { region.state.dictation?.phase == .review }
        #expect(sent.isEmpty)
        #expect(session.calls == ["start", "finish"])
        region.perform(.send)
        #expect(sent == ["Run the tests"])
    }

    @Test func done_finishesTheTakeAndDeliversItsText() async {
        let (driver, session, region) = make()
        await driver.begin(region)

        region.done()
        await waitUntil { session.isFinishing }
        #expect(session.calls == ["start", "finish"])
        #expect(region.state.dictation?.phase == .transcribing)

        session.deliver("Run the tests")
        await waitUntil { region.state.dictation?.phase == .review }

        #expect(region.state.dictation?.recordings.map(\.text) == ["Run the tests"])
        // Review asks for no session; the finished one is not stopped again.
        #expect(session.calls == ["start", "finish"])
    }

    @Test func cancel_stopsTheSessionAndIgnoresALateResult() async {
        let (driver, session, region) = make()
        await driver.begin(region)

        region.perform(.cancelRecording)

        #expect(session.calls == ["start", "stop"])
        #expect(region.state.dictation == nil)
        session.onError?("late")
        #expect(region.state.dictation == nil)
    }

    @Test func errorMidTake_keepsTheTextHeardSoFar() async {
        let (driver, session, region) = make()
        await driver.begin(region)
        region.partial(committed: "Run the", volatile: "")

        session.onError?(nil)

        #expect(region.state.dictation?.phase == .review)
        #expect(region.state.dictation?.recordings.map(\.text) == ["Run the"])
    }

    @Test func errorMidTake_permissionRevokedShowsThePermissionCard() async {
        let (driver, session, region) = make(denied: true)
        await driver.begin(region)

        session.onError?("Microphone access is off")

        #expect(region.state.dictation?.phase == .unavailable(.permissionDenied))
    }

    @Test func clear_restartsListeningForTheNewTake() async {
        let (driver, session, region) = make()
        await driver.begin(region)
        region.done()
        await waitUntil { session.isFinishing }
        session.deliver("one")
        await waitUntil { region.state.dictation?.phase == .review }

        region.clear()

        #expect(session.calls == ["start", "finish", "start"])
        #expect(region.state.dictation?.phase == .recording)
    }

    @Test func stop_duringTranscribingCancelsQuietly() async {
        let (driver, session, region) = make()
        await driver.begin(region)
        region.done()
        await waitUntil { session.isFinishing }

        driver.stop()
        await Task.yield()

        #expect(session.calls == ["start", "finish", "stop"])
        // The card is the host's to move on (background, dismiss); the driver adds nothing.
        #expect(region.state.dictation?.phase == .transcribing)
    }
}
