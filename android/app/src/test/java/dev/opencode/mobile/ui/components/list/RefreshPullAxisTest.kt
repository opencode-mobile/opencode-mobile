package dev.opencode.mobile.ui.components.list

import dev.opencode.mobile.ui.components.RefreshPullAxis
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshPullAxisTest {
    private fun axis() = RefreshPullAxis(holdPx = 60f, slopPx = 20f).also { it.down() }

    @Test
    fun aStraightPullRefreshesAfterTheHold() {
        val axis = axis()
        axis.move(0f, 40f)
        assertFalse(axis.pullsToRefresh)
        axis.move(2f, 30f)
        assertTrue(axis.pullsToRefresh)
    }

    @Test
    fun aSidewaysSwipeNeverRefreshes() {
        val axis = axis()
        assertTrue(axis.move(-40f, 5f))
        axis.move(-200f, 80f)
        assertFalse(axis.pullsToRefresh)
    }

    @Test
    fun aPullThatTurnsSidewaysStopsRefreshingForTheRestOfTheTouch() {
        val axis = axis()
        axis.move(-5f, 80f)
        assertTrue(axis.pullsToRefresh)
        assertTrue(axis.move(-300f, 20f))
        assertFalse(axis.pullsToRefresh)
        // Coming back down does not undo it.
        axis.move(0f, 400f)
        assertFalse(axis.pullsToRefresh)
    }

    @Test
    fun jitterUnderTheSlopStaysDownward() {
        val axis = axis()
        assertFalse(axis.move(-15f, 2f))
        axis.move(0f, 70f)
        assertTrue(axis.pullsToRefresh)
    }

    @Test
    fun aNewTouchStartsOver() {
        val axis = axis()
        axis.move(-100f, 0f)
        axis.down()
        axis.move(0f, 70f)
        assertTrue(axis.pullsToRefresh)
    }
}
