package dev.opencode.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.overlays.DSImageViewer
import dev.opencode.designsystem.components.overlays.DSImageViewerLabels
import dev.opencode.designsystem.components.overlays.DSViewerPicture
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Rule 7 of "Keyboard focus": nothing hidden has the focus. */
@OptIn(ExperimentalTestApi::class)
class ViewerFocusTest {
    @get:Rule
    val rule = createComposeRule()

    private val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).styles.first()
    private val labels = DSImageViewerLabels("Close", "Zoom in", "Zoom out", "Previous", "Next") { number, count -> "$number of $count" }
    private var closed = 0

    private fun focused(): String =
        rule.onAllNodes(isFocused(), useUnmergedTree = true).fetchSemanticsNodes().joinToString { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: "?"
        }

    private fun press(key: Key) {
        rule.onNode(isDialog()).performKeyInput { pressKey(key) }
        rule.waitForIdle()
    }

    /** A click with a mouse leaves the keyboard in charge, so the button in the bar keeps the focus until the bar goes. */
    private fun click() {
        rule.onNode(isDialog()).performMouseInput {
            moveTo(Offset(width / 2f, height / 2f))
            press()
            release()
        }
        rule.mainClock.advanceTimeBy(DOUBLE_CLICK)
        rule.waitForIdle()
    }

    private fun bars(): Int = rule.onAllNodesWithContentDescription("Close").fetchSemanticsNodes().size

    @After
    fun touchAgain() = InstrumentationRegistry.getInstrumentation().setInTouchMode(true)

    @Test
    fun theFocusLeavesABarThatHidesAndComesBackWithIt() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        rule.setContent {
            DSTheme(style) {
                DSImageViewer(true, { closed++ }, listOf("One", "Two").map { DSViewerPicture(null, it) }, 1, {}, "Photos", labels)
            }
        }
        rule.waitForIdle()
        press(Key.Tab)
        val button = focused()
        assertTrue("on a button of the bar: $button", button in listOf("Close", "Zoom in"))
        click()
        assertEquals("the bars are gone", 0, bars())
        assertTrue("on the pictures: ${focused()}", "One" in focused())
        press(Key.Enter)
        assertEquals("a key brings the bars back", 1, bars())
        assertTrue("and the focus: ${focused()}", focused() in listOf("Close", "Zoom in"))
        click()
        assertEquals("gone again", 0, bars())
        press(Key.Tab)
        assertEquals("Tab brings them back too", 1, bars())
        assertTrue("and goes to a button: ${focused()}", focused() in listOf("Close", "Zoom in"))
        assertEquals("without pressing the button", 0, closed)
    }

    private companion object {
        const val DOUBLE_CLICK = 600L
    }
}
