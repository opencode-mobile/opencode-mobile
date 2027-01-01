package dev.opencode.designsystem.components.actions

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import kotlin.math.abs
import kotlin.math.sign

/**
 * For an app that moves to the library and has a swipe of its own: an aid for the move, as `DSGlyphHook` is, and no choice of a style.
 * With it a [DSSwipeActions] whose `open` is the caller's is caught while it still moves, takes `swipeActions.resist` from each step past
 * its actions, and lets go as `letGo: projected` does in every style. The caller hears of a change when the row has come to rest, and the
 * row takes no keyboard focus while it is closed. One that is drawn anew while it is open slides open. Its screen reader actions stand on
 * the outside of it.
 */
@Immutable
class DSSwipeHook(
    /** The colour under the row while it is off its place. */
    val ground: Color,
    /** Whether a label that is too wide is cut without an ellipsis. */
    val clipsLabel: Boolean = false,
    /** Whether a screen reader finds each action under the row too, as a button with no name, besides the one the row offers. */
    val leavesButtons: Boolean = false,
)

/** Read by the nearest [DSSwipeActions] inside, and by none in its row. */
val LocalDSSwipeHook = staticCompositionLocalOf<DSSwipeHook?> { null }

/** Where a row at [shift] is after one more step [by] a finger. Past the width of its actions the row [follows] a part of it. */
internal fun stepped(
    shift: Float,
    by: Float,
    leading: Int,
    trailing: Int,
    follows: Float,
): Float {
    val next = shift + by
    val width = if (next > 0) leading else trailing
    // It never leaves its place for a side without actions.
    if (width == 0 || shift != 0f && next * shift < 0f) return 0f
    val past = abs(next) - width
    return if (past <= 0f) next else sign(next) * (width + past * follows)
}

/**
 * The drag of an app that gave a [DSSwipeHook], with the [feel] of the style. [open] is what the caller says, who hears in [tell] of
 * another one.
 */
@Composable
internal fun Modifier.hookedSwipe(
    feel: SwipeFeel,
    state: DSSwipeActionsState,
    open: DSSwipeActionsEdge?,
    rtl: Boolean,
    speed: FiniteAnimationSpec<Float>,
    actions: List<CustomAccessibilityAction>,
    tell: (DSSwipeActionsEdge?) -> Unit,
): Modifier {
    val was by rememberUpdatedState(open)
    val hears by rememberUpdatedState(tell)
    val felt by rememberUpdatedState(feel)
    val drag = rememberDraggableState { state.drag(it, felt.follows) }
    return semantics { customActions = actions }.draggable(
        state = drag,
        orientation = Orientation.Horizontal,
        // Along the reading direction.
        reverseDirection = rtl,
        // A row on its way is caught at once. One at rest leaves a tap to what is under it, and the page can scroll.
        startDragImmediately = state.isSettling,
        onDragStarted = { state.halt() },
        onDragStopped = { velocity ->
            val shift = state.shiftNow()
            val edge = if (shift > 0f) DSSwipeActionsEdge.leading else DSSwipeActionsEdge.trailing
            val stays = restsOpen(abs(shift), velocity * edge.sign, state.widthOf(edge).toFloat(), felt.flingAt ?: FLING_AT)
            val now = edge.takeIf { stays }
            state.settle(now, speed)
            if (now != was) hears(now)
        },
    )
}

/** Lies over an open row, so that a tap closes it and does nothing else. */
@Composable
internal fun BoxScope.ClosesOnTap(close: () -> Unit) {
    val closes by rememberUpdatedState(close)
    Spacer(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { closes() } })
}
