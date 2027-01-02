import Foundation

enum DictationSupport: Equatable {
    case hidden
    /// `textAtPauses` is false when the engine writes text only after Done.
    case ready(languageLabel: String, onDevice: Bool, textAtPauses: Bool = true)
    /// No model is ready yet, but this phone can get one: the mic opens the setup card.
    case setupNeeded
    case permissionDenied
    case modelNotInstalled(languageLabel: String)
    /// iOS is already fetching the locale's model.
    case modelDownloading(languageLabel: String)

    /// The mic stays available for permission-denied and model-not-installed so
    /// a tap can open the card in that state. Only an unsupported OS or locale hides it.
    var showsMic: Bool {
        if case .hidden = self { return false }
        return true
    }
}

/// `finish()` could not confirm the whole take: the final result timed out or failed. The host keeps what was
/// heard for review and shows its own generic message.
struct DictationIncompleteError: Error {}

/// One take of listening. Partials and level are optional extras: a batch engine reports level
/// only, so the card must look right with no live text. `finish()` is what ends a take.
protocol ComposerDictationSession: AnyObject {
    func probe() async -> DictationSupport
    /// Starts listening. `onError` reports a failure mid-take, with a localised message or nil
    /// for the generic one; the session has stopped by then.
    func start(
        onPartial: @escaping @MainActor (String, String) -> Void,
        onLevel: @escaping @MainActor (Double) -> Void,
        onError: @escaping @MainActor (String?) -> Void
    )
    /// Stops listening and delivers the take's final text, possibly empty. Throws
    /// `CancellationError` when `stop()` ends the take first, and `DictationIncompleteError` when the
    /// final text could not be confirmed.
    func finish() async throws -> String
    /// Drops the take without a result.
    func stop()
    /// Downloads the speech model, reporting 0...1 progress. Returns false when iOS fails it.
    func downloadModel(onProgress: @escaping @MainActor @Sendable (Double) -> Void) async -> Bool
}

enum ComposerDictationSessions {
    @MainActor
    static func make(store: SpeechModelsStore = .shared) -> any ComposerDictationSession {
        guard store.isAvailable else { return HiddenComposerDictationSession() }
        var builtIn: (any ComposerDictationSession)?
        if #available(iOS 26, *) {
            builtIn = IOS26ComposerDictationSession { [weak store] in
                store.map { spokenLocale($0.choice.spoken) } ?? .current
            }
        }
        return SpeechModelDictationSession(store: store, builtIn: builtIn)
    }

    /// The "I speak" language with the phone's region, so English on a UK phone listens for British English.
    static func spokenLocale(_ code: String, current: Locale = .current) -> Locale {
        if current.language.languageCode?.identifier == code { return current }
        return Locale(languageCode: Locale.LanguageCode(code), languageRegion: current.region)
    }
}

/// Below iOS 26 there is no SpeechTranscriber / DictationTranscriber. The mic stays hidden.
private final class HiddenComposerDictationSession: ComposerDictationSession {
    func probe() async -> DictationSupport { .hidden }

    func start(
        onPartial: @escaping @MainActor (String, String) -> Void,
        onLevel: @escaping @MainActor (Double) -> Void,
        onError: @escaping @MainActor (String?) -> Void
    ) {}

    func finish() async throws -> String { "" }

    func stop() {}

    func downloadModel(onProgress: @escaping @MainActor @Sendable (Double) -> Void) async -> Bool { false }
}
