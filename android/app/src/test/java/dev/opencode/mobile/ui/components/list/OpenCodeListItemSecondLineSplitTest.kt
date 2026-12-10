package dev.opencode.mobile.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** A row's second line with a tag, such as Removed from Recents (#1217). */
class OpenCodeListItemSecondLineSplitTest {
    private fun widths(
        line: Int,
        status: Int,
        tag: Int,
        available: Int,
    ) = OpenCodeListItemSecondLineSplit.widths(line, status, tag, tagGap = 8, lineMinimum = 48, available = available)

    @Test
    fun allFit_keepEveryWidth() {
        assertEquals(OpenCodeListItemSecondLineSplit.Widths(100, 80), widths(100, 50, 80, available = 300))
    }

    @Test
    fun lineIsCutBeforeTheTag() {
        // 300 - 50 status - 8 gap - 120 tag = 122 for the line; the tag stays whole.
        assertEquals(OpenCodeListItemSecondLineSplit.Widths(122, 120), widths(300, 50, 120, available = 300))
    }

    @Test
    fun lineAtTheMinimum_keepsTheWholeTag() {
        // 50 status + 8 gap + 120 tag + 48 line = 226.
        assertEquals(OpenCodeListItemSecondLineSplit.Widths(48, 120), widths(300, 50, 120, available = 226))
    }

    @Test
    fun lineBelowTheMinimum_dropsTheTagAndGivesTheLineItsRoom() {
        val result = widths(300, 50, 120, available = 225)
        assertFalse(result.showsTag)
        assertEquals(OpenCodeListItemSecondLineSplit.Widths(175, 0), result)
    }

    @Test
    fun lineShorterThanTheMinimum_keepsTheTagWhileItsOwnWidthFits() {
        assertEquals(OpenCodeListItemSecondLineSplit.Widths(30, 120), widths(30, 50, 120, available = 208))
        assertEquals(OpenCodeListItemSecondLineSplit.Widths(30, 0), widths(30, 50, 120, available = 207))
    }

    @Test
    fun noRoom_givesNoWidth() {
        assertEquals(OpenCodeListItemSecondLineSplit.Widths(0, 0), widths(100, 50, 80, available = 40))
    }
}
