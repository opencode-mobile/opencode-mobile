package dev.opencode.mobile.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** Downward travel held back before a pull reaches pull-to-refresh, so the direction is clear. */
private val RefreshPullHold = 24.dp

/**
 * Which way one touch goes, for [refreshPullAxisGuard]. A touch is downward until it has moved
 * further sideways than down by more than [slopPx]; from then on it stays sideways until the finger
 * lifts. A downward touch reaches pull-to-refresh once it has travelled [holdPx] down.
 */
class RefreshPullAxis(
    private val holdPx: Float,
    private val slopPx: Float,
) {
    private var dx = 0f
    private var dy = 0f

    /** The touch turned sideways, such as a swipe on a row; it never refreshes. */
    var sideways = false
        private set

    fun down() {
        dx = 0f
        dy = 0f
        sideways = false
    }

    /** Adds one pointer move; true when this move turned the touch sideways. */
    fun move(
        deltaX: Float,
        deltaY: Float,
    ): Boolean {
        dx += deltaX
        dy += deltaY
        if (sideways || abs(dx) <= slopPx || abs(dx) <= abs(dy)) return false
        sideways = true
        return true
    }

    /** A downward overscroll may pull to refresh now. */
    val pullsToRefresh: Boolean get() = !sideways && dy >= holdPx
}

/**
 * Lets pull-to-refresh start only from a clearly downward pull (#1217). Put it on the content of a
 * pull-to-refresh container that has rows with a sideways gesture, such as Remove from Recents: a
 * swipe that begins with a little downward movement does not start a refresh, and one that turns
 * sideways mid-pull hides the indicator again and does nothing.
 */
fun Modifier.refreshPullAxisGuard(): Modifier =
    composed {
        val density = LocalDensity.current
        val slop = LocalViewConfiguration.current.touchSlop
        val axis = remember(density, slop) { RefreshPullAxis(with(density) { RefreshPullHold.toPx() }, slop) }
        val dispatcher = remember { NestedScrollDispatcher() }
        val pull = remember { PassedPull() }
        val connection =
            remember(axis) {
                object : NestedScrollConnection {
                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource,
                    ): Offset {
                        if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                        if (!axis.pullsToRefresh) {
                            // Kept from the pull-to-refresh container above.
                            return Offset(0f, available.y)
                        }
                        pull.px += available.y
                        return Offset.Zero
                    }
                }
            }
        this
            .pointerInput(axis) {
                awaitEachGesture {
                    val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    axis.down()
                    pull.px = 0f
                    var last = first.position
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == first.id } ?: break
                        if (!change.pressed) break
                        val delta = change.position - last
                        last = change.position
                        if (axis.move(delta.x, delta.y) && pull.px > 0f) {
                            // Turned sideways: take back the pull already shown.
                            dispatcher.dispatchPreScroll(Offset(0f, -pull.px), NestedScrollSource.UserInput)
                            pull.px = 0f
                        }
                    }
                }
            }.nestedScroll(connection, dispatcher)
    }

/** Downward overscroll let through to pull-to-refresh during the current touch. */
private class PassedPull {
    var px = 0f
}
