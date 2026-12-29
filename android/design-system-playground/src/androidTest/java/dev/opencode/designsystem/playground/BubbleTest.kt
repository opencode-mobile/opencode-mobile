package dev.opencode.designsystem.playground

import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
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

    private fun press(key: Int) {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(key)
        rule.waitForIdle()
    }

    @Test
    fun aBareScreenHasNone() = launch("screen:home", bare = true) { rule.onNode(NAMED).assertDoesNotExist() }

    private companion object {
        val NAMED = SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Playground controls"))
        val OPENS = SemanticsMatcher.keyIsDefined(SemanticsActions.Expand)
        val CLOSES = SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse)
    }
}
