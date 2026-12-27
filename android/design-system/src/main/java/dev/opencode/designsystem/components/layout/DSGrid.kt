package dev.opencode.designsystem.components.layout

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import dev.opencode.designsystem.theme.DSTheme

enum class DSGridColumns { two, three, adaptive }

/**
 * Equal columns; `adaptive` fits as many as the width allows, and the others have fewer where a word would not fit in one. The items of a row are equally high. It lays out all its
 * [items] at once, so it is for a screenful, not for an endless list, and an item cannot be a lazy list.
 */
@Composable
fun DSGrid(
    modifier: Modifier = Modifier,
    columns: DSGridColumns = DSGridColumns.two,
    items: @Composable () -> Unit,
) {
    val space = DSTheme.component("grid").space("gap")
    val least = DSTheme.size.row * ADAPTIVE_ROWS
    Layout(items, modifier) { measurables, constraints ->
        if (measurables.isEmpty()) return@Layout layout(constraints.minWidth, constraints.minHeight) {}
        val gap = space.roundToPx()
        val bounded = constraints.hasBoundedWidth
        val widest = { measurables.maxOf { it.minIntrinsicWidth(Constraints.Infinity) } }
        val count =
            when {
                columns == DSGridColumns.adaptive ->
                    if (bounded) ((constraints.maxWidth + gap) / (least.roundToPx() + gap)).coerceAtLeast(1) else measurables.size
                bounded -> fittingColumns(if (columns == DSGridColumns.two) 2 else 3, constraints.maxWidth, gap, widest())
                else -> if (columns == DSGridColumns.two) 2 else 3
            }
        val cell =
            if (bounded) {
                columnWidth(count, constraints.maxWidth, gap)
            } else {
                measurables.maxOf { it.maxIntrinsicWidth(Constraints.Infinity) }
            }
        val rows =
            measurables.chunked(count).map { row ->
                val height = row.maxOf { it.minIntrinsicHeight(cell) }
                row.map { it.measure(Constraints(minWidth = cell, maxWidth = cell, minHeight = height)) }
            }
        val heights = rows.map { row -> row.maxOf { it.height } }
        layout(
            width = constraints.constrainWidth(cell * count + gap * (count - 1)),
            height = constraints.constrainHeight(heights.sum() + gap * (rows.size - 1)),
        ) {
            var y = 0
            rows.forEachIndexed { index, row ->
                row.forEachIndexed { column, item -> item.placeRelative(column * (cell + gap), y) }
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

/** The [most] columns, or as many fewer as it takes for the [widest] word in an item to fit in one. */
internal fun fittingColumns(
    most: Int,
    width: Int,
    gap: Int,
    widest: Int,
): Int = (most downTo 2).firstOrNull { columnWidth(it, width, gap) >= widest } ?: 1

/** The narrowest adaptive column, in rows. */
private const val ADAPTIVE_ROWS = 2.5f
