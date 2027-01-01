package dev.opencode.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.feedback.DSHeldPull
import dev.opencode.designsystem.components.feedback.DSPullToRefresh
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Bolt's Pull to Refresh stands `over` the page: its disc fades in with the pull, so half of a pull shows it already. */
class PullDiscTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun theDiscShowsDuringThePull() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var pull by mutableStateOf(0f)
        rule.setContent {
            DSTheme(DSLibrary.load(context).style("bolt"), dark = false) {
                Box(Modifier.testTag("page").size(200.dp)) {
                    key(pull) {
                        DSHeldPull(pull) {
                            DSPullToRefresh(false, {}, "Refresh", "Refreshing", rememberScrollState()) {
                                Box(Modifier.size(200.dp).background(Color.Red))
                            }
                        }
                    }
                }
            }
        }

        // Beside the spinner, inside the disc. The page is red, and the disc on it light.
        fun lightness(units: Float): Float {
            pull = units
            rule.waitForIdle()
            val pixels = rule.onNodeWithTag("page").captureToImage().toPixelMap()
            val unit = pixels.width / 200f
            return pixels[(pixels.width / 2 + 14 * unit).toInt(), (14 * unit).toInt()].green
        }
        val none = lightness(0f)
        val half = lightness(43f)
        val whole = lightness(72f)
        assertTrue("$none, $half, $whole", none < 0.05f && half > 0.4f && half < 0.8f && whole > 0.95f)
    }
}
