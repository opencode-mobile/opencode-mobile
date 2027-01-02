import Foundation

/// The dictation card and its notice. The notice outlives the card: Discard closes the card
/// and still offers Undo.
struct ComposerDictationState: Equatable {
    var dictation: ComposerDictationUiState?
    var notice: DictationNotice?
}

/// Print dictation's recording and review rules, shared by Session Chat and the Feedback sheet.
/// It never edits the host's text: Insert hands the joined recordings to `onInsert`, and the
/// host splices them in with `DictationInsertion`. The host runs the dictation session from
/// `ComposerDictationUiState.sessionDemand` and reports its results back here.
@MainActor
final class ComposerDictation {
    var onChange: (() -> Void)?
    /// A level change only, so a host can update the meter without a full publish.
    var onLevelChange: ((ComposerDictationUiState) -> Void)?
    var onInsert: ((String) -> Void)?
    var onSend: ((String) -> Void)?
    var canSend: () -> Bool = { true }

    private(set) var state = ComposerDictationState()

    /// Names the host in log lines: `chat` or `feedback`.
    private let host: String
    private let now: () -> Date
    private var nextRecordingID = 1
    private var nextTakeID = 1
    private var nextNoticeID = 1
    private var undo: (() -> Void)?
    /// What Clear removed, while the take it started runs: an empty, failed or cancelled take gives it back.
    private var cleared: (takeID: Int, recordings: [DictationRecording])?

    init(host: String, now: @escaping () -> Date = Date.init) {
        self.host = host
        self.now = now
    }

    // MARK: - Opening

    /// The mic was tapped and the recogniser is ready: the first take starts.
    func begin(languageLabel: String, onDevice: Bool, textAtPauses: Bool = true) {
        state.dictation = ComposerDictationUiState(
            phase: .review,
            languageLabel: languageLabel,
            onDevice: onDevice,
            textAtPauses: textAtPauses
        )
        startTake(replacing: nil)
    }

    func beginUnavailable(_ reason: ComposerDictationUnavailable, languageLabel: String = "") {
        let onDevice = state.dictation?.onDevice ?? true
        state.dictation = ComposerDictationUiState(
            phase: .unavailable(reason),
            languageLabel: languageLabel,
            onDevice: onDevice
        )
        log("dictation unavailable host=\(host) reason=\(reason.logToken)")
        notifyChange()
    }

    /// Applies a model download update only while the card still shows the model.
    func modelDownload(_ reason: ComposerDictationUnavailable) {
        guard reason.isModel, var current = state.dictation,
              case let .unavailable(shown) = current.phase, shown.isModel else { return }
        current.phase = .unavailable(reason)
        state.dictation = current
        notifyChange()
    }

    /// A tap on the card. The unavailable card's recovery belongs to the host (it needs the
    /// session and the system), so it is not handled here.
    func perform(_ action: OpenCodeDictationCardAction) {
        switch action {
        case .cancelRecording: cancelTake()
        case .done: done()
        case .send: send()
        case .reviewInstead: reviewInstead()
        case .discard: discard()
        case .clearSelection: clearSelection()
        case .recordMore: recordMore()
        case .rerecord: rerecord()
        case .insert: insert()
        case let .select(id): select(id)
        case .deleteSelected: deleteSelected()
        case .clear: clear()
        case .close: close()
        case .unavailableAction: break
        }
    }

    // MARK: - Session reports

    func partial(committed: String, volatile: String) {
        guard var current = state.dictation, current.isCapturing, var take = current.take else { return }
        // A recognizer can clear its volatile text just before timing out. Keep the last usable preview.
        if current.phase == .transcribing, (committed + volatile).trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            return
        }
        take.committed = committed
        take.volatile = volatile
        current.take = take
        state.dictation = current
        notifyChange()
    }

    func level(_ level: Double) {
        guard var current = state.dictation, current.phase == .recording, var take = current.take else { return }
        let clamped = min(1, max(0, level.isFinite ? level : 0))
        guard clamped != take.level else { return }
        take.level = clamped
        current.take = take
        state.dictation = current
        onLevelChange?(current)
    }

    /// The session delivered the finished take's text, possibly empty.
    func takeFinished(takeID: Int, text: String) {
        guard let current = state.dictation, current.phase == .transcribing,
              let take = current.take, take.id == takeID else { return }
        // Words were shown but the final text is empty: the transcription did not finish.
        if onSend != nil, text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty, !take.heard.isEmpty {
            return takeFailed(takeID: takeID, message: nil, permissionDenied: false)
        }
        settle(take, text: text)
    }

    /// The session failed mid-take. Text heard so far is kept as a recording; with nothing
    /// heard and nothing recorded the card shows why it stopped.
    func takeFailed(takeID: Int, message: String?, permissionDenied: Bool) {
        guard var current = state.dictation, current.isCapturing,
              let take = current.take, take.id == takeID else { return }
        OpenCodeLog.sessionChat.warning(
            "dictation take failed host=\(host) take=\(takeID) kept=\(take.heard.isEmpty ? 0 : 1) permission=\(permissionDenied ? 1 : 0)"
        )
        if take.sendPreview != nil { log("dictation send cancelled host=\(host) reason=incomplete") }
        if !take.heard.isEmpty {
            settle(take, text: take.heard, failed: true)
            return
        }
        if current.recordings.isEmpty, cleared?.takeID != take.id {
            current.take = nil
            current.phase = .unavailable(permissionDenied ? .permissionDenied : .recognizerError(message: message))
            state.dictation = current
            notifyChange()
            return
        }
        dropTake(take, showOriginalKept: true, failed: true)
    }

    // MARK: - Recording actions

    /// Done: stop listening and wait for the take's final text.
    func done() {
        finish(send: false)
    }

    func send() {
        guard let current = state.dictation, onSend != nil, canSend() else {
            return log("dictation send skipped host=\(host) reason=blocked")
        }
        switch current.phase {
        case .recording:
            log("dictation send start host=\(host) phase=recording")
            finish(send: true)
        case .review:
            log("dictation send start host=\(host) phase=review")
            sendRecordings(current.recordings)
        default:
            log("dictation send skipped host=\(host) reason=busy")
        }
    }

    private func sendRecordings(_ recordings: [DictationRecording]) {
        guard let onSend, !recordings.isEmpty else {
            return log("dictation send skipped host=\(host) reason=empty")
        }
        state.dictation = nil
        clearNotice()
        log("dictation send success host=\(host) recordings=\(recordings.count)")
        notifyChange()
        onSend(recordings.map(\.text).joined(separator: " "))
    }

    private func reviewInstead() {
        guard var current = state.dictation, current.take?.sendPreview != nil else {
            return log("dictation send skipped host=\(host) reason=not-pending")
        }
        current.take?.sendPreview = nil
        state.dictation = current
        log("dictation send cancelled host=\(host) reason=review")
        notifyChange()
    }

    private func finish(send: Bool) {
        guard var current = state.dictation, current.phase == .recording, var take = current.take else { return }
        take.sendPreview = send ? take.heard : nil
        take.durationSeconds = max(0, now().timeIntervalSince(take.startedAt))
        take.level = 0
        current.take = take
        current.phase = .transcribing
        state.dictation = current
        log("dictation take done host=\(host) take=\(take.id)")
        notifyChange()
    }

    /// Cancel recording: drop the take. A re-record keeps the original and selects it again.
    func cancelTake() {
        guard let current = state.dictation, current.phase == .recording, let take = current.take else {
            log("dictation take skipped host=\(host) reason=not-recording")
            return
        }
        log("dictation take cancelled host=\(host) take=\(take.id) reason=user")
        dropTake(take, showOriginalKept: true)
    }

    // MARK: - Review actions

    /// Tapping a recording's text toggles its selection.
    func select(_ id: Int) {
        guard var current = state.dictation, current.phase == .review,
              current.recordings.contains(where: { $0.id == id }) else { return }
        current.selectedId = current.selectedId == id ? nil : id
        state.dictation = current
        notifyChange()
    }

    func clearSelection() {
        guard var current = state.dictation, current.selectedId != nil else { return }
        current.selectedId = nil
        state.dictation = current
        notifyChange()
    }

    func deleteSelected() {
        guard var current = state.dictation, current.phase == .review, let selected = current.selectedId,
              let index = current.recordings.firstIndex(where: { $0.id == selected }) else {
            log("dictation delete skipped host=\(host) reason=no-selection")
            return
        }
        let cut = current.recordings.remove(at: index)
        current.selectedId = nil
        // The last recording gone leaves nothing to review; Undo brings the card back.
        state.dictation = current.recordings.isEmpty ? nil : current
        log("dictation delete host=\(host) recording=\(cut.id) remaining=\(current.recordings.count)")
        showNotice(.deleted, detail: .text(cut.text)) { [weak self] in
            self?.restore(like: current) { recordings in
                var restored = recordings
                restored.insert(cut, at: min(index, restored.count))
                return restored
            }
        }
        notifyChange()
    }

    /// Clear: removes every recording and listens again at once.
    func clear() {
        guard var current = state.dictation, current.phase == .review, current.selectedId == nil else {
            log("dictation clear skipped host=\(host) reason=not-review")
            return
        }
        let kept = current.recordings
        current.recordings = []
        state.dictation = current
        log("dictation clear host=\(host) recordings=\(kept.count)")
        startTake(replacing: nil)
        if let take = state.dictation?.take { cleared = (take.id, kept) }
        // Undo puts the old recordings back before any new ones.
        showNotice(.cleared, detail: .recordingCount(kept.count)) { [weak self] in
            self?.cleared = nil
            self?.restore(like: current) { kept + $0 }
        }
        notifyChange()
    }

    func discard() {
        guard let current = state.dictation, current.phase == .review else {
            log("dictation discard skipped host=\(host) reason=not-review")
            return
        }
        let kept = current.recordings
        state.dictation = nil
        log("dictation discard host=\(host) recordings=\(kept.count) reason=user")
        showNotice(.discarded, detail: .recordingCount(kept.count)) { [weak self] in
            self?.restore(like: current) { kept + $0 }
        }
        notifyChange()
    }

    func recordMore() {
        guard let current = state.dictation, current.phase == .review, current.selectedId == nil else { return }
        startTake(replacing: nil)
    }

    /// Re-record replaces only the selected recording.
    func rerecord() {
        guard let current = state.dictation, current.phase == .review, let selected = current.selectedId else { return }
        startTake(replacing: selected)
    }

    /// Joins every recording with single spaces and hands the text to `onInsert`.
    func insert() {
        guard let current = state.dictation, current.phase == .review, !current.recordings.isEmpty else {
            log("dictation insert skipped host=\(host) reason=nothing-to-insert")
            return
        }
        let text = current.recordings.map(\.text).joined(separator: " ")
        state.dictation = nil
        clearNotice()
        log("dictation insert host=\(host) recordings=\(current.recordings.count)")
        notifyChange()
        onInsert?(text)
    }

    // MARK: - Notice

    func undoNotice() {
        guard let notice = state.notice, notice.canUndo, let undo else { return }
        log("dictation undo host=\(host) kind=\(notice.kind.logToken)")
        clearNotice()
        undo()
        notifyChange()
    }

    /// The notice's host hid it (its own timer or a tap). Only that notice goes: a newer one stays.
    func dismissNotice(id: Int) {
        guard state.notice?.id == id else { return }
        clearNotice()
        notifyChange()
    }

    // MARK: - Closing

    /// Closes the card as it is (an unavailable card's Cancel). The notice stays.
    func close() {
        guard state.dictation != nil else { return }
        if let take = state.dictation?.take {
            log("dictation take cancelled host=\(host) take=\(take.id) reason=close")
        }
        cleared = nil
        state.dictation = nil
        notifyChange()
    }

    /// The app went to the background: an active take is cancelled, a review stays.
    func cancelForBackground() {
        guard let current = state.dictation else { return }
        if let take = current.take {
            log("dictation take cancelled host=\(host) take=\(take.id) reason=background")
            dropTake(take, showOriginalKept: false)
        } else if case .unavailable = current.phase {
            close()
        }
    }

    /// A lockout or the screen going away: everything is discarded, with no Undo.
    func discardAll(reason: String) {
        let hadNotice = state.notice != nil
        clearNotice()
        guard let current = state.dictation else {
            if hadNotice { notifyChange() }
            return
        }
        log("dictation discard host=\(host) recordings=\(current.recordings.count) reason=\(reason)")
        cleared = nil
        state.dictation = nil
        notifyChange()
    }

    // MARK: - Private

    private func startTake(replacing replacesId: Int?) {
        guard var current = state.dictation else { return }
        clearNotice()
        let take = DictationTake(id: nextTakeID, replacesId: replacesId, startedAt: now())
        nextTakeID += 1
        current.take = take
        current.selectedId = nil
        current.warning = nil
        current.phase = .recording
        state.dictation = current
        log(
            "dictation take start host=\(host) take=\(take.id) rerecord=\(replacesId == nil ? 0 : 1) recordings=\(current.recordings.count)"
        )
        notifyChange()
    }

    /// The take's final text lands: appended, or in place of the recording it re-records.
    private func settle(_ take: DictationTake, text: String, failed: Bool = false) {
        guard var current = state.dictation else { return }
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        let clearedHere = takeCleared(take)
        current.take = nil
        current.selectedId = nil
        if trimmed.isEmpty {
            if take.sendPreview != nil { log("dictation send cancelled host=\(host) reason=no-speech") }
            log("dictation take skipped host=\(host) take=\(take.id) reason=no-speech")
            // An empty take after Clear loses nothing: the cleared recordings are the review again.
            current.recordings = clearedHere + current.recordings
            current.phase = .review
            state.dictation = current.recordings.isEmpty ? nil : current
            showNotice(.noSpeech, detail: take.replacesId == nil ? nil : .originalKept, undo: nil)
            notifyChange()
            return
        }
        let recording = DictationRecording(
            id: nextRecordingID,
            text: trimmed,
            durationSeconds: take.durationSeconds ?? max(0, now().timeIntervalSince(take.startedAt))
        )
        nextRecordingID += 1
        if let replaced = take.replacesId, let index = current.recordings.firstIndex(where: { $0.id == replaced }) {
            current.recordings[index] = recording
        } else {
            current.recordings.append(recording)
        }
        current.phase = .review
        if failed, onSend != nil {
            current.warning = .incomplete
        } else if let preview = take.sendPreview {
            if !DictationPreview.isKept(preview, in: trimmed) {
                current.warning = .changed
                log("dictation send cancelled host=\(host) reason=changed")
            } else if canSend(), onSend != nil {
                logTakeSuccess(take, recordings: current.recordings.count)
                return sendRecordings(current.recordings)
            } else {
                log("dictation send cancelled host=\(host) reason=blocked")
            }
        }
        state.dictation = current
        logTakeSuccess(take, recordings: current.recordings.count)
        notifyChange()
    }

    private func logTakeSuccess(_ take: DictationTake, recordings: Int) {
        log(
            "dictation take success host=\(host) take=\(take.id) replaced=\(take.replacesId == nil ? 0 : 1) recordings=\(recordings)"
        )
    }

    /// Back to Review without the take, or closed when nothing was recorded.
    private func dropTake(_ take: DictationTake, showOriginalKept: Bool, failed: Bool = false) {
        guard var current = state.dictation else { return }
        if failed, onSend != nil { current.warning = .incomplete }
        let clearedHere = takeCleared(take)
        current.take = nil
        current.phase = .review
        if !clearedHere.isEmpty {
            // The take Clear started was dropped: the cleared recordings come back, so Clear's Undo has nothing
            // left to do.
            current.recordings = clearedHere + current.recordings
            clearNotice()
        }
        if let original = take.replacesId, current.recordings.contains(where: { $0.id == original }) {
            current.selectedId = original
            if showOriginalKept { showNotice(.originalKept, detail: nil, undo: nil) }
        }
        state.dictation = current.recordings.isEmpty ? nil : current
        notifyChange()
    }

    /// The recordings Clear removed before `take`, once; empty for any other take.
    private func takeCleared(_ take: DictationTake) -> [DictationRecording] {
        guard let cleared, cleared.takeID == take.id else { return [] }
        self.cleared = nil
        return cleared.recordings
    }

    /// Puts recordings back for an Undo, reopening the review when the card has closed or
    /// shows an unavailable reason.
    /// `earlier` is the card as it was, for its language label and engine traits.
    private func restore(
        like earlier: ComposerDictationUiState,
        _ merge: ([DictationRecording]) -> [DictationRecording]
    ) {
        if var current = state.dictation, !current.phase.isUnavailable {
            current.recordings = merge(current.recordings)
            state.dictation = current
            return
        }
        var restored = ComposerDictationUiState(
            phase: .review,
            languageLabel: earlier.languageLabel,
            onDevice: earlier.onDevice,
            textAtPauses: earlier.textAtPauses
        )
        restored.recordings = merge([])
        state.dictation = restored
    }

    private func showNotice(_ kind: DictationNoticeKind, detail: DictationNoticeDetail?, undo: (() -> Void)?) {
        clearNotice()
        let notice = DictationNotice(id: nextNoticeID, kind: kind, detail: detail, canUndo: undo != nil)
        nextNoticeID += 1
        state.notice = notice
        self.undo = undo
    }

    private func clearNotice() {
        undo = nil
        state.notice = nil
    }

    private func log(_ message: String) {
        OpenCodeLog.sessionChat.info(message)
    }

    private func notifyChange() {
        onChange?()
    }
}

/// Whether a take's final text still says what the card showed when Send was tapped.
nonisolated enum DictationPreview {
    /// Words added after the preview are expected. A changed word is not: "can" to "cannot", "iOS" to "Android".
    /// Case and punctuation do not count, and text written without spaces between words may simply go on.
    static func isKept(_ preview: String, in finalText: String) -> Bool {
        let shown = comparable(preview)
        let result = comparable(finalText)
        guard let last = shown.last else { return true }
        guard result.count >= shown.count, zip(shown, result).allSatisfy({ $0 == $1 }) else { return false }
        guard result.count > shown.count else { return true }
        let next = result[shown.count]
        return next == " " || !spacesWords(next) || !spacesWords(last)
    }

    /// Lowercase letters and digits, with one space between words.
    private static func comparable(_ text: String) -> [Character] {
        var characters: [Character] = []
        var gap = false
        for character in text.lowercased() {
            if character.isLetter || character.isNumber {
                if gap, !characters.isEmpty { characters.append(" ") }
                gap = false
                characters.append(character)
            } else if character.isWhitespace {
                gap = true
            }
        }
        return characters
    }

    /// False for Chinese, Japanese, Thai, Lao, Khmer and Burmese, which run words together.
    private static func spacesWords(_ character: Character) -> Bool {
        guard let scalar = character.unicodeScalars.first?.value else { return true }
        switch scalar {
        case 0x0E00 ... 0x0EFF, 0x1000 ... 0x109F, 0x1780 ... 0x17FF, 0x2E80 ... 0x9FFF, 0xF900 ... 0xFAFF,
             0x20000 ... 0x3FFFF:
            return false
        default:
            return true
        }
    }
}

/// Splices dictated text into a draft at the cursor.
nonisolated enum DictationInsertion {
    /// Adds a separating space when the text before the cursor does not end in whitespace.
    static func splice(_ insert: String, into text: String, at cursor: Int) -> (text: String, cursor: Int) {
        let cursor = min(max(0, cursor), text.count)
        let before = text.prefix(cursor)
        let separated = (before.last.map { !$0.isWhitespace } ?? false) ? " " + insert : insert
        return (String(before) + separated + String(text.dropFirst(cursor)), cursor + separated.count)
    }
}

extension ComposerDictationPhase {
    var isUnavailable: Bool {
        if case .unavailable = self { return true }
        return false
    }
}

private extension ComposerDictationUnavailable {
    var logToken: String {
        switch self {
        case .permissionDenied: "permission-denied"
        case .modelNotInstalled: "model-not-installed"
        case .modelDownloading: "model-downloading"
        case .modelDownloadFailed: "model-download-failed"
        case .recognizerError: "recognizer-error"
        }
    }
}

private extension DictationNoticeKind {
    var logToken: String {
        switch self {
        case .cleared: "cleared"
        case .deleted: "deleted"
        case .discarded: "discarded"
        case .originalKept: "original-kept"
        case .noSpeech: "no-speech"
        }
    }
}

// MARK: - Card mapping

extension ComposerDictationUiState {
    /// What the design-system card draws for this state.
    var cardState: OpenCodeDictationCardState {
        cardState(sendEnabled: nil)
    }

    func cardState(sendEnabled: Bool?) -> OpenCodeDictationCardState {
        OpenCodeDictationCardState(
            phase: phase.cardPhase,
            sendEnabled: sendEnabled,
            sending: take?.sendPreview != nil,
            warning: warning,
            recordings: recordings.map {
                OpenCodeDictationCardRecording(id: $0.id, text: $0.text, durationSeconds: $0.durationSeconds)
            },
            selectedID: selectedId,
            take: take.map {
                OpenCodeDictationCardTake(
                    replacesID: $0.replacesId,
                    committed: $0.committed,
                    volatile: $0.volatile,
                    level: $0.level,
                    startedAt: $0.startedAt,
                    durationSeconds: $0.durationSeconds
                )
            },
            languageLabel: languageLabel,
            textAtPauses: textAtPauses
        )
    }
}

private extension ComposerDictationPhase {
    var cardPhase: OpenCodeDictationCardPhase {
        switch self {
        case .recording: .recording
        case .transcribing: .transcribing
        case .review: .review
        case let .unavailable(reason): .unavailable(reason.cardReason)
        }
    }
}

private extension ComposerDictationUnavailable {
    var cardReason: OpenCodeDictationUnavailableReason {
        switch self {
        case .permissionDenied: .permissionDenied
        case .modelNotInstalled: .modelNotInstalled
        case let .modelDownloading(progress): .modelDownloading(progress: progress)
        case .modelDownloadFailed: .modelDownloadFailed
        case let .recognizerError(message): .recognizerError(message ?? "")
        }
    }
}

extension DictationNotice {
    var title: String {
        switch kind {
        case .cleared: String(localized: "dictation.cleared", defaultValue: "Dictation cleared")
        case .deleted: String(localized: "dictation.recording_deleted", defaultValue: "Recording deleted")
        case .discarded: String(localized: "dictation.discarded", defaultValue: "Dictation discarded")
        case .originalKept: String(localized: "dictation.original_kept", defaultValue: "Original recording kept")
        case .noSpeech: String(localized: "dictation.no_speech", defaultValue: "No speech detected")
        }
    }

    var detailText: String? {
        switch detail {
        case let .recordingCount(count): OpenCodeDictationCardCopy.recordingCount(count)
        case let .text(text): text
        case .originalKept: String(localized: "dictation.original_kept", defaultValue: "Original recording kept")
        case nil: nil
        }
    }

    var snackbarMessage: OpenCodeSnackbarMessage {
        OpenCodeSnackbarMessage(
            text: title,
            detail: detailText,
            actionLabel: canUndo ? String(localized: "dictation.undo", defaultValue: "Undo") : nil,
            id: UInt64(id)
        )
    }
}
