package dev.opencode.mobile.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenCodeSwipeToRevealTest {
    private val width = 200f

    @Test
    fun aSlowReleaseSettlesOpenOnlyPastHalfTheAction() {
        assertFalse(swipeRevealSettlesOpen(travel = 90f, velocityTowardStart = 0f, actionWidth = width))
        assertTrue(swipeRevealSettlesOpen(travel = 110f, velocityTowardStart = 0f, actionWidth = width))
    }

    @Test
    fun aFlingDecides() {
        assertTrue(swipeRevealSettlesOpen(travel = 20f, velocityTowardStart = 2_000f, actionWidth = width))
        // A fling back toward the end closes an open row.
        assertFalse(swipeRevealSettlesOpen(travel = 200f, velocityTowardStart = -3_000f, actionWidth = width))
    }

    @Test
    fun anUnmeasuredActionNeverOpens() {
        assertFalse(swipeRevealSettlesOpen(travel = 500f, velocityTowardStart = 0f, actionWidth = 0f))
    }
}
