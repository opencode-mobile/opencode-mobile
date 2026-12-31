package dev.opencode.designsystem

import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.inputs.segmentWidths
import dev.opencode.designsystem.components.layout.WindowRoom
import dev.opencode.designsystem.components.navigation.DSSplitPaneLimits
import dev.opencode.designsystem.components.navigation.DSSplitPaneState
import dev.opencode.designsystem.components.navigation.railWidth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What decides how a window's room is used, and what gives way when there is little. */
class WideTest {
    private val limits = DSSplitPaneLimits()

    @Test
    fun `a window has a rail from 600 and an expanded one from 840`() {
        val rooms = listOf(599, 600, 839, 840).map { WindowRoom.of(it.dp) }
        assertEquals(listOf(WindowRoom.Compact, WindowRoom.Medium, WindowRoom.Medium, WindowRoom.Expanded), rooms)
    }

    @Test
    fun `a rail grows with the text up to a point`() {
        assertEquals(listOf(80.dp, 80.dp, 120.dp, 128.dp), listOf(0.85f, 1f, 1.5f, 2f).map { railWidth(false, it) })
        assertEquals(listOf(280.dp, 280.dp, 360.dp), listOf(0.85f, 1f, 2f).map { railWidth(true, it) })
    }

    @Test
    fun `both panes keep their least width and one shows alone below that`() {
        assertTrue(limits.stacked(599.dp))
        assertFalse(limits.stacked(600.dp))
        assertEquals(280.dp, limits.held(100.dp, 1000.dp))
        assertEquals(680.dp, limits.held(900.dp, 1000.dp))
        assertEquals(280.dp, limits.held(360.dp, 600.dp))
    }

    @Test
    fun `a pane that had to give way gets its width back`() {
        val state = DSSplitPaneState()
        state.moveTo(500.dp, all = 1000.dp)
        assertEquals(380.dp, limits.held(state.width, 700.dp))
        assertEquals(500.dp, limits.held(state.width, 1000.dp))
    }

    @Test
    fun `moving a closed pane opens it`() {
        val state = DSSplitPaneState(closed = true)
        state.moveTo(280.dp, all = 1000.dp)
        assertFalse(state.closed)
    }

    private fun segments(
        room: Int,
        fill: Boolean = false,
    ) = segmentWidths(natural = listOf(60, 80, 40), words = listOf(60, 50, 40), room, fill, padding = 4..12, least = 48)

    @Test
    fun `segments are as wide as the widest while they fit`() {
        assertEquals(listOf(104, 104, 104), segments(400).each)
        assertEquals(listOf(133, 133, 134), segments(400, fill = true).each)
        assertEquals(12, segments(400).side)
    }

    @Test
    fun `their padding gives way first and then the shorter words make room`() {
        val tighter = segments(276)
        assertEquals(listOf(92, 92, 92), tighter.each)
        assertEquals(6, tighter.side)
        val narrow = segments(186)
        assertEquals(68, narrow.each[0])
        assertEquals(186, narrow.each.sum())
        assertEquals(4, narrow.side)
        assertFalse(narrow.stacked)
    }

    @Test
    fun `segments stand under each other when their longest words do not fit`() {
        val column = segments(170)
        assertTrue(column.stacked)
        assertEquals(listOf(104, 104, 104), column.each)
        assertEquals(listOf(170, 170, 170), segments(170, fill = true).each)
    }
}
