package dev.opencode.designsystem

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.actions.DSButtonGroup
import dev.opencode.designsystem.components.actions.DSButtonGroupItem
import dev.opencode.designsystem.draw.focusRingColor
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The line round a pill of buttons covers nothing of the ring of the one that has the focus. */
class PillRingTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun theRingInAPillIsAsThickAsItsStyleSays() {
        val style =
            DSLibrary
                .load(InstrumentationRegistry.getInstrumentation().targetContext)
                .style("opencode")
                .withSettings(mapOf("buttonGroup" to mapOf("join" to "one"), "focusRing" to mapOf("place" to "outside")))
        var ring = Color.Unspecified
        var width: Dp = 0.dp
        rule.setContent {
            DSTheme(style, dark = false) {
                ring = focusRingColor()
                width = DSTheme.state.focusWidth
                Box(Modifier.testTag("page").background(Color.White).padding(12.dp)) {
                    DSButtonGroup(listOf("First", "Second", "Third").map { DSButtonGroupItem(it, {}) })
                }
            }
        }
        val second = hasText("Second") and isFocused()
        var steps = 0
        do {
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_TAB)
            rule.waitForIdle()
        } while (rule.onAllNodes(second).fetchSemanticsNodes().isEmpty() && steps++ < 12)
        val at = rule.onNode(second).fetchSemanticsNode().boundsInRoot
        val page = rule.onNodeWithTag("page").captureToImage().toPixelMap()
        val want = with(rule.density) { width.toPx() }.toInt()
        val half = at.height.toInt() / 2

        fun thick(fromTop: Boolean) =
            (0 until half).count { by ->
                val y = if (fromTop) at.top.toInt() + by else at.bottom.toInt() - 1 - by
                page[at.center.x.toInt(), y] == ring
            }
        val got = listOf(thick(fromTop = true), thick(fromTop = false))
        assertTrue("$got of $want pixels", got.all { it >= want })
    }
}
