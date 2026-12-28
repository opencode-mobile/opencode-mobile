package dev.opencode.designsystem.draw

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
    }.scrollsAcross(scroll).showsFocus(scroll, Orientation.Horizontal, edge).padding(horizontal = room + inset)
}

/** Scrolls sideways where there is more than fits. A row that fits leaves a sideways drag to what is round it. */
@Composable
internal fun Modifier.scrollsAcross(
    scroll: ScrollState,
    flingBehavior: FlingBehavior? = null,
): Modifier {
    val hasMore by remember(scroll) { derivedStateOf { scroll.maxValue in 1..<Int.MAX_VALUE } }
    return horizontalScroll(scroll, enabled = hasMore, flingBehavior = flingBehavior)
}
