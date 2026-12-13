package dev.opencode.mobile.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.theme.openCodeColor
import kotlin.math.roundToInt

private val SwipeRevealActionMinWidth = 88.dp

/** What the row sits on; the sliding row is painted with it so the action shows only beside it. */
enum class OpenCodeSwipeToRevealContainer {
    /** A screen's background. */
    Screen,

    /** An [OpenCodeBottomSheet] body. */
    Sheet,
}
private val SwipeRevealActionShape = RoundedCornerShape(10.dp)

/** Space between the slid row and the action, and between the action and the row's end. */
private val SwipeRevealActionGap = 8.dp
private val SwipeRevealActionEndInset = 8.dp

/**
 * A row whose swipe toward the start reveals one action at its end, such as Remove from
 * favorites. Unlike [OpenCodeSwipeToRemove] the swipe never acts by itself: the row settles open
 * and the user taps the action ([onAction]); a tap on the open row, or a swipe back, closes it.
 *
 * The open state is the caller's ([revealed] / [onRevealedChange]), so a list keeps at most one
 * row open and closes it when the list changes mode. The swipe follows the layout direction
 * (toward the left in left-to-right layouts, toward the right in right-to-left ones) and only
 * horizontal drags take it, so the list still scrolls vertically. Screen readers get the action
 * as a custom action named [actionDescription] whether or not the row is open.
 */
@Composable
fun OpenCodeSwipeToReveal(
    actionLabel: String,
    actionDescription: String,
    revealed: Boolean,
    onRevealedChange: (Boolean) -> Unit,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    container: OpenCodeSwipeToRevealContainer = OpenCodeSwipeToRevealContainer.Screen,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        Box(modifier = modifier) { content() }
        return
    }
    val currentOnAction by rememberUpdatedState(onAction)
    val currentOnRevealedChange by rememberUpdatedState(onRevealedChange)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val surface =
        when (container) {
            OpenCodeSwipeToRevealContainer.Screen -> openCodeColor("background-base")
            OpenCodeSwipeToRevealContainer.Sheet -> openCodeColor("surface-base")
        }
    // Travel toward the start in pixels, 0 at rest; the layout mirrors it in right-to-left.
    var travel by remember { mutableFloatStateOf(0f) }
    var actionWidth by remember { mutableIntStateOf(0) }
    val motion = remember { Animatable(0f) }
    val settle = spring<Float>(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)

    // The caller opens or closes the row (another row opened, edit mode, a removal).
    LaunchedEffect(revealed, actionWidth) {
        val target = if (revealed) actionWidth.toFloat() else 0f
        if (travel == target) return@LaunchedEffect
        motion.snapTo(travel)
        motion.animateTo(target, settle) { travel = value }
    }

    val dragState =
        rememberDraggableState { delta ->
            val width = actionWidth.toFloat()
            // A drag past the action gives with resistance; a drag the other way stops at rest.
            val next = travel - delta
            travel =
                when {
                    next <= 0f -> 0f
                    next > width -> width + (next - width) * 0.25f
                    else -> next
                }
        }

    Box(
        modifier =
            modifier
                .clipToBounds()
                .semantics {
                    customActions =
                        listOf(
                            CustomAccessibilityAction(actionDescription) {
                                currentOnAction()
                                true
                            },
                        )
                }.draggable(
                    state = dragState,
                    orientation = Orientation.Horizontal,
                    // Delta in layout terms: positive toward the end in either direction.
                    reverseDirection = rtl,
                    // Only a row still settling is caught by the first touch. An open, settled row
                    // waits for the touch slop, so taps reach Remove and the row, and vertical
                    // drags reach the list's scroll.
                    startDragImmediately = motion.isRunning,
                    onDragStarted = { motion.stop() },
                    onDragStopped = { velocity ->
                        // The velocity is in layout terms too (reversed with the drag in right-to-left).
                        val open = swipeRevealSettlesOpen(travel, -velocity, actionWidth.toFloat())
                        motion.snapTo(travel)
                        motion.animateTo(if (open) actionWidth.toFloat() else 0f, settle) { travel = value }
                        if (open != revealed) currentOnRevealedChange(open)
                    },
                ),
    ) {
        // The one action: always composed so it is measured before the first drag, hidden and
        // inert at rest (the row covers it and screen readers use the custom action instead).
        val open = travel > 0f
        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = if (actionWidth > 0) (travel / actionWidth).coerceIn(0f, 1f) else 0f },
            contentAlignment = Alignment.CenterEnd,
        ) {
            Box(
                modifier =
                    Modifier
                        // Measured outside the padding: the row opens by the action's full width.
                        .onSizeChanged { actionWidth = it.width }
                        .fillMaxHeight()
                        .widthIn(min = SwipeRevealActionMinWidth)
                        .padding(start = SwipeRevealActionGap, end = SwipeRevealActionEndInset, top = 4.dp, bottom = 4.dp)
                        .clip(SwipeRevealActionShape)
                        .background(openCodeColor("error"))
                        .clickable(enabled = open, role = Role.Button) {
                            currentOnAction()
                            currentOnRevealedChange(false)
                        }.clearAndSetSemantics {}
                        .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = openCodeColor("text-on-brand-base"),
                    maxLines = 1,
                )
            }
        }
        Box(
            modifier =
                Modifier
                    .offset { IntOffset(-travel.roundToInt(), 0) }
                    .then(if (travel > 0f) Modifier.background(surface) else Modifier),
        ) {
            content()
            // While open, a tap on the row closes it instead of choosing it.
            // Pointer-only: screen readers keep the row's own actions and the custom action.
            if (revealed || open) {
                Box(
                    modifier =
                        Modifier
                            .matchParentSize()
                            .pointerInput(Unit) { detectTapGestures { currentOnRevealedChange(false) } },
                )
            }
        }
    }
}

/**
 * Whether a reveal swipe released at [travel] (pixels toward the start) with [velocityTowardStart]
 * (px/s, positive toward the start) settles open: past half the action, or flung far enough.
 */
internal fun swipeRevealSettlesOpen(
    travel: Float,
    velocityTowardStart: Float,
    actionWidth: Float,
): Boolean {
    if (actionWidth <= 0f) return false
    val projected = exponentialDecay<Float>().calculateTargetValue(travel, velocityTowardStart)
    return projected >= actionWidth / 2f
}
