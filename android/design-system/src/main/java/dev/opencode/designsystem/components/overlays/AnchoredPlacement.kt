package dev.opencode.designsystem.components.overlays

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.unit.toSize

/** Where the thing that opened an overlay is on the screen, or null before it was laid out. */
@Stable
internal class AnchorSpot {
    var bounds: Rect? by mutableStateOf(null)
        private set

    fun moved(place: LayoutCoordinates) {
        bounds = Rect(place.positionOnScreen(), place.size.toSize())
    }
}

internal fun Modifier.marks(spot: AnchorSpot): Modifier = onGloballyPositioned(spot::moved)

/** Which part of the anchor and the panel line up, in the reading direction. */
internal enum class AnchorAlign { Start, Center, End }

/**
 * Places its one child next to [spot], [gap] away, on the side it fits on: [above] or below, as asked, when it can. When it fits
 * on neither it gets the larger side and that much height. It keeps [margin] clear at the sides. [onSide] hears on which side it
 * stands and how many pixels from its left edge the middle of the anchor is.
 */
@Composable
internal fun AnchoredPlacement(
    spot: AnchorSpot,
    gap: Dp,
    margin: Dp,
    modifier: Modifier,
    above: Boolean = false,
    align: AnchorAlign = AnchorAlign.Start,
    onSide: (above: Boolean, at: Int) -> Unit = { _, _ -> },
    content: @Composable () -> Unit,
) {
    var origin by remember { mutableStateOf<Offset?>(null) }
    Layout(content = content, modifier = modifier.onPlaced { origin = it.positionOnScreen() }) { measurables, constraints ->
        val from = origin ?: Offset.Zero
        val anchor = (spot.bounds ?: Rect.Zero).translate(-from.x, -from.y).roundToIntRect()
        val space = gap.roundToPx()
        val side = margin.roundToPx()
        val height = constraints.maxHeight
        val rooms = SideRooms(over = anchor.top - 2 * space, under = height - anchor.bottom - 2 * space)
        val width = (constraints.maxWidth - 2 * side).coerceAtLeast(0)
        val panel = measurables.first().measure(Constraints(maxWidth = width, maxHeight = rooms.largest))
        val goesAbove = rooms.isAbove(panel.height, wanted = above)
        val x = alignedLeft(anchor, panel.width, constraints.maxWidth, side, align, layoutDirection == LayoutDirection.Rtl)
        layout(constraints.maxWidth, height) {
            // Its place on the screen is known only once this layer has been placed itself.
            if (origin == null) return@layout
            onSide(goesAbove, anchor.center.x - x)
            panel.place(x, if (goesAbove) anchor.top - space - panel.height else anchor.bottom + space)
        }
    }
}

/** The height there is [over] and [under] an anchor. */
internal class SideRooms(
    val over: Int,
    val under: Int,
) {
    val largest: Int get() = maxOf(over, under, 0)

    /** The side for a panel no taller than the [largest] room: the [wanted] one, or the other when only that has room. */
    fun isAbove(
        panel: Int,
        wanted: Boolean,
    ): Boolean {
        val own = if (wanted) over else under
        val other = if (wanted) under else over
        return if (panel <= own || own >= other) wanted else !wanted
    }
}

/** The left edge of a panel [width] wide lined up with [anchor] in a layer [room] wide, and [margin] clear of its sides. */
internal fun alignedLeft(
    anchor: IntRect,
    width: Int,
    room: Int,
    margin: Int,
    align: AnchorAlign,
    rtl: Boolean,
): Int {
    val left =
        when {
            align == AnchorAlign.Center -> anchor.left + (anchor.width - width) / 2
            (align == AnchorAlign.Start) == rtl -> anchor.right - width
            else -> anchor.left
        }
    return left.coerceIn(margin, (room - width - margin).coerceAtLeast(margin))
}
