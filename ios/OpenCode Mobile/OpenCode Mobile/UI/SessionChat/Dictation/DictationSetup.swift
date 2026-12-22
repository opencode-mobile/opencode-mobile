import Foundation
import Observation

/// The dictation pill above the composer while a speech model downloads, fails or turns ready.
enum SessionChatDictationPill: Equatable {
    /// "Speech model 26%", or "Setting up…" with no share.
    case downloading(label: String, fraction: Double?)
    case failed
    /// "Parakeet V2 is ready", or "Dictation ready" for built-in dictation.
    case ready(label: String)
    /// "Try dictation", until it is closed or setup opens.
    case invite

    var label: String {
        switch self {
        case let .downloading(label, _), let .ready(label): label
        case .failed: String(localized: "dictation.download_interrupted", defaultValue: "Download interrupted")
        case .invite: String(localized: "dictation.try", defaultValue: "Try dictation")
        }
    }
}

/// Where the host goes after a setup tap.
enum DictationSetupRoute: Equatable {
    /// Settings › Speech models.
    case speechModels
    /// Speech models with the search sheet open.
    case search
}

struct DictationSetupUiState: Equatable {
    /// The setup card in the composer's place; nil while closed or tucked.
    var card: SpeechModelsUiState.Card?
    var pill: SessionChatDictationPill?
    /// The mic's ring while dictation waits on a download: 0 to 1, or nil.
    var micProgress: Double?
}

/// First use from the composer (#1347): the mic with no usable model opens the setup card. A download carries on
/// when the card is hidden, shown by a pill and a ring on the mic; a failure shows the failed card, or a pill when the
/// card is hidden; a finished model shows a ready pill briefly. One per Session Chat; the models are the app's.
@MainActor
@Observable
final class DictationSetup {
    @ObservationIgnored let store: SpeechModelsStore
    @ObservationIgnored private let readyPillDuration: Duration
    @ObservationIgnored private let pause: @Sendable (Duration) async throws -> Void
    @ObservationIgnored private var readyTask: Task<Void, Never>?

    /// The card was asked for and not dismissed.
    private var open = false
    /// The card is hidden while its download runs; the pill brings it back.
    private var tucked = false
    private var readyLabel: String?
    private var seenEvent: UUID?

    init(
        store: SpeechModelsStore = .shared,
        readyPillDuration: Duration = .seconds(5),
        pause: @escaping @Sendable (Duration) async throws -> Void = { try await Task.sleep(for: $0) }
    ) {
        self.store = store
        self.readyPillDuration = readyPillDuration
        self.pause = pause
        seenEvent = store.lastEvent?.id
    }

    var state: DictationSetupUiState {
        _ = store.revision
        let phase = store.phase(store.choice.chosen)
        let card = open && !tucked ? SpeechModelsViewModel.card(store) : nil
        return DictationSetupUiState(
            card: card,
            pill: card == nil ? pill(phase) : nil,
            // Only while dictation waits for it: a second model downloading leaves the mic as it is.
            micProgress: store.isReady ? nil : Self.progress(phase)
        )
    }

    // MARK: - Actions

    /// The mic found no usable model: the setup card opens. With no model for the language, that card shows once;
    /// after it, the mic opens Speech models (the returned route) instead of the same dead end again.
    @discardableResult
    func show() -> DictationSetupRoute? {
        if store.setupDeclined { return .speechModels }
        store.dismissInvite(reason: "setup")
        open = true
        tucked = false
        clearReady()
        return nil
    }

    /// A tap on the setup card, and where the host goes next, if anywhere.
    @discardableResult
    func perform(_ action: SpeechModelCardAction) -> DictationSetupRoute? {
        switch action {
        case .download: store.download()
        case .cancel: store.cancel()
        case .useMobileData: store.useMobileData()
        case .useBuiltIn:
            store.pick(SpeechModel.builtInID)
            open = false
            showReady(String(localized: "dictation.ready", defaultValue: "Dictation ready"))
        case .hide: tucked = true
        case .notNow: close()
        case .openModels, .changeLanguage:
            close()
            return .speechModels
        case .findMore:
            close()
            return .search
        case .tryIt:
            // Ready closes the card; Try it is the Speech models screen's.
            close()
        }
        return nil
    }

    /// A tap on the dictation pill, and where the host goes next, if anywhere.
    func tapPill() -> DictationSetupRoute? {
        if open, tucked {
            tucked = false
            return nil
        }
        switch state.pill {
        case .ready:
            clearReady()
            return nil
        case .invite:
            return show()
        case .downloading, .failed, nil:
            return .speechModels
        }
    }

    /// The "Try dictation" pill's close button.
    func dismissInvite() {
        store.dismissInvite(reason: "closed")
    }

    /// Follows the app's models: a finished model closes the card with a ready pill, a failure brings the card back
    /// unless hidden.
    func follow(_ event: SpeechModelEvent?) {
        guard let event, event.id != seenEvent else { return }
        seenEvent = event.id
        guard event.modelID == store.choice.chosen else { return }
        switch event.kind {
        case .ready:
            open = false
            tucked = false
            showReady(SpeechModelsText.modelReady(event.modelName))
        case .failed:
            break
        }
    }

    // MARK: - Private

    private func close() {
        // The no-model card was seen: the next mic tap goes to Speech models.
        if open { store.declineSetup() }
        open = false
        tucked = false
    }

    private func pill(_ phase: SpeechModelPhase) -> SessionChatDictationPill? {
        switch phase {
        case let .downloading(fraction, _, _), let .waitingForWiFi(fraction, _, _):
            return .downloading(label: SpeechModelsText.progressLabel(percent: Int((fraction * 100).rounded(.down))), fraction: fraction)
        case .settingUp:
            return .downloading(label: String(localized: "speech_models.setting_up", defaultValue: "Setting up…"), fraction: nil)
        case .failed:
            return .failed
        case .none, .installed:
            if let readyLabel { return .ready(label: readyLabel) }
            return store.invitesDictation ? .invite : nil
        }
    }

    private static func progress(_ phase: SpeechModelPhase) -> Double? {
        switch phase {
        case let .downloading(fraction, _, _), let .waitingForWiFi(fraction, _, _): fraction
        case .settingUp: 1
        case .none, .installed, .failed: nil
        }
    }

    private func showReady(_ label: String) {
        readyLabel = label
        readyTask?.cancel()
        readyTask = Task { [weak self, pause, readyPillDuration] in
            do { try await pause(readyPillDuration) } catch { return }
            self?.readyLabel = nil
        }
    }

    private func clearReady() {
        readyTask?.cancel()
        readyTask = nil
        readyLabel = nil
    }
}
