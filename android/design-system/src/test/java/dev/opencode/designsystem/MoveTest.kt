package dev.opencode.designsystem

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import dev.opencode.designsystem.spec.DSMove
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveTest {
    private val library = bundledLibrary()

    @Test
    fun `a time runs on its curve, and none is at once`() {
        val move = DSMove(ms = 180, curve = "standard").spec<Float>() as TweenSpec
        assertEquals(180, move.durationMillis)
        assertEquals(FastOutSlowInEasing, move.easing)
        assertTrue(DSMove(ms = 0).spec<Float>() is SnapSpec)
    }

    @Test
    fun `a spring of 162 and of 314 are Compose's own`() {
        assertEquals(Spring.StiffnessMedium, DSMove.stiffness(162), 5f)
        assertEquals(Spring.StiffnessMediumLow, DSMove.stiffness(314), 1f)
        assertEquals(0.62f, (DSMove(spring = 162, damping = 0.62f).spec<Float>() as SpringSpec).dampingRatio)
    }

    @Test
    fun `a movement is one of the two, on a curve that has a name`() {
        assertThrows(IllegalArgumentException::class.java) { DSMove() }
        assertThrows(IllegalArgumentException::class.java) { DSMove(ms = 100, spring = 100, curve = "out") }
        assertThrows(IllegalArgumentException::class.java) { DSMove(ms = 100, curve = "bounce") }
    }

    @Test
    fun `what Android says comes before what the style says, and other styles say nothing`() {
        val own =
            openCodeOver(
                """{ "moves": { "segmentedControl": { "thumb": { "ms": 180, "curve": "out" } }, "meter": { "fill": { "ms": 0 } } },
                  "platforms": { "android": { "moves": { "segmentedControl": { "thumb": { "ms": 180, "curve": "standard" } },
                    "pageIndicator": { "mark": { "spring": 162, "damping": 1 } } } } } }""",
            )
        assertEquals(DSMove(ms = 180, curve = "standard"), own.move("segmentedControl", "thumb"))
        assertEquals(DSMove(spring = 162), own.move("pageIndicator", "mark"))
        assertNull(library.style("linear").move("segmentedControl", "thumb"))
        assertEquals(DSMove(ms = 0), own.move("meter", "fill"))
        assertNull(library.style("linear").move("meter", "fill"))
    }
}
