package dev.opencode.designsystem.playground

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.playground.screens.smallBubbleWindow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** The playground's controls over a sample screen. */
class BubbleTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun forget() {
        context
            .getSharedPreferences("playground", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    /** Keys take the device out of touch mode, where the next screen opens with the focus shown. */
    @After
    fun touchAgain() = InstrumentationRegistry.getInstrumentation().setInTouchMode(true)

    private fun launch(
        page: String,
        bare: Boolean = false,
        test: (ActivityScenario<MainActivity>) -> Unit,
    ) {
        val intent =
            Intent(context, MainActivity::class.java)
                .putExtra("page", page)
                .putExtra("mode", "light")
                .putExtra("style", "opencode")
                .putExtra("bare", bare)
        ActivityScenario.launch<MainActivity>(intent).use(test)
    }

    private fun bubble() = rule.onNode(NAMED and OPENS)

    private fun openBubble() = rule.onNode(NAMED and CLOSES)

    private fun styles() = rule.onNodeWithContentDescription("Style")

    @Test
    fun theControlsAreInTheBubble() =
        launch("screen:home") {
            styles().assertDoesNotExist()
            rule.onNodeWithText("Reset").assertDoesNotExist()
            bubble().performClick()
            rule.onNodeWithText("Light").performClick()
            rule.onNodeWithText("Dark").assertExists()
            rule.onNodeWithText("Hex").performScrollTo().performClick()
            rule.onNodeWithText("Hex").assertIsSelected()
            rule.onNodeWithText("Reset").performClick()
            openBubble().performClick()
            styles().assertDoesNotExist()
            bubble().performClick()
            rule.onNodeWithText("Screens").performClick()
            rule.onAllNodesWithContentDescription("Areas").onFirst().assertExists()
            rule.onNode(NAMED).assertDoesNotExist()
        }

    @Test
    fun backClosesThePanelAndThenLeaves() =
        launch("screens:generic") { scenario ->
            rule.onNodeWithText("Routes").performScrollTo().performClick()
            bubble().performClick()
            styles().assertExists()
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            styles().assertDoesNotExist()
            bubble().assertExists()
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            rule.onNode(NAMED).assertDoesNotExist()
            rule.onNodeWithContentDescription("Areas").assertExists()
        }

    @Test
    fun aDraggedBubbleGoesToTheNearerSideAndIsRemembered() {
        launch("screen:home") {
            val before = bubble().getUnclippedBoundsInRoot()
            bubble().performTouchInput {
                down(center)
                repeat(10) { moveBy(Offset(-25.dp.toPx(), -20.dp.toPx())) }
                up()
            }
            styles().assertDoesNotExist()
            val after = bubble().getUnclippedBoundsInRoot()
            assertEquals(16f, after.left.value, 1f)
            assertTrue("$before to $after", before.top - after.top > 150.dp)
        }
        launch("screen:settings") { assertEquals(16f, bubble().getUnclippedBoundsInRoot().left.value, 1f) }
    }

    @Test
    fun itLiesOverAnOpenSheet() =
        launch("screen:overlays:bottomSheet") {
            rule.waitUntil(5_000) { rule.onAllNodesWithContentDescription("Share route").fetchSemanticsNodes().isNotEmpty() || isTitled() }
            bubble().performClick()
            rule.onNodeWithText("Light").performClick()
            rule.onNodeWithText("Dark").assertExists()
            assertTrue("the sheet is still open", isTitled())
            openBubble().performClick()
            styles().assertDoesNotExist()
            assertTrue("the sheet is still open", isTitled())
        }

    private fun isTitled() =
        rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Heading, Unit)).fetchSemanticsNodes().any { node ->
            node.config.getOrElse(SemanticsProperties.Text) { emptyList() }.any { it.text == "Share route" }
        }

    @Test
    fun aKeyboardStartsAtTheBubbleAndStaysInItsPanel() =
        launch("screen:home") {
            bubble().assertExists()
            press(KeyEvent.KEYCODE_TAB)
            bubble().assertIsFocused()
            press(KeyEvent.KEYCODE_ENTER)
            rule.onNodeWithText("Screens").assertIsFocused()
            repeat(20) { press(KeyEvent.KEYCODE_TAB) }
            rule.onNodeWithText("Reset").assertIsFocused()
            press(KeyEvent.KEYCODE_ESCAPE)
            styles().assertDoesNotExist()
            bubble().assertIsFocused()
        }

    /** The bubble comes after the last part of the overlay and before its first, and Tab goes on from it. */
    @Test
    fun aKeyboardComesToTheBubbleFromAnOpenSheet() = keysOverASheet()

    @Test
    fun aKeyboardComesToTheSmallWindowOfOlderVersionsToo() = small { keysOverASheet() }

    private fun keysOverASheet() =
        launch("screen:overlays:bottomSheet") {
            rule.waitUntil(5_000) { isTitled() }
            var steps = 0
            while (!isOnBubble() && steps++ < 25) press(KeyEvent.KEYCODE_TAB)
            bubble().assertIsFocused()
            press(KeyEvent.KEYCODE_TAB)
            assertTrue("Tab goes on into the sheet", !isOnBubble())
            var back = 0
            while (!isOnBubble() && back++ < 25) press(KeyEvent.KEYCODE_TAB)
            bubble().assertIsFocused()
            press(KeyEvent.KEYCODE_ENTER)
            styles().assertExists()
            press(KeyEvent.KEYCODE_ESCAPE)
            styles().assertDoesNotExist()
            assertTrue("the sheet is still open", isTitled())
            bubble().assertIsFocused()
            press(KeyEvent.KEYCODE_ESCAPE)
            assertTrue("the sheet is still open", isTitled())
            press(KeyEvent.KEYCODE_ESCAPE)
            rule.waitUntil(5_000) { !isTitled() }
        }

    private fun isOnBubble(): Boolean {
        rule.waitForIdle()
        return rule
            .onAllNodes(NAMED and isFocused())
            .fetchSemanticsNodes()
            .isNotEmpty()
    }

    private fun small(test: () -> Unit) {
        smallBubbleWindow = true
        try {
            test()
        } finally {
            smallBubbleWindow = false
        }
    }

    /** Before Android 13 the bubble has a small window over the sheet, which leaves the rest of the sheet its touches. */
    @Test
    fun onOlderVersionsTheBubbleLiesOverAnOpenSheetToo() =
        small {
            launch("screen:overlays:bottomSheet") {
                rule.waitUntil(5_000) { isTitled() }
                val before = place()
                touch(before)
                rule.onNodeWithText("Light").performClick()
                rule.onNodeWithText("Dark").assertExists()
                openBubble().performClick()
                styles().assertDoesNotExist()
                val far = Offset(before.x * 0.3f, before.y * 0.5f)
                touch(before, far)
                rule.waitUntil(5_000) { place().x < before.x / 2 }
                assertEquals("the height it was dropped at", far.y, place().y, 6 * density)
                assertTrue("the sheet is still open", isTitled())
                // Beside the sheet, which hears it and closes.
                touch(Offset(before.x / 2, 90 * density))
                rule.waitUntil(5_000) { !isTitled() }
            }
        }

    private val density = context.resources.displayMetrics.density

    /** The middle of the bubble on the screen. */
    private fun place(): Offset = bubble().middle()

    private fun SemanticsNodeInteraction.middle(): Offset {
        rule.waitForIdle()
        val node = fetchSemanticsNode()
        return node.positionOnScreen + Offset(node.size.width / 2f, node.size.height / 2f)
    }

    /** A real finger, which finds the window under it by itself. */
    private fun touch(
        from: Offset,
        to: Offset = from,
    ) {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val start = SystemClock.uptimeMillis()

        fun send(
            action: Int,
            at: Offset,
        ) {
            val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, at.x, at.y, 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            automation.injectInputEvent(event, true)
            event.recycle()
        }
        send(MotionEvent.ACTION_DOWN, from)
        if (to != from) (1..STEPS).forEach { send(MotionEvent.ACTION_MOVE, from + (to - from) * (it / STEPS.toFloat())) }
        send(MotionEvent.ACTION_UP, to)
        rule.waitForIdle()
    }

    /** The handle of a cursor is a window of its own and would lie over the panel. */
    @Test
    fun aFieldGivesUpItsCursorWhileThePanelIsOpen() =
        launch("screen:home") {
            val field = rule.onNode(hasSetTextAction())
            touch(field.middle())
            field.performTextInput("lake")
            touch(field.middle())
            field.assertIsFocused()
            rule.waitUntil(5_000) { rule.onAllNodes(isPopup()).fetchSemanticsNodes().isNotEmpty() }
            touch(place())
            styles().assertExists()
            assertEquals("windows over the screen", 0, rule.onAllNodes(isPopup()).fetchSemanticsNodes().size)
            touch(openBubble().middle())
            styles().assertDoesNotExist()
            field.assertIsFocused()
            rule.waitUntil("the cursor is back", 5_000) { rule.onAllNodes(isPopup()).fetchSemanticsNodes().isNotEmpty() }
            field.performTextInput("s")
            field.assertTextContains("lakes")
        }

    /** The bubble is not the screen's: a row that is swiped open neither takes its tap nor closes for it. */
    @Test
    fun anOpenRowLeavesTheBubbleItsTap() =
        launch("screen:refLinearInbox") {
            val title = "Filter routes by surface and climb"
            val shut = rule.onNodeWithText("Quieter alerts on group walks").start()

            fun isRowOpen() = rule.onNodeWithText(title).start() > shut + 40 * density
            rule.waitUntil(5_000) { isRowOpen() }
            touch(place())
            styles().assertExists()
            touch(openBubble().middle())
            styles().assertDoesNotExist()
            assertTrue("the row is still open", isRowOpen())
        }

    private fun SemanticsNodeInteraction.start(): Float = fetchSemanticsNode().positionOnScreen.x

    private fun press(key: Int) {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(key)
        rule.waitForIdle()
    }

    @Test
    fun aBareScreenHasNone() = launch("screen:home", bare = true) { rule.onNode(NAMED).assertDoesNotExist() }

    private companion object {
        const val STEPS = 12
        val NAMED = SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Playground controls"))
        val OPENS = SemanticsMatcher.keyIsDefined(SemanticsActions.Expand)
        val CLOSES = SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse)
    }
}
