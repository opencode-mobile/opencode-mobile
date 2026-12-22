import Foundation
import Testing
import VoiceEngineKit
@testable import OpenCode_Mobile

/// An engine whose phases the test sets; it records what the store asked for.
@MainActor
final class FakeSpeechModelEngine: SpeechModelEngine {
    var supportsDownloads = true
    var onChange: (@MainActor () -> Void)?
    private(set) var phases: [String: SpeechModelPhase] = [:]
    private(set) var downloads: [String] = []
    private(set) var forgotten: [String] = []
    private(set) var removed: [String] = []
    private(set) var removedAll = false
    private(set) var mobileDataAllowed = false
    var takes: [FakeSpeechModelTake] = []
    var takeError: (any Error)?
    var takesFindPauses = true

    func set(_ id: String, _ phase: SpeechModelPhase) {
        phases[id] = phase
        onChange?()
    }

    func phase(of model: SpeechModel) -> SpeechModelPhase {
        model.isBuiltIn ? .installed : phases[model.id] ?? .none
    }

    func download(_ model: SpeechModel) {
        downloads.append(model.id)
        phases[model.id] = .downloading(fraction: 0, done: 0, total: model.bytes)
        onChange?()
    }

    func cancelDownload() {}

    func forget(_ model: SpeechModel) {
        forgotten.append(model.id)
        if phases[model.id] != .installed { phases[model.id] = nil }
    }

    func allowMobileData() { mobileDataAllowed = true }

    func remove(_ model: SpeechModel) async {
        removed.append(model.id)
        phases[model.id] = nil
    }

    func removeAll() async {
        removedAll = true
        phases = [:]
    }

    func makeTake(for model: SpeechModel) async throws -> any SpeechModelTake {
        if let takeError { throw takeError }
        let take = FakeSpeechModelTake()
        take.findsPauses = takesFindPauses
        takes.append(take)
        return take
    }
}

@MainActor
final class FakeSpeechModelTake: SpeechModelTake {
    var findsPauses = true
    var text = ""
    private(set) var started = false
    private(set) var cancelled = false
    private var onText: (@MainActor (String) -> Void)?
    private var onLevel: (@MainActor (Double) -> Void)?

    func start(onLevel: @escaping @MainActor (Double) -> Void, onText: @escaping @MainActor (String) -> Void) throws {
        started = true
        self.onLevel = onLevel
        self.onText = onText
    }

    func hear(_ text: String, level: Double = 0.5) {
        self.text = text
        onLevel?(level)
        onText?(text)
    }

    func finish() async throws -> String {
        guard started, !cancelled else { throw CancellationError() }
        return text
    }

    func cancel() { cancelled = true }
}

/// Fresh, empty preferences for one test.
func isolatedSpeechModelPreferences() -> SpeechModelPreferences {
    let name = "speech-models-test-\(UUID().uuidString)"
    let defaults = UserDefaults(suiteName: name)!
    defaults.removePersistentDomain(forName: name)
    return SpeechModelPreferences(defaults: defaults)
}

@MainActor
func makeSpeechModelsStore(
    engine: FakeSpeechModelEngine? = nil,
    preferences: SpeechModelPreferences = isolatedSpeechModelPreferences(),
    hasBuiltIn: Bool = true,
    spoken: String = "en"
) -> SpeechModelsStore {
    SpeechModelsStore(engine: engine ?? FakeSpeechModelEngine(), preferences: preferences, hasBuiltIn: hasBuiltIn, deviceLanguage: spoken)
}

/// A model found by search, from a publisher that isn't tested with the app.
func foundSpeechModel(_ repo: String = "example-org/parakeet-demo-coreml", languages: SpeechModelLanguages = .only(["en"])) -> SpeechModel {
    SpeechModel(
        id: repo,
        name: SpeechModelSearchFilter.displayName(repo: repo),
        bytes: 400_000_000,
        languages: languages,
        spec: SpeechModelSpec(id: repo, repo: repo, revision: String(repeating: "0", count: 40), contract: .v2, bytes: 400_000_000),
        publisher: "example-org",
        isUntested: true
    )
}

/// Re-checks `condition` as other tasks run, until it holds; records an issue at the suite's backstop.
@MainActor
func expectEventually(
    _ condition: @MainActor () async -> Bool,
    sourceLocation: SourceLocation = #_sourceLocation
) async throws {
    let clock = ContinuousClock()
    let deadline = clock.now + TestWait.backstop
    while !(await condition()) {
        guard clock.now < deadline else {
            Issue.record("condition never held", sourceLocation: sourceLocation)
            return
        }
        await Task.yield()
        try await Task.sleep(for: .milliseconds(1))
    }
}
