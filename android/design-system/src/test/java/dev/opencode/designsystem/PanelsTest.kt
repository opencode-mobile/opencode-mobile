package dev.opencode.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntRect
import dev.opencode.designsystem.components.navigation.PathFit
import dev.opencode.designsystem.components.navigation.pathFit
import dev.opencode.designsystem.components.overlays.AnchorAlign
import dev.opencode.designsystem.components.overlays.SideRooms
import dev.opencode.designsystem.components.overlays.ViewerView
import dev.opencode.designsystem.components.overlays.alignedLeft
import dev.opencode.designsystem.components.overlays.fitted
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelsTest {
    @Test
    fun `a panel goes to the side it fits on, or the larger one`() {
        val rooms = SideRooms(over = 100, under = 300)
        assertFalse("fits below as asked", rooms.isAbove(200, wanted = false))
        assertTrue("fits above as asked", rooms.isAbove(80, wanted = true))
        assertFalse("too tall for above", rooms.isAbove(200, wanted = true))
        assertFalse("fits on neither, so the larger", rooms.isAbove(300, wanted = true))
        assertTrue("the anchor is at the bottom", SideRooms(over = 300, under = 40).isAbove(200, wanted = false))
        assertEquals(300, rooms.largest)
    }

    @Test
    fun `a panel lines up in the reading direction and stays clear of the sides`() {
        val anchor = IntRect(100, 0, 140, 40)

        fun left(
            align: AnchorAlign,
            rtl: Boolean = false,
            width: Int = 80,
        ) = alignedLeft(anchor, width, room = 400, margin = 16, align = align, rtl = rtl)
        assertEquals(100, left(AnchorAlign.Start))
        assertEquals(60, left(AnchorAlign.End))
        assertEquals(80, left(AnchorAlign.Center))
        assertEquals(60, left(AnchorAlign.Start, rtl = true))
        assertEquals(100, left(AnchorAlign.End, rtl = true))
        assertEquals("clear of the left", 16, left(AnchorAlign.End, width = 200))
        assertEquals("clear of the right", 400 - 350 - 16, left(AnchorAlign.Start, width = 350))
        assertEquals("wider than the room", 16, left(AnchorAlign.Start, width = 390))
    }

    @Test
    fun `a zoom keeps its point in place and the picture over the screen`() {
        val room = Size(400f, 800f)
        val zoomed = ViewerView().zoomed(2f, Offset(100f, 50f), room)
        assertEquals(ViewerView(2f, -100f, -50f), zoomed)
        assertEquals("at most four times", 4f, ViewerView().zoomed(9f, Offset.Zero, room).zoom)
        assertEquals("never smaller than whole", ViewerView(), zoomed.zoomed(0.5f, Offset(30f, 30f), room))
        assertEquals("stops at its edge", 200f, zoomed.moved(room, room, x = 5f, y = 0f).x)
        assertEquals(zoomed, ViewerView().towards(zoomed, 1f))
    }

    @Test
    fun `a zoomed picture stops at its own edge and stays in the middle where it is smaller`() {
        val room = Size(400f, 800f)
        val wide = fitted(Size(1200f, 900f), room)
        assertEquals(Size(400f, 300f), wide)
        val twice = ViewerView().zoomed(2f, Offset(100f, 90f), room, wide)
        assertEquals("600 high in 800", ViewerView(2f, -100f, 0f), twice)
        assertEquals("no way up or down", 0f, twice.moved(room, wide, x = 0f, y = 1f).y)
        assertEquals("1200 high at most zoom", 200f, ViewerView(4f).moved(room, wide, x = 0f, y = 1f).y)
        assertEquals("without a size", room, fitted(Size.Unspecified, room))
    }

    @Test
    fun `a path loses its middle and then its first place's width`() {
        val places = listOf(50, 80, 80, 60)
        assertEquals(PathFit.Whole, pathFit(places, between = 20, more = 16, room = 330, collapsed = false))
        assertEquals(PathFit.Short, pathFit(places, between = 20, more = 16, room = 329, collapsed = false))
        assertEquals(PathFit.Short, pathFit(places, between = 20, more = 16, room = 900, collapsed = true))
        assertEquals(PathFit.Cut, pathFit(places, between = 20, more = 16, room = 150, collapsed = false))
        assertEquals("nothing between", PathFit.Whole, pathFit(listOf(50, 60), 20, 16, room = 200, collapsed = true))
        assertEquals(PathFit.Cut, pathFit(listOf(50, 60), 20, 16, room = 100, collapsed = false))
    }
}
