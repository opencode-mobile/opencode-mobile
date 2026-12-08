package dev.opencode.mobile.platform

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Copy and Cut from a text field under the guarded clipboard (#1223), on a real clipboard. */
class GuardedClipboardTest {
    @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var field: () -> TextFieldValue

    private val clipboard: ClipboardManager
        get() = composeTestRule.activity.getSystemService(ClipboardManager::class.java)

    @Before
    fun markClipboard() {
        composeTestRule.runOnUiThread { clipboard.setPrimaryClip(ClipData.newPlainText("", MARKER)) }
    }

    @Test
    fun longPressInGuardedField_showsToolbarWithoutCrashing() {
        // Foundation asks the clipboard for its platform manager to offer Paste; a Clipboard that
        // is not an AndroidClipboard made that throw on the first long press.
        setField("long press here")

        composeTestRule.onNodeWithTag(FIELD).performTouchInput { longClick() }
        composeTestRule.waitForIdle()
    }

    @Test
    fun refusedCut_keepsTextAndSelection() {
        val huge = "x".repeat(ClipboardWriteGuard.MAX_CLIP_CHARS + 1)
        setField(huge)

        composeTestRule.onNodeWithTag(FIELD).performTextInputSelection(TextRange(0, huge.length))
        composeTestRule.onNodeWithTag(FIELD).performSemanticsAction(SemanticsActions.CutText)
        composeTestRule.waitForIdle()

        assertEquals(huge, field().text)
        assertEquals(TextRange(0, huge.length), field().selection)
        assertEquals(MARKER, clipText())
    }

    @Test
    fun cutThatFits_cutsAndCopies() {
        setField("keep CUT keep")

        composeTestRule.onNodeWithTag(FIELD).performTextInputSelection(TextRange(5, 8))
        composeTestRule.onNodeWithTag(FIELD).performSemanticsAction(SemanticsActions.CutText)
        composeTestRule.waitForIdle()

        assertEquals("keep  keep", field().text)
        assertEquals("CUT", clipText())
    }

    @Test
    fun refusedCopy_leavesClipboardAlone() {
        val huge = "y".repeat(ClipboardWriteGuard.MAX_CLIP_CHARS + 1)
        setField(huge)

        composeTestRule.onNodeWithTag(FIELD).performTextInputSelection(TextRange(0, huge.length))
        composeTestRule.onNodeWithTag(FIELD).performSemanticsAction(SemanticsActions.CopyText)
        composeTestRule.waitForIdle()

        assertEquals(huge, field().text)
        assertNotEquals(huge, clipText())
        assertEquals(MARKER, clipText())
    }

    private fun setField(text: String) {
        composeTestRule.setContent {
            ProvideGuardedClipboard {
                var value by remember { mutableStateOf(TextFieldValue(text)) }
                field = { value }
                CutGuardedTextField(value = value, onValueChange = { value = it }) { onValueChange ->
                    BasicTextField(value = value, onValueChange = onValueChange, modifier = Modifier.testTag(FIELD))
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun clipText(): String? {
        var text: String? = null
        // The clipboard only answers an app that has focus, so read it on the UI thread.
        composeTestRule.runOnUiThread {
            val clip = clipboard.primaryClip ?: return@runOnUiThread
            text = clip.getItemAt(0).text.toString()
        }
        return text
    }

    private companion object {
        const val FIELD = "field"
        const val MARKER = "clipboard before the test"
    }
}
