package dev.opencode.mobile.ui.components

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

class OpenCodeBinaryIndicatorTest {
    private val geometry = OpenCodeBinaryGeometry

    private fun radii(clockMs: Long) = geometry.centers.indices.map { geometry.radius(it, clockMs) }

    @Test
    fun twentyOneDotsSitOnACentredGrid() {
        assertEquals(21, geometry.centers.size)
        assertEquals(21, geometry.centers.toSet().size)
        assertTrue(Offset(8f, 8f) in geometry.centers)
        assertTrue(Offset(2f, 5f) in geometry.centers)
        // The corners are left out, which makes the field round.
        assertTrue(Offset(2f, 2f) !in geometry.centers)
        val xs = geometry.centers.map { it.x }
        val ys = geometry.centers.map { it.y }
        assertEquals(8f, xs.average().toFloat(), 0.0001f)
        assertEquals(8f, ys.average().toFloat(), 0.0001f)
    }

    @Test
    fun radiiStayInBoundsAndFollowTheFormula() {
        for (ms in 0L until geometry.PERIOD_MS step 40) {
            val angle = 2 * PI * ms / 3_200
            geometry.centers.forEachIndexed { index, center ->
                val x = (center.x - 8.0) / 3
                val y = (center.y - 8.0) / 3
                val distance =
                    (abs(x * cos(angle) + y * sin(angle)) - 1.55).pow(2) + (y * cos(angle) - x * sin(angle)).pow(2)
                val radius = geometry.radius(index, ms)
                assertEquals(0.48 + 1.3 * exp(-0.65 * distance), radius.toDouble(), 0.0001)
                assertTrue(radius >= 0.48f && radius <= 1.78f)
            }
        }
    }

    @Test
    fun theClockAloneDecidesTheFrameAndRepeatsEveryPeriod() {
        assertEquals(radii(1_234), radii(1_234 + 3_200L * 500_000_000))
        assertNotEquals(radii(0), radii(400))
    }

    @Test
    fun theStillFrameShowsTwoSwells() {
        assertEquals(710L, geometry.STILL_MS)
        val radii = radii(geometry.STILL_MS)
        assertTrue(radii.max() > 1.5f)
        assertTrue(radii.min() < 0.8f)
    }

    @Test
    fun doneSmoothstepsToTheCheck() {
        assertEquals(380L, geometry.DONE_MS)
        assertEquals(0f, geometry.doneProgress(0), 0f)
        assertEquals(0.5f, geometry.doneProgress(190), 0.0001f)
        assertTrue(geometry.doneProgress(95) < 0.25f)
        assertEquals(1f, geometry.doneProgress(380), 0f)
        assertEquals(1f, geometry.doneProgress(5_000), 0f)
        assertEquals(1f, geometry.doneProgress(geometry.REDUCED_DONE_MS, geometry.REDUCED_DONE_MS), 0f)
        assertEquals(listOf(Offset(2.4f, 8.3f), Offset(6.25f, 11.8f), Offset(13.6f, 3.8f)), geometry.CheckLine)
    }
}
