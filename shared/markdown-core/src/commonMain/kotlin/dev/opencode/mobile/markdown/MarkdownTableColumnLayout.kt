package dev.opencode.mobile.markdown

/**
 * How a chat markdown table shares the width it is given between its columns, the way a
 * browser's automatic table layout does: columns wrap their text to fit the width before the
 * table scrolls sideways. Both apps measure their own text and call [columnWidths], so the
 * platforms size columns alike.
 *
 * Widths are in the caller's unit (dp on Android, points on iOS). Columns are [CELL_GUTTER]
 * apart: a cell pads each side by half of it, and the first and last cells pad their outer side
 * by [EDGE_INSET] more, so text sits a full gutter from the table border.
 */
object MarkdownTableColumnLayout {
    /** Space between two columns' text; each cell pads each side by half of it. */
    const val CELL_GUTTER: Double = 12.0

    /** Extra padding on the outer side of the first and last column. */
    const val EDGE_INSET: Double = 6.0

    /** Narrowest column, in the caller's unit. */
    const val MIN_COLUMN_WIDTH: Double = 64.0

    /**
     * Largest share of the available width one column's longest word may claim as its minimum.
     * A longer word breaks inside the cell instead of pushing the table into a sideways scroll.
     */
    const val MAX_WORD_SHARE: Double = 0.45

    /**
     * Width a wrapping column gets before spare width is shared out, when every column can have
     * it. A column whose one-line width is smaller keeps that width.
     */
    const val COMFORTABLE_COLUMN_WIDTH: Double = 128.0

    /**
     * Column widths for a table [available] wide.
     *
     * [minWidths] is each column's widest unbreakable word plus [CELL_GUTTER], [maxWidths] its
     * widest cell laid out on one line plus [CELL_GUTTER]. The two lists have the same size. The
     * returned widths include the [EDGE_INSET]s on the first and last column, so they add up to
     * [available] whenever the table fits.
     *
     * - Everything fits on one line: each column keeps its one-line width and the last column
     *   takes the rest, so a short table reads as pairs instead of spreading across the screen.
     * - Otherwise, if every column fits its longest word: each column gets its minimum plus a
     *   share of the rest in proportion to how much it would grow on one line, so long cells
     *   wrap and short ones stay on one line. The minimum is raised to
     *   [COMFORTABLE_COLUMN_WIDTH] (or the one-line width, if smaller) when all columns fit that.
     * - Otherwise each column gets its minimum, and the table is wider than [available].
     *
     * A non-positive [available] (not measured yet) returns the one-line widths.
     */
    fun columnWidths(
        minWidths: List<Double>,
        maxWidths: List<Double>,
        available: Double,
    ): List<Double> {
        require(minWidths.size == maxWidths.size) { "minWidths and maxWidths differ in size" }
        if (minWidths.isEmpty()) return emptyList()
        val inner = innerWidths(minWidths, maxWidths, available - EDGE_INSET * 2)
        return inner.mapIndexed { index, width ->
            width + (if (index == 0) EDGE_INSET else 0.0) + (if (index == inner.lastIndex) EDGE_INSET else 0.0)
        }
    }

    private fun innerWidths(
        minWidths: List<Double>,
        maxWidths: List<Double>,
        available: Double,
    ): List<Double> {
        val wordCap = if (available > 0) maxOf(MIN_COLUMN_WIDTH, available * MAX_WORD_SHARE) else Double.MAX_VALUE
        val maxes = maxWidths.map { maxOf(MIN_COLUMN_WIDTH, it) }
        val wordMins =
            minWidths.mapIndexed { index, width ->
                width.coerceIn(MIN_COLUMN_WIDTH, maxOf(MIN_COLUMN_WIDTH, minOf(wordCap, maxes[index])))
            }
        if (available <= 0) return maxes

        val maxTotal = maxes.sum()
        if (maxTotal <= available) {
            return maxes.mapIndexed { index, max -> if (index == maxes.lastIndex) max + available - maxTotal else max }
        }
        // Prefer giving every column room for a short phrase, so a label column next to a long
        // description wraps once instead of putting each word on its own line.
        val comfortableMins =
            wordMins.mapIndexed { index, min -> maxOf(min, minOf(COMFORTABLE_COLUMN_WIDTH, maxes[index])) }
        val mins = if (comfortableMins.sum() <= available) comfortableMins else wordMins
        val minTotal = mins.sum()
        if (minTotal >= available) return mins

        val spare = available - minTotal
        val growth = maxes.zip(mins) { max, min -> max - min }
        val growthTotal = growth.sum()
        return mins.mapIndexed { index, min ->
            if (growthTotal > 0) min + spare * growth[index] / growthTotal else min + spare / mins.size
        }
    }

    /**
     * Where the words of a cell's rendered text start and end, as UTF-16 offsets in pairs:
     * `[start0, end0, start1, end1, …]`, end exclusive. Words are split at spaces, tabs and line
     * breaks only, so an inline code span's thin-space padding stays part of its word. Callers
     * measure each range in the cell's own styling and take the widest as the column's
     * unbreakable minimum.
     */
    fun wordBoundaries(text: String): List<Int> {
        val bounds = mutableListOf<Int>()
        var start = -1
        text.forEachIndexed { index, char ->
            val breaks = char == ' ' || char == '\n' || char == '\t'
            if (breaks && start >= 0) {
                bounds += start
                bounds += index
                start = -1
            } else if (!breaks && start < 0) {
                start = index
            }
        }
        if (start >= 0) {
            bounds += start
            bounds += text.length
        }
        return bounds
    }
}
