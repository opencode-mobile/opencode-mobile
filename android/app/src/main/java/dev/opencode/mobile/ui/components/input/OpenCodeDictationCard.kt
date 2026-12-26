package dev.opencode.mobile.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.theme.CodeTextStyle
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.text.resolve
import java.util.Locale
import kotlin.math.roundToInt

private const val DICTATION_SWAP_MS = 360
private val DictationLiveDotSize = 8.dp
private val DictationTranscriptMinHeight = 94.dp
private val DictationReviewHeaderHeight = 56.dp

/** One callback per thing the user can do on the card. */
data class OpenCodeDictationCardActions(
    val onCancelRecording: () -> Unit = {},
    val onDone: () -> Unit = {},
    val onSend: () -> Unit = {},
    val onReviewInstead: () -> Unit = {},
    val onDiscard: () -> Unit = {},
    val onClearSelection: () -> Unit = {},
    val onRecordMore: () -> Unit = {},
    val onRerecord: () -> Unit = {},
    val onInsert: () -> Unit = {},
    val onSelect: (recordingId: Long) -> Unit = {},
    val onDelete: () -> Unit = {},
    val onClear: () -> Unit = {},
    /** Closes an unavailable card. */
    val onCancel: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onDownload: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

/**
 * Print dictation: a dot field that swells as the user speaks, then a review of the
 * recordings to select, re-record, delete or insert. [elapsedSeconds] is the take's clock.
 * A host with a pinned bottom bar passes `showsActions = false` and places
 * [OpenCodeDictationActionRow] there itself.
 */
@Composable
fun OpenCodeDictationCard(
    state: ComposerDictationUiState,
    elapsedSeconds: Long,
    actions: OpenCodeDictationCardActions,
    modifier: Modifier = Modifier,
    showsActions: Boolean = true,
) {
    val animationsOn = rememberFloatingPillAnimationsOn()
    val resize = dictationResizeSpec(animationsOn)
    // The header and the content below it each animate their own height, so the card's height is
    // their sum on every frame and the action row never leaves its bottom edge. One animation
    // around the whole card trails the header's: the row rides up, then back down.
    Column(modifier = modifier.fillMaxWidth()) {
        state.tryOutLabel?.let { label ->
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = openCodeColor("text-weak"),
                modifier = Modifier.padding(bottom = 10.dp).testTag("dictationTryOutTag"),
            )
        }
        DictationHeader(state = state, elapsedSeconds = elapsedSeconds, actions = actions, animationsOn = animationsOn)
        Column(Modifier.fillMaxWidth().animateContentSize(resize)) {
            val reason = state.unavailableReason
            if (reason != null) {
                DictationUnavailableBody(
                    reason = reason,
                    errorMessage = state.errorMessage,
                    languageLabel = state.languageLabel,
                    downloadProgress = state.downloadProgress,
                )
            } else {
                Spacer(Modifier.height(14.dp))
                state.warning?.let {
                    Text(
                        text =
                            stringResource(
                                if (it == DictationReviewWarning.Changed) R.string.dictation_changed else R.string.dictation_incomplete,
                            ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = openCodeColor("text-strong"),
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                DictationBody(state = state, onSelect = actions.onSelect)
            }
        }
        if (showsActions) {
            // Its own height changes only when the "will send" text wraps past the buttons.
            OpenCodeDictationActionRow(
                state = state,
                actions = actions,
                modifier = Modifier.padding(top = 16.dp).animateContentSize(resize),
            )
        }
    }
}

private fun dictationResizeSpec(animationsOn: Boolean): FiniteAnimationSpec<IntSize> =
    if (animationsOn) tween(DICTATION_SWAP_MS, easing = FastOutSlowInEasing) else snap()

/** What sits above the transcript. An unavailable card has no header. */
private enum class DictationHeaderKind { None, Recording, Review }

/** Recording ↔ review header: the status line and dot field collapse into the mark. */
@Composable
private fun DictationHeader(
    state: ComposerDictationUiState,
    elapsedSeconds: Long,
    actions: OpenCodeDictationCardActions,
    animationsOn: Boolean,
) {
    val kind =
        when (state.phase) {
            is ComposerDictationPhase.Unavailable -> DictationHeaderKind.None
            ComposerDictationPhase.Review -> DictationHeaderKind.Review
            ComposerDictationPhase.Recording, ComposerDictationPhase.Transcribing -> DictationHeaderKind.Recording
        }
    AnimatedContent(
        targetState = kind,
        transitionSpec = {
            val enter = fadeIn(tween(if (animationsOn) DICTATION_SWAP_MS - 90 else 160, delayMillis = if (animationsOn) 90 else 0))
            val exit = fadeOut(tween(if (animationsOn) 90 else 160))
            (enter togetherWith exit).using(SizeTransform(clip = true) { _, _ -> dictationResizeSpec(animationsOn) })
        },
        label = "dictation-header",
    ) { shown ->
        // A header on its way out keeps what it showed. With the new state it would read
        // "Recording 00:00" as it fades, and announce that.
        val held = remember { DictationHeaderContent(state, elapsedSeconds) }
        if (shown == kind) {
            held.state = state
            held.elapsedSeconds = elapsedSeconds
        }
        when (shown) {
            DictationHeaderKind.None -> Spacer(Modifier.fillMaxWidth())
            DictationHeaderKind.Review ->
                Column {
                    DictationHint(selected = held.state.selectedId != null)
                    DictationReviewHeader(state = held.state, onClear = actions.onClear, onDelete = actions.onDelete)
                }
            DictationHeaderKind.Recording ->
                DictationRecordingHeader(state = held.state, elapsedSeconds = held.elapsedSeconds, animationsOn = animationsOn)
        }
    }
}

/** What one header last showed while it was the current one. */
private class DictationHeaderContent(
    var state: ComposerDictationUiState,
    var elapsedSeconds: Long,
)

@Composable
private fun DictationRecordingHeader(
    state: ComposerDictationUiState,
    elapsedSeconds: Long,
    animationsOn: Boolean,
) {
    val ink = openCodeColor("text-strong")
    val quiet = openCodeColor("text-base")
    val transcribing = state.phase == ComposerDictationPhase.Transcribing
    val replacesId = state.take?.replacesId
    val replacing = state.recordings.indexOfFirst { it.id == replacesId }.takeIf { replacesId != null && it >= 0 }
    val label =
        when {
            transcribing -> stringResource(R.string.dictation_status_transcribing)
            replacing != null -> stringResource(R.string.dictation_status_rerecording, replacing + 1)
            else -> stringResource(R.string.dictation_status_recording)
        }
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 26.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OpenCodePulsingDot(color = ink, size = DictationLiveDotSize, animated = animationsOn && !transcribing)
            Text(
                text = label.uppercase(LocalConfiguration.current.locales[0]),
                style = dictationStatusStyle(),
                color = quiet,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                // The phase is announced when it changes; the clock is not read every second.
                modifier =
                    Modifier.weight(1f).semantics {
                        contentDescription = label
                        liveRegion = LiveRegionMode.Polite
                    },
            )
            Text(
                text = formatDictationClock(elapsedSeconds),
                style = dictationClockStyle(),
                color = quiet,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(openCodeColor("text-weak")))
        Spacer(Modifier.height(8.dp))
        DictationDotField(level = state.take?.level ?: 0f, transcribing = transcribing, color = ink)
    }
}

@Composable
private fun DictationReviewHeader(
    state: ComposerDictationUiState,
    onClear: () -> Unit,
    onDelete: () -> Unit,
) {
    val ink = openCodeColor("text-strong")
    val muted = openCodeColor("text-base")
    val count = state.recordings.size
    val selectedIndex = state.recordings.indexOfFirst { it.id == state.selectedId }.takeIf { it >= 0 }
    val label =
        if (selectedIndex != null) {
            stringResource(R.string.dictation_selected_position, selectedIndex + 1, count)
        } else {
            pluralStringResource(R.plurals.dictation_recording_count, count, count)
        }
    val totalSeconds = state.recordings.sumOf { it.durationSeconds }.toLong()
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = DictationReviewHeaderHeight),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            DictationReviewMark(color = ink.copy(alpha = 0.86f))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (selectedIndex != null) {
                OpenCodeButton(
                    variant = OpenCodeButtonVariant.IconCircle(OpenCodeIcons.Delete, stringResource(R.string.dictation_delete_recording)),
                    contrast = OpenCodeButtonContrast.Text,
                    onClick = onDelete,
                )
            } else {
                OpenCodeButton(
                    variant = OpenCodeButtonVariant.CompactText(stringResource(R.string.dictation_clear)),
                    contrast = OpenCodeButtonContrast.Text,
                    onClick = onClear,
                )
            }
            Text(
                text = formatDictationClock(totalSeconds),
                style = dictationClockStyle(),
                color = muted,
                maxLines = 1,
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(openCodeColor("text-weak")))
    }
}

@Composable
private fun DictationBody(
    state: ComposerDictationUiState,
    onSelect: (Long) -> Unit,
) {
    val take = state.take
    Column(Modifier.fillMaxWidth().heightIn(min = DictationTranscriptMinHeight)) {
        if (state.phase == ComposerDictationPhase.Review || take == null) {
            DictationReviewTranscript(
                recordings = state.recordings,
                selectedId = state.selectedId,
                onSelect = onSelect,
                draftBefore = state.draftBefore,
                draftAfter = state.draftAfter,
            )
        } else {
            val transcribing = state.phase == ComposerDictationPhase.Transcribing
            DictationRecordingTranscript(
                recordings = state.recordings,
                take = take,
                transcribing = transcribing,
                draftBefore = state.draftBefore,
                draftAfter = state.draftAfter,
            )
            if (!take.hasText) {
                // Hidden but kept while transcribing, so the card does not jump.
                Text(
                    text = stringResource(R.string.dictation_pause_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = openCodeColor("text-weak").copy(alpha = if (transcribing) 0f else 1f),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

/**
 * One row, always: round buttons on the leading side and the pill filling the rest. Recording:
 * Cancel and Done (Review beside Send). Review: Discard (or Clear selection), Record more (or
 * Re-record) and Insert.
 */
@Composable
fun OpenCodeDictationActionRow(
    state: ComposerDictationUiState,
    actions: OpenCodeDictationCardActions,
    modifier: Modifier = Modifier,
) {
    val reason = state.unavailableReason
    val review = state.phase == ComposerDictationPhase.Review
    val transcribing = state.phase == ComposerDictationPhase.Transcribing
    val selected = review && state.selectedId != null
    val showSend = state.sendEnabled != null && reason == null && !transcribing
    Row(
        modifier = modifier.fillMaxWidth().testTag("dictationActionRow"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (state.take?.sendPreview != null) {
            Text(
                text = stringResource(R.string.dictation_will_send),
                style = MaterialTheme.typography.bodyMedium,
                color = openCodeColor("text-base"),
                modifier = Modifier.weight(1f),
            )
            OpenCodeButton(
                variant = OpenCodeButtonVariant.PillText(stringResource(R.string.dictation_review_instead)),
                size = OpenCodeButtonSize.Large,
                contrast = OpenCodeButtonContrast.Low,
                onClick = actions.onReviewInstead,
                modifier = Modifier.weight(1f),
            )
            return@Row
        }
        val (leadingIcon, leadingLabel, leadingAction) =
            when {
                reason != null -> Triple(OpenCodeIcons.Close, R.string.dictation_cancel_description, actions.onCancel)
                selected -> Triple(OpenCodeIcons.ArrowBack, R.string.dictation_clear_selection, actions.onClearSelection)
                review -> Triple(OpenCodeIcons.Close, R.string.dictation_discard, actions.onDiscard)
                else -> Triple(OpenCodeIcons.Close, R.string.dictation_cancel_recording, actions.onCancelRecording)
            }
        DictationRoundButton(leadingIcon, leadingLabel, enabled = !transcribing, onClick = leadingAction)
        AnimatedVisibility(
            visible = review,
            enter = expandHorizontally(expandFrom = Alignment.Start) + fadeIn(),
            exit = shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut(),
        ) {
            DictationRoundButton(
                icon = OpenCodeIcons.Mic,
                label = if (selected) R.string.dictation_rerecord else R.string.dictation_record_more,
                onClick = if (selected) actions.onRerecord else actions.onRecordMore,
            )
        }
        val pill =
            when {
                reason != null -> {
                    val recovery = recoveryAction(reason)
                    DictationPill(recovery.title, recovery != DictationRecovery.Downloading) {
                        when (recovery) {
                            DictationRecovery.OpenSettings -> actions.onOpenSettings()
                            DictationRecovery.Download, DictationRecovery.DownloadAgain -> actions.onDownload()
                            DictationRecovery.Retry, DictationRecovery.CheckAgain -> actions.onRetry()
                            DictationRecovery.Downloading -> Unit
                        }
                    }
                }
                review ->
                    DictationPill(
                        when {
                            state.tryOutLabel != null -> R.string.speech_models_back_to_models
                            selected && state.recordings.size > 1 -> R.string.dictation_insert_all
                            else -> R.string.dictation_insert
                        },
                        enabled = true,
                        onClick = actions.onInsert,
                    )
                else ->
                    DictationPill(
                        // Beside Send, the button says where it leads instead.
                        if (state.sendEnabled == null) R.string.dictation_done else R.string.dictation_review,
                        enabled = !transcribing,
                        onClick = actions.onDone,
                    )
            }
        OpenCodeButton(
            variant = OpenCodeButtonVariant.PillText(stringResource(pill.title)),
            size = OpenCodeButtonSize.Large,
            contrast = if (showSend) OpenCodeButtonContrast.Low else OpenCodeButtonContrast.High,
            enabled = pill.enabled,
            onClick = pill.onClick,
            modifier = Modifier.weight(1f),
        )
        if (showSend) {
            val label = if (state.sendAll) R.string.dictation_send_all else R.string.component_composer_send
            OpenCodeButton(
                variant = OpenCodeButtonVariant.PillText(stringResource(label)),
                size = OpenCodeButtonSize.Large,
                enabled = state.sendEnabled == true && (!review || state.recordings.isNotEmpty()),
                onClick = actions.onSend,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private data class DictationPill(
    @param:StringRes val title: Int,
    val enabled: Boolean,
    val onClick: () -> Unit,
)

@Composable
private fun DictationRoundButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    @StringRes label: Int,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    OpenCodeButton(
        variant = OpenCodeButtonVariant.IconCircle(icon, stringResource(label)),
        contrast = OpenCodeButtonContrast.Low,
        size = OpenCodeButtonSize.Large,
        enabled = enabled,
        onClick = onClick,
    )
}

/** The review's first row: how to select, or what Re-record does once something is selected. */
@Composable
private fun DictationHint(selected: Boolean) {
    val muted = openCodeColor("text-base")
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 3.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(OpenCodeIcons.Edit, contentDescription = null, tint = muted, modifier = Modifier.size(15.dp))
        Text(
            text = stringResource(if (selected) R.string.dictation_hint_rerecord else R.string.dictation_hint_select),
            style = MaterialTheme.typography.bodySmall,
            color = muted,
        )
    }
}

/** A dictation notice as an inline row with Undo, for hosts without a snackbar. Announced when it appears. */
@Composable
fun OpenCodeDictationNoticeRow(
    notice: DictationNotice,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = dictationNoticeTitle(notice.kind).resolve()
    val detail = notice.detail?.resolve()
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = false) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.labelLarge, color = openCodeColor("text-strong"))
            if (!detail.isNullOrBlank()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = openCodeColor("text-base"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (notice.canUndo) {
            OpenCodeButton(
                variant = OpenCodeButtonVariant.CompactText(stringResource(R.string.dictation_undo)),
                contrast = OpenCodeButtonContrast.Low,
                onClick = onUndo,
            )
        }
    }
}

/** The notice's headline. */
fun dictationNoticeTitle(kind: DictationNoticeKind): UiText =
    UiText.resource(
        when (kind) {
            DictationNoticeKind.Cleared -> R.string.dictation_cleared
            DictationNoticeKind.Deleted -> R.string.dictation_recording_deleted
            DictationNoticeKind.Discarded -> R.string.dictation_discarded
            DictationNoticeKind.OriginalKept -> R.string.dictation_original_kept
            DictationNoticeKind.NoSpeech -> R.string.dictation_no_speech
        },
    )

/** Minutes and seconds, "01:05". */
internal fun formatDictationClock(seconds: Long): String {
    val total = seconds.coerceAtLeast(0L)
    return String.format(Locale.ROOT, "%02d:%02d", total / 60, total % 60)
}

@Composable
private fun dictationStatusStyle(): TextStyle = CodeTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.5.sp)

@Composable
private fun dictationClockStyle(): TextStyle =
    CodeTextStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.5).sp, fontFeatureSettings = "tnum")

@Composable
private fun DictationUnavailableBody(
    reason: OpenCodeDictationUnavailableReason,
    errorMessage: UiText?,
    languageLabel: String,
    downloadProgress: Float?,
) {
    val copy = unavailableCopy(reason, errorMessage, languageLabel).resolved()
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = copy.title,
            style = MaterialTheme.typography.bodyLarge,
            color = openCodeColor("text-strong"),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (reason == OpenCodeDictationUnavailableReason.ModelDownloading) {
            DictationDownloadProgress(progress = downloadProgress)
        }
        copy.detail?.let { detail ->
            Text(
                text = detail,
                style = MaterialTheme.typography.bodyMedium,
                color = openCodeColor("text-weak"),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun DictationDownloadProgress(progress: Float?) {
    val track = openCodeColor("border-weak-base")
    val indicator = openCodeColor("text-strong")
    val label = progress?.let { "${(it.coerceIn(0f, 1f) * 100).roundToInt()}%" } ?: stringResource(R.string.dictation_starting)
    val downloading = stringResource(R.string.dictation_downloading_model)
    val downloadingProgress = stringResource(R.string.dictation_downloading_model_progress, label)
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (progress == null) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = downloading },
                color = indicator,
                trackColor = track,
            )
        } else {
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = downloadingProgress },
                color = indicator,
                trackColor = track,
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = openCodeColor("text-weak"),
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

internal data class DictationUnavailableCopy(
    val title: UiText,
    val detail: UiText?,
)

/** [DictationUnavailableCopy] resolved for display. */
internal data class DictationUnavailableText(
    val title: String,
    val detail: String?,
)

@Composable
private fun DictationUnavailableCopy.resolved(): DictationUnavailableText = DictationUnavailableText(title.resolve(), detail?.resolve())

/** The system that owns the speech model; a name, so never translated. */
private const val SPEECH_SYSTEM_NAME = "Android"

/** Model copy names Android, so a slow or deferred system download is not read as an app fault. */
internal fun unavailableCopy(
    reason: OpenCodeDictationUnavailableReason?,
    errorMessage: UiText?,
    languageLabel: String,
): DictationUnavailableCopy {
    val model =
        if (languageLabel.isBlank()) {
            UiText.resource(R.string.dictation_speech_model)
        } else {
            UiText.resource(R.string.dictation_language_speech_model, languageLabel)
        }
    val system = SPEECH_SYSTEM_NAME
    return when (reason) {
        OpenCodeDictationUnavailableReason.PermissionDenied ->
            DictationUnavailableCopy(UiText.resource(R.string.dictation_microphone_off), null)
        OpenCodeDictationUnavailableReason.ModelNotInstalled ->
            DictationUnavailableCopy(
                title = UiText.resource(R.string.dictation_model_not_installed_title, system, model),
                detail = UiText.resource(R.string.dictation_model_not_installed_detail, system),
            )
        OpenCodeDictationUnavailableReason.ModelDownloading ->
            DictationUnavailableCopy(
                title = UiText.resource(R.string.dictation_model_downloading_title, system, model),
                detail = UiText.resource(R.string.dictation_model_downloading_detail),
            )
        OpenCodeDictationUnavailableReason.ModelDownloadQueued ->
            DictationUnavailableCopy(
                title = UiText.resource(R.string.dictation_model_queued_title, system, model),
                detail = UiText.resource(R.string.dictation_model_queued_detail, system),
            )
        OpenCodeDictationUnavailableReason.ModelDownloadFailed ->
            DictationUnavailableCopy(
                title = UiText.resource(R.string.dictation_model_download_failed_title, system, model),
                detail = UiText.resource(R.string.dictation_model_download_failed_detail),
            )
        OpenCodeDictationUnavailableReason.RecognizerError, null ->
            DictationUnavailableCopy(
                errorMessage?.takeUnless { it is UiText.Verbatim && it.value.isBlank() } ?: UiText.resource(R.string.dictation_stopped),
                null,
            )
    }
}

private enum class DictationRecovery(
    @param:StringRes val title: Int,
) {
    OpenSettings(R.string.dictation_action_open_settings),
    Download(R.string.dictation_action_download),
    Downloading(R.string.dictation_action_downloading),
    CheckAgain(R.string.dictation_action_check_again),
    DownloadAgain(R.string.dictation_action_try_again),
    Retry(R.string.common_retry),
}

private fun recoveryAction(reason: OpenCodeDictationUnavailableReason): DictationRecovery =
    when (reason) {
        OpenCodeDictationUnavailableReason.PermissionDenied -> DictationRecovery.OpenSettings
        OpenCodeDictationUnavailableReason.ModelNotInstalled -> DictationRecovery.Download
        OpenCodeDictationUnavailableReason.ModelDownloading -> DictationRecovery.Downloading
        OpenCodeDictationUnavailableReason.ModelDownloadQueued -> DictationRecovery.CheckAgain
        OpenCodeDictationUnavailableReason.ModelDownloadFailed -> DictationRecovery.DownloadAgain
        OpenCodeDictationUnavailableReason.RecognizerError -> DictationRecovery.Retry
    }
