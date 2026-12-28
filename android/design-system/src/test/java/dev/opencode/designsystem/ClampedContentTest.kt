package dev.opencode.designsystem

import dev.opencode.designsystem.components.data.Clamp
import dev.opencode.designsystem.components.data.isTooLong
import dev.opencode.designsystem.components.data.lastWholeLine
import dev.opencode.designsystem.draw.Lines
import dev.opencode.designsystem.draw.inLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClampedContentTest {
    @Test
    fun `content hardly taller than the cut shows whole`() {
        assertEquals(listOf(false, false, true), listOf(100, 124, 125).map { isTooLong(it, limit = 100, spare = 24) })
    }

    @Test
    fun `it shows as much as it is open`() {
        val clamp = Clamp(startsOpen = false)
        clamp.measured(300, limit = 100, spare = 24, byLines = false)
        assertEquals(100, clamp.shown())
        assertTrue(clamp.hides(150f))
        assertFalse(clamp.hides(100f))
        clamp.open = 0.5f
        assertEquals(200, clamp.shown())
        clamp.open = 1f
        assertEquals(300, clamp.shown())
        assertFalse(clamp.hides(300f))
    }

    @Test
    fun `short content is never cut`() {
        val clamp = Clamp(startsOpen = false)
        clamp.measured(110, limit = 100, spare = 24, byLines = true)
        assertEquals(110, clamp.shown())
        assertFalse(clamp.isCut)
    }

    @Test
    fun `a plain cut ends at the last whole line`() {
        val text = Lines(0f, 200f).inLines(20f)
        assertEquals(10, text.size)
        assertEquals(80, lastWholeLine(text, limit = 95))
        assertEquals(100, lastWholeLine(text, limit = 100))
        assertEquals(95, lastWholeLine(emptyList(), limit = 95))
    }

    @Test
    fun `a plain cut goes through no line of two columns`() {
        // One column has long lines, so there is a place where neither is cut.
        val lines = listOf(Lines(0f, 40f), Lines(40f, 80f), Lines(0f, 20f), Lines(20f, 40f), Lines(40f, 60f), Lines(60f, 80f))
        assertEquals(40, lastWholeLine(lines, limit = 70))
    }

    @Test
    fun `the cut follows the lines once they have their places`() {
        val clamp = Clamp(startsOpen = false)
        repeat(2) {
            clamp.measured(300, limit = 95, spare = 24, byLines = true)
            clamp.placed { Lines(0f, 300f).inLines(20f) }
        }
        assertEquals(80, clamp.shown())
    }
}
