package dev.opencode.mobile.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import kotlinx.coroutines.delay
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

/** Travel at which the swipe arms; releasing beyond it removes the row. Matches iOS. */
private val SwipeToRemoveThreshold = 96.dp

/** Travel over which the action label fades in. Matches iOS. */
private val SwipeToRemoveLabelFade = 48.dp

/**
 * Most a blocked row moves: wide enough for the lock and a short status, well short of
 * [SwipeToRemoveThreshold], so it never looks about to arm. Matches iOS.
 */
private val SwipeBlockedTravel = 80.dp

/** Share of [SwipeBlockedTravel] at which a blocked swipe ticks once. Matches iOS. */
private const val SWIPE_BLOCKED_TICK = 0.9f

/**
 * Least room a short action keeps between [SwipeToRemoveThreshold] and the point where the swipe
 * switches to removing, on a narrow row. Matches iOS.
 */
private val SwipeShortActionMinSpan = 48.dp

/** Share of the row's width past which a swipe with a short action switches to removing. Matches iOS. */
private const val SWIPE_FULL_SHARE = 0.5f

/**
 * A second, shorter action on a swipe-to-remove row, such as Mark as read on an unread Recent row.
 * A short swipe past the threshold shows and arms it; carrying on past half the row switches the
 * reveal to the remove action instead.
 */
data class OpenCodeSwipeShortAction(
    val label: String,
    val icon: ImageVector,
    val onAction: () -> Unit,
)

/**
 * A row that a swipe toward the start removes from a list it does not delete from, such as Hide
 * from Recents (#1217). Only end-to-start swipes act; the revealed background names the action in
 * [label] over a neutral fill. Past [SwipeToRemoveThreshold] the swipe arms: the icon grows and a
 * haptic marks it; releasing there (or flinging) slides the row out. Screen readers get the
 * same action as a custom action. [onRemove] runs once per swipe; the row settles back so a list
 * that keeps it (or brings it back with Undo) shows it in place.
 *
 * With a [shortAction] the swipe has two stages. Past the threshold it shows and arms the short
 * action; past half the row's width it shows and arms the remove action instead. Releasing runs
 * only the action on display, and only once armed: pulling back under the threshold cancels, and a
 * fling never picks an action the reveal did not show. The short action springs the row back in
 * place. Screen readers get both actions.
 *
 * A non-null [blockedReason] says why this row cannot be removed now (an active session stays in
 * Recents). The row then gives under the drag with growing resistance, up to
 * [SwipeBlockedTravel], over a neutral fill with a lock and the reason; it never arms, never calls
 * [onRemove], offers no accessibility action, and springs back on release.
 */
@Composable
fun OpenCodeSwipeToRemove(
    label: String,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    blockedReason: String? = null,
    shortAction: OpenCodeSwipeShortAction? = null,
    content: @Composable () -> Unit,
) {
    when {
        !enabled -> Box(modifier = modifier) { content() }
        blockedReason != null -> BlockedSwipe(reason = blockedReason, modifier = modifier, content = content)
        else ->
            RemovableSwipe(
                label = label,
                onRemove = onRemove,
                shortAction = shortAction,
                modifier = modifier,
                content = content,
            )
    }
}

/** What a removable swipe shows and would run on release. Matches iOS. */
internal enum class SwipeStage {
    /** Short of the threshold: releasing cancels. */
    Idle,

    /** The short action is armed. */
    Short,

    /** The remove action is armed. */
    Remove,
}

/**
 * The stage of a removable swipe at [offset] (negative toward the start). Without a short action
 * ([fullAt] null) it arms the remove action at [threshold]; with one, [fullAt] is where removing
 * takes over. Matches iOS.
 */
internal fun swipeStage(
    offset: Float,
    threshold: Float,
    fullAt: Float?,
): SwipeStage =
    when {
        !isSwipeToRemoveArmed(offset, threshold) -> SwipeStage.Idle
        fullAt == null || -offset >= fullAt -> SwipeStage.Remove
        else -> SwipeStage.Short
    }

/**
 * Where a swipe with a short action switches to removing: half the row's [rowWidth], and at least
 * [minSpan] past [threshold] so the short action keeps room on a narrow row. Matches iOS.
 */
internal fun swipeFullAt(
    rowWidth: Float,
    threshold: Float,
    minSpan: Float,
): Float = maxOf(rowWidth * SWIPE_FULL_SHARE, threshold + minSpan)

@Composable
private fun RemovableSwipe(
    label: String,
    onRemove: () -> Unit,
    shortAction: OpenCodeSwipeShortAction?,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val currentOnRemove by rememberUpdatedState(onRemove)
    val currentShortAction by rememberUpdatedState(shortAction)
    val density = LocalDensity.current
    val thresholdPx = with(density) { SwipeToRemoveThreshold.toPx() }
    val labelFadePx = with(density) { SwipeToRemoveLabelFade.toPx() }
    val minSpanPx = with(density) { SwipeShortActionMinSpan.toPx() }
    val haptic = LocalHapticFeedback.current
    // Row offset in pixels; negative while it slides toward the start.
    var offset by remember { mutableFloatStateOf(0f) }
    var rowWidth by remember { mutableIntStateOf(0) }
    // Spring-back and slide-out; a new drag stops it and takes the row from where it is.
    val motion = remember { Animatable(0f) }
    val fullAt = if (shortAction != null) swipeFullAt(rowWidth.toFloat(), thresholdPx, minSpanPx) else null
    val stage = swipeStage(offset, thresholdPx, fullAt)
    val armed = stage != SwipeStage.Idle
    val dragState =
        rememberDraggableState { delta ->
            val floor = -(rowWidth.toFloat().takeIf { it > 0f } ?: Float.MAX_VALUE)
            val next = (offset + delta).coerceIn(floor, 0f)
            val nextStage = swipeStage(next, thresholdPx, fullAt)
            if (nextStage != swipeStage(offset, thresholdPx, fullAt)) {
                haptic.performHapticFeedback(
                    if (next < offset) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove,
                )
            }
            offset = next
        }

    val armSpring = spring<Float>(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
    val armProgress by animateFloatAsState(if (armed) 1f else 0f, armSpring, label = "swipeArm")
    val fill = openCodeColor("surface-raised-base")
    val tint = openCodeColor("text-strong")
    // Until the swipe reaches the remove stage, a row with a short action names the short action.
    val shownShort = shortAction?.takeIf { stage != SwipeStage.Remove }
    val shownLabel = shownShort?.label ?: label
    val shownIcon = shownShort?.icon ?: OpenCodeIcons.Close

    Box(
        modifier =
            modifier
                .onSizeChanged { rowWidth = it.width }
                .clipToBounds()
                .semantics {
                    customActions =
                        listOfNotNull(
                            shortAction?.let { short ->
                                CustomAccessibilityAction(short.label) {
                                    currentShortAction?.onAction?.invoke()
                                    true
                                }
                            },
                            CustomAccessibilityAction(label) {
                                currentOnRemove()
                                true
                            },
                        )
                }.draggable(
                    state = dragState,
                    orientation = Orientation.Horizontal,
                    // Catching the row mid-animation stops it where it is.
                    startDragImmediately = offset != 0f,
                    onDragStarted = { motion.stop() },
                    onDragStopped = { velocity ->
                        val short = currentShortAction
                        val releaseStage = swipeStage(offset, thresholdPx, fullAt)
                        val releases =
                            if (short != null) {
                                // Only the action on display runs: no fling shortcut past the short stage.
                                releaseStage == SwipeStage.Remove
                            } else {
                                swipeToRemoveReleases(offset, velocity, thresholdPx)
                            }
                        if (short != null && releaseStage == SwipeStage.Short) {
                            short.onAction()
                        } else if (releases) {
                            // Slide the row out, then remove it while it is off screen, so it never
                            // flashes back in place as the rows below close up (matches iOS).
                            val width = rowWidth.toFloat().takeIf { it > 0f } ?: thresholdPx * 4
                            motion.snapTo(offset)
                            motion.animateTo(-width, tween(SLIDE_OUT_MILLIS, easing = LinearOutSlowInEasing)) {
                                offset = value
                            }
                            currentOnRemove()
                            // A list that keeps the row (or a removal that is ignored) gets it back.
                            delay(KEPT_ROW_RETURN_MILLIS)
                        }
                        motion.snapTo(offset)
                        motion.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)) {
                            offset = value
                        }
                    },
                ),
    ) {
        // Drawn only while swiping: list rows are see-through when they rest.
        if (offset < 0f) {
            Row(
                modifier =
                    Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = (-offset / labelFadePx).coerceIn(0f, 1f) }
                        .background(fill)
                        .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = shownIcon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp).scale(1f + 0.15f * armProgress),
                )
                Text(
                    text = shownLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = tint,
                    maxLines = 1,
                )
            }
        }
        Box(
            modifier =
                Modifier
                    .offset { IntOffset(offset.roundToInt(), 0) }
                    .background(openCodeColor("background-base")),
        ) { content() }
    }
}

/** Slide-out time for a removed row. Matches iOS. */
private const val SLIDE_OUT_MILLIS = 200

/** Longer than the list's removal animation, so a removed row is gone before it would return. Matches iOS. */
private const val KEPT_ROW_RETURN_MILLIS = 400L

/**
 * Whether releasing a removable swipe at [offset] (negative toward the start) with [velocity]
 * (px/s) removes the row: it is armed ([isSwipeToRemoveArmed]), or a fling toward the start would
 * carry it twice [threshold]. Decided here rather than by anchors, so a row that showed as armed
 * always goes, even when the finger stopped before lifting. Matches iOS.
 */
internal fun swipeToRemoveReleases(
    offset: Float,
    velocity: Float,
    threshold: Float,
): Boolean {
    if (isSwipeToRemoveArmed(offset, threshold)) return true
    if (velocity >= 0f) return false
    val projected = exponentialDecay<Float>().calculateTargetValue(offset, velocity)
    return -projected >= threshold * 2
}

/**
 * Whether a removable swipe at [offset] (negative toward the start) has reached [threshold], where
 * releasing removes the row. Matches iOS.
 */
internal fun isSwipeToRemoveArmed(
    offset: Float,
    threshold: Float,
): Boolean = threshold > 0f && -offset >= threshold

/**
 * Travel for a finger [drag] past the start of a blocked swipe: close to the drag at first, then
 * slower and slower, never reaching [cap]. Matches iOS.
 */
internal fun blockedSwipeTravel(
    drag: Float,
    cap: Float,
): Float = if (drag <= 0f || cap <= 0f) 0f else cap * (1f - exp(-drag / cap))

/** Smallest type scale for a blocked reason, so it stays readable in the narrow strip. */
private const val BLOCKED_REASON_MIN_SCALE = 0.75f

/**
 * Type scale that fits a blocked reason's widest word ([widestWord] pixels) into [available]
 * pixels: 1 when it fits, never below [BLOCKED_REASON_MIN_SCALE] (the word is cut then).
 */
internal fun blockedReasonScale(
    widestWord: Float,
    available: Float,
): Float =
    if (widestWord <= available || widestWord <= 0f) {
        1f
    } else {
        (available / widestWord).coerceAtLeast(BLOCKED_REASON_MIN_SCALE)
    }

/** The finger drag that gives [travel]; picks a drag back up where a spring-back left the row. */
private fun blockedSwipeDrag(
    travel: Float,
    cap: Float,
): Float = if (travel <= 0f || cap <= 0f) 0f else -cap * ln(1f - (travel / cap).coerceAtMost(0.999f))

@Composable
private fun BlockedSwipe(
    reason: String,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val capPx = with(LocalDensity.current) { SwipeBlockedTravel.toPx() }
    val haptic = LocalHapticFeedback.current
    // How far the row has moved toward the start, in pixels (0 at rest).
    var travel by remember { mutableFloatStateOf(0f) }
    var drag by remember { mutableFloatStateOf(0f) }
    var ticked by remember { mutableStateOf(false) }
    // The spring back after release; a new drag stops it and takes the row from where it is.
    val springBack = remember { Animatable(0f) }
    val dragState =
        rememberDraggableState { delta ->
            drag = (drag - delta).coerceAtLeast(0f)
            travel = blockedSwipeTravel(drag, capPx)
            if (!ticked && travel >= capPx * SWIPE_BLOCKED_TICK) {
                ticked = true
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }

    Box(
        modifier =
            modifier.draggable(
                state = dragState,
                orientation = Orientation.Horizontal,
                // Starting a drag stops a spring-back in flight: the row moves from where it is.
                startDragImmediately = travel > 0f,
                onDragStarted = {
                    springBack.stop()
                    drag = blockedSwipeDrag(travel, capPx)
                    ticked = false
                },
                onDragStopped = {
                    springBack.snapTo(travel)
                    springBack.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
                    ) { travel = value }
                },
            ),
    ) {
        if (travel > 0f) {
            Box(
                modifier =
                    Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = (travel / (capPx * 0.6f)).coerceIn(0f, 1f) }
                        .background(openCodeColor("surface-raised-base")),
            ) {
                Column(
                    modifier =
                        Modifier
                            .align(Alignment.CenterEnd)
                            .width(SwipeBlockedTravel)
                            .padding(horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                ) {
                    Icon(
                        imageVector = OpenCodeIcons.Lock,
                        contentDescription = null,
                        tint = openCodeColor("text-weak"),
                        modifier = Modifier.size(16.dp),
                    )
                    BoxWithConstraints {
                        // A long single word ("Выполняется") would break mid-word in the narrow
                        // strip: shrink the type until the longest word fits on one line, down to
                        // a readable floor.
                        val base = MaterialTheme.typography.labelSmall
                        val measurer = rememberTextMeasurer()
                        val widest =
                            remember(reason, base) {
                                reason.split(' ').maxOf { word ->
                                    measurer.measure(word, base, maxLines = 1, softWrap = false).size.width
                                }
                            }
                        val available = with(LocalDensity.current) { maxWidth.toPx() }
                        val fontSize = base.fontSize * blockedReasonScale(widest.toFloat(), available)
                        Text(
                            text = reason,
                            style =
                                base.copy(
                                    fontSize = fontSize,
                                    lineHeight = base.lineHeight * (fontSize.value / base.fontSize.value),
                                ),
                            color = openCodeColor("text-weak"),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        Box(
            modifier =
                Modifier
                    .offset { IntOffset(-travel.roundToInt(), 0) }
                    .background(openCodeColor("background-base")),
        ) { content() }
    }
}
