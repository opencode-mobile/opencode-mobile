package dev.opencode.designsystem

import androidx.compose.ui.geometry.Rect
import dev.opencode.designsystem.components.feedback.DSStatusNotice
import dev.opencode.designsystem.components.feedback.keepsFocus
import dev.opencode.designsystem.components.layout.CornerControl
import dev.opencode.designsystem.components.lists.andUnder
import dev.opencode.designsystem.components.navigation.RailBadgePlace
import dev.opencode.designsystem.components.navigation.railBadgePlace
import dev.opencode.designsystem.components.overlays.BodyRoom
import dev.opencode.designsystem.components.overlays.bodyRoom
import dev.opencode.designsystem.draw.missing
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
    fun `a badge much larger than the glyph stands past its end, inside the item`() {
        assertEquals(RailBadgePlace(down = 14, start = 22, top = -22), railBadgePlace(20, 34, 34, 200, 8, 2))
        assertEquals(20, railBadgePlace(20, 40, 34, 100, 8, 2).start)
    }

    @Test
    fun `a stack keeps the focus while it has another button`() {
        val fixed = DSStatusNotice(id = 1, title = "No connection")
        val maps = DSStatusNotice(id = 2, title = "Storage is almost full", dismissLabel = "Dismiss")
        val saved = DSStatusNotice(id = 3, title = "Saved", dismissLabel = "Dismiss")
        assertEquals(true, keepsFocus(listOf(maps, saved), gone = maps, closed = 2))
        assertEquals(false, keepsFocus(listOf(fixed, maps), gone = maps, closed = 2))
        assertEquals(true, keepsFocus(listOf(fixed, maps, DSStatusNotice(id = 4, title = "Offline")), gone = maps, closed = 1))
        assertEquals(false, keepsFocus(listOf(maps), gone = maps, closed = 1))
    }
}
