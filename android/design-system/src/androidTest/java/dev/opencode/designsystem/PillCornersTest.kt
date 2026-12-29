package dev.opencode.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonWidth
import dev.opencode.designsystem.components.actions.DSSplitButton
import dev.opencode.designsystem.components.inputs.DSSegment
import dev.opencode.designsystem.components.inputs.DSSegmentedControl
import dev.opencode.designsystem.components.inputs.DSSegmentedControlWidth
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** A pill keeps the corners of one line when its words take two, so that they never reach the words. */
class PillCornersTest {
    @get:Rule val rule = createComposeRule()

    private val parts =
        mapOf<String, @Composable (String) -> Unit>(
            "button" to { DSButton(it, {}, width = DSButtonWidth.fill) },
            "splitButton" to { DSSplitButton(it, {}, "More", {}) },
            "segmentedControl" to {
                DSSegmentedControl(listOf(DSSegment(it), DSSegment("Year")), 1, {}, width = DSSegmentedControlWidth.fill)
            },
        )

    private class Shape(
        val tall: Float,
        val round: Float,
    )

    @Test
    fun theCornersOfAPillStayThoseOfOneLine() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val style = DSLibrary.load(context).style("wise")
        var case by mutableStateOf(Triple("button", "Six", 1f))
        var width by mutableStateOf(340.dp)
        rule.setContent {
            val (part, label, text) = case
            key(case, width) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, text)) {
                    DSTheme(style) {
                        Box(Modifier.testTag("part").background(Color.Red).width(width)) { parts.getValue(part)(label) }
                    }
                }
            }
        }

        /** How far down the left side the page still shows in the first pixel column but one. */
        fun shape(
            part: String,
            label: String,
            text: Float,
            wide: Dp,
        ): Shape {
            case = Triple(part, label, text)
            width = wide
            rule.waitForIdle()
            val pixels = rule.onNodeWithTag("part").captureToImage().toPixelMap()
            val unit = pixels.width / wide.value
            val round = (0 until pixels.height / 2).count { pixels[0, it] == Color.Red }
            return Shape(pixels.height / unit, round / unit)
        }
        for (part in parts.keys) {
            for (text in listOf(1f, 2f)) {
                val one = shape(part, "Six", text, 340.dp)
                val more = shape(part, "Six long and rainy months", text, if (part == "button") 200.dp else 300.dp)
                val said = "$part at $text: ${one.tall} round ${one.round}, ${more.tall} round ${more.round}"
                assertTrue(said, one.round > one.tall * 0.3f && one.round <= one.tall / 2)
                if (more.tall > one.tall + 8) assertEquals(said, one.round, more.round, 1f) else assertTrue(said, text == 1f)
            }
        }
    }
}
