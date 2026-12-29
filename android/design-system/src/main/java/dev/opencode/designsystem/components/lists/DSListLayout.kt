package dev.opencode.designsystem.components.lists

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.LayoutModifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme

/** The shape a List Group gives the row at this place, so its fill and focus ring follow the group's corners. */
internal val LocalDSRowShape = staticCompositionLocalOf<Shape> { RectangleShape }

/** True inside a List Group, where a Key Value Row takes List Item's padding. */
internal val LocalDSInListGroup = staticCompositionLocalOf { false }

/** True where a List Group draws a block around its rows, which their fills must stay inside. */
internal val LocalDSInBlock = staticCompositionLocalOf { false }

/** The fill of the block a List Group draws around its rows. Null without one. */
internal val LocalDSRowGround = staticCompositionLocalOf<Color?> { null }

/** True inside Swipe Actions, which have the row's outset themselves, so the row is as wide as its place. */
internal val LocalDSWideRow = staticCompositionLocalOf { false }

/** True in a Bottom Sheet, where a row outside a List Group lines its content, not its edge, up with the title. */
internal val LocalDSFlushRows = staticCompositionLocalOf { false }

/** True in a row of another component, such as a Reorderable List, which has the room at the sides itself. */
internal val LocalDSBareRow = staticCompositionLocalOf { false }

/** The colour of a title in a row that a Reorderable List has lifted, or null. */
internal val LocalDSLiftedInk = staticCompositionLocalOf<Color?> { null }

/** How far a row's fill reaches past the row on each side, and how far inside the fill its content starts. */
@Immutable
internal class DSRowInset(
    val outset: Dp,
    val padding: Dp,
) {
    /** Where the content starts, seen from the row's own edge. */
    val content: Dp get() = padding - outset
}

/**
 * The sides of a List Item, and of what lines up with it. A selected or pressed fill always keeps `sm` clear of the
 * text: where List Item's `padX` is less, the fill reaches out over the page margin, and inside a List Group's block,
 * where it cannot, the content moves in.
 */
@Composable
internal fun rowInset(item: DSComponentStyle = DSTheme.component("listItem")): DSRowInset =
    if (LocalDSBareRow.current) {
        DSRowInset(0.dp, 0.dp)
    } else {
        rowInset(
            padX = item.space("padX"),
            clear = DSTheme.space.sm,
            inBlock = LocalDSInBlock.current || LocalDSWideRow.current,
            flush = LocalDSFlushRows.current && !LocalDSInListGroup.current,
        )
    }

internal fun rowInset(
    padX: Dp,
    clear: Dp,
    inBlock: Boolean,
    flush: Boolean,
): DSRowInset {
    val padding = maxOf(padX, clear)
    return when {
        inBlock -> DSRowInset(0.dp, padding)
        flush -> DSRowInset(padding, padding)
        else -> DSRowInset(padding - padX, padding)
    }
}

/** Never wider than half of what the row has left, so the other side keeps room. */
internal class HalfWidth : LayoutModifier {
    private var word = 0

    /** Goes on the row, which needs twice the width of the longest word in here. */
    val whole: LayoutModifier =
        object : LayoutModifier {
            override fun MeasureScope.measure(
                measurable: Measurable,
                constraints: Constraints,
            ): MeasureResult {
                val row = measurable.measure(constraints)
                return layout(row.width, row.height) { row.place(0, 0) }
            }

            override fun IntrinsicMeasureScope.minIntrinsicWidth(
                measurable: IntrinsicMeasurable,
                height: Int,
            ): Int = maxOf(measurable.minIntrinsicWidth(height), 2 * word)
        }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurable: IntrinsicMeasurable,
        height: Int,
    ): Int = measurable.minIntrinsicWidth(height).also { word = it }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val limited =
            if (constraints.hasBoundedWidth) {
                constraints.copy(minWidth = 0, maxWidth = constraints.maxWidth / 2)
            } else {
                constraints
            }
        val side = measurable.measure(limited)
        return layout(side.width, side.height) { side.place(0, 0) }
    }

    // A row that asks how high this is has given it its own width already, not that of the row.
    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurable: IntrinsicMeasurable,
        width: Int,
    ): Int = measurable.minIntrinsicHeight(width)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurable: IntrinsicMeasurable,
        width: Int,
    ): Int = measurable.maxIntrinsicHeight(width)
}
