package dev.opencode.designsystem

import android.graphics.Insets
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.overlays.DSBottomSheet
import dev.opencode.designsystem.components.overlays.DSBottomSheetDetent
import dev.opencode.designsystem.components.overlays.DSBottomSheetEdge
import dev.opencode.designsystem.components.overlays.DSBottomSheetKeyboard
import dev.opencode.designsystem.components.overlays.DSOverlaysInWindow
import dev.opencode.designsystem.components.overlays.DSSheetState
import dev.opencode.designsystem.components.overlays.rememberDSSheetState
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

/** Bottom Sheets in the window of the page: focus, keyboard and Back. */
@OptIn(ExperimentalTestApi::class)
class SheetInWindowTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val style = DSLibrary.load(instrumentation.targetContext).styles.first()
    private val root: ViewGroup get() = rule.activity.window.decorView as ViewGroup
    private var first by mutableStateOf(false)
    private var second by mutableStateOf(false)
    private var policy by mutableStateOf(DSBottomSheetKeyboard.dismiss)
    private var title by mutableStateOf("First")
    private val asked = mutableListOf<String>()
    private var state: DSSheetState? = null

    /** A page with a field and a button that opens a sheet, which has a button for another one. */
    private fun show(
        inWindow: Boolean = true,
        detent: DSBottomSheetDetent = DSBottomSheetDetent.content,
        high: Int = 100,
    ) = rule.setContent {
        DSTheme(style) {
            if (inWindow) DSOverlaysInWindow { Page(detent, high) } else Page(detent, high)
        }
    }

    @Composable
    private fun Page(
        detent: DSBottomSheetDetent,
        high: Int,
    ) {
        state = rememberDSSheetState()
        Column {
            BasicTextField("", {}, Modifier.testTag("field").fillMaxWidth().height(48.dp))
            DSButton("Open", { first = true }, Modifier.testTag("open"))
        }
        DSBottomSheet(
            open = first,
            onDismiss = {
                asked += "first"
                first = false
            },
            title = title,
            detent = detent,
            edge = DSBottomSheetEdge.floating,
            keyboard = policy,
            state = state,
        ) {
            DSButton("Next", { second = true }, Modifier.testTag("next"))
            DSButton("Other", {}, Modifier.testTag("other"))
            Box(Modifier.testTag("body").fillMaxWidth().height(high.dp))
        }
        DSBottomSheet(
            open = second,
            onDismiss = {
                asked += "second"
                second = false
            },
            title = "Second",
        ) { DSButton("Last", {}, Modifier.testTag("last")) }
    }

    @After
    fun touchAgain() = touch(true)

    private fun touch(on: Boolean) = instrumentation.setInTouchMode(on)

    private fun back() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    private fun pressOn(
        tag: String,
        key: Key,
    ) {
        rule.onNodeWithTag(tag).performKeyInput { pressKey(key) }
        rule.waitForIdle()
    }

    private fun children() = rule.runOnUiThread { List(root.childCount) { root.getChildAt(it) } }

    private fun hidden(view: View) = view.importantForAccessibility == View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS

    @Test
    fun withoutAHostASheetHasAWindowOfItsOwn() {
        show(inWindow = false)
        val before = children()
        first = true
        rule.waitForIdle()
        assertEquals("nothing is added to the window of the page", before, children())
        rule.onNodeWithTag("next").assertExists()
    }

    @Test
    fun theNewestIsTheOnlyOneForAScreenReaderAndThePageComesBack() {
        show()
        val page = children()
        first = true
        rule.waitForIdle()
        second = true
        rule.waitForIdle()
        val all = children()
        assertEquals("two views more", page.size + 2, all.size)
        assertEquals("only the last is there", listOf(all.last()), all.filterNot(::hidden))
        back()
        back()
        assertEquals(page, children())
        assertTrue("the page is there again", page.none(::hidden))
    }

    @Test
    fun backAsksTheNewestOnly() {
        show()
        first = true
        rule.waitForIdle()
        second = true
        rule.waitForIdle()
        back()
        assertEquals(listOf("second"), asked)
        back()
        assertEquals(listOf("second", "first"), asked)
    }

    @Test
    fun aSheetOnItsWayOutIsNotAskedAgain() {
        show()
        first = true
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { first = false }
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        rule.onNodeWithTag("next").assertExists()
        rule.onNode(isDialog()).performKeyInput { pressKey(Key.Escape) }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(emptyList<String>(), asked)
        rule.onNodeWithTag("next").assertDoesNotExist()
    }

    @Test
    fun withAKeyboardTheFocusStaysInTheSheetAndGoesBackToWhatOpenedIt() {
        touch(false)
        show()
        rule.onNodeWithTag("open").requestFocus()
        pressOn("open", Key.Enter)
        rule.onNode(isDialog()).performKeyInput { pressKey(Key.Tab) }
        rule.waitForIdle()
        val seen =
            List(TABS) {
                val inSheet = listOf("next", "other").filter(::isOn)
                rule.onNode(isDialog()).performKeyInput { pressKey(Key.Tab) }
                rule.waitForIdle()
                inSheet.singleOrNull()
            }
        assertEquals("round the sheet: $seen", setOf("next", "other"), seen.toSet())
        rule.onNode(isDialog()).performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
        rule.waitForIdle()
        assertTrue("and back", isOn("next") || isOn("other"))
        rule.onNode(isDialog()).performKeyInput { pressKey(Key.Escape) }
        rule.waitForIdle()
        assertEquals(listOf("first"), asked)
        rule.onNodeWithTag("open").assertIsFocused()
    }

    @Test
    fun theFocusGoesBackIntoTheSheetThatOpenedAnother() {
        touch(false)
        show()
        rule.onNodeWithTag("open").requestFocus()
        pressOn("open", Key.Enter)
        rule.onNodeWithTag("next").requestFocus()
        pressOn("next", Key.Enter)
        back()
        rule.onNodeWithTag("next").assertIsFocused()
        back()
        rule.onNodeWithTag("open").assertIsFocused()
    }

    @Test
    fun theFocusDoesNotGoBackWhileAnotherSheetHasTakenOver() {
        touch(false)
        show()
        rule.onNodeWithTag("open").requestFocus()
        pressOn("open", Key.Enter)
        rule.runOnUiThread {
            first = false
            second = true
        }
        rule.waitForIdle()
        rule.onNodeWithTag("next").assertDoesNotExist()
        rule.onNodeWithTag("open").assertIsNotFocused()
        rule.onNodeWithTag("last").assertExists()
    }

    @Test
    fun aFieldBelowIsNotGivenTheFocusWhenASheetGoes() {
        touch(true)
        show()
        first = true
        rule.waitForIdle()
        back()
        rule.onNodeWithTag("next").assertDoesNotExist()
        rule.onNodeWithTag("field").assertIsNotFocused()
    }

    @Test
    fun dismissTakesTheFocusFromAFieldAndKeepLeavesItThere() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
        touch(true)
        withoutTheKeyboardOfTheDevice()
        policy = DSBottomSheetKeyboard.keep
        show()
        rule.onNodeWithTag("field").performClick()
        keyboard(KEYBOARD)
        first = true
        rule.waitForIdle()
        rule.onNodeWithTag("field").assertIsFocused()
        policy = DSBottomSheetKeyboard.dismiss
        rule.waitForIdle()
        rule.onNodeWithTag("field").assertIsNotFocused()
    }

    /** As in the first moments after a tap on a field: the system says nothing of a keyboard yet. */
    @Test
    fun keepLeavesTheFocusAlsoWhileTheKeyboardIsStillComing() {
        touch(true)
        withoutTheKeyboardOfTheDevice()
        policy = DSBottomSheetKeyboard.keep
        show()
        rule.onNodeWithTag("field").performClick()
        first = true
        rule.waitForIdle()
        rule.onNodeWithTag("next").assertExists()
        rule.onNodeWithTag("field").assertIsFocused()
        assertFalse("the sheet has not taken it", focusIsInTheNewest())
    }

    @Test
    fun keepTakesTheFocusWhereNobodyTypes() {
        touch(true)
        withoutTheKeyboardOfTheDevice()
        policy = DSBottomSheetKeyboard.keep
        show()
        first = true
        rule.waitForIdle()
        assertTrue("the sheet has it", focusIsInTheNewest())
        rule.onNodeWithTag("field").assertIsNotFocused()
    }

    @Test
    fun dismissTakesTheFocusAlsoWhileTheKeyboardIsStillComing() {
        touch(true)
        withoutTheKeyboardOfTheDevice()
        show()
        rule.onNodeWithTag("field").performClick()
        rule.onNodeWithTag("field").assertIsFocused()
        first = true
        rule.waitForIdle()
        rule.onNodeWithTag("field").assertIsNotFocused()
        assertTrue("the sheet has it", focusIsInTheNewest())
    }

    @Test
    fun keepRidesOverTheKeyboardAndExpandFillsTheRoom() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
        policy = DSBottomSheetKeyboard.keep
        show()
        first = true
        rule.waitForIdle()
        val resting = rule.onNodeWithTag("next").getBoundsInRoot()
        keyboard(KEYBOARD)
        val kept = rule.onNodeWithTag("next").getBoundsInRoot()
        assertTrue("it has gone up: $resting $kept", kept.top < resting.top)
        policy = DSBottomSheetKeyboard.expand
        rule.waitForIdle()
        val expanded = rule.onNodeWithTag("next").getBoundsInRoot()
        assertTrue("its top is higher still: $kept $expanded", expanded.top < kept.top)
        keyboard(0)
        assertEquals("and back", resting, rule.onNodeWithTag("next").getBoundsInRoot())
        policy = DSBottomSheetKeyboard.dismiss
        rule.waitForIdle()
        keyboard(KEYBOARD)
        assertEquals("dismiss makes no room", resting, rule.onNodeWithTag("next").getBoundsInRoot())
    }

    @Test
    fun onItsWayOutASheetKeepsItsTitle() {
        show()
        first = true
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread {
            first = false
            title = "Gone"
        }
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        assertEquals(1, rule.onAllNodesWithText("First").fetchSemanticsNodes().size)
        assertEquals(0, rule.onAllNodesWithText("Gone").fetchSemanticsNodes().size)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.onNodeWithTag("next").assertDoesNotExist()
    }

    @Test
    fun itsScrollAndTheRoomAreHandedOutAndStartAfresh() {
        show(detent = DSBottomSheetDetent.half, high = 3000)
        first = true
        rule.waitForIdle()
        val sheet = state
        assertNotNull(sheet)
        checkNotNull(sheet)
        assertTrue("the room is known: ${sheet.viewport}", sheet.viewport > 0)
        assertTrue("there is more than fits: ${sheet.scroll.maxValue}", sheet.scroll.maxValue > 0)
        val before = rule.onNodeWithTag("next").getBoundsInRoot().top
        rule.runOnUiThread { sheet.scroll.dispatchRawDelta(200f) }
        rule.waitForIdle()
        assertTrue("it scrolls", rule.onNodeWithTag("next").getBoundsInRoot().top < before)
        back()
        assertEquals(0, sheet.viewport)
        assertEquals(0, sheet.scroll.value)
    }

    private fun isOn(tag: String): Boolean = rule.onAllNodes(hasTestTag(tag) and isFocused()).fetchSemanticsNodes().isNotEmpty()

    /** Whether the view that has the focus lies in the view that was added last. */
    private fun focusIsInTheNewest(): Boolean =
        rule.runOnUiThread {
            var view: View? = root.findFocus()
            while (view != null && view.parent !== root) view = view.parent as? View
            view != null && view === root.getChildAt(root.childCount - 1)
        }

    /** It comes in its own time, and while it does it would overrule what [keyboard] says. */
    private fun withoutTheKeyboardOfTheDevice() {
        val flag = WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
        rule.runOnUiThread { rule.activity.window.setFlags(flag, flag) }
    }

    /** Says to every view of the window that a keyboard this high is there, without depending on that of the device. */
    private fun keyboard(height: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        rule.runOnUiThread {
            val type = WindowInsets.Type.ime()
            val insets =
                WindowInsets
                    .Builder(root.rootWindowInsets)
                    .setInsets(type, Insets.of(0, 0, 0, height))
                    .setVisible(type, height > 0)
                    .build()
            root.dispatchApplyWindowInsets(insets)
        }
        rule.waitForIdle()
    }

    private companion object {
        const val TABS = 4
        const val KEYBOARD = 700
    }
}
