import AVFoundation
import Foundation

/// Runs the dictation session for one host (Session Chat or the Feedback sheet): the mic's
/// permission and model checks, and the session's listen/finish/stop as the region's
/// `sessionDemand` changes. The region owns the state; this only reports into it.
@MainActor
@Observable
final class ComposerDictationDriver {
    /// Whether the mic shows, and why a tap would open an unavailable card.
    private(set) var support = DictationSupport.hidden

    @ObservationIgnored private let session: any ComposerDictationSession
    @ObservationIgnored private let requestPermission: () async -> Bool
    @ObservationIgnored private let permissionDenied: () -> Bool
    /// The take the session is listening for or finishing.
    @ObservationIgnored private var runningTakeID: Int?
    @ObservationIgnored private var finishTask: Task<Void, Never>?

    init(
        session: (any ComposerDictationSession)? = nil,
        requestPermission: @escaping () async -> Bool = ComposerDictationDriver.requestMicrophoneAccess,
        permissionDenied: @escaping () -> Bool = { AVAudioApplication.shared.recordPermission == .denied }
    ) {
        self.session = session ?? ComposerDictationSessions.make()
        self.requestPermission = requestPermission
        self.permissionDenied = permissionDenied
    }

    func refreshSupport() async {
        support = await session.probe()
    }

    /// The mic, or an unavailable card's Retry. `beforeListening` runs just before the first
    /// take starts (the host drops the keyboard).
    func begin(_ region: ComposerDictation, beforeListening: () -> Void = {}) async {
        let support = await session.probe()
        self.support = support
        switch support {
        case .hidden, .setupNeeded:
            // The host shows the setup card for `.setupNeeded`.
            return
        case .permissionDenied:
            region.beginUnavailable(.permissionDenied)
        case let .modelNotInstalled(languageLabel):
            region.beginUnavailable(.modelNotInstalled, languageLabel: languageLabel)
        case let .modelDownloading(languageLabel):
            region.beginUnavailable(.modelNotInstalled, languageLabel: languageLabel)
            await downloadModel(region, beforeListening: beforeListening)
        case let .ready(languageLabel, onDevice, textAtPauses):
            guard await requestPermission() else {
                self.support = .permissionDenied
                region.beginUnavailable(.permissionDenied)
                return
            }
            beforeListening()
            region.begin(languageLabel: languageLabel, onDevice: onDevice, textAtPauses: textAtPauses)
        }
    }

    /// The model card's Download: shows progress, then starts listening once iOS has the model.
    func downloadModel(_ region: ComposerDictation, beforeListening: () -> Void = {}) async {
        region.modelDownload(.modelDownloading(progress: nil))
        let installed = await session.downloadModel { [weak region] progress in
            region?.modelDownload(.modelDownloading(progress: progress))
        }
        // Cancel closed the card; the system download carries on without it.
        guard Self.showsModelCard(region) else { return }
        guard installed else {
            region.modelDownload(.modelDownloadFailed)
            return
        }
        let support = await session.probe()
        self.support = support
        // Cancel during the probe closed the card too: it stays closed and nothing listens.
        guard Self.showsModelCard(region) else { return }
        switch support {
        case let .ready(languageLabel, onDevice, textAtPauses):
            beforeListening()
            region.begin(languageLabel: languageLabel, onDevice: onDevice, textAtPauses: textAtPauses)
        case .permissionDenied:
            region.beginUnavailable(.permissionDenied)
        case .modelNotInstalled, .modelDownloading:
            region.modelDownload(.modelDownloadFailed)
        case .hidden, .setupNeeded:
            region.close()
        }
    }

    /// The card still waits on the model: nobody cancelled it.
    private static func showsModelCard(_ region: ComposerDictation) -> Bool {
        guard case let .unavailable(reason) = region.state.dictation?.phase else { return false }
        return reason.isModel
    }

    /// Follows the region: listen for a new take, finish the current one, or stop.
    func apply(_ demand: DictationSessionDemand, to region: ComposerDictation) {
        switch demand {
        case let .listen(takeID):
            guard runningTakeID != takeID else { return }
            stop()
            listen(takeID: takeID, region: region)
        case let .finish(takeID):
            guard finishTask == nil else { return }
            guard runningTakeID == takeID else {
                // The session already ended (an error raced Done): keep what was heard.
                region.takeFailed(takeID: takeID, message: nil, permissionDenied: false)
                return
            }
            finish(takeID: takeID, region: region)
        case .idle:
            stop()
        }
    }

    /// Ends any take without a result.
    func stop() {
        finishTask?.cancel()
        finishTask = nil
        guard runningTakeID != nil else { return }
        runningTakeID = nil
        session.stop()
    }

    private func listen(takeID: Int, region: ComposerDictation) {
        runningTakeID = takeID
        session.start(
            onPartial: { [weak self, weak region] committed, volatile in
                guard self?.runningTakeID == takeID else { return }
                region?.partial(committed: committed, volatile: volatile)
            },
            onLevel: { [weak self, weak region] level in
                guard self?.runningTakeID == takeID else { return }
                region?.level(level)
            },
            onError: { [weak self, weak region] message in
                guard let self, self.runningTakeID == takeID else { return }
                self.runningTakeID = nil
                region?.takeFailed(takeID: takeID, message: message, permissionDenied: self.permissionDenied())
            }
        )
    }

    private func finish(takeID: Int, region: ComposerDictation) {
        finishTask = Task { [weak self, weak region] in
            let outcome: Result<String, Error>
            do {
                outcome = .success(try await self?.session.finish() ?? "")
            } catch {
                outcome = .failure(error)
            }
            guard let self, !Task.isCancelled, self.runningTakeID == takeID else { return }
            self.runningTakeID = nil
            self.finishTask = nil
            switch outcome {
            case let .success(text):
                region?.takeFinished(takeID: takeID, text: text)
            case let .failure(error):
                // stop() ended it: whoever stopped it already moved the card on.
                if error is CancellationError { return }
                // An unconfirmed final text has no message of its own: the card says "Dictation stopped".
                let message = error is DictationIncompleteError ? nil : error.localizedDescription
                region?.takeFailed(takeID: takeID, message: message, permissionDenied: self.permissionDenied())
            }
        }
    }

    nonisolated static func requestMicrophoneAccess() async -> Bool {
        await withCheckedContinuation { continuation in
            AVAudioApplication.requestRecordPermission { granted in
                continuation.resume(returning: granted)
            }
        }
    }
}
