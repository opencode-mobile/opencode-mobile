package dev.opencode.mobile.ui.components

import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.mobile.theme.OpenCodeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test

/**
 * Sheets that overlap in the window (one opening while another runs its exit motion) must leave
 * the window as they found it: a stranded focus block made every text field behind them dead
 * until the app restarted.
 */
class OpenCodeBottomSheetOverlapTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var showA by mutableStateOf(false)
    private var showB by mutableStateOf(false)
    private var behindFocused = false

    private fun setUp() {
        rule.setContent {
            OpenCodeTheme {
                var text by remember { mutableStateOf("") }
                Column {
                    BasicTextField(text, { text = it }, Modifier.fillMaxWidth().testTag("field"))
                    Box(
                        Modifier
                            .size(48.dp)
                            .onFocusChanged { if (it.isFocused) behindFocused = true }
                            .focusable(),
                    )
                }
                OpenCodeBottomSheet(visible = showA, title = "Sheet A", onDismissRequest = { showA = false }) {
                    OpenCodeBottomSheetEntry(title = "A one", onClick = {})
                    OpenCodeBottomSheetEntry(title = "A two", onClick = {})
                }
                OpenCodeBottomSheet(visible = showB, title = "Sheet B", onDismissRequest = { showB = false }) {
                    OpenCodeBottomSheetEntry(title = "B one", onClick = {})
                    OpenCodeBottomSheetEntry(title = "B two", onClick = {})
                }
            }
        }
        rule.waitForIdle()
    }

    private data class WindowValues(
        val accessibility: List<Int>,
        val focusability: List<Int?>,
    )

    private fun decor(): ViewGroup = rule.activity.window.decorView as ViewGroup

    private fun windowValues(): WindowValues =
        rule.runOnIdle {
            val children = List(decor().childCount) { decor().getChildAt(it) }
            WindowValues(
                accessibility = children.map(View::getImportantForAccessibility),
                focusability = children.map { (it as? ViewGroup)?.descendantFocusability },
            )
        }

    private fun openBThenCloseA() {
        rule.runOnIdle { showA = true }
        rule.waitForIdle()
        // One sheet opening the next in a single update: A is still exiting when B appears.
        rule.runOnIdle {
            showA = false
            showB = true
        }
    }

    private fun assertFieldTakesFocus() {
        rule.onNodeWithTag("field").performClick()
        rule.onNodeWithTag("field").assertIsFocused()
    }

    @Test
    fun aSheetOpeningWhileAnotherExits_leavesTheWindowAsItWas() {
        setUp()
        val before = windowValues()

        openBThenCloseA()
        rule.waitForIdle()
        rule.runOnIdle { showB = false }
        rule.waitForIdle()

        assertEquals(before, windowValues())
        assertFieldTakesFocus()
    }

    @Test
    fun theNewerSheetClosingFirst_alsoLeavesTheWindowAsItWas() {
        setUp()
        val before = windowValues()

        rule.runOnIdle { showA = true }
        rule.waitForIdle()
        rule.runOnIdle { showB = true }
        rule.waitForIdle()
        rule.runOnIdle { showB = false }
        rule.waitForIdle()
        rule.runOnIdle { showA = false }
        rule.waitForIdle()

        assertEquals(before, windowValues())
        assertFieldTakesFocus()
    }

    @Test
    fun duringTheOverlap_theNewSheetIsOpenAndTheContentStaysBlocked() {
        setUp()
        val before = rule.runOnIdle { decor().childCount }
        rule.runOnIdle { showA = true }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        rule.runOnIdle {
            showA = false
            showB = true
        }
        // Partway through A's exit motion: both sheets are in the window.
        rule.mainClock.advanceTimeBy(100)

        try {
            assertNewestSheetOwnsTheWindow(before)
        } finally {
            rule.mainClock.autoAdvance = true
            rule.waitForIdle()
        }
    }

    private fun assertNewestSheetOwnsTheWindow(before: Int) {
        rule.runOnIdle {
            val children = List(decor().childCount) { decor().getChildAt(it) }
            assertEquals("both sheets are attached", before + 2, children.size)
            val top = children.last() as ViewGroup
            assertNotEquals(ViewGroup.FOCUS_BLOCK_DESCENDANTS, top.descendantFocusability)
            assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_YES, top.importantForAccessibility)
            children.dropLast(1).forEach { child ->
                assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS, child.importantForAccessibility)
                if (child is ViewGroup) assertEquals(ViewGroup.FOCUS_BLOCK_DESCENDANTS, child.descendantFocusability)
            }
        }
    }

    @Test
    fun hardwareKeys_neverReachTheContentBehindASheet() {
        setUp()
        rule.runOnIdle { showA = true }
        rule.waitForIdle()
        rule.runOnIdle { behindFocused = false }

        val instrumentation = InstrumentationRegistry.getInstrumentation()
        listOf(
            KeyEvent.KEYCODE_TAB,
            KeyEvent.KEYCODE_TAB,
            KeyEvent.KEYCODE_TAB,
            KeyEvent.KEYCODE_TAB,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_UP,
        ).forEach { key ->
            instrumentation.sendKeyDownUpSync(key)
            rule.waitForIdle()
        }

        rule.runOnIdle { assertFalse("the content behind the sheet took focus", behindFocused) }
    }
}
