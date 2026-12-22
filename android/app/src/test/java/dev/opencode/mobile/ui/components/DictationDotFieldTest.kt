package dev.opencode.mobile.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DictationDotFieldTest {
    private val dots = OpenCodeDictationDots

    @Test
    fun smoothing_risesFasterThanItFalls() {
        val frame = 1f / 60f
        val rise = smoothDictationLevel(current = 0f, target = 1f, dtSeconds = frame)
        val fall = 1f - smoothDictationLevel(current = 1f, target = 0f, dtSeconds = frame)
        assertTrue(rise > fall)
        assertEquals(0.4f, smoothDictationLevel(0.4f, 1f, dtSeconds = 0f))
    }

    @Test
    fun radii_stayInBoundsAndSwellWithTheLevel() {
        val columns = 60
        val rows = 19
        var quietTotal = 0f
        var loudTotal = 0f
        for (column in 0 until columns) {
            for (row in 0 until rows) {
                val quiet = dots.radius(column, row, columns, rows, seconds = 2.3f, amplitude = 0f)
                val loud = dots.radius(column, row, columns, rows, seconds = 2.3f, amplitude = 1f)
                assertTrue(quiet >= 0f && quiet <= dots.MAX_RADIUS_FRACTION)
                assertTrue(loud >= quiet && loud <= dots.MAX_RADIUS_FRACTION)
                quietTotal += quiet
                loudTotal += loud
            }
        }
        assertTrue(loudTotal > quietTotal * 1.3f)
    }

    @Test
    fun radii_thinTowardsTheTopAndBottom() {
        val middle = (0 until 40).sumOf { dots.radius(it, 9, 40, 19, 1.7f, 0.5f).toDouble() }
        val edge = (0 until 40).sumOf { dots.radius(it, 0, 40, 19, 1.7f, 0.5f).toDouble() }
        assertTrue(middle > edge * 1.5)
    }

    @Test
    fun theFieldDriftsWithTimeAndHoldsStillAtTheStillFrame() {
        assertEquals(1.7f, dots.STILL_SECONDS)
        assertTrue(dots.radius(10, 5, 40, 19, 1.7f, 0.5f) != dots.radius(10, 5, 40, 19, 2.2f, 0.5f))
        assertEquals(dots.radius(10, 5, 40, 19, 1.7f, 0.5f), dots.radius(10, 5, 40, 19, 1.7f, 0.5f))
    }

    @Test
    fun doneFoldsTheLevelAwayOverAboutTwoThirdsOfASecond() {
        assertEquals(1f, dots.fold(0f))
        assertEquals(0.5f, dots.fold(0.325f), 0.001f)
        assertEquals(0f, dots.fold(0.65f))
        assertEquals(0f, dots.fold(3f))
    }

    @Test
    fun stillLevelMovesInCoarseSteps() {
        assertEquals(0f, steppedDictationLevel(0.1f))
        assertEquals(1f / 3, steppedDictationLevel(0.3f), 0.0001f)
        assertEquals(1f, steppedDictationLevel(1.4f))
    }

    @Test
    fun theReviewMarkHasItsColumnsOfDots() {
        assertEquals(41, dots.markDots.size)
        val first = dots.markDots.first()
        assertEquals(1.5f, first.first.x, 0.0001f)
        assertEquals(9.5f, first.first.y, 0.0001f)
        assertEquals(0.76f, first.second, 0.0001f)
        // The tallest column, fourth from the left, shrinks by 0.18 per step from its centre.
        val tallest = dots.markDots.filter { kotlin.math.abs(it.first.x - (1.5f + 2.9f * 3)) < 0.001f }
        assertEquals(7, tallest.size)
        assertEquals(1.38f - 3 * 0.18f, tallest.minOf { it.second }, 0.0001f)
        assertTrue(dots.markDots.all { it.first.x in 0f..32f && it.first.y in 0f..19f })
    }

    @Test
    fun clockShowsMinutesAndSeconds() {
        assertEquals("00:00", formatDictationClock(0))
        assertEquals("01:05", formatDictationClock(65))
        assertEquals("00:00", formatDictationClock(-3))
    }
}
