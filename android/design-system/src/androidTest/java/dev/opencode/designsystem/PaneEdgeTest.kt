package dev.opencode.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.navigation.DSSplitPane
import dev.opencode.designsystem.components.navigation.DSSplitPaneLimits
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** A first pane as wide as the window leaves no room for the divider, and then there is no line, not even half of one on the edge. */
class PaneEdgeTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun aPaneThatTakesAllOfTheWindowHasNoLine() {
        // The line and the handle each for itself. With `grab: divider` the strip stays at the edge, for the drag back.
        val style =
            DSLibrary
                .load(InstrumentationRegistry.getInstrumentation().targetContext)
                .style("opencode")
                .withSettings(mapOf("splitPane" to mapOf("grab" to "handle")))
        var case by mutableStateOf(LayoutDirection.Ltr to 300.dp)
        rule.setContent {
            key(case) {
                CompositionLocalProvider(LocalLayoutDirection provides case.first) {
                    DSTheme(style) {
                        Box(Modifier.testTag("page").background(Color.Red).padding(20.dp).width(320.dp).height(300.dp)) {
                            DSSplitPane(
                                label = "Width",
                                width = case.second,
                                collapsed = false,
                                onChange = { _, _ -> },
                                limits = DSSplitPaneLimits(least = 280.dp, most = 480.dp, leastSecond = 0.dp),
                                stacked = false,
                                hostKeepsPanes = true,
                                primary = {},
                                secondary = {},
                            )
                        }
                    }
                }
            }
        }

        /** The pixels of the line, in a row above the handle, which is in the middle. */
        fun line(
            direction: LayoutDirection,
            pane: Dp,
        ): Int {
            case = direction to pane
            rule.waitForIdle()
            val picture = rule.onNodeWithTag("page").captureToImage().toPixelMap()
            val row = with(rule.density) { 40.dp.roundToPx() }
            return (0 until picture.width).count { picture[it, row] != Color.Red }
        }
        val stroke = with(rule.density) { 1.dp.roundToPx() }
        LayoutDirection.entries.forEach {
            // The line need not begin on a whole pixel.
            assertTrue("$it, with room for both", line(it, 300.dp) in stroke..stroke + 1)
            assertEquals("$it, as wide as the window", 0, line(it, 320.dp))
            assertEquals("$it, wider than the window", 0, line(it, 480.dp))
        }
    }
}
