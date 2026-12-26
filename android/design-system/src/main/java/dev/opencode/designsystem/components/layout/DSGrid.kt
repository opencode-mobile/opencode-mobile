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
 * Equal columns; `adaptive` fits as many as the width allows. The items of a row are equally high. It lays out all its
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
        val count =
            when (columns) {
                DSGridColumns.two -> 2
                DSGridColumns.three -> 3
                DSGridColumns.adaptive ->
                    if (bounded) ((constraints.maxWidth + gap) / (least.roundToPx() + gap)).coerceAtLeast(1) else measurables.size
            }
        val cell =
            if (bounded) {
                ((constraints.maxWidth - gap * (count - 1)) / count).coerceAtLeast(0)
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

/** The narrowest adaptive column, in rows. */
private const val ADAPTIVE_ROWS = 2.5f
