package dev.opencode.designsystem

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.test.onRoot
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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The line of a Split Pane in the OpenCode style: a drag, a tap, the keys, and what a screen reader can do. A pixel is a unit here. */
class SplitPaneHandleTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    /** How much both panes have. Unspecified is all of the window. */
    private var across by mutableStateOf(Dp.Unspecified)
    private var width by mutableStateOf(360.dp)
    private var closed by mutableStateOf(false)
    private var changes = 0

    /** The next test, also one of the next run, starts as after a touch. */
    @After
    fun touchAgain() = InstrumentationRegistry.getInstrumentation().setInTouchMode(true)

    private fun show(direction: LayoutDirection = LayoutDirection.Ltr) {
        val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f), LocalLayoutDirection provides direction) {
                DSTheme(style, style.themes.first().id, false) {
                    Box(Modifier.width(across)) {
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
    }

    /** The style has no limit of its own, so the pane beside it keeps the library's 320. */
    private val widest: Dp get() = (rule.onRoot().fetchSemanticsNode().size.width - 320).dp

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
        drag(500f)
        assertRests(widest, false, 2)
        drag(240f - widest.value)
        assertRests(280.dp, false, 3)
    }

    /** Only the page beside the pane says how far it goes, so a wider window gives the pane all that it has more. Its 320 begin with the line. */
    @Test
    fun thePaneHasNoGreatestWidthAndThePageBesideItKeeps320() {
        show()

        fun drawn(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode().size.width

        fun assertDrawn(
            first: Int,
            room: Int,
        ) = assertEquals("both as drawn in $room", first to 320 - LINE, drawn("first") to drawn("second"))
        val window = rule.onRoot().fetchSemanticsNode().size.width
        listOf(900, 1_000, window).forEach { room ->
            across = room.dp
            width = 360.dp
            rule.waitForIdle()
            drag(room.toFloat())
            assertEquals("the first pane in $room", (room - 320).dp, width)
            assertDrawn(room - 320, room)
        }
        // A window that gets narrower takes from the first pane, and not from the page.
        across = 700.dp
        rule.waitForIdle()
        assertDrawn(380, 700)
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
        assertRests(widest, false, 2)
        handle.performKeyInput { pressKey(Key.MoveHome) }
        assertRests(280.dp, false, 3)
        handle.performKeyInput { pressKey(Key.Enter) }
        assertRests(280.dp, true, 4)
    }

    private companion object {
        const val HANDLE = "Resize"
        const val STEPS = 10

        /** The line between the panes. */
        const val LINE = 1
    }
}
