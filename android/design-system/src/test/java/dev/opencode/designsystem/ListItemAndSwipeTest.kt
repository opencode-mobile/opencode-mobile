package dev.opencode.designsystem

import dev.opencode.designsystem.components.actions.cardWidths
import dev.opencode.designsystem.components.actions.shownCards
import dev.opencode.designsystem.components.actions.stepped
import dev.opencode.designsystem.components.lists.foundIn
import org.junit.Assert.assertEquals
import org.junit.Test

class ListItemAndSwipeTest {
    @Test
    fun `a part of the title is marked only when all of it is there`() {
        assertEquals(0..2, foundIn("walk", 0..2))
        assertEquals("the last letter", 3..3, foundIn("walk", 3..3))
        listOf(null, IntRange.EMPTY, 2..1, -1..2, 2..4).forEach { assertEquals("$it", null, foundIn("walk", it)) }
    }

    @Test
    fun `cards are as wide as they need, and share what there is when that is too much`() {
        assertEquals(listOf(120), cardWidths(wanted = listOf(120), room = 384, most = 280, least = 72))
        assertEquals("one by itself is not less than its words", listOf(300), cardWidths(listOf(300), room = 384, most = 280, least = 72))
        assertEquals("and stays in the row", listOf(384), cardWidths(listOf(500), room = 384, most = 280, least = 72))
        assertEquals(listOf(100, 90), cardWidths(listOf(100, 90), room = 376, most = 280, least = 72))
        assertEquals(listOf(72, 72), cardWidths(listOf(200, 90), room = 376, most = 280, least = 72))
        assertEquals("no room at all", listOf(0), cardWidths(listOf(100), room = -8, most = 0, least = 72))
    }

    @Test
    fun `cards lie there, or grow with the room beside the row`() {
        fun shown(
            shift: Int,
            grows: Boolean,
            committed: Boolean = false,
        ) = shownCards(listOf(100, 50), shift, gap = 8, outer = 1, grows = grows, committed = committed)
        assertEquals(listOf(100, 50), shown(20, grows = false))
        assertEquals("less than the gaps", listOf(0, 0), shown(20, grows = true))
        assertEquals("half", listOf(50, 25), shown(99, grows = true))
        assertEquals("open", listOf(100, 50), shown(174, grows = true))
        assertEquals("the outermost is to be done", listOf(0, 284), shown(300, grows = false, committed = true))
    }

    @Test
    fun `an app's swipe gives less past the end and stops at rest`() {
        fun step(
            shift: Float,
            by: Float,
        ) = stepped(shift, by, leading = 0, trailing = 100, gives = 0.25f)
        assertEquals(-40f, step(-30f, -10f), 0f)
        assertEquals("only the part past the end", -105f, step(-90f, -30f), 0f)
        assertEquals("nothing on the other side", 0f, step(-10f, 30f), 0f)
        assertEquals(0f, step(0f, 30f), 0f)
        assertEquals("with both sides it stops on its way through", 0f, stepped(-10f, 30f, leading = 80, trailing = 100, gives = 0.25f), 0f)
    }
}
