package dev.opencode.mobile.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withContext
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
 * A row that a swipe toward the start removes from a list it does not delete from, such as Remove
 * from Recents (#1217). Only end-to-start swipes act; the revealed background names the action in
 * [label] over a neutral fill. Past [SwipeToRemoveThreshold] the swipe arms: the icon grows and a
 * haptic marks it; releasing there (or flinging) slides the row out. Screen readers get the
 * same action as a custom action. [onRemove] runs once per swipe; the row settles back so a list
 * that keeps it (or brings it back with Undo) shows it in place.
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
    content: @Composable () -> Unit,
) {
    when {
        !enabled -> Box(modifier = modifier) { content() }
        blockedReason != null -> BlockedSwipe(reason = blockedReason, modifier = modifier, content = content)
        else -> RemovableSwipe(label = label, onRemove = onRemove, modifier = modifier, content = content)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RemovableSwipe(
    label: String,
    onRemove: () -> Unit,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val currentOnRemove by rememberUpdatedState(onRemove)
    val thresholdPx = with(LocalDensity.current) { SwipeToRemoveThreshold.toPx() }
    val labelFadePx = with(LocalDensity.current) { SwipeToRemoveLabelFade.toPx() }
    val state = rememberSwipeToDismissBoxState(positionalThreshold = { thresholdPx })
    val haptic = LocalHapticFeedback.current

    // From the travel itself, like iOS: targetValue does not follow the release threshold, so
    // a release could remove the row before it ever showed as armed.
    val armed by remember(state, thresholdPx) {
        derivedStateOf {
            isSwipeToRemoveArmed(runCatching { state.requireOffset() }.getOrDefault(0f), thresholdPx)
        }
    }
    LaunchedEffect(state) {
        // Only while the finger drives it: not when the row slides out or settles back.
        snapshotFlow { armed }.drop(1).collect { isArmed ->
            if (state.currentValue != SwipeToDismissBoxValue.Settled) return@collect
            haptic.performHapticFeedback(
                if (isArmed) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove,
            )
        }
    }
    LaunchedEffect(state.currentValue) {
        if (state.currentValue == SwipeToDismissBoxValue.EndToStart) {
            // Settle first: removing can take the row out of composition before a later snap
            // runs, and the saved state would bring an undone row back dismissed. Settling
            // changes this effect's key, so both steps run as one, not cancelled between them.
            withContext(NonCancellable) {
                state.snapTo(SwipeToDismissBoxValue.Settled)
                currentOnRemove()
            }
        }
    }

    val armSpring = spring<Float>(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
    val armProgress by animateFloatAsState(if (armed) 1f else 0f, armSpring, label = "swipeArm")
    val fill = openCodeColor("surface-raised-base")
    val tint = openCodeColor("text-strong")

    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        modifier =
            modifier.semantics {
                customActions =
                    listOf(
                        CustomAccessibilityAction(label) {
                            currentOnRemove()
                            true
                        },
                    )
            },
        backgroundContent = {
            // Drawn only while swiping: list rows are see-through when they rest.
            if (state.dismissDirection != SwipeToDismissBoxValue.EndToStart) return@SwipeToDismissBox
            Row(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val travel = -(runCatching { state.requireOffset() }.getOrDefault(0f))
                            alpha = (travel / labelFadePx).coerceIn(0f, 1f)
                        }.background(fill)
                        .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = OpenCodeIcons.Close,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp).scale(1f + 0.15f * armProgress),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = tint,
                    maxLines = 1,
                )
            }
        },
    ) {
        Box(modifier = Modifier.background(openCodeColor("background-base"))) { content() }
    }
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
                    Text(
                        text = reason,
                        style = MaterialTheme.typography.labelSmall,
                        color = openCodeColor("text-weak"),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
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
