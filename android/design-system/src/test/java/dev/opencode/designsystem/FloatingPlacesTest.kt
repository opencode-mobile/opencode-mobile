package dev.opencode.designsystem

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.layout.DSScreenScaffoldWashReach
import dev.opencode.designsystem.components.layout.FloatingStack
import dev.opencode.designsystem.components.layout.centerGoesAbove
import dev.opencode.designsystem.components.layout.on
import dev.opencode.designsystem.components.layout.pageRadius
import dev.opencode.designsystem.components.layout.rowReach
import dev.opencode.designsystem.components.layout.sidePlace
import dev.opencode.designsystem.theme.DSTheme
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
    fun `a row that scrolls in a floating place runs to the edge of the screen where nothing stands before it`() {
        assertEquals("alone", 16 to 16, rowReach(index = 0, count = 1, margin = 16))
        assertEquals("after a round button", 0 to 16, rowReach(index = 1, count = 2, margin = 16))
        assertEquals("before one", 16 to 0, rowReach(index = 0, count = 2, margin = 16))
        assertEquals("between two", 0 to 0, rowReach(index = 1, count = 3, margin = 16))
    }

    @Test
    fun `a start button at the side has its middle three fifths of the way down between the bars`() {
        assertEquals(100 + 480 - 20, sidePlace(topBar = 100, bottomBar = 900, height = 40))
    }

    @Test
    fun `without a Top Bar a start button at the side is measured from under the status bar`() {
        assertEquals(50 + 510 - 20, sidePlace(topBar = 0, bottomBar = 900, height = 40, statusBar = 50))
        // A Top Bar has the status bar in its own height.
        assertEquals(100 + 480 - 20, sidePlace(topBar = 100, bottomBar = 900, height = 40, statusBar = 50))
    }

    @Test
    fun `a wash goes as far as asked`() {
        assertEquals(listOf(320.dp, 240.dp, 915.dp), DSScreenScaffoldWashReach.entries.map { it.on(915.dp) })
    }

    @Test
    fun `the corners of a page are round only under a bar of another colour and without a wash`() {
        fun radius(
            underSurface: Boolean,
            isWashed: Boolean,
        ): Dp {
            var radius = 0.dp
            compose {
                DSTheme(sampleStyle().withSettings(mapOf("screenScaffold" to mapOf("pageRadius" to "lg"))), dark = false) {
                    radius = DSTheme.component("screenScaffold").pageRadius(underSurface, isWashed)
                }
            }
            return radius
        }
        assertEquals(sampleStyle().shape.lg, radius(underSurface = true, isWashed = false))
        assertEquals(
            listOf(0.dp, 0.dp),
            listOf(radius(underSurface = false, isWashed = false), radius(underSurface = true, isWashed = true)),
        )
    }

    @Test
    fun `nothing in the places takes no room`() {
        assertNull(stack(bar = 0, start = 0, center = 0, end = 0).top(edge = null))
    }
}
