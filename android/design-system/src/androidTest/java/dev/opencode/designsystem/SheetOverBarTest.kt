package dev.opencode.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.layout.DSScreenScaffold
import dev.opencode.designsystem.components.navigation.DSTabBar
import dev.opencode.designsystem.components.navigation.DSTabBarItem
import dev.opencode.designsystem.components.overlays.DSBottomSheet
import dev.opencode.designsystem.components.overlays.DSBottomSheetEdge
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** What shows between a sheet and the Tab Bar it stands on, where the page fades out behind the bar. */
class SheetOverBarTest {
    @get:Rule
    val rule = createComposeRule()

    private val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("spotify")

    /** How much of the page's magenta is in the middle of the row this far above the bar. */
    private fun PixelMap.magenta(above: Dp): Float {
        val bar = rule.onNodeWithTag("bar").getUnclippedBoundsInRoot().top
        val at = with(rule.density) { (bar - above).roundToPx() }
        return this[width / 2, at].let { it.red - it.green }
    }

    @Test
    fun thePageStaysFadedOutUnderASheetThatStandsOnTheBar() {
        var open by mutableStateOf(false)
        rule.setContent {
            DSTheme(style, dark = false) {
                Box(Modifier.testTag("screen")) {
                    DSScreenScaffold(
                        bottomBar = {
                            DSTabBar(listOf(DSTabBarItem(DSGlyph.home, "Home")), 0, {}, Modifier.testTag("bar"))
                        },
                    ) {
                        Box(Modifier.fillMaxWidth().height(2000.dp).background(Color.Magenta))
                        DSBottomSheet(open, { open = false }, edge = DSBottomSheetEdge.aboveBar, accessibilityLabel = "Things") {
                            Box(Modifier.fillMaxWidth().height(200.dp).background(Color.Green))
                        }
                    }
                }
            }
        }

        fun pixels(): PixelMap {
            rule.waitForIdle()
            return rule.onNodeWithTag("screen").captureToImage().toPixelMap()
        }
        val rest = pixels()
        assertTrue("the page fades above the bar", rest.magenta(60.dp) > 0.3f && rest.magenta(2.dp) < 0.1f)
        open = true
        val under = pixels()
        assertTrue("the page is as faded in the gap: ${under.magenta(4.dp)}", under.magenta(4.dp) < 0.1f)
        val bar = rule.onNodeWithTag("bar").getUnclippedBoundsInRoot().top
        val sheet = with(rule.density) { (bar - 60.dp).roundToPx() }
        assertEquals("the sheet itself does not fade", Color.Green, under[under.width / 2, sheet])
    }
}
