package dev.opencode.mobile.ui.scroll

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Keeps a reader's place while rows below it grow (#1185).
 *
 * A reverse-layout LazyColumn keeps the first visible row's distance from its bottom edge, so
 * text streaming into the newest row pushes everything above it up. iOS keeps the offset from
 * the top instead, so the reader's text stays put there.
 *
 * While the reader holds a place, the hold pins the top edge of the highest visible row (the
 * reference). When growth below pushes it up, the list is drawn shifted back down in that same
 * frame and a scroll by the same amount is requested; once the scroll lands the shift is 0.
 * Scrolling cannot happen inside layout, so without the shift every streamed batch would flash
 * the text up for a frame.
 */
internal object MessageListGrowthHold {
    /** Reference row and the scroll requested for it but not landed yet. */
    data class State(
        val referenceKey: Any? = null,
        val referenceTop: Int = 0,
        val pendingScroll: Int = 0,
    )

    /**
     * One layout pass. [visibleTops] are the visible rows, newest first, as (key, distance of
     * the row's top edge from the list start); in a reverse layout that start is the bottom edge,
     * so a row pushed up has a larger value.
     */
    data class Step(
        val state: State,
        /** Pixels to draw the list lower in this frame. */
        val drawShift: Int,
        /** Pixels to scroll now (positive moves rows toward the list start); 0 for none. */
        val requestScroll: Int,
    )

    fun step(
        state: State,
        visibleTops: List<Pair<Any, Int>>,
        isHolding: Boolean,
    ): Step {
        val top = visibleTops.lastOrNull()
        if (!isHolding || top == null) {
            return Step(State(pendingScroll = state.pendingScroll), drawShift = 0, requestScroll = 0)
        }
        val referenceTop = visibleTops.firstOrNull { it.first == state.referenceKey }?.second
        if (state.referenceKey == null || referenceTop == null) {
            return Step(
                State(referenceKey = top.first, referenceTop = top.second, pendingScroll = state.pendingScroll),
                drawShift = 0,
                requestScroll = 0,
            )
        }
        val needed = referenceTop - state.referenceTop
        val request = needed - state.pendingScroll
        return Step(
            state = state.copy(pendingScroll = state.pendingScroll + request),
            drawShift = needed,
            requestScroll = request,
        )
    }

    /** A requested scroll finished; [consumed] can fall short at the end of the list. */
    fun scrollLanded(
        state: State,
        requested: Int,
        consumed: Int,
    ): State {
        val settled = state.copy(pendingScroll = state.pendingScroll - requested)
        // Whatever could not be scrolled stays as it is: re-pin the reference where it ended up.
        return if (consumed == requested) settled else settled.copy(referenceTop = settled.referenceTop + requested - consumed)
    }
}

/** Mutable owner of [MessageListGrowthHold.State] for one timeline column. */
internal class MessageListGrowthHoldTracker(
    private val scope: CoroutineScope,
) {
    private var state = MessageListGrowthHold.State()

    /** Runs in the list's placement pass; returns how far to draw the list lower this frame. */
    fun afterMeasure(
        listState: LazyListState,
        isHolding: Boolean,
    ): Int {
        val visibleTops = listState.layoutInfo.visibleItemsInfo.map { it.key to it.offset + it.size }
        val step = MessageListGrowthHold.step(state, visibleTops, isHolding)
        state = step.state
        val request = step.requestScroll
        if (request != 0) {
            scope.launch {
                var consumed = 0
                try {
                    consumed = listState.scrollBy(request.toFloat()).roundToInt()
                } finally {
                    state = MessageListGrowthHold.scrollLanded(state, request, consumed)
                }
            }
        }
        return step.drawShift
    }
}

internal fun Modifier.messageListGrowthHold(
    tracker: MessageListGrowthHoldTracker,
    listState: LazyListState,
    isHolding: () -> Boolean,
): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) {
            val shift = tracker.afterMeasure(listState, isHolding())
            placeable.place(0, shift)
        }
    }
