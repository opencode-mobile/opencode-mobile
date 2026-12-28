package dev.opencode.designsystem

import dev.opencode.designsystem.components.layout.FloatingStack
import dev.opencode.designsystem.components.layout.centerGoesAbove
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingPlacesTest {
    private fun stack(
        bar: Int = 40,
        start: Int = 50,
        center: Int = 30,
        end: Int = 60,
        above: Boolean = false,
        rise: Int? = null,
    ) = FloatingStack(floor = 900, first = 16, gap = 8, bar, start, center, end, above, rise)

    @Test
    fun `the row stands lowest and the corners and the middle on one line over it`() {
        val all = stack()
        assertEquals(844, all.barTop)
        assertEquals(listOf(836, 836, 836), listOf(all.startTop + 50, all.centerTop + 30, all.endTop + 60))
        assertEquals(all.endTop, all.top(edge = null))
    }

    @Test
    fun `without a row the corners stand on the bar themselves`() {
        assertEquals(884, stack(bar = 0).startTop + 50)
    }

    @Test
    fun `a middle that does not fit goes over the higher corner`() {
        val all = stack(above = true)
        assertEquals(all.endTop - 8, all.centerTop + 30)
        assertTrue(centerGoesAbove(start = 50, center = 200, end = 60, room = 330, gap = 8))
        assertFalse(centerGoesAbove(start = 50, center = 190, end = 60, room = 330, gap = 8))
        assertFalse(centerGoesAbove(start = 0, center = 330, end = 0, room = 330, gap = 8))
    }

    @Test
    fun `a row with a field stands on the keyboard and hides what it covers`() {
        val typed = stack(rise = 500)
        assertEquals(452, typed.barTop)
        assertTrue(typed.hides(typed.startTop, 50, edge = 500))
        assertEquals(452, typed.top(edge = 500))
    }

    @Test
    fun `without a field the keyboard covers all of them`() {
        assertNull(stack().top(edge = 500))
    }

    @Test
    fun `nothing in the places takes no room`() {
        assertNull(stack(bar = 0, start = 0, center = 0, end = 0).top(edge = null))
    }
}
