package dev.opencode.designsystem.draw

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.offset

/** A horizontal scroll that clips [room] outside its own edges, so the first item's focus ring is whole. [inset] is the room before the first item and after the last, and [edge] what an item with focus keeps clear of the ends. */
@Composable
internal fun Modifier.scrollWithRoom(
    room: Dp,
    inset: Dp,
    edge: Dp = room,
): Modifier {
    val scroll = rememberScrollState()
    return layout { measurable, constraints ->
        val extra = room.roundToPx()
        val row = measurable.measure(constraints.offset(horizontal = 2 * extra))
        layout(row.width - 2 * extra, row.height) { row.place(-extra, 0) }
    }.horizontalScroll(scroll).showsFocus(scroll, Orientation.Horizontal, edge).padding(horizontal = room + inset)
}
