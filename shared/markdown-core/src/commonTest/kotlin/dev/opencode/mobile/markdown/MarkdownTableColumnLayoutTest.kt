package dev.opencode.mobile.markdown

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MarkdownTableColumnLayoutTest {
    private val edge = MarkdownTableColumnLayout.EDGE_INSET

    private fun assertWidths(
        expected: List<Double>,
        actual: List<Double>,
    ) {
        assertEquals(expected.size, actual.size)
        expected.zip(actual).forEach { (want, got) ->
            assertTrue(abs(want - got) < 0.001, "expected $expected, got $actual")
        }
    }

    @Test
    fun oneLineTableKeepsColumnsAndGivesTheRestToTheLastColumn() {
        val widths = MarkdownTableColumnLayout.columnWidths(listOf(80.0, 80.0), listOf(100.0, 200.0), 600.0)
        assertWidths(listOf(100.0 + edge, 600.0 - 100.0 - edge), widths)
    }

    @Test
    fun longCellsWrapInsteadOfScrolling() {
        // A short label column and a long description column on a 360-wide screen: 348 inside
        // the edge insets, both columns start at the comfortable 128, and the 92 spare is split
        // by how much each would still grow (22 : 772).
        val widths = MarkdownTableColumnLayout.columnWidths(listOf(90.0, 110.0), listOf(150.0, 900.0), 360.0)
        assertWidths(listOf(128.0 + 92.0 * 22 / 794 + edge, 128.0 + 92.0 * 772 / 794 + edge), widths)
        assertEquals(360.0, widths.sum(), 0.001)
    }

    @Test
    fun manyColumnsFallBackToTheirLongestWordBeforeScrolling() {
        // Four comfortable columns (4 × 128) overflow 333, but their words (4 × 70) fit.
        val widths = MarkdownTableColumnLayout.columnWidths(List(4) { 70.0 }, List(4) { 200.0 }, 345.0)
        assertWidths(listOf(83.25 + edge, 83.25, 83.25, 83.25 + edge), widths)
    }

    @Test
    fun columnsThatCannotFitTheirWordsKeepTheirMinimumAndScroll() {
        val widths = MarkdownTableColumnLayout.columnWidths(List(6) { 100.0 }, List(6) { 300.0 }, 360.0)
        assertWidths(listOf(100.0 + edge, 100.0, 100.0, 100.0, 100.0, 100.0 + edge), widths)
    }

    @Test
    fun aVeryLongWordIsCappedSoItBreaksInsideTheCell() {
        val widths = MarkdownTableColumnLayout.columnWidths(listOf(80.0, 700.0), listOf(120.0, 700.0), 400.0)
        assertEquals(400.0, widths.sum(), 0.001)
        assertTrue(widths[1] < 300.0)
    }

    @Test
    fun narrowColumnsHaveAFloor() {
        val widths = MarkdownTableColumnLayout.columnWidths(listOf(10.0), listOf(20.0), 0.0)
        assertWidths(listOf(MarkdownTableColumnLayout.MIN_COLUMN_WIDTH + edge * 2), widths)
    }

    @Test
    fun wordBoundariesSplitOnSpacesTabsAndLineBreaksOnly() {
        assertEquals(listOf(0, 1, 2, 6, 7, 18, 19, 23), MarkdownTableColumnLayout.wordBoundaries("a long\tdescription\nhere"))
        assertEquals(listOf(1, 3), MarkdownTableColumnLayout.wordBoundaries(" ab  "))
        assertEquals(emptyList(), MarkdownTableColumnLayout.wordBoundaries(""))
        // An inline code span keeps its thin-space padding inside its word.
        assertEquals(listOf(0, 8), MarkdownTableColumnLayout.wordBoundaries("\u2009$10.04\u2009"))
    }
}
