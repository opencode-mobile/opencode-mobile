package dev.opencode.mobile.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/** A row's second line with a tag, such as Removed from Recents (#1217). */
class OpenCodeListItemSecondLineSplitTest {
    private fun widths(
        line: Int,
        status: Int,
        tag: Int,
        available: Int,
    ) = OpenCodeListItemSecondLineSplit.widths(line, status, tag, tagMinimum = 32, available = available)

    @Test
    fun allFit_keepEveryWidth() {
        assertEquals(OpenCodeListItemSecondLineSplit.Widths(100, 80), widths(100, 50, 80, available = 300))
    }

    @Test
    fun tagIsCutBeforeTheLine() {
        assertEquals(OpenCodeListItemSecondLineSplit.Widths(100, 50), widths(100, 50, 120, available = 200))
    }

    @Test
    fun longLine_leavesTheTagItsShortestCut() {
        // 200 - 50 status - 32 minimum = 118 for the line; the tag keeps 32.
        assertEquals(OpenCodeListItemSecondLineSplit.Widths(118, 32), widths(300, 50, 120, available = 200))
    }

    @Test
    fun tagNarrowerThanTheMinimum_keepsItsOwnWidth() {
        assertEquals(OpenCodeListItemSecondLineSplit.Widths(180, 20), widths(300, 0, 20, available = 200))
    }

    @Test
    fun noRoom_givesNoWidth() {
        assertEquals(OpenCodeListItemSecondLineSplit.Widths(0, 0), widths(100, 50, 80, available = 40))
    }
}
