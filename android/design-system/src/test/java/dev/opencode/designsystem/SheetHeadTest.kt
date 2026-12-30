package dev.opencode.designsystem

import dev.opencode.designsystem.components.overlays.HeadPlaces
import dev.opencode.designsystem.components.overlays.headPlaces
import org.junit.Assert.assertEquals
import org.junit.Test

class SheetHeadTest {
    private fun places(
        start: Int = 0,
        end: Int = 60,
        word: Int = 100,
    ) = headPlaces(width = 300, start, end, word, edge = 16, gap = 8)

    @Test
    fun `the title takes the room beside the buttons`() {
        assertEquals(HeadPlaces(left = 16, width = 216, isUnder = false), places())
        assertEquals(HeadPlaces(left = 68, width = 164, isUnder = false), places(start = 60))
        assertEquals(HeadPlaces(left = 68, width = 216, isUnder = false), places(start = 60, end = 0))
    }

    @Test
    fun `a title with a word too wide for that goes under the buttons`() {
        assertEquals(HeadPlaces(left = 68, width = 164, isUnder = false), places(start = 60, word = 164))
        assertEquals(HeadPlaces(left = 16, width = 268, isUnder = true), places(start = 60, word = 165))
    }
}
