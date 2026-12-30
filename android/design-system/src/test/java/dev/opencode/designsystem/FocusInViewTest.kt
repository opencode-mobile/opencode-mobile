package dev.opencode.designsystem

import androidx.compose.ui.geometry.Rect
import dev.opencode.designsystem.components.layout.CornerControl
import dev.opencode.designsystem.components.lists.andUnder
import dev.opencode.designsystem.components.navigation.RailBadgePlace
import dev.opencode.designsystem.components.navigation.railBadgePlace
import dev.opencode.designsystem.components.overlays.BodyRoom
import dev.opencode.designsystem.components.overlays.bodyRoom
import dev.opencode.designsystem.draw.FocusFollow
import dev.opencode.designsystem.draw.Lines
import dev.opencode.designsystem.draw.missing
import dev.opencode.designsystem.draw.nextInOrder
import dev.opencode.designsystem.draw.readAt
import dev.opencode.designsystem.draw.scrollBackTo
import org.junit.Assert.assertEquals
import org.junit.Test

/** "Keyboard focus" in the spec's README, as far as it is arithmetic. */
class FocusInViewTest {
    @Test
    fun `a scroll area moves just enough for what has focus`() {
        // In view from 0 to 400.
        assertEquals(listOf(0f, 0f, 50f, -20f), listOf(0f, 300f, 350f, -20f).map { missing(it, it + 100f, 0f, 400f) })
    }

    @Test
    fun `what is larger than the room fills it from its start`() {
        assertEquals(listOf(30f, -500f, 0f), listOf(30f, -500f, -50f).map { missing(it, it + 460f, 0f, 400f) })
        assertEquals(listOf(90f, -440f), listOf(30f, -500f).map { missing(it, it + 460f, 0f, 400f, startsHigh = true) })
    }

    @Test
    fun `a cell asks for the room that the pinned column and the header take`() {
        val cell = Rect(10f, 5f, 90f, 25f)
        assertEquals(Rect(-110f, -35f, 90f, 25f), cell.andUnder(beside = 120, above = 40, rtl = false))
        assertEquals(Rect(10f, 5f, 210f, 25f), cell.andUnder(beside = 120, above = 0, rtl = true))
    }

    @Test
    fun `a corner without a control covers nothing`() {
        assertEquals(false, CornerControl().covers(0f, 400f))
    }

    @Test
    fun `an overlay scrolls as a whole when its body has less than two touches left`() {
        assertEquals(BodyRoom(left = 96, most = 96), bodyRoom(place = 300, fixed = 204, least = 96))
        val low = bodyRoom(place = 300, fixed = 205, least = 96)
        assertEquals(95, low.left)
        assertEquals(true, low.most > 10_000)
        assertEquals(0, bodyRoom(place = 100, fixed = 205, least = 96).left)
    }

    @Test
    fun `a badge moves its glyph down and never stands above the item`() {
        // A glyph of 20 in an item 100 wide, with 8 above it.
        assertEquals(RailBadgePlace(down = 0, start = 15, top = -6), railBadgePlace(20, 18, 18, 100, 8, 2))
        assertEquals(RailBadgePlace(down = 6, start = 15, top = -14), railBadgePlace(20, 26, 26, 100, 8, 2))
    }

    @Test
    fun `a dot stands higher than a count, on the glyph's corner`() {
        assertEquals(RailBadgePlace(down = 0, start = 15, top = -1), railBadgePlace(20, 8, 8, 100, 8, 2, dot = true))
        assertEquals(4, railBadgePlace(20, 8, 8, 100, 8, 2).top)
    }

    @Test
    fun `a badge much larger than the glyph stands past its end, inside the item`() {
        assertEquals(RailBadgePlace(down = 14, start = 22, top = -22), railBadgePlace(20, 34, 34, 200, 8, 2))
        assertEquals(20, railBadgePlace(20, 40, 34, 100, 8, 2).start)
    }

    @Test
    fun `the focus of what goes is taken by what comes next, or by what came before after the last`() {
        val left = listOf("back", "search", "row", "save")
        assertEquals(listOf("row", "save", "search", "back"), nextInOrder(left, from = 2))
        assertEquals(listOf("save", "row", "search", "back"), nextInOrder(left, from = 4))
        assertEquals(left, nextInOrder(left, from = 0))
    }

    @Test
    fun `a page remembers the words at its top`() {
        val page = listOf("title" to Lines(0f, 40f), "beside" to Lines(210f, 230f), "body" to Lines(100f, 220f), "end" to Lines(300f, 320f))
        val read = readAt(page, top = 150f)
        assertEquals(listOf("body", "beside", "end"), read.map { it.first })
        assertEquals(Lines(-50f, 70f), read.first().second)
    }

    @Test
    fun `the words at the top come back to where they were`() {
        assertEquals(480, scrollBackTo(was = Lines(20f, 40f), now = Lines(500f, 520f)))
        // Scrolled past a quarter of a text that now has twice the lines.
        assertEquals(550, scrollBackTo(was = Lines(-25f, 75f), now = Lines(500f, 700f)))
    }

    @Test
    fun `only the person's own scrolling ends that what has focus stays in view`() {
        val follow = FocusFollow()
        assertEquals("nothing has the focus yet", false, follow.isOn)
        follow.starts(at = 100, most = 500)
        follow.sees(at = 100, most = 700) { 30f }
        assertEquals("the page got longer", true, follow.isOn)
        follow.sees(at = 60, most = 60) { 30f }
        assertEquals("the page got shorter and took the scroll along", true, follow.isOn)
        follow.isAt(at = 40, most = 60)
        follow.sees(at = 40, most = 60) { 30f }
        assertEquals("it scrolled by itself", true, follow.isOn)
        follow.sees(at = 45, most = 60) { ago -> 12f + ago }
        assertEquals("Compose has scrolled part of the way to it", true, follow.isOn)
        follow.sees(at = 30, most = 60) { ago -> if (ago == 0) -15f else 0f }
        assertEquals("the person has cut it off", false, follow.isOn)
        follow.sees(at = 30, most = 900) { 0f }
        assertEquals("a change of size does not bring it back", false, follow.isOn)
        follow.sees(at = 35, most = 900) { ago -> 22f + ago }
        assertEquals("nor does a part of the way back", false, follow.isOn)
        follow.sees(at = 57, most = 900) { 0f }
        assertEquals("the person has scrolled all of it into view", true, follow.isOn)
    }
}
