package dev.opencode.designsystem.playground.tool

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BubblePlacesTest {
    private val phone = BubbleRoom(width = 402f, height = 900f, top = 50f, bottom = 24f)

    private fun assertNear(
        expected: Offset,
        actual: Offset,
    ) = assertTrue("$expected, was $actual", (expected - actual).getDistance() < 0.01f)

    @Test
    fun `it starts at the end of the lines, two thirds down`() {
        assertNear(Offset(362f, 600f), phone.rest(BubblePlace(), rtl = false))
        assertNear(Offset(40f, 600f), phone.rest(BubblePlace(), rtl = true))
    }

    @Test
    fun `a dropped bubble goes to the nearer side and keeps its height`() {
        assertEquals(BubblePlace(atEnd = false, share = 0.5f), phone.dropped(Offset(200f, 450f), rtl = false))
        assertEquals(BubblePlace(atEnd = true, share = 0.5f), phone.dropped(Offset(202f, 450f), rtl = false))
        assertEquals(BubblePlace(atEnd = true, share = 0.5f), phone.dropped(Offset(200f, 450f), rtl = true))
        listOf(true, false).forEach { assertTrue(phone.dropped(Offset(201f, 450f), it).atEnd) }
    }

    @Test
    fun `it stays clear of the system's bars and of a camera at the side`() {
        val top = phone.dropped(Offset(10f, 0f), rtl = false)
        assertNear(Offset(40f, 82f), phone.rest(top, rtl = false))
        val bottom = phone.dropped(Offset(10f, 900f), rtl = false)
        assertNear(Offset(40f, 844f), phone.rest(bottom, rtl = false))
        val turned = BubbleRoom(width = 900f, height = 402f, left = 50f, right = 30f, bottom = 24f)
        assertNear(Offset(830f, 268f), turned.rest(BubblePlace(), rtl = false))
        assertNear(Offset(90f, 268f), turned.rest(BubblePlace(), rtl = true))
    }

    @Test
    fun `the keyboard and a turn move it, and what is remembered brings it back`() {
        val place = BubblePlace(atEnd = false, share = 0.8f)
        assertNear(Offset(40f, 720f), phone.rest(place, rtl = false))
        assertNear(Offset(40f, 568f), phone.copy(bottom = 300f).rest(place, rtl = false))
        assertNear(Offset(40f, 320f), BubbleRoom(900f, 400f).rest(place, rtl = false))
        assertNear(Offset(40f, 720f), phone.rest(place, rtl = false))
    }

    @Test
    fun `a window with no room for it keeps it at the top`() {
        assertEquals(82f, phone.copy(bottom = 840f).rest(BubblePlace(), rtl = false).y)
    }

    @Test
    fun `the panel opens above, or below when only that has room`() {
        val centre = phone.rest(BubblePlace(), rtl = false)
        assertEquals(Rect(66f, 268f, 386f, 568f), phone.panel(centre, tall = 300f))
        val high = phone.rest(BubblePlace(atEnd = false, share = 0f), rtl = false)
        assertEquals(Rect(16f, 114f, 336f, 414f), phone.panel(high, tall = 300f))
    }

    @Test
    fun `in a low window it opens beside the bubble, inside the window`() {
        val turned = BubbleRoom(width = 900f, height = 402f, top = 24f, bottom = 24f)
        val end = turned.rest(BubblePlace(), rtl = false)
        assertEquals(Rect(508f, 70f, 828f, 370f), turned.panel(end, tall = 300f))
        val start = turned.rest(BubblePlace(), rtl = true)
        assertEquals(Rect(72f, 32f, 392f, 370f), turned.panel(start, tall = 600f))
    }

    @Test
    fun `with no room anywhere it scrolls on the side that has more`() {
        val small = BubbleRoom(width = 320f, height = 500f, top = 24f, bottom = 24f)
        assertEquals(288f, small.panelWidth)
        val low = small.rest(BubblePlace(share = 0.6f), rtl = false)
        assertEquals(Rect(16f, 32f, 304f, 268f), small.panel(low, tall = 600f))
        val high = small.rest(BubblePlace(share = 0.4f), rtl = false)
        assertEquals(Rect(16f, 232f, 304f, 468f), small.panel(high, tall = 600f))
    }
}
