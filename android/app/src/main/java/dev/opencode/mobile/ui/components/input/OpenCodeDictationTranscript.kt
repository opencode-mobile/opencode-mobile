package dev.opencode.mobile.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.opencode.mobile.R
import dev.opencode.mobile.theme.openCodeColor
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val DictationRecordingTranscriptMaxHeight = 215.dp
private val DictationReviewTranscriptMaxHeight = 286.dp

private val DictationFadeHeight = 18.dp

/** Fades the top or bottom edge only while there is more text past it. A mask, not a colour. */
private fun Modifier.dictationFadingEdges(scrollState: ScrollState): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val fade = DictationFadeHeight.toPx().coerceAtMost(size.height / 2)
            if (scrollState.value > 0) {
                drawRect(
                    brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = 0f, endY = fade),
                    size = Size(size.width, fade),
                    blendMode = BlendMode.DstIn,
                )
            }
            if (scrollState.value < scrollState.maxValue) {
                drawRect(
                    brush = Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = size.height - fade, endY = size.height),
                    topLeft = Offset(0f, size.height - fade),
                    size = Size(size.width, fade),
                    blendMode = BlendMode.DstIn,
                )
            }
        }

/** The card's large transcript type: the app's title type, heavier and tighter. */
@Composable
internal fun dictationTranscriptStyle(): TextStyle =
    MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp)

/** Where each recording sits in the joined transcript. */
internal data class DictationSpan(
    val recordingId: Long,
    val start: Int,
    val end: Int,
)

/** Recordings joined with single spaces, and each one's character range. */
internal fun dictationSpans(recordings: List<DictationRecording>): List<DictationSpan> {
    var cursor = 0
    return recordings.map { recording ->
        val span = DictationSpan(recording.id, cursor, cursor + recording.text.length)
        cursor = span.end + 1
        span
    }
}

/**
 * Whether the transcript keeps the newest words in view while recording. It does until the user
 * scrolls away from them, and again once they scroll back. iOS's `OpenCodeDictationFollow` is the
 * same rule. All values are pixels.
 */
internal class DictationFollow(
    private val slop: Float,
) {
    data class Layout(
        val maxOffset: Int,
        val viewportHeight: Int,
        /** The bottom of the take being recorded. */
        val liveEnd: Float,
    ) {
        /** The offset that puts the newest words at the bottom. */
        val target: Int get() = (liveEnd - viewportHeight).roundToInt().coerceIn(0, maxOffset.coerceAtLeast(0))
    }

    var isFollowing = true
        private set
    private var layout: Layout? = null
    private var distance = 0

    /**
     * Takes the current position and says whether to scroll to [Layout.target]. Only the user
     * moves away from it while the text stays the same; growing text is never a scroll.
     */
    fun update(
        offset: Int,
        newLayout: Layout,
    ): Boolean {
        val newDistance = abs(offset - newLayout.target)
        val layoutChanged = newLayout != layout
        if (!layoutChanged) {
            if (newDistance <= slop) {
                isFollowing = true
            } else if (newDistance > distance) {
                isFollowing = false
            }
        }
        layout = newLayout
        distance = newDistance
        return isFollowing && layoutChanged && newDistance > 0
    }
}

private val DictationFollowSlop = 8.dp

/**
 * Recording: earlier recordings dimmed, the live take in place (a re-record replaces its
 * recording) followed by "Listening…". Follows the newest words unless the user scrolls back.
 */
@Composable
internal fun DictationRecordingTranscript(
    recordings: List<DictationRecording>,
    take: DictationTake,
    transcribing: Boolean,
    modifier: Modifier = Modifier,
) {
    val strong = openCodeColor("text-strong")
    val weak = openCodeColor("text-weak")
    val listening = stringResource(R.string.dictation_listening_placeholder)
    var liveEndIndex = 0
    val text =
        buildAnnotatedString {
            val replaced = recordings.any { it.id == take.replacesId }
            val items = if (replaced) recordings.map { if (it.id == take.replacesId) null else it } else recordings + null
            items.forEachIndexed { index, recording ->
                if (index > 0) append(" ")
                if (recording != null) {
                    withStyle(SpanStyle(color = weak)) { append(recording.text) }
                } else {
                    withStyle(SpanStyle(color = strong)) { append(take.committed.trim()) }
                    withStyle(SpanStyle(color = openCodeColor("text-base"))) { append(take.volatile.trimEnd()) }
                    if (!transcribing) {
                        if (take.hasText) append(" ")
                        withStyle(SpanStyle(color = weak, fontWeight = FontWeight.Normal)) { append(listening) }
                    }
                    liveEndIndex = length
                }
            }
        }
    val scrollState = rememberScrollState()
    var liveEnd by remember { mutableStateOf<Float?>(null) }
    val slop = with(LocalDensity.current) { DictationFollowSlop.toPx() }
    LaunchedEffect(scrollState, take.id, slop) {
        val follow = DictationFollow(slop)
        snapshotFlow {
            liveEnd?.let { scrollState.value to DictationFollow.Layout(scrollState.maxValue, scrollState.viewportSize, it) }
        }.collect { position ->
            val (offset, layout) = position ?: return@collect
            // In its own job: a touch cancels the animation, and that must not end the collection.
            if (follow.update(offset, layout)) launch { scrollState.animateScrollTo(layout.target) }
        }
    }
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(max = DictationRecordingTranscriptMaxHeight)
            .dictationFadingEdges(scrollState)
            .verticalScroll(scrollState),
    ) {
        Text(
            text = text,
            style = dictationTranscriptStyle(),
            onTextLayout = { result ->
                val end = liveEndIndex.coerceAtMost(result.layoutInput.text.length)
                liveEnd = result.getLineBottom(result.getLineForOffset(end))
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * Review: recordings flow as inline text. Tapping one selects it; the others dim while one is
 * selected. Each recording is its own accessibility button, "2 of 4: …", with its selected
 * state. Keeps the selected or newly added recording in view.
 */
@Composable
internal fun DictationReviewTranscript(
    recordings: List<DictationRecording>,
    selectedId: Long?,
    onSelect: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strong = openCodeColor("text-strong")
    val weak = openCodeColor("text-weak")
    val highlight = strong.copy(alpha = 0.09f)
    val selectedText = MaterialTheme.colorScheme.surface
    val spans = remember(recordings) { dictationSpans(recordings) }
    val text =
        remember(recordings, selectedId, strong, weak, highlight, selectedText) {
            buildAnnotatedString {
                recordings.forEachIndexed { index, recording ->
                    if (index > 0) append(" ")
                    val style =
                        when {
                            selectedId == null -> SpanStyle(color = strong, background = highlight)
                            recording.id == selectedId -> SpanStyle(color = selectedText, background = strong)
                            else -> SpanStyle(color = weak)
                        }
                    withStyle(style) { append(recording.text) }
                }
            }
        }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val currentSpans by rememberUpdatedState(spans)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val scrollState = rememberScrollState()

    // Bring the selected recording, or one that just arrived, into view.
    // The newest recording counts as arrived when the review first shows, so it starts in view.
    var knownIds by remember { mutableStateOf(recordings.dropLast(1).map { it.id }.toSet()) }
    val arrived = recordings.lastOrNull { it.id !in knownIds }?.id
    val followId = selectedId ?: arrived
    LaunchedEffect(followId, layout) {
        val result = layout ?: return@LaunchedEffect
        knownIds = recordings.map { it.id }.toSet()
        val span = spans.firstOrNull { it.recordingId == followId } ?: return@LaunchedEffect
        val bounds = spanBounds(result, span)
        val viewport = scrollState.viewportSize
        if (viewport <= 0) return@LaunchedEffect
        val top = bounds.top.roundToInt()
        val bottom = bounds.bottom.roundToInt()
        when {
            top < scrollState.value || bottom - top > viewport -> scrollState.animateScrollTo(top)
            bottom > scrollState.value + viewport -> scrollState.animateScrollTo(bottom - viewport)
        }
    }

    val counts = recordings.size
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(max = DictationReviewTranscriptMaxHeight)
            .dictationFadingEdges(scrollState)
            .verticalScroll(scrollState),
    ) {
        Text(
            text = text,
            style = dictationTranscriptStyle(),
            onTextLayout = { layout = it },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clearAndSetSemantics {}
                    .pointerInput(Unit) {
                        detectTapGestures { position ->
                            val result = layout ?: return@detectTapGestures
                            val offset = result.getOffsetForPosition(position)
                            currentSpans.firstOrNull { offset >= it.start && offset <= it.end }?.let { currentOnSelect(it.recordingId) }
                        }
                    },
        )
        val result = layout
        if (result != null) {
            recordings.forEachIndexed { index, recording ->
                val span = spans.getOrNull(index) ?: return@forEachIndexed
                DictationSpanAccessibilityNode(
                    bounds = spanFirstLineBounds(result, span),
                    label = stringResource(R.string.dictation_recording_position_description, index + 1, counts, recording.text),
                    selected = recording.id == selectedId,
                    onClick = { onSelect(recording.id) },
                )
            }
        }
    }
}

/** An invisible node over one recording's text, so a screen reader can treat it as a button. */
@Composable
private fun DictationSpanAccessibilityNode(
    bounds: Rect,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val density = LocalDensity.current
    Box(
        Modifier
            .offset { IntOffset(bounds.left.roundToInt(), bounds.top.roundToInt()) }
            .size(with(density) { bounds.width.toDp() }, with(density) { bounds.height.toDp() })
            .semantics {
                role = Role.Button
                contentDescription = label
                this.selected = selected
                onClick {
                    onClick()
                    true
                }
            },
    )
}

private fun spanBounds(
    layout: TextLayoutResult,
    span: DictationSpan,
): Rect {
    val end = span.end.coerceAtMost(layout.layoutInput.text.length)
    val start = span.start.coerceAtMost(end)
    if (start == end) return layout.getCursorRect(start)
    return layout.getPathForRange(start, end).getBounds()
}

/**
 * The part of [span] on its first line. A recording that wraps has a full-width bounding box
 * that would cover its neighbours, and Compose reports only the uncovered part of a covered
 * node, so the earlier recording could not be focused. First-line parts never overlap.
 */
private fun spanFirstLineBounds(
    layout: TextLayoutResult,
    span: DictationSpan,
): Rect {
    val length = layout.layoutInput.text.length
    val start = span.start.coerceAtMost(length)
    val lineEnd = layout.getLineEnd(layout.getLineForOffset(start), visibleEnd = true)
    return spanBounds(layout, span.copy(end = span.end.coerceAtMost(lineEnd)))
}
