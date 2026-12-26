package dev.opencode.designsystem.draw

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.offset

/** A horizontal scroll that clips [room] outside its own edges, so the first item's focus ring is whole. [inset] is the room before the first item and after the last. */
@Composable
internal fun Modifier.scrollWithRoom(
    room: Dp,
    inset: Dp,
): Modifier =
    layout { measurable, constraints ->
        val extra = room.roundToPx()
        val row = measurable.measure(constraints.offset(horizontal = 2 * extra))
        layout(row.width - 2 * extra, row.height) { row.place(-extra, 0) }
    }.horizontalScroll(rememberScrollState()).padding(horizontal = room + inset)

/** Scrolls what gets focus into view with [margin] pixels to spare at both edges. */
@OptIn(ExperimentalFoundationApi::class)
internal class ClearOfEdges(
    private val own: BringIntoViewSpec,
    private val margin: Float,
) : BringIntoViewSpec {
    override fun calculateScrollDistance(
        offset: Float,
        size: Float,
        containerSize: Float,
    ): Float = own.calculateScrollDistance(offset - margin, size, (containerSize - 2 * margin).coerceAtLeast(0f))
}
