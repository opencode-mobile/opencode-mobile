package dev.opencode.mobile.ui.sessionchat.dictation

import dev.opencode.mobile.R
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.ui.components.ComposerDictationPhase
import dev.opencode.mobile.ui.components.ComposerDictationUiState
import dev.opencode.mobile.ui.components.DictationNotice
import dev.opencode.mobile.ui.components.DictationNoticeKind
import dev.opencode.mobile.ui.components.DictationRecording
import dev.opencode.mobile.ui.components.DictationReviewWarning
import dev.opencode.mobile.ui.components.DictationTake
import dev.opencode.mobile.ui.components.OpenCodeDictationUnavailableReason
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ComposerDictationRegionState(
    /** Null while closed. A value shows the dictation card in place of text entry. */
    val dictation: ComposerDictationUiState? = null,
    /** Outlives a closed dictation, so Discard can still be undone. */
    val notice: DictationNotice? = null,
)

/** What the recognizer reports about one take. Stale takes are ignored by id. */
interface ComposerDictationTakeSink {
    fun takePartial(
        takeId: Long,
        committed: String,
        volatile: String,
    )

    fun takeLevel(
        takeId: Long,
        level: Float,
    )

    /** The take's final text, possibly empty. */
    fun takeFinished(
        takeId: Long,
        text: String,
    )

    fun takeFailed(
        takeId: Long,
        reason: OpenCodeDictationUnavailableReason,
        message: UiText?,
    )
}

/** The user's dictation actions, shared by Session Chat and Feedback. */
interface ComposerDictationControls : ComposerDictationTakeSink {
    /** Mic, Record more, Re-record: starts a take; in review it replaces the selected recording. */
    fun startTake(languageLabel: String)

    fun showUnavailable(
        reason: OpenCodeDictationUnavailableReason,
        message: UiText? = null,
        languageLabel: String = "",
    )

    /** Applies a model download update only while the card still shows the model. */
    fun modelDownload(
        reason: OpenCodeDictationUnavailableReason,
        progress: Float? = null,
    )

    fun done()

    fun send()

    fun reviewInstead()

    fun cancelRecording()

    /** Closes an unavailable card; back to the review when there are recordings. */
    fun cancel()

    fun select(recordingId: Long)

    fun clearSelection()

    fun deleteSelected()

    fun discard()

    fun clear()

    fun insert()

    fun undo()

    fun dismissNotice()
}

/**
 * Print dictation state for one composer. The recognizer session lives in the view: a new
 * take starts it, Done finishes it and the final text comes back through [takeFinished].
 *
 * The region never edits the draft: Insert hands the joined text to [onCommit], and every
 * change is reported through [onChange] so the owner republishes.
 */
class ComposerDictationRegion(
    private val nowMs: () -> Long,
    private val logArea: DiagnosticLogArea,
    private val onChange: () -> Unit,
    private val onCommit: (text: String) -> Unit,
    /** False blocks new takes, such as while a Feedback report is sending. */
    private val canStart: () -> Boolean = { true },
    private val onSend: ((String) -> Unit)? = null,
    private val canSend: () -> Boolean = { true },
) : ComposerDictationControls {
    private val _state = MutableStateFlow(ComposerDictationRegionState())
    val state: StateFlow<ComposerDictationRegionState> = _state.asStateFlow()

    private var nextId = 1L
    private var noticeSequence = 0L
    private var languageLabel = ""
    private var pendingUndo: (() -> Unit)? = null

    /**
     * The take Clear started and the recordings it cleared. Until that take ends with words, or Undo puts them back,
     * an empty, cancelled or failed end of it brings them back as the review, so Clear never loses them.
     */
    private var clearedFor: Pair<Long, List<DictationRecording>>? = null

    private val dictation: ComposerDictationUiState? get() = _state.value.dictation

    private fun publish(
        dictation: ComposerDictationUiState?,
        notice: DictationNotice? = _state.value.notice,
    ) {
        _state.value = ComposerDictationRegionState(dictation, notice)
        onChange()
    }

    override fun startTake(languageLabel: String) {
        val current = dictation
        if (current?.take != null) return log("dictation take skipped reason=take-active")
        if (!canStart()) return log("dictation take skipped reason=blocked")
        if (languageLabel.isNotBlank()) this.languageLabel = languageLabel
        val replacesId = current?.selectedId?.takeIf { current.phase == ComposerDictationPhase.Review }
        val take = DictationTake(id = nextId++, replacesId = replacesId, startedAtEpochMs = nowMs())
        val rerecord = if (replacesId != null) 1 else 0
        log("dictation take start take=${take.id} rerecord=$rerecord recordings=${current?.recordings?.size ?: 0}")
        pendingUndo = null
        clearedFor = null
        publish(
            ComposerDictationUiState(
                phase = ComposerDictationPhase.Recording,
                recordings = current?.recordings.orEmpty(),
                take = take,
                languageLabel = this.languageLabel,
            ),
            notice = null,
        )
    }

    override fun showUnavailable(
        reason: OpenCodeDictationUnavailableReason,
        message: UiText?,
        languageLabel: String,
    ) {
        if (languageLabel.isNotBlank()) this.languageLabel = languageLabel
        log("dictation unavailable reason=${reason.name} recordings=${dictation?.recordings?.size ?: 0}")
        val current = dictation
        publish(
            ComposerDictationUiState(
                phase = ComposerDictationPhase.Unavailable(reason),
                recordings = current?.recordings.orEmpty(),
                languageLabel = this.languageLabel,
                errorMessage = message,
            ),
        )
    }

    override fun modelDownload(
        reason: OpenCodeDictationUnavailableReason,
        progress: Float?,
    ) {
        val current = dictation ?: return
        if (!reason.isModelReason || current.unavailableReason?.isModelReason != true) return
        publish(current.copy(phase = ComposerDictationPhase.Unavailable(reason), downloadProgress = progress))
    }

    override fun takePartial(
        takeId: Long,
        committed: String,
        volatile: String,
    ) {
        val current = dictation ?: return
        val take = current.take?.takeIf { it.id == takeId } ?: return
        // A recognizer can clear volatile text just before timing out. Keep the last usable preview.
        if (current.phase == ComposerDictationPhase.Transcribing && committed.isBlank() && volatile.isBlank()) return
        publish(current.copy(take = take.copy(committed = committed, volatile = volatile)))
    }

    override fun takeLevel(
        takeId: Long,
        level: Float,
    ) {
        val (current, take) = recordingTake(takeId) ?: return
        publish(current.copy(take = take.copy(level = level.coerceIn(0f, 1f))))
    }

    override fun done() = finish(send = false)

    override fun send() {
        val current = dictation
        if (current == null || onSend == null || !canSend()) return log("dictation send skipped reason=blocked")
        when (current.phase) {
            ComposerDictationPhase.Recording -> {
                log("dictation send start phase=recording")
                finish(send = true)
            }
            ComposerDictationPhase.Review -> {
                log("dictation send start phase=review")
                sendRecordings(current.recordings)
            }
            else -> log("dictation send skipped reason=busy")
        }
    }

    private fun sendRecordings(recordings: List<DictationRecording>) {
        val send = onSend
        if (send == null || recordings.isEmpty()) return log("dictation send skipped reason=empty")
        pendingUndo = null
        publish(null, notice = null)
        log("dictation send success recordings=${recordings.size}")
        send(recordings.joinToString(" ") { it.text.trim() })
    }

    override fun reviewInstead() {
        val current = dictation
        val take = current?.take
        if (current == null || take?.sendPreview == null) return log("dictation send skipped reason=not-pending")
        log("dictation send cancelled reason=review")
        publish(current.copy(take = take.copy(sendPreview = null)))
    }

    private fun finish(send: Boolean) {
        val current = dictation ?: return
        val take = current.take
        if (current.phase != ComposerDictationPhase.Recording || take == null) return log("dictation done skipped reason=no-take")
        log("dictation take done take=${take.id}")
        publish(
            current.copy(
                phase = ComposerDictationPhase.Transcribing,
                take = take.copy(level = 0f, endedAtEpochMs = nowMs(), sendPreview = if (send) take.heard else null),
            ),
        )
    }

    override fun takeFinished(
        takeId: Long,
        text: String,
    ) {
        val current = dictation ?: return
        val take = current.take?.takeIf { it.id == takeId && current.isTakeActive } ?: return
        val durationSeconds = ((take.endedAtEpochMs ?: nowMs()) - take.startedAtEpochMs).coerceAtLeast(0L) / 1000.0
        val trimmed = text.trim()
        log("dictation take finished take=$takeId empty=${if (trimmed.isEmpty()) 1 else 0}")
        if (trimmed.isEmpty()) {
            if (onSend != null && take.hasText) {
                return takeFailed(takeId, OpenCodeDictationUnavailableReason.RecognizerError, null)
            }
            if (take.sendPreview != null) log("dictation send cancelled reason=no-speech")
            val notice =
                newNotice(
                    DictationNoticeKind.NoSpeech,
                    detail = take.replacesId?.let { UiText.resource(R.string.dictation_original_kept) },
                )
            pendingUndo = null
            publish(current.toReview(current.recordings.withClearedBack(take)), notice)
            return
        }
        // Words: the cleared recordings stay cleared; the Clear notice's Undo still puts them back first.
        clearedFor = null
        val recordings = current.withRecording(take, trimmed, durationSeconds)
        val review = current.toReview(recordings)
        val preview = take.sendPreview ?: return publish(review)
        if (!dictationPreviewIsKept(preview, trimmed)) {
            log("dictation send cancelled reason=changed")
            return publish(review?.copy(warning = DictationReviewWarning.Changed))
        }
        if (!canSend() || onSend == null) {
            log("dictation send cancelled reason=blocked")
            return publish(review)
        }
        sendRecordings(recordings)
    }

    /**
     * A failure mid-take keeps what was heard as a recording. With nothing heard the take is
     * dropped (a re-record keeps its original); only a dictation left empty shows the reason.
     */
    override fun takeFailed(
        takeId: Long,
        reason: OpenCodeDictationUnavailableReason,
        message: UiText?,
    ) {
        val current = dictation ?: return
        val take = current.take?.takeIf { it.id == takeId } ?: return
        val heard = take.heard
        val warning = if (onSend != null) DictationReviewWarning.Incomplete else null
        if (take.sendPreview != null) log("dictation send cancelled reason=incomplete")
        log("dictation take failed take=$takeId reason=${reason.name} heard=${if (heard.isEmpty()) 0 else 1}")
        val afterClear = clearedFor?.first == take.id
        val recordings = if (heard.isEmpty()) current.recordings.withClearedBack(take) else current.recordings
        clearedFor = null
        if (heard.isEmpty() && recordings.isEmpty()) return showUnavailable(reason, message)
        if (heard.isEmpty()) {
            pendingUndo = null
            val kept = take.replacesId?.takeIf { id -> recordings.any { it.id == id } }
            publish(current.toReview(recordings)?.copy(selectedId = kept, warning = warning), notice = null)
            return
        }
        // Words after Clear: as when the take finishes, the Clear notice's Undo still puts the cleared ones back.
        if (!afterClear) pendingUndo = null
        val durationSeconds = ((take.endedAtEpochMs ?: nowMs()) - take.startedAtEpochMs).coerceAtLeast(0L) / 1000.0
        val notice = if (afterClear) _state.value.notice else null
        publish(current.toReview(current.withRecording(take, heard, durationSeconds))?.copy(warning = warning), notice)
    }

    /**
     * These recordings with the ones Clear took away put back first, when [take] is the one Clear started; the Clear
     * notice's Undo has nothing left to do then, so it goes.
     */
    private fun List<DictationRecording>.withClearedBack(take: DictationTake): List<DictationRecording> {
        val (clearedTake, cleared) = clearedFor ?: return this
        if (clearedTake != take.id) return this
        log("dictation clear taken back take=${take.id} recordings=${cleared.size}")
        clearedFor = null
        pendingUndo = null
        return cleared + this
    }

    /** The recordings with [take]'s text in place of the one it replaces, or appended. */
    private fun ComposerDictationUiState.withRecording(
        take: DictationTake,
        text: String,
        durationSeconds: Double,
    ): List<DictationRecording> {
        val recording = DictationRecording(id = take.id, text = text, durationSeconds = durationSeconds)
        val index = recordings.indexOfFirst { it.id == take.replacesId }
        return if (index >= 0) recordings.toMutableList().also { it[index] = recording } else recordings + recording
    }

    override fun cancelRecording() {
        val current = dictation ?: return
        val take = current.take
        if (current.phase != ComposerDictationPhase.Recording || take == null) return log("dictation cancel skipped reason=no-take")
        log("dictation take cancelled take=${take.id} reason=user")
        val clearedBack = clearedFor?.first == take.id
        val recordings = current.recordings.withClearedBack(take)
        val kept = take.replacesId?.takeIf { id -> recordings.any { it.id == id } }
        val notice =
            when {
                kept != null -> newNotice(DictationNoticeKind.OriginalKept)
                clearedBack -> null
                else -> _state.value.notice
            }
        if (kept != null) pendingUndo = null
        publish(current.toReview(recordings)?.copy(selectedId = kept), notice)
    }

    override fun cancel() {
        val current = dictation ?: return
        if (current.isTakeActive) return cancelRecording()
        log("dictation card closed reason=user recordings=${current.recordings.size}")
        publish(current.toReview(current.recordings))
    }

    override fun select(recordingId: Long) {
        val current = reviewing() ?: return
        if (current.recordings.none { it.id == recordingId }) return
        publish(current.copy(selectedId = if (current.selectedId == recordingId) null else recordingId))
    }

    override fun clearSelection() {
        val current = reviewing() ?: return
        publish(current.copy(selectedId = null))
    }

    override fun deleteSelected() {
        val current = reviewing() ?: return
        val index = current.recordings.indexOfFirst { it.id == current.selectedId }
        if (index < 0) return log("dictation delete skipped reason=no-selection")
        val removed = current.recordings[index]
        log("dictation delete recording=${removed.id}")
        val remaining = current.recordings.filterIndexed { i, _ -> i != index }
        val notice = newNotice(DictationNoticeKind.Deleted, UiText.verbatim(removed.text), canUndo = true)
        pendingUndo = {
            restore { recordings -> recordings.toMutableList().also { it.add(index.coerceAtMost(it.size), removed) } }
        }
        publish(current.toReview(remaining)?.copy(selectedId = null), notice)
    }

    override fun discard() {
        val current = reviewing() ?: return
        val kept = current.recordings
        log("dictation discard recordings=${kept.size}")
        val notice = newNotice(DictationNoticeKind.Discarded, countText(kept.size), canUndo = true)
        pendingUndo = { restore { kept } }
        publish(null, notice)
    }

    override fun clear() {
        val current = reviewing() ?: return
        if (current.selectedId != null) return log("dictation clear skipped reason=selection")
        if (!canStart()) return log("dictation clear skipped reason=blocked")
        val kept = current.recordings
        log("dictation clear recordings=${kept.size}")
        _state.value = _state.value.copy(dictation = current.copy(recordings = emptyList(), selectedId = null))
        startTake(languageLabel)
        dictation?.take?.let { clearedFor = it.id to kept }
        // Undo puts the cleared recordings back before anything recorded since.
        pendingUndo = {
            clearedFor = null
            restore { recordings -> kept + recordings }
        }
        publish(dictation, newNotice(DictationNoticeKind.Cleared, countText(kept.size), canUndo = true))
    }

    override fun insert() {
        val current = reviewing() ?: return
        val text = current.recordings.joinToString(" ") { it.text.trim() }.trim()
        if (text.isEmpty()) return log("dictation insert skipped reason=empty")
        log("dictation insert recordings=${current.recordings.size}")
        pendingUndo = null
        publish(null, notice = null)
        onCommit(text)
    }

    override fun undo() {
        val notice = _state.value.notice ?: return
        val undo = pendingUndo ?: return log("dictation undo skipped reason=nothing")
        log("dictation undo kind=${notice.kind.name}")
        pendingUndo = null
        _state.value = _state.value.copy(notice = null)
        undo()
    }

    override fun dismissNotice() {
        if (_state.value.notice == null) return
        pendingUndo = null
        publish(dictation, notice = null)
    }

    /** Background: an active take is cancelled, but the review stays for when the user returns. */
    fun cancelForBackground() {
        val current = dictation ?: return
        if (current.phase == ComposerDictationPhase.Review) return
        log("dictation take cancelled take=${current.take?.id ?: 0} reason=background")
        val take = current.take
        val clearedBack = take != null && clearedFor?.first == take.id
        val recordings = take?.let { current.recordings.withClearedBack(it) } ?: current.recordings
        val kept = take?.replacesId?.takeIf { id -> recordings.any { it.id == id } }
        publish(current.toReview(recordings)?.copy(selectedId = kept), if (clearedBack) null else _state.value.notice)
    }

    /** A lockout or dismiss: the dictation and anything it could undo are dropped. */
    fun discardAll(reason: String) {
        if (dictation == null && _state.value.notice == null) return
        log("dictation closed reason=$reason recordings=${dictation?.recordings?.size ?: 0}")
        pendingUndo = null
        clearedFor = null
        publish(null, notice = null)
    }

    /** The owner goes away: drops everything without republishing. */
    fun dispose() {
        pendingUndo = null
        clearedFor = null
        _state.value = ComposerDictationRegionState()
    }

    private fun recordingTake(takeId: Long): Pair<ComposerDictationUiState, DictationTake>? {
        val current = dictation ?: return null
        val take = current.take ?: return null
        if (take.id != takeId || current.phase != ComposerDictationPhase.Recording) return null
        return current to take
    }

    private fun reviewing(): ComposerDictationUiState? = dictation?.takeIf { it.phase == ComposerDictationPhase.Review }

    /** Puts recordings back: into the current dictation, or as a new review when it is closed. */
    private fun restore(transform: (List<DictationRecording>) -> List<DictationRecording>) {
        val current = dictation
        val recordings = transform(current?.recordings.orEmpty())
        val restored =
            if (current == null || current.unavailableReason != null) {
                ComposerDictationUiState(phase = ComposerDictationPhase.Review, recordings = recordings, languageLabel = languageLabel)
            } else {
                current.copy(recordings = recordings, selectedId = null)
            }
        publish(restored)
    }

    /** Review of [recordings], or closed when there are none. */
    private fun ComposerDictationUiState.toReview(recordings: List<DictationRecording>): ComposerDictationUiState? =
        if (recordings.isEmpty()) {
            null
        } else {
            ComposerDictationUiState(
                phase = ComposerDictationPhase.Review,
                recordings = recordings,
                languageLabel = languageLabel,
                // A review warning stays while the review is edited; a new take starts without one.
                warning = warning,
            )
        }

    private fun newNotice(
        kind: DictationNoticeKind,
        detail: UiText? = null,
        canUndo: Boolean = false,
    ): DictationNotice = DictationNotice(kind = kind, detail = detail, canUndo = canUndo, id = ++noticeSequence)

    private fun countText(count: Int): UiText = UiText.plural(R.plurals.dictation_recording_count, count)

    private fun log(message: String) {
        DiagnosticLog.info(logArea, message)
    }
}

/**
 * Whether a take's [finalText] still says what the card showed as [preview] when Send was tapped. Words added after
 * the preview are expected. A changed word is not: "can" to "cannot", "iOS" to "Android". Case and punctuation do
 * not count, and text written without spaces between words may simply go on.
 */
internal fun dictationPreviewIsKept(
    preview: String,
    finalText: String,
): Boolean {
    val shown = comparableDictationText(preview)
    val result = comparableDictationText(finalText)
    if (shown.isEmpty()) return true
    if (result.size < shown.size || result.subList(0, shown.size) != shown) return false
    if (result.size == shown.size) return true
    val next = result[shown.size]
    return next == ' '.code || !spacesWords(next) || !spacesWords(shown.last())
}

/** Lowercase letters and digits as code points, with one space between words. */
private fun comparableDictationText(text: String): List<Int> {
    val codePoints = mutableListOf<Int>()
    var gap = false
    text.lowercase().codePoints().forEach { codePoint ->
        val mark =
            when (Character.getType(codePoint).toByte()) {
                Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK, Character.ENCLOSING_MARK -> true
                else -> false
            }
        if (Character.isLetterOrDigit(codePoint) || mark) {
            if (gap && codePoints.isNotEmpty()) codePoints += ' '.code
            gap = false
            codePoints += codePoint
        } else if (Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint)) {
            gap = true
        }
    }
    return codePoints
}

/** False for Chinese, Japanese, Thai, Lao, Khmer and Burmese, which run words together. */
private fun spacesWords(codePoint: Int): Boolean =
    codePoint !in 0x0E00..0x0EFF &&
        codePoint !in 0x1000..0x109F &&
        codePoint !in 0x1780..0x17FF &&
        codePoint !in 0x2E80..0x9FFF &&
        codePoint !in 0xF900..0xFAFF &&
        codePoint !in 0x20000..0x3FFFF

/**
 * Inserts dictated [text] at [cursor], with a space before it unless the draft before the
 * cursor is empty or already ends in whitespace. Returns the new draft and cursor.
 */
internal fun spliceDictationText(
    draft: String,
    cursor: Int,
    text: String,
): Pair<String, Int> {
    val at = cursor.coerceIn(0, draft.length)
    val before = draft.substring(0, at)
    val insert = if (before.isEmpty() || before.last().isWhitespace()) text else " $text"
    return (before + insert + draft.substring(at)) to at + insert.length
}
