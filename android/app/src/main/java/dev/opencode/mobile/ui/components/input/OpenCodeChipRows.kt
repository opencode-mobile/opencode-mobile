package dev.opencode.mobile.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.theme.LetterAccent
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.ui.icons.OpenCodeIcons

private val ChipRowsItemSpacing = 8.dp
private val ChipRowsRowSpacing = 8.dp
private val ChipRowsContentPadding = 16.dp

/**
 * Menu Chips, such as project filters, in up to [rows] rows that scroll sideways together. They
 * take one row while it fits the width, and more only when it does not. The children keep their
 * order and split into contiguous runs whose widths are as even as they can be
 * ([OpenCodeChipRowsSplit]). The first chip lines up with the screen's 16 dp content edge and the
 * scroll reaches the screen edges. Rows are 8 dp apart as drawn: the chips' taller touch targets
 * overlap in the gap. The rows' bounds are the chips as drawn, as on iOS, so neighbours sit
 * against the chips themselves; the touch slack above the first row and below the last spills
 * past them. [selectedIndex] is scrolled into view, centred where it can be, when the rows
 * first show and whenever it changes.
 */
@Composable
fun OpenCodeChipRows(
    selectedIndex: Int?,
    modifier: Modifier = Modifier,
    rows: Int = 2,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier = modifier) {
        val available = if (constraints.hasBoundedWidth) constraints.maxWidth else null
        ChipRowsScroll(selectedIndex = selectedIndex, rows = rows, availableWidth = available, content = content)
    }
}

@Composable
private fun ChipRowsScroll(
    selectedIndex: Int?,
    rows: Int,
    availableWidth: Int?,
    content: @Composable () -> Unit,
) {
    // A Menu Chip's touch target is taller than the chip; the rows overlap by that much.
    val touchTarget = LocalMinimumInteractiveComponentSize.current
    val touchSlack = if (touchTarget == Dp.Unspecified) 0.dp else (touchTarget - MenuChipMinHeight).coerceAtLeast(0.dp)
    val scrollState = rememberScrollState()
    val positions = remember { ChipRowsPositions() }
    LaunchedEffect(selectedIndex) {
        val index = selectedIndex ?: return@LaunchedEffect
        // Positions come from the next layout pass.
        withFrameNanos {}
        val span = positions.spans.getOrNull(index) ?: return@LaunchedEffect
        val viewport = scrollState.viewportSize
        val target =
            (span.first + (span.last - span.first) / 2 - viewport / 2)
                .coerceIn(0, scrollState.maxValue)
        // The first reveal jumps, so the rows open already showing the selection.
        if (positions.revealedOnce) scrollState.animateScrollTo(target) else scrollState.scrollTo(target)
        positions.revealedOnce = true
    }
    Layout(
        content = content,
        modifier =
            Modifier
                .selectableGroup()
                .horizontalScroll(scrollState)
                .padding(horizontal = ChipRowsContentPadding),
    ) { measurables, constraints ->
        val itemSpacing = ChipRowsItemSpacing.roundToPx()
        val rowSpacing = (ChipRowsRowSpacing - touchSlack).roundToPx()
        // Half the slack sits above each chip and half below it.
        val edgeSlack = (touchSlack / 2).roundToPx()
        val padding = ChipRowsContentPadding.roundToPx()
        val childConstraints = Constraints(maxHeight = constraints.maxHeight)
        val placeables = measurables.map { it.measure(childConstraints) }
        val split =
            OpenCodeChipRowsSplit.fitting(
                widths = placeables.map { it.width },
                spacing = itemSpacing,
                maxRows = rows,
                available = availableWidth?.let { it - 2 * padding },
            )
        val rowHeights = split.map { range -> range.maxOfOrNull { placeables[it].height } ?: 0 }
        val rowWidths = split.map { range -> OpenCodeChipRowsSplit.rowWidth(range.map { placeables[it].width }, itemSpacing) }
        val width = (rowWidths.maxOrNull() ?: 0).coerceAtLeast(constraints.minWidth)
        val rowsHeight = rowHeights.sum() + rowSpacing * (split.size - 1).coerceAtLeast(0)
        val height =
            (rowsHeight - 2 * edgeSlack)
                .coerceAtLeast(0)
                .coerceIn(constraints.minHeight, constraints.maxHeight)
        val spans = arrayOfNulls<IntRange>(placeables.size)
        layout(width, height) {
            var y = -edgeSlack
            split.forEachIndexed { row, range ->
                var x = 0
                range.forEach { index ->
                    val placeable = placeables[index]
                    placeable.placeRelative(x, y + (rowHeights[row] - placeable.height) / 2)
                    // In scroll content coordinates, which include the leading padding.
                    spans[index] = (padding + x)..(padding + x + placeable.width)
                    x += placeable.width + itemSpacing
                }
                y += rowHeights[row] + rowSpacing
            }
            positions.spans = spans.map { it ?: 0..0 }
        }
    }
}

/** Where each chip sits along the scroll; written by layout, read to reveal the selection. */
private class ChipRowsPositions {
    var spans: List<IntRange> = emptyList()
    var revealedOnce = false
}

/** How [OpenCodeChipRows] splits its chips into rows. */
object OpenCodeChipRowsSplit {
    /**
     * Index ranges of each row for chips of [widths], in order, separated by [spacing]: at most
     * [rows] contiguous, non-empty rows, chosen so the widest row is as narrow as it can be. On a
     * tie the earlier rows take more chips. No chips is no rows; one chip is one row.
     */
    fun rows(
        widths: List<Int>,
        spacing: Int,
        rows: Int = 2,
    ): List<IntRange> {
        val count = widths.size
        val rowCount = rows.coerceAtLeast(1).coerceAtMost(count)
        if (rowCount == 0) return emptyList()
        val prefix = IntArray(count + 1)
        widths.forEachIndexed { index, width -> prefix[index + 1] = prefix[index] + width }

        fun width(
            from: Int,
            to: Int,
        ): Int = prefix[to] - prefix[from] + spacing * (to - from - 1)
        // best[r][i]: narrowest widest row for the first i chips in r rows; cut[r][i] starts the last row.
        val best = Array(rowCount + 1) { IntArray(count + 1) { Int.MAX_VALUE } }
        val cut = Array(rowCount + 1) { IntArray(count + 1) }
        best[0][0] = 0
        for (r in 1..rowCount) {
            for (i in r..count) {
                // From the latest start down, so a tie keeps the last row shortest.
                for (j in i - 1 downTo r - 1) {
                    val before = best[r - 1][j]
                    if (before == Int.MAX_VALUE) continue
                    val candidate = maxOf(before, width(j, i))
                    if (candidate < best[r][i]) {
                        best[r][i] = candidate
                        cut[r][i] = j
                    }
                }
            }
        }
        val ranges = ArrayList<IntRange>(rowCount)
        var end = count
        for (r in rowCount downTo 1) {
            val start = cut[r][end]
            ranges.add(start until end)
            end = start
        }
        return ranges.reversed()
    }

    /**
     * [rows] for the fewest rows, up to [maxRows], whose widest row fits [available]; [maxRows]
     * rows when none fits or [available] is unknown.
     */
    fun fitting(
        widths: List<Int>,
        spacing: Int,
        maxRows: Int,
        available: Int?,
    ): List<IntRange> {
        if (available != null) {
            for (count in 1 until maxRows.coerceAtLeast(1)) {
                val split = rows(widths, spacing, count)
                if (split.all { range -> rowWidth(range.map { widths[it] }, spacing) <= available }) return split
            }
        }
        return rows(widths, spacing, maxRows)
    }

    /** Width of one row of chips of [widths] separated by [spacing]. */
    fun rowWidth(
        widths: List<Int>,
        spacing: Int,
    ): Int = if (widths.isEmpty()) 0 else widths.sum() + spacing * (widths.size - 1)
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeChipRowsPreview() {
    OpenCodeTheme(darkTheme = true) {
        OpenCodeChipRows(selectedIndex = 3) {
            OpenCodeMenuChip(
                title = "All",
                onClick = {},
                leading = OpenCodeMenuChipLeading.Icon(OpenCodeIcons.Widgets),
                variant = OpenCodeMenuChipVariant.Choice,
            )
            listOf("acme-invoices", "billing-service", "docs", "mobile-app", "infra").forEachIndexed { index, title ->
                OpenCodeMenuChip(
                    title = title,
                    onClick = {},
                    leading =
                        OpenCodeMenuChipLeading.Letter(
                            title.first().uppercaseChar(),
                            LetterAccent.entries[index % LetterAccent.entries.size],
                        ),
                    selected = index == 2,
                    variant = OpenCodeMenuChipVariant.Choice,
                )
            }
        }
    }
}
