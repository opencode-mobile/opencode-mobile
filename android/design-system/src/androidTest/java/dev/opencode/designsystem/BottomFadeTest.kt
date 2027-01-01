package dev.opencode.designsystem

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.layout.DSBottomFade
import dev.opencode.designsystem.components.layout.DSScreenScaffold
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Where a Bottom Fade stands. */
class BottomFadeTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    /** Android lays a veil of its own over what is behind a bar with buttons, and that is in the picture too. Here only the fade counts. */
    @Before
    fun withoutTheVeilOfTheSystem() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        rule.runOnUiThread { rule.activity.window.isNavigationBarContrastEnforced = false }
    }

    private val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("linear")

    /** How much magenta is in the middle of [tag], a little above its foot and at its middle. */
    private fun magenta(tag: String): Pair<Float, Float> {
        rule.waitForIdle()
        val pixels = rule.onNodeWithTag(tag).captureToImage().toPixelMap()
        val near = with(rule.density) { 2.dp.roundToPx() }
        return listOf(pixels.height - 1 - near, pixels.height / 2)
            .map { y -> pixels[pixels.width / 2, y].let { it.red - it.green } }
            .let { (foot, middle) -> foot to middle }
    }

    @Test
    fun inAScaffoldItStaysAtTheFootWhileThePageScrolls() {
        val scroll = ScrollState(0)
        rule.setContent {
            DSTheme(style, dark = true) {
                Box(Modifier.testTag("screen")) {
                    DSScreenScaffold(scroll = scroll) {
                        Box(Modifier.fillMaxWidth().height(4000.dp).background(Color.Magenta))
                        DSBottomFade()
                    }
                }
            }
        }
        listOf(0, 700).forEach { at ->
            rule.runOnIdle { runBlocking { scroll.scrollTo(at) } }
            val (foot, middle) = magenta("screen")
            assertTrue("scrolled to $at: $foot at the foot, $middle in the middle", foot < 0.2f && middle > 0.95f)
        }
    }

    @Test
    fun overAPartThatScrollsByItselfItStaysOnThatPart() {
        rule.setContent {
            DSTheme(style, dark = true) {
                Box(Modifier.testTag("screen")) {
                    DSScreenScaffold {
                        Box(Modifier.testTag("part").height(200.dp)) {
                            Column(Modifier.verticalScroll(rememberScrollState())) {
                                Box(Modifier.fillMaxWidth().height(600.dp).background(Color.Magenta))
                            }
                            DSBottomFade(Modifier.align(Alignment.BottomCenter))
                        }
                        Box(Modifier.fillMaxWidth().height(4000.dp).background(Color.Magenta))
                    }
                }
            }
        }
        val (foot, middle) = magenta("part")
        assertTrue("the part: $foot at its foot, $middle in its middle", foot < 0.2f && middle > 0.95f)
        assertTrue("the page does not fade: ${magenta("screen").first}", magenta("screen").first > 0.95f)
    }
}
