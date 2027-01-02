package dev.opencode.designsystem.components.navigation

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalDragOrCancellation
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** What a finger does to a divider. */
private class DividerCalls(
    /** The first pane's width when the finger goes down. */
    val start: () -> Dp,
    /** 1 where the reading direction is to the right, else -1. */
    val reading: Int,
    val onMove: (Dp) -> Unit,
    val onEnd: () -> Unit,
    val onCancel: () -> Unit,
    val onTap: () -> Unit,
)

/** A drag along the whole divider, which begins after [NEAR] and takes the finger at once. */
@Composable
internal fun Modifier.dividerDrag(
    start: () -> Dp,
    reading: Int,
    onMove: (Dp) -> Unit,
    onEnd: () -> Unit,
    onCancel: () -> Unit,
    onTap: () -> Unit,
): Modifier {
    val calls by rememberUpdatedState(DividerCalls(start, reading, onMove, onEnd, onCancel, onTap))
    return pointerInput(Unit) { awaitDivider { calls } }
}

private suspend fun PointerInputScope.awaitDivider(calls: () -> DividerCalls) =
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        var lifted = false
        try {
            lifted = follow(down.id, calls().start(), calls)
        } finally {
            if (lifted) calls().onEnd() else calls().onCancel()
        }
    }

/** True when the finger lifted, false when it was taken away. */
private suspend fun AwaitPointerEventScope.follow(
    finger: PointerId,
    from: Dp,
    calls: () -> DividerCalls,
): Boolean {
    // The divider moves with the finger, so only the steps say how far that went.
    var moved = 0f
    var drags = false
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == finger } ?: return false
        if (!change.pressed) {
            val taken = change.isConsumed
            change.consume()
            if (!drags) calls().onTap()
            return !taken
        }
        moved += change.stepX() * calls().reading
        change.consume()
        if (!drags && abs(moved) < NEAR.toPx()) continue
        drags = true
        calls().onMove(from + moved.toDp())
    }
}

/**
 * A drag on the handle alone, which begins after the system's own distance and only sideways. One that went less than [TAP], as a mouse's
 * can, is a tap.
 */
@Composable
internal fun Modifier.handleDrag(
    start: () -> Dp,
    reading: Int,
    onMove: (Dp) -> Unit,
    onEnd: () -> Unit,
    onCancel: () -> Unit,
    onTap: () -> Unit,
): Modifier {
    val calls by rememberUpdatedState(DividerCalls(start, reading, onMove, onEnd, onCancel, onTap))
    return pointerInput(Unit) { awaitHandle { calls } }.pointerInput(Unit) { detectTapGestures(onTap = { calls.onTap() }) }
}

private suspend fun PointerInputScope.awaitHandle(calls: () -> DividerCalls) =
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var travelled = 0f
        val begins =
            awaitHorizontalTouchSlopOrCancellation(down.id) { change, overSlop ->
                change.consume()
                travelled += abs(overSlop)
            } ?: return@awaitEachGesture
        val first = begins.position.x - down.position.x
        travelled += abs(first)
        var lifted = false
        try {
            val drag = HandleDrag(calls().start(), first, travelled)
            lifted = followHandle(begins.id, drag, calls)
            travelled = drag.travelled
        } finally {
            if (!lifted || travelled < TAP.toPx()) calls().onCancel()
        }
        if (!lifted) return@awaitEachGesture
        if (travelled < TAP.toPx()) calls().onTap() else calls().onEnd()
    }

/** One drag of the handle: the width it began [from], how far it is from there, and the way it has gone. */
private class HandleDrag(
    val from: Dp,
    var moved: Float,
    var travelled: Float,
)

/** True when the finger lifted, false when something else took it. */
private suspend fun AwaitPointerEventScope.followHandle(
    finger: PointerId,
    drag: HandleDrag,
    calls: () -> DividerCalls,
): Boolean {
    fun move() = calls().onMove((drag.from + (drag.moved * calls().reading).toDp()).coerceAtLeast(0.dp))
    move()
    while (true) {
        val change = awaitHorizontalDragOrCancellation(finger) ?: return false
        // The last event can carry the end of the movement, so it counts too.
        drag.moved += change.stepX()
        drag.travelled += abs(change.stepX())
        move()
        change.consume()
        if (change.changedToUpIgnoreConsumed()) return true
    }
}

private fun PointerInputChange.stepX(): Float = positionChangeIgnoreConsumed().x

/** Tells [onChange] of a finger that is here, whatever becomes of it. It takes nothing from the drag and the tap. */
internal fun Modifier.saysTouched(onChange: (Boolean) -> Unit): Modifier =
    pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            onChange(true)
            try {
                do {
                    val event = awaitPointerEvent()
                } while (event.changes.any { it.pressed })
            } finally {
                onChange(false)
            }
        }
    }

/** A finger moves this far before it is a drag. */
private val NEAR = 3.dp

/** A drag of the handle that went less than this is a tap. */
private val TAP = 4.dp
