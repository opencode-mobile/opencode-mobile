package dev.opencode.mobile.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenCodeSwipeToRemoveTest {
    private val cap = 80f

    @Test
    fun blockedTravel_isZeroAtRestAndForADragTowardTheEnd() {
        assertEquals(0f, blockedSwipeTravel(0f, cap))
        assertEquals(0f, blockedSwipeTravel(-40f, cap))
    }

    @Test
    fun blockedTravel_followsTheFingerAtFirstThenResists() {
        val small = blockedSwipeTravel(4f, cap)
        assertTrue("near the finger at first: $small", small > 3.8f && small <= 4f)
        val atCap = blockedSwipeTravel(cap, cap)
        assertTrue("well behind the finger by then: $atCap", atCap < cap * 0.7f)
    }

    @Test
    fun blockedTravel_neverReachesTheCapOrTheArmThreshold() {
        var last = 0f
        for (drag in 1..2_000 step 7) {
            val travel = blockedSwipeTravel(drag.toFloat(), cap)
            assertTrue(travel >= last)
            assertTrue(travel <= cap)
            last = travel
        }
        // 96 dp arms a removable row; a blocked one stays short of it.
        assertTrue(last < 96f)
    }

    @Test
    fun armed_atTheReleaseThresholdTowardTheStart() {
        val threshold = 96f
        assertFalse(isSwipeToRemoveArmed(0f, threshold))
        assertFalse(isSwipeToRemoveArmed(-95f, threshold))
        assertTrue(isSwipeToRemoveArmed(-96f, threshold))
        assertTrue(isSwipeToRemoveArmed(-120f, threshold))
        assertFalse(isSwipeToRemoveArmed(120f, threshold))
    }

    @Test
    fun release_removesAnArmedRowWhateverTheVelocity() {
        val threshold = 96f
        // The finger stopped before lifting.
        assertTrue(swipeToRemoveReleases(-150f, 0f, threshold))
        // The finger eased back a little but the row still shows armed.
        assertTrue(swipeToRemoveReleases(-150f, 300f, threshold))
        assertTrue(swipeToRemoveReleases(-96f, 0f, threshold))
    }

    @Test
    fun release_keepsAnUnarmedRowWithoutAFling() {
        val threshold = 96f
        assertFalse(swipeToRemoveReleases(-95f, 0f, threshold))
        assertFalse(swipeToRemoveReleases(-60f, -100f, threshold))
        assertFalse(swipeToRemoveReleases(-60f, 2_000f, threshold))
    }

    @Test
    fun release_removesAShortRowFlungFarEnough() {
        val threshold = 96f
        assertTrue(swipeToRemoveReleases(-40f, -3_000f, threshold))
        assertFalse(swipeToRemoveReleases(0f, -200f, threshold))
    }

    @Test
    fun stage_withoutAShortAction_armsRemovingAtTheThreshold() {
        val threshold = 96f
        assertEquals(SwipeStage.Idle, swipeStage(-95f, threshold, fullAt = null))
        assertEquals(SwipeStage.Remove, swipeStage(-96f, threshold, fullAt = null))
        assertEquals(SwipeStage.Remove, swipeStage(-400f, threshold, fullAt = null))
    }

    @Test
    fun stage_withAShortAction_armsItFirstThenRemovingPastHalfTheRow() {
        val threshold = 96f
        val fullAt = swipeFullAt(rowWidth = 400f)
        assertEquals(200f, fullAt)
        assertEquals(threshold, swipeShortThreshold(fullAt, threshold, minSpan = 48f))
        assertEquals(SwipeStage.Idle, swipeStage(-60f, threshold, fullAt))
        assertEquals(SwipeStage.Short, swipeStage(-96f, threshold, fullAt))
        assertEquals(SwipeStage.Short, swipeStage(-199f, threshold, fullAt))
        assertEquals(SwipeStage.Remove, swipeStage(-200f, threshold, fullAt))
        // Pulling back under the threshold cancels.
        assertEquals(SwipeStage.Idle, swipeStage(-95f, threshold, fullAt))
    }

    @Test
    fun narrowRow_switchesToRemovingAtHalfAndArmsTheShortActionSooner() {
        val threshold = 96f
        // 200 wide: removing takes over at 100, so the short action arms at 52, keeping 48.
        val fullAt = swipeFullAt(rowWidth = 200f)
        assertEquals(100f, fullAt)
        val shortAt = swipeShortThreshold(fullAt, threshold, minSpan = 48f)
        assertEquals(52f, shortAt)
        assertEquals(SwipeStage.Idle, swipeStage(-51f, shortAt, fullAt))
        assertEquals(SwipeStage.Short, swipeStage(-52f, shortAt, fullAt))
        assertEquals(SwipeStage.Short, swipeStage(-99f, shortAt, fullAt))
        assertEquals(SwipeStage.Remove, swipeStage(-100f, shortAt, fullAt))
    }

    @Test
    fun shortThreshold_neverDropsUnderHalfOfFullAt_andNeverArmsUnmeasured() {
        // 120 wide: removing at 60; 60 - 48 would arm at 12, so the short action arms at 30.
        assertEquals(30f, swipeShortThreshold(swipeFullAt(120f), 96f, 48f))
        // A wide row keeps the usual threshold.
        assertEquals(96f, swipeShortThreshold(swipeFullAt(1_000f), 96f, 48f))
        // Before the row is measured nothing arms.
        assertEquals(0f, swipeShortThreshold(swipeFullAt(0f), 96f, 48f))
        assertEquals(SwipeStage.Idle, swipeStage(-50f, 0f, 0f))
    }

    @Test
    fun blockedReasonScale_shrinksOnlyALongWord_toAFloor() {
        assertEquals(1f, blockedReasonScale(widestWord = 120f, available = 180f), 0f)
        assertEquals(0.9f, blockedReasonScale(widestWord = 200f, available = 180f), 0.001f)
        assertEquals(0.75f, blockedReasonScale(widestWord = 400f, available = 180f), 0f)
    }
}
