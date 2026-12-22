import AVFoundation
import Foundation

/// Dictation with whatever Speech models has active: a downloaded model as a batch take, or built-in dictation in
/// the "I speak" language. With no model yet the mic offers setup, where this phone can get a model.
@MainActor
final class SpeechModelDictationSession: ComposerDictationSession {
    private let store: SpeechModelsStore
    /// Built-in dictation, where the phone has it.
    private let builtIn: (any ComposerDictationSession)?
    private let permission: () -> AVAudioApplication.recordPermission

    private var take: (any SpeechModelTake)?
    private var starting: Task<Void, Never>?
    /// Each start or stop moves this on, so a late model load can't revive a take that ended.
    private var runID = 0
    private var usesBuiltIn = false
    /// What the last take showed, for the next card's pause tip; a missing pause detector is rare.
    private var textAtPauses = true

    init(
        store: SpeechModelsStore,
        builtIn: (any ComposerDictationSession)?,
        permission: @escaping () -> AVAudioApplication.recordPermission = { AVAudioApplication.shared.recordPermission }
    ) {
        self.store = store
        self.builtIn = builtIn
        self.permission = permission
    }

    func probe() async -> DictationSupport {
        guard store.isAvailable else { return .hidden }
        guard let model = store.activeModel else {
            return .setupNeeded
        }
        if model.isBuiltIn {
            return await builtIn?.probe() ?? .hidden
        }
        if permission() == .denied { return .permissionDenied }
        return .ready(
            languageLabel: SpeechModelsText.language(store.choice.spoken),
            onDevice: true,
            textAtPauses: textAtPauses
        )
    }

    func start(
        onPartial: @escaping @MainActor (String, String) -> Void,
        onLevel: @escaping @MainActor (Double) -> Void,
        onError: @escaping @MainActor (String?) -> Void
    ) {
        stop()
        guard let model = store.activeModel else {
            onError(nil)
            return
        }
        if model.isBuiltIn, let builtIn {
            usesBuiltIn = true
            builtIn.start(onPartial: onPartial, onLevel: onLevel, onError: onError)
            return
        }
        runID += 1
        let run = runID
        starting = Task { [weak self, store] in
            do {
                let take = try await store.engine.makeTake(for: model)
                guard let self, self.runID == run else {
                    take.cancel()
                    return
                }
                self.take = take
                self.textAtPauses = take.findsPauses
                try take.start(onLevel: onLevel) { text in onPartial(text, "") }
            } catch {
                guard let self, self.runID == run else { return }
                self.take = nil
                onError(nil)
            }
        }
    }

    func finish() async throws -> String {
        if usesBuiltIn, let builtIn { return try await builtIn.finish() }
        let run = runID
        await starting?.value
        guard runID == run, let take else { throw CancellationError() }
        defer { if runID == run { self.take = nil } }
        return try await take.finish()
    }

    func stop() {
        if usesBuiltIn {
            usesBuiltIn = false
            builtIn?.stop()
        }
        runID += 1
        starting?.cancel()
        starting = nil
        take?.cancel()
        take = nil
    }

    func downloadModel(onProgress: @escaping @MainActor @Sendable (Double) -> Void) async -> Bool {
        guard store.activeModel?.isBuiltIn == true, let builtIn else { return false }
        return await builtIn.downloadModel(onProgress: onProgress)
    }
}
