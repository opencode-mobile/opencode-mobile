import AVFoundation
import Foundation
import Testing
@testable import OpenCode_Mobile

/// The batch session: which engine a take uses, and a take's text and end.
@MainActor
struct SpeechModelDictationSessionTests {
    private let v2 = SpeechModelCatalog.parakeetV2

    /// Built-in dictation, as far as the session sees it.
    private final class BuiltIn: ComposerDictationSession {
        var calls: [String] = []
        func probe() async -> DictationSupport { .ready(languageLabel: "Chinese", onDevice: true) }
        func start(
            onPartial: @escaping @MainActor (String, String) -> Void,
            onLevel: @escaping @MainActor (Double) -> Void,
            onError: @escaping @MainActor (String?) -> Void
        ) { calls.append("start") }
        func finish() async throws -> String {
            calls.append("finish")
            return "你好"
        }
        func stop() { calls.append("stop") }
        func downloadModel(onProgress: @escaping @MainActor @Sendable (Double) -> Void) async -> Bool { true }
    }

    private func make(
        installed: Bool = true,
        spoken: String = "en",
        permission: AVAudioApplication.recordPermission = .granted
    ) -> (SpeechModelDictationSession, FakeSpeechModelEngine, BuiltIn) {
        let engine = FakeSpeechModelEngine()
        if installed { engine.set(v2.id, .installed) }
        let builtIn = BuiltIn()
        let store = makeSpeechModelsStore(engine: engine, spoken: spoken)
        let session = SpeechModelDictationSession(store: store, builtIn: builtIn, permission: { permission })
        return (session, engine, builtIn)
    }

    @Test func probe_withNoModel_asksForSetup() async {
        let (session, _, _) = make(installed: false)
        #expect(await session.probe() == .setupNeeded)
    }

    @Test func probe_withAModel_isReadyInTheSpokenLanguage() async {
        let (session, _, _) = make()
        #expect(await session.probe() == .ready(languageLabel: "English", onDevice: true, textAtPauses: true))
    }

    @Test func probe_deniedMicrophone_saysSo() async {
        let (session, _, _) = make(permission: .denied)
        #expect(await session.probe() == .permissionDenied)
    }

    @Test func probe_withNeitherDownloadsNorBuiltIn_hidesTheMic() async {
        let engine = FakeSpeechModelEngine()
        engine.supportsDownloads = false
        let store = makeSpeechModelsStore(engine: engine, hasBuiltIn: false)
        let session = SpeechModelDictationSession(store: store, builtIn: nil)
        #expect(await session.probe() == .hidden)
    }

    @Test func take_showsTextAtPausesAndEndsWithTheWholeText() async throws {
        let (session, engine, _) = make()
        var partials: [String] = []
        var levels: [Double] = []
        session.start(onPartial: { committed, _ in partials.append(committed) }, onLevel: { levels.append($0) }, onError: { _ in })
        try await expectEventually { engine.takes.first?.started == true }
        engine.takes[0].hear("hello there", level: 0.4)
        #expect(partials == ["hello there"])
        #expect(levels == [0.4])
        #expect(try await session.finish() == "hello there")
    }

    @Test func takeWithoutPauses_tellsTheNextCard() async throws {
        let (session, engine, _) = make()
        engine.takesFindPauses = false
        session.start(onPartial: { _, _ in }, onLevel: { _ in }, onError: { _ in })
        try await expectEventually { engine.takes.first?.started == true }
        _ = try await session.finish()
        #expect(await session.probe() == .ready(languageLabel: "English", onDevice: true, textAtPauses: false))
    }

    @Test func stop_cancelsTheTake() async throws {
        let (session, engine, _) = make()
        session.start(onPartial: { _, _ in }, onLevel: { _ in }, onError: { _ in })
        try await expectEventually { engine.takes.first?.started == true }
        session.stop()
        #expect(engine.takes[0].cancelled)
        await #expect(throws: CancellationError.self) { try await session.finish() }
    }

    @Test func modelThatWontLoad_reportsAnError() async throws {
        let (session, engine, _) = make()
        engine.takeError = URLError(.cannotOpenFile)
        var errors = 0
        session.start(onPartial: { _, _ in }, onLevel: { _ in }, onError: { _ in errors += 1 })
        try await expectEventually { errors == 1 }
    }

    @Test func builtIn_takesGoToTheSystemRecogniser() async throws {
        let engine = FakeSpeechModelEngine()
        let store = makeSpeechModelsStore(engine: engine, spoken: "zh")
        store.pick(SpeechModel.builtInID)
        let builtIn = BuiltIn()
        let session = SpeechModelDictationSession(store: store, builtIn: builtIn)
        #expect(await session.probe() == .ready(languageLabel: "Chinese", onDevice: true))
        session.start(onPartial: { _, _ in }, onLevel: { _ in }, onError: { _ in })
        #expect(try await session.finish() == "你好")
        session.stop()
        #expect(builtIn.calls == ["start", "finish", "stop"])
        #expect(engine.takes.isEmpty)
    }

    @Test func spokenLocale_keepsThePhonesRegion() {
        let uk = Locale(identifier: "en_GB")
        #expect(ComposerDictationSessions.spokenLocale("en", current: uk) == uk)
        let german = ComposerDictationSessions.spokenLocale("de", current: uk)
        #expect(german.language.languageCode?.identifier == "de")
        #expect(german.region?.identifier == "GB")
    }
}
