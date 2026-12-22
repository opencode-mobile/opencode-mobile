import Foundation
import Observation

/// Something that happened to a model, for a brief pill or snackbar.
struct SpeechModelEvent: Equatable {
    enum Kind: Equatable {
        case ready
        case failed
    }

    let id: UUID
    let kind: Kind
    let modelID: String
    let modelName: String
}

/// The app's speech models: the "I speak" language, which model dictation uses, and each model's phase. One for
/// the app, so a download carries on when its screen closes and the composer shows it. Every change goes through
/// `SpeechModelChoice`.
@MainActor
@Observable
final class SpeechModelsStore {
    private(set) var choice: SpeechModelChoice
    /// Bumped on every engine change, so views that read phases redraw.
    private(set) var revision = 0
    /// The last model that finished or failed.
    private(set) var lastEvent: SpeechModelEvent?
    /// Built-in dictation is listed (iOS 26 and later).
    let hasBuiltIn: Bool

    @ObservationIgnored let engine: any SpeechModelEngine
    @ObservationIgnored private let preferences: SpeechModelPreferences
    /// The phone's language, which "I speak" starts from (again after Clear All Data).
    @ObservationIgnored private let deviceLanguage: String
    private var phases: [String: SpeechModelPhase] = [:]
    /// Languages whose no-model card was declined in the composer.
    private var declinedSetup: Set<String>
    /// The "Try dictation" pill was closed, or setup was opened: it never shows again.
    private(set) var inviteDismissed: Bool

    init(
        engine: any SpeechModelEngine,
        preferences: SpeechModelPreferences = SpeechModelPreferences(),
        hasBuiltIn: Bool,
        deviceLanguage: String = SpeechModelPreferences.deviceLanguage()
    ) {
        self.engine = engine
        self.preferences = preferences
        self.hasBuiltIn = hasBuiltIn
        self.deviceLanguage = deviceLanguage
        let saved = preferences.load()
        var models = engine.supportsDownloads ? SpeechModelCatalog.downloads + saved.found : []
        if hasBuiltIn { models.append(SpeechModelCatalog.builtIn) }
        choice = SpeechModelChoice(
            models: models,
            spoken: saved.spoken ?? deviceLanguage,
            chosen: saved.chosen,
            picked: saved.picked,
            active: saved.active
        )
        declinedSetup = Set(saved.declinedSetup ?? [])
        inviteDismissed = saved.inviteDismissed ?? false
        engine.onChange = { [weak self] in self?.engineChanged() }
        notePhases()
        settle()
    }

    /// The Speech models entry shows only when there is something to set up.
    var isAvailable: Bool { engine.supportsDownloads || hasBuiltIn }

    var supportsDownloads: Bool { engine.supportsDownloads }

    func phase(_ id: String?) -> SpeechModelPhase {
        guard let id, let model = choice.model(id) else { return .none }
        if model.isBuiltIn { return .installed }
        return phases[id] ?? .none
    }

    var chosenModel: SpeechModel? { choice.model(choice.chosen) }
    /// The model a take uses now; nil until one is ready.
    var activeModel: SpeechModel? { choice.model(choice.active) }
    var suggestedModel: SpeechModel? { choice.suggested }
    var isReady: Bool { activeModel != nil }
    var onPhone: [SpeechModel] { choice.onPhone(phase) }

    /// Phases as last read from the engine, for `choice`'s mutating rules: they must not read `choice` back while
    /// it changes (an exclusivity conflict).
    private var snapshot: (String) -> SpeechModelPhase {
        let phases = phases
        return { phases[$0] ?? .none }
    }

    /// No model knows the "I speak" language: the card says so and offers search.
    var hasNoModel: Bool { chosenModel == nil }

    /// "Try dictation" has a model to offer and hasn't been answered yet.
    var invitesDictation: Bool { supportsDownloads && !isReady && !hasNoModel && !inviteDismissed }

    /// The composer's no-model card got Not now for this language, so the mic opens Speech models instead.
    var setupDeclined: Bool { hasNoModel && declinedSetup.contains(choice.spoken) }

    /// The chosen model is downloading, waiting for Wi-Fi or setting up.
    var chosenIsUnderWay: Bool { phase(choice.chosen).isUnderWay }

    // MARK: - Actions

    func setSpoken(_ code: String) {
        drop(choice.setSpoken(code, snapshot))
        saved()
    }

    func pick(_ id: String) {
        drop(choice.pick(id, snapshot))
        saved()
    }

    /// Adds a model found by search and picks it; the card then offers its download.
    func choose(found model: SpeechModel) {
        choice.add(model)
        // It may be on the phone already, from an earlier search.
        notePhases()
        pick(model.id)
    }

    /// Download (and Try Again) for the chosen model.
    func download() {
        guard let model = chosenModel, !model.isBuiltIn, !phase(model.id).isInstalled else { return }
        choice.picked = true
        dismissInvite(reason: "download")
        engine.download(model)
        saved()
    }

    /// Cancel on the card: the unfinished download stops; partial files stay for a resume.
    func cancel() {
        guard let model = chosenModel, !phase(model.id).isInstalled else { return }
        engine.forget(model)
        notePhases()
    }

    /// Not now on the composer's no-model card: it isn't shown again for this language.
    func declineSetup() {
        guard hasNoModel else { return }
        declinedSetup.insert(choice.spoken)
        saved()
    }

    /// The "Try dictation" pill was answered: closed, setup opened, or a download started. `reason` is a token for the log.
    func dismissInvite(reason: String) {
        guard !inviteDismissed else { return }
        inviteDismissed = true
        saved()
        OpenCodeLog.sessionChat.info("dictation invite dismissed reason=\(reason)")
    }

    func useMobileData() {
        engine.allowMobileData()
    }

    /// What dictation switches to if `id` is removed; nil means it stops until another download.
    func successor(removing id: String) -> SpeechModel? {
        choice.successor(removing: id, phase)
    }

    func remove(_ id: String) async {
        guard let model = choice.model(id), !model.isBuiltIn else { return }
        let next = choice.successor(removing: id, phase)
        await engine.remove(model)
        notePhases()
        choice.removed(id, next: next, snapshot)
        saved()
    }

    /// Clear All Data: every model on the phone (downloaded, found by search, half downloaded) goes, after the
    /// engine stops any download and unloads the model in use; so do the choice, "I speak", the models found by
    /// search and the declined setup.
    func clearAll() async {
        await engine.removeAll()
        preferences.clear()
        var models = engine.supportsDownloads ? SpeechModelCatalog.downloads : []
        if hasBuiltIn { models.append(SpeechModelCatalog.builtIn) }
        choice = SpeechModelChoice(models: models, spoken: deviceLanguage)
        declinedSetup = []
        inviteDismissed = false
        notePhases()
        settle()
    }

    // MARK: - Following the engine

    private func engineChanged() {
        let before = phases
        notePhases()
        for model in choice.models where !model.isBuiltIn {
            let now = phases[model.id] ?? .none
            guard let was = before[model.id], was != now else { continue }
            if now == .installed, was.isUnderWay {
                lastEvent = SpeechModelEvent(id: UUID(), kind: .ready, modelID: model.id, modelName: model.name)
            } else if case .failed = now, !(was.isFailed) {
                lastEvent = SpeechModelEvent(id: UUID(), kind: .failed, modelID: model.id, modelName: model.name)
            }
        }
        settle()
    }

    private func settle() {
        drop(choice.settle(snapshot))
        saved()
    }

    /// A model the choice left while unfinished stops downloading.
    private func drop(_ model: SpeechModel?) {
        guard let model else { return }
        engine.forget(model)
        notePhases()
    }

    private func notePhases() {
        phases = Dictionary(uniqueKeysWithValues: choice.models.map { ($0.id, $0.isBuiltIn ? .installed : engine.phase(of: $0)) })
        revision &+= 1
    }

    private func saved() {
        preferences.save(SpeechModelPreferences.Saved(
            spoken: choice.spoken,
            chosen: choice.chosen,
            picked: choice.picked,
            active: choice.active,
            found: choice.models.filter(\.isFound),
            declinedSetup: declinedSetup.isEmpty ? nil : declinedSetup.sorted(),
            inviteDismissed: inviteDismissed ? true : nil
        ))
    }
}

extension SpeechModelsStore {
    /// The app's store: the live engine from iOS 18, built-in dictation from iOS 26.
    static let shared: SpeechModelsStore = {
        let engine: any SpeechModelEngine = if #available(iOS 18, *) { LiveSpeechModelEngine() } else { UnsupportedSpeechModelEngine() }
        let builtIn: Bool = if #available(iOS 26, *) { true } else { false }
        return SpeechModelsStore(engine: engine, hasBuiltIn: builtIn)
    }()
}

extension SpeechModelPhase {
    var isFailed: Bool {
        if case .failed = self { return true }
        return false
    }
}
