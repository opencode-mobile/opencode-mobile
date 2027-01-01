package dev.opencode.designsystem

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.navigation.DSSplitPane
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The line of a Split Pane in the OpenCode style: a drag, a tap, the keys, and what a screen reader can do. A pixel is a unit here. */
class SplitPaneHandleTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var width by mutableStateOf(360.dp)
    private var closed by mutableStateOf(false)
    private var changes = 0

    private fun show(direction: LayoutDirection = LayoutDirection.Ltr) {
        val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f), LocalLayoutDirection provides direction) {
                DSTheme(style, style.themes.first().id, false) {
                    DSSplitPane(
                        label = HANDLE,
                        hint = "Hide",
                        width = width,
                        collapsed = closed,
                        onChange = { to, away ->
                            width = to
                            closed = away
                            changes++
                        },
                        stacked = false,
                        hostKeepsPanes = true,
                        primary = { Box(Modifier.fillMaxSize().testTag("first")) },
                        secondary = { Box(Modifier.fillMaxSize().testTag("second")) },
                    )
                }
            }
        }
    }

    private fun drag(by: Float) {
        rule.onNodeWithContentDescription(HANDLE).performTouchInput {
            down(center)
            repeat(STEPS) { moveBy(Offset(by / STEPS, 0f)) }
            up()
        }
        rule.waitForIdle()
    }

    private fun assertRests(
        at: Dp,
        away: Boolean,
        heard: Int,
    ) = assertEquals(Triple(at, away, heard), Triple(width, closed, changes))

    @Test
    fun aDragResizesWithinTheLimits() {
        show()
        drag(-40f)
        assertRests(320.dp, false, 1)
        drag(400f)
        assertRests(480.dp, false, 2)
        drag(-240f)
        assertRests(280.dp, false, 3)
    }

    @Test
    fun aDragUnderHalfTheLeastWidthClosesAndKeepsTheWidth() {
        show()
        // Half of the least width of 280 is where it closes.
        drag(-210f)
        assertRests(280.dp, false, 1)
        drag(-150f)
        assertRests(280.dp, true, 2)
        rule.onAllNodesWithContentDescription(HANDLE).assertCountEquals(0)
        rule.onAllNodesWithTag("first").assertCountEquals(0)
    }

    @Test
    fun inRightToLeftTheHandleGoesTheOtherWay() {
        show(LayoutDirection.Rtl)
        drag(-60f)
        assertRests(420.dp, false, 1)
    }

    @Test
    fun aTapDoesNothingAndTheReadersActionCloses() {
        show()
        rule.onNodeWithContentDescription(HANDLE).performTouchInput {
            down(center)
            up()
        }
        rule.waitForIdle()
        assertRests(360.dp, false, 0)
        rule.onNodeWithContentDescription(HANDLE).performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertRests(360.dp, true, 1)
    }

    @Test
    fun aDragThatIsTakenAwayChangesNothing() {
        show()
        rule.onNodeWithContentDescription(HANDLE).performTouchInput {
            down(center)
            repeat(STEPS) { moveBy(Offset(-20f, 0f)) }
            cancel()
        }
        rule.waitForIdle()
        assertRests(360.dp, false, 0)
        assertEquals(360, rule.onNodeWithTag("first").fetchSemanticsNode().size.width)
    }

    @Test
    @OptIn(ExperimentalTestApi::class)
    fun theKeysMoveAndClose() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        show()
        val handle = rule.onNodeWithContentDescription(HANDLE)
        handle.performSemanticsAction(SemanticsActions.RequestFocus)
        handle.performKeyInput { pressKey(Key.DirectionRight) }
        assertRests(384.dp, false, 1)
        handle.performKeyInput { pressKey(Key.MoveEnd) }
        assertRests(480.dp, false, 2)
        handle.performKeyInput { pressKey(Key.MoveHome) }
        assertRests(280.dp, false, 3)
        handle.performKeyInput { pressKey(Key.Enter) }
        assertRests(280.dp, true, 4)
    }

    private companion object {
        const val HANDLE = "Resize"
        const val STEPS = 10
    }
}
