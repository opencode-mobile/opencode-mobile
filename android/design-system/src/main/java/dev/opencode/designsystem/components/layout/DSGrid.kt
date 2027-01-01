package dev.opencode.designsystem.components.layout

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import dev.opencode.designsystem.theme.DSTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

enum class DSGridColumns { two, three, adaptive }

/**
 * Equal columns; `adaptive` fits as many as the width allows, and the others have fewer where a word would not fit in one. The items of a row are equally high. It lays out all its
 * [items] at once, so it is for a screenful, not for an endless list, and an item cannot be a lazy list.
 *
 * An `adaptive` grid has as many columns as fit at [minItemWidth], within [minColumns] and [maxColumns]. The lower bound holds also
 * where an item is then narrower.
 */
@Composable
fun DSGrid(
    modifier: Modifier = Modifier,
    columns: DSGridColumns = DSGridColumns.two,
    minItemWidth: Dp? = null,
    minColumns: Int? = null,
    maxColumns: Int? = null,
    items: @Composable () -> Unit,
) {
    val style = DSTheme.component("grid")
    val space = style.sizeBetween("gap") ?: style.space("gap")
    val least = minItemWidth ?: (DSTheme.size.row * ADAPTIVE_ROWS)
    // A grid with its columns bounded fills its width to the pixel. Others keep what does not divide at their end.
    val fills = columns == DSGridColumns.adaptive && (minColumns != null || maxColumns != null)
    Layout(items, modifier) { measurables, constraints ->
        if (measurables.isEmpty()) return@Layout layout(constraints.minWidth, constraints.minHeight) {}
        val gap = space.roundToPx()
        val bounded = constraints.hasBoundedWidth
        val widest = { measurables.maxOf { it.minIntrinsicWidth(Constraints.Infinity) } }
        val count =
            when {
                columns == DSGridColumns.adaptive ->
                    (if (bounded) adaptiveColumns(constraints.maxWidth, gap, least.roundToPx()) else measurables.size)
                        .within(minColumns, maxColumns)
                bounded -> fittingColumns(if (columns == DSGridColumns.two) 2 else 3, constraints.maxWidth, gap, widest())
                else -> if (columns == DSGridColumns.two) 2 else 3
            }
        val cell =
            if (bounded) {
                columnWidth(count, constraints.maxWidth, gap)
            } else {
                measurables.maxOf { it.maxIntrinsicWidth(Constraints.Infinity) }
            }
        val cells = if (fills && bounded) sharedWidths(count, constraints.maxWidth, gap) else List(count) { cell }
        val starts = cells.runningFold(0) { x, width -> x + width + gap }
        val rows =
            measurables.chunked(count).map { row ->
                val height = row.withIndex().maxOf { (column, item) -> item.minIntrinsicHeight(cells[column]) }
                row.mapIndexed { column, item ->
                    item.measure(Constraints(minWidth = cells[column], maxWidth = cells[column], minHeight = height))
                }
            }
        val heights = rows.map { row -> row.maxOf { it.height } }
        layout(
            width = constraints.constrainWidth(cells.sum() + gap * (count - 1)),
            height = constraints.constrainHeight(heights.sum() + gap * (rows.size - 1)),
        ) {
            var y = 0
            rows.forEachIndexed { index, row ->
                row.forEachIndexed { column, item -> item.placeRelative(starts[column], y) }
                y += heights[index] + gap
            }
        }
    }
}

private fun columnWidth(
    count: Int,
    width: Int,
    gap: Int,
): Int = ((width - gap * (count - 1)) / count).coerceAtLeast(0)

/** As many columns as fit when none is narrower than [least]. */
internal fun adaptiveColumns(
    width: Int,
    gap: Int,
    least: Int,
): Int = ((width + gap) / (least + gap)).coerceAtLeast(1)

/** This number of columns within the bounds a caller gives. The lower one counts where they contradict each other. */
internal fun Int.within(
    least: Int?,
    most: Int?,
): Int = coerceAtMost(most ?: this).coerceAtLeast(least ?: 1).coerceAtLeast(1)

/**
 * [count] widths that fill [width] with [gap] between them. What does not divide goes to the first columns a pixel each, or is taken from
 * them, as Compose shares a Row among equal weights.
 */
internal fun sharedWidths(
    count: Int,
    width: Int,
    gap: Int,
): List<Int> {
    val room = (width - gap * (count - 1)).coerceAtLeast(0)
    val share = (room / count.toFloat()).roundToInt()
    val left = room - share * count
    return List(count) { (share + if (it < abs(left)) left.sign else 0).coerceAtLeast(0) }
}

/** The [most] columns, or as many fewer as it takes for the [widest] word in an item to fit in one. */
internal fun fittingColumns(
    most: Int,
    width: Int,
    gap: Int,
    widest: Int,
): Int = (most downTo 2).firstOrNull { columnWidth(it, width, gap) >= widest } ?: 1

/** The narrowest adaptive column, in rows. */
private const val ADAPTIVE_ROWS = 2.5f
