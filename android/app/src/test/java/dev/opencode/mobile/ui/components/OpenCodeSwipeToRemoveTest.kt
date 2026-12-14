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
        val fullAt = swipeFullAt(rowWidth = 400f, threshold = threshold, minSpan = 48f)
        assertEquals(200f, fullAt)
        assertEquals(SwipeStage.Idle, swipeStage(-60f, threshold, fullAt))
        assertEquals(SwipeStage.Short, swipeStage(-96f, threshold, fullAt))
        assertEquals(SwipeStage.Short, swipeStage(-199f, threshold, fullAt))
        assertEquals(SwipeStage.Remove, swipeStage(-200f, threshold, fullAt))
        // Pulling back under the threshold cancels.
        assertEquals(SwipeStage.Idle, swipeStage(-95f, threshold, fullAt))
    }

    @Test
    fun fullAt_keepsRoomForTheShortActionOnANarrowRow() {
        assertEquals(144f, swipeFullAt(rowWidth = 200f, threshold = 96f, minSpan = 48f))
        // Before the row is measured.
        assertEquals(144f, swipeFullAt(rowWidth = 0f, threshold = 96f, minSpan = 48f))
    }

    @Test
    fun blockedReasonScale_shrinksOnlyALongWord_toAFloor() {
        assertEquals(1f, blockedReasonScale(widestWord = 120f, available = 180f), 0f)
        assertEquals(0.9f, blockedReasonScale(widestWord = 200f, available = 180f), 0.001f)
        assertEquals(0.75f, blockedReasonScale(widestWord = 400f, available = 180f), 0f)
    }
}
