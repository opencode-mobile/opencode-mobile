package dev.opencode.designsystem

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.navigation.DSSplitPaneLimits
import dev.opencode.designsystem.components.navigation.DSSplitPaneState
import dev.opencode.designsystem.components.navigation.OpenAtStart
import dev.opencode.designsystem.components.navigation.ToldPane
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** How far the divider of a Split Pane goes, where it comes to rest, and what its caller hears of it. */
class SplitPaneTest {
    private val style = openCodeOver("""{ "between": { "splitPane": { "most": 480, "leastSecond": 0, "closeAt": 220 } } }""")

    private fun size(key: String): Dp = checkNotNull(style.between("splitPane", key)).dp

    private val limits = DSSplitPaneLimits(most = size("most"), leastSecond = size("leastSecond"), closeAt = size("closeAt"))
    private val heard = mutableListOf<Pair<Dp, Boolean>>()

    /** A pane whose caller keeps its width and whether it is closed. */
    private fun kept(
        width: Dp,
        closed: Boolean = false,
    ): DSSplitPaneState {
        val told = mutableStateOf(ToldPane(width, closed, null))

        fun hear(
            width: Dp,
            closed: Boolean,
        ) {
            heard += width to closed
            told.value = ToldPane(width, closed, ::hear)
        }
        told.value = ToldPane(width, closed, ::hear)
        return DSSplitPaneState().also { it.told = told }
    }

    @Test
    fun `a pane with limits of an app's own is 280 to 480 wide and closes under 220, however wide the window`() {
        assertEquals(DSSplitPaneLimits(280.dp, 480.dp, 0.dp, 220.dp), limits)
        assertTrue(limits.standAlone)
        listOf(700.dp, 840.dp, 1200.dp, Dp.Infinity).forEach { all ->
            assertEquals(280.dp, limits.held(100.dp, all))
            assertEquals(360.dp, limits.held(360.dp, all))
            assertEquals(480.dp, limits.held(900.dp, all))
        }
    }

    @Test
    fun `a pane that goes with the finger rests where the app's own rule put it`() {
        for (before in listOf(280, 360, 480)) {
            for (to in 0..700) {
                val state = kept(before.dp)
                state.drag(to.dp, Dp.Infinity, limits, follows = true)
                assertEquals("under the finger", minOf(to, 480).dp, state.width)
                assertFalse("open while it is held", state.closed)
                state.letGo()
                val expected = if (to < 220) before.dp to true else to.coerceIn(280, 480).dp to false
                assertEquals("$before to $to", expected, state.width to state.closed)
            }
        }
    }

    @Test
    fun `the caller hears once of each thing, and nothing when nothing changed`() {
        val state = kept(360.dp)
        listOf(300.dp, 200.dp, 340.dp).forEach { state.drag(it, Dp.Infinity, limits, follows = true) }
        assertEquals(emptyList<Pair<Dp, Boolean>>(), heard)
        state.letGo()
        assertEquals(listOf(340.dp to false), heard)
        state.drag(340.dp, Dp.Infinity, limits, follows = true)
        state.letGo()
        assertEquals(1, heard.size)
        state.toggle(limits)
        state.toggle(limits)
        assertEquals(listOf(340.dp to false, 340.dp to true, 340.dp to false), heard)
    }

    @Test
    fun `a drag that is taken away changes nothing`() {
        val state = kept(400.dp)
        state.drag(100.dp, Dp.Infinity, limits, follows = true)
        state.forgetDrag()
        state.letGo()
        assertEquals(400.dp to false, state.width to state.closed)
        assertEquals(emptyList<Pair<Dp, Boolean>>(), heard)
    }

    @Test
    fun `a pane that does not go with the finger closes under it, at half its least width`() {
        val state = DSSplitPaneState()
        state.drag(141.dp, 1000.dp)
        assertEquals(280.dp to false, state.width to state.closed)
        state.drag(139.dp, 1000.dp)
        assertTrue(state.closed)
        state.drag(500.dp, 1000.dp)
        state.letGo()
        assertEquals(500.dp to false, state.width to state.closed)
    }

    @Test
    fun `a pane that may be seen past its outer side is still cut at the other pane`() {
        fun frame(direction: LayoutDirection) = OpenAtStart.createOutline(Size(300f, 800f), direction, Density(1f)).bounds
        assertEquals(Rect(-300f, 0f, 300f, 800f), frame(LayoutDirection.Ltr))
        assertEquals(Rect(0f, 0f, 600f, 800f), frame(LayoutDirection.Rtl))
    }

    @Test
    fun `a stored width outside the limits is brought inside when the pane is closed`() {
        val state = kept(640.dp)
        state.toggle(limits)
        assertEquals(listOf(480.dp to true), heard)
    }
}
