package dev.opencode.mobile.ui.componentgallery.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.ui.components.ComposerDictationPhase
import dev.opencode.mobile.ui.components.ComposerDictationUiState
import dev.opencode.mobile.ui.components.DictationRecording
import dev.opencode.mobile.ui.components.DictationTake
import dev.opencode.mobile.ui.components.OpenCodeChoiceBadge
import dev.opencode.mobile.ui.components.OpenCodeDictationCard
import dev.opencode.mobile.ui.components.OpenCodeDictationCardActions
import dev.opencode.mobile.ui.components.OpenCodeDictationNoticeRow
import dev.opencode.mobile.ui.components.OpenCodeDictationUnavailableReason
import dev.opencode.mobile.ui.components.OpenCodeFloatingChrome
import dev.opencode.mobile.ui.components.openCodeComposerEdgeColor
import dev.opencode.mobile.ui.sessionchat.dictation.ComposerDictationRegion
import dev.opencode.mobile.ui.sessionchat.dictation.ComposerDictationSession
import dev.opencode.mobile.ui.sessionchat.dictation.DictationSessionEffects
import dev.opencode.mobile.ui.sessionchat.dictation.rememberDictationElapsedSeconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin

internal enum class DictationCardGallerySample(
    val label: String,
) {
    Demo("Interactive"),
    RecordingQuiet("Recording, quiet"),
    RecordingLoud("Recording, loud"),
    RecordingLong("Recording, long"),
    RecordingNoText("Recording, no text yet"),
    DraftNoText("Draft, no text yet"),
    DraftRecording("Draft, recording"),
    DraftReview("Draft, review"),
    Rerecording("Re-recording"),
    Transcribing("Transcribing"),
    ReviewOne("Review, 1"),
    ReviewFour("Review, 4"),
    ReviewMany("Review, many"),
    Selected("Selected"),
    PermissionDenied("Permission denied"),
    ModelNotInstalled("Model not installed"),
    ModelDownloading("Downloading"),
    ModelDownloadStarting("Download starting"),
    ModelDownloadQueued("Download queued"),
    ModelDownloadFailed("Download failed"),
    RecognizerError("Recognizer error"),
}

private val GalleryLines =
    listOf(
        "Run the tests with a subagent.",
        "Push the branch when tests pass.",
        "Then open a pull request.",
        "Ask for a review before you merge.",
        "Include the exact rounding examples in the pull request.",
        "Run the same cases with negative numbers and check the currency symbols.",
        "Leave the locale settings alone.",
        "Add a short explanation of the integer conversion.",
    )

/** Taller than the card, so it shows the newest words and hides the first. */
private val GalleryLongText =
    listOf(
        "Start with the failing checkout test and find out why it fails.",
        "Run the unit tests for the composer with a subagent.",
        "If anything fails, fix it before you touch the gallery.",
        "Then check the largest text size and the dark theme.",
        "Keep the screenshots to the gallery only.",
        "Mention what you could not verify on a device.",
        "Open a pull request with a short summary.",
        "These are the newest words.",
    ).joinToString(" ")

private fun galleryRecordings(count: Int): List<DictationRecording> =
    (0 until count).map { DictationRecording(id = it + 1L, text = GalleryLines[it % GalleryLines.size], durationSeconds = 4.0 + it) }

@Composable
fun DictationCardGalleryScreen(modifier: Modifier = Modifier) {
    var sampleName by rememberSaveable { mutableStateOf(DictationCardGallerySample.Demo.name) }
    var level by rememberSaveable { mutableFloatStateOf(0.6f) }
    val sample = DictationCardGallerySample.entries.firstOrNull { it.name == sampleName } ?: DictationCardGallerySample.Demo

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DictationCardGallerySample.entries.forEach { value ->
                OpenCodeChoiceBadge(label = value.label, selected = sample == value, onClick = { sampleName = value.name })
            }
        }
        if (sample == DictationCardGallerySample.Demo) {
            Text(
                text = "Scripted speech: Done, Record more, select, Re-record, Clear, Discard and Undo all run the real dictation logic.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            DictationGalleryDemo()
        } else {
            if (sample == DictationCardGallerySample.RecordingLoud || sample == DictationCardGallerySample.ModelDownloading) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.3f, 0.6f, 1f).forEach { value ->
                        OpenCodeChoiceBadge(label = "${(value * 100).toInt()}%", selected = level == value, onClick = { level = value })
                    }
                }
            }
            val state = dictationCardGalleryState(sample, level)
            DictationGalleryChrome {
                OpenCodeDictationCard(state = state, elapsedSeconds = 12, actions = OpenCodeDictationCardActions())
            }
        }
    }
}

/** The card's state for one gallery sample; shared with the debug Component Capture registry. */
internal fun dictationCardGalleryState(
    sample: DictationCardGallerySample,
    level: Float,
): ComposerDictationUiState {
    val take = DictationTake(id = 99, committed = "Run the tests with a subagent.", volatile = " Push the branch", startedAtEpochMs = 0)

    fun unavailable(
        reason: OpenCodeDictationUnavailableReason,
        progress: Float? = null,
    ) = ComposerDictationUiState(
        phase = ComposerDictationPhase.Unavailable(reason),
        languageLabel = "English",
        errorMessage = UiText.verbatim("Dictation stopped"),
        downloadProgress = progress,
    )
    return when (sample) {
        DictationCardGallerySample.Demo, DictationCardGallerySample.RecordingQuiet ->
            ComposerDictationUiState(ComposerDictationPhase.Recording, take = take.copy(level = 0f))
        DictationCardGallerySample.RecordingLoud ->
            ComposerDictationUiState(ComposerDictationPhase.Recording, take = take.copy(level = level))
        DictationCardGallerySample.RecordingLong ->
            ComposerDictationUiState(ComposerDictationPhase.Recording, take = take.copy(committed = GalleryLongText, volatile = "", level = level))
        DictationCardGallerySample.RecordingNoText ->
            ComposerDictationUiState(ComposerDictationPhase.Recording, take = DictationTake(id = 99, level = 0.3f, startedAtEpochMs = 0))
        DictationCardGallerySample.DraftNoText ->
            ComposerDictationUiState(
                ComposerDictationPhase.Recording,
                take = DictationTake(id = 99, level = 0.3f, startedAtEpochMs = 0),
                draftBefore = "I had never",
            )
        DictationCardGallerySample.DraftRecording ->
            ComposerDictationUiState(
                ComposerDictationPhase.Recording,
                take =
                    DictationTake(
                        id = 99,
                        committed = "seen this crash before the last update.",
                        level = 0.3f,
                        startedAtEpochMs = 0,
                    ),
                draftBefore = "I had never",
            )
        DictationCardGallerySample.DraftReview ->
            // The cursor was inside the draft, so its end follows the recordings.
            ComposerDictationUiState(
                ComposerDictationPhase.Review,
                recordings = galleryRecordings(2),
                draftBefore = "Before you start:\n",
                draftAfter = " Thanks!",
            )
        DictationCardGallerySample.Rerecording ->
            ComposerDictationUiState(
                ComposerDictationPhase.Recording,
                recordings = galleryRecordings(3),
                take = DictationTake(id = 99, replacesId = 2, committed = "Push only after review.", level = 0.5f, startedAtEpochMs = 0),
            )
        DictationCardGallerySample.Transcribing ->
            ComposerDictationUiState(
                ComposerDictationPhase.Transcribing,
                recordings = galleryRecordings(1),
                take =
                    DictationTake(
                        id = 99,
                        committed = "Push the branch",
                        volatile = " when tests pass",
                        startedAtEpochMs = 0,
                        endedAtEpochMs = 12_000,
                        sendPreview = "Push the branch when tests pass",
                    ),
            )
        DictationCardGallerySample.ReviewOne -> ComposerDictationUiState(ComposerDictationPhase.Review, galleryRecordings(1))
        DictationCardGallerySample.ReviewFour -> ComposerDictationUiState(ComposerDictationPhase.Review, galleryRecordings(4))
        DictationCardGallerySample.ReviewMany -> ComposerDictationUiState(ComposerDictationPhase.Review, galleryRecordings(14))
        DictationCardGallerySample.Selected -> ComposerDictationUiState(ComposerDictationPhase.Review, galleryRecordings(4), selectedId = 2)
        DictationCardGallerySample.PermissionDenied -> unavailable(OpenCodeDictationUnavailableReason.PermissionDenied)
        DictationCardGallerySample.ModelNotInstalled -> unavailable(OpenCodeDictationUnavailableReason.ModelNotInstalled)
        DictationCardGallerySample.ModelDownloading -> unavailable(OpenCodeDictationUnavailableReason.ModelDownloading, level)
        DictationCardGallerySample.ModelDownloadStarting -> unavailable(OpenCodeDictationUnavailableReason.ModelDownloading)
        DictationCardGallerySample.ModelDownloadQueued -> unavailable(OpenCodeDictationUnavailableReason.ModelDownloadQueued)
        DictationCardGallerySample.ModelDownloadFailed -> unavailable(OpenCodeDictationUnavailableReason.ModelDownloadFailed)
        DictationCardGallerySample.RecognizerError -> unavailable(OpenCodeDictationUnavailableReason.RecognizerError)
    }.copy(sendEnabled = true)
}

/** The composer's floating surface, so the card is seen where it lives. */
@Composable
internal fun DictationGalleryChrome(content: @Composable () -> Unit) {
    OpenCodeFloatingChrome(
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, openCodeComposerEdgeColor()),
        opaque = true,
    ) {
        Column(Modifier.padding(12.dp)) { content() }
    }
}

/** The real dictation region driven by [GalleryDictationSession] instead of the microphone. */
@Composable
private fun DictationGalleryDemo() {
    val scope = rememberCoroutineScope()
    var inserted by remember { mutableStateOf("") }
    val region =
        remember {
            ComposerDictationRegion(
                nowMs = { System.currentTimeMillis() },
                logArea = DiagnosticLogArea.Chat,
                onChange = {},
                onCommit = { inserted = "Inserted: $it" },
                onSend = { inserted = "Sent in demo: $it" },
            )
        }
    val session = remember(scope) { GalleryDictationSession(scope) }
    DisposableEffect(region) { onDispose { region.dispose() } }
    val regionState by region.state.collectAsState()
    val dictation = regionState.dictation
    DictationSessionEffects(session = session, dictation = dictation, languageTag = null, sink = region)
    val elapsed = rememberDictationElapsedSeconds(dictation)
    val notice = regionState.notice
    LaunchedEffect(notice?.id) {
        if (notice == null) return@LaunchedEffect
        delay(4_000)
        region.dismissNotice()
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        notice?.let { OpenCodeDictationNoticeRow(notice = it, onUndo = region::undo) }
        DictationGalleryChrome {
            if (dictation == null) {
                OpenCodeChoiceBadge(label = "Dictate", selected = false, onClick = { region.startTake("English") })
            } else {
                OpenCodeDictationCard(
                    state = dictation.copy(sendEnabled = true),
                    elapsedSeconds = elapsed,
                    actions =
                        OpenCodeDictationCardActions(
                            onCancelRecording = region::cancelRecording,
                            onDone = region::done,
                            onSend = region::send,
                            onReviewInstead = region::reviewInstead,
                            onDiscard = region::discard,
                            onClearSelection = region::clearSelection,
                            onRecordMore = { region.startTake("English") },
                            onRerecord = { region.startTake("English") },
                            onInsert = region::insert,
                            onSelect = region::select,
                            onDelete = region::deleteSelected,
                            onClear = region::clear,
                            onCancel = region::cancel,
                        ),
                )
            }
        }
        if (inserted.isNotEmpty()) {
            Text(
                text = inserted,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * A fake recognizer for the gallery: each take speaks the next sample line word by word, with
 * a level that rises while it speaks, and turns it into text a moment after Done.
 */
private class GalleryDictationSession(
    private val scope: CoroutineScope,
) : ComposerDictationSession {
    private var job: Job? = null
    private var listener: ComposerDictationSession.Listener? = null
    private var heard = ""
    private var line = 0

    override fun start(
        listener: ComposerDictationSession.Listener,
        languageTag: String?,
    ) {
        stop()
        this.listener = listener
        heard = ""
        val words = GalleryLines[line++ % GalleryLines.size].split(" ")
        job =
            scope.launch {
                delay(500)
                var tick = 0
                for (word in words) {
                    repeat(4) {
                        listener.onLevel(0.35f + 0.6f * abs(sin(tick++ * 0.7f)))
                        delay(70)
                    }
                    heard = if (heard.isEmpty()) word else "$heard $word"
                    // Words land in a burst at the end, like a recognizer that waits for a pause.
                }
                listener.onLevel(0f)
                delay(600)
                listener.onPartial(heard, "")
            }
    }

    override fun finish() {
        val current = listener ?: return
        job?.cancel()
        job =
            scope.launch {
                delay(700)
                listener = null
                current.onFinished(heard)
            }
    }

    override fun stop() {
        job?.cancel()
        job = null
        listener = null
    }
}
