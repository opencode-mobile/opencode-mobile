package dev.opencode.mobile.platform

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextFieldCutGuardTest {
    private val before = TextFieldValue(text = "keep CUT keep", selection = TextRange(5, 8))
    private val afterCut = TextFieldValue(text = "keep  keep", selection = TextRange(5))

    @Test
    fun `restores the value before a refused cut`() {
        assertEquals(before, valueBeforeRefusedCut(before, afterCut, "CUT"))
    }

    @Test
    fun `restores a reversed selection as it was`() {
        val reversed = before.copy(selection = TextRange(8, 5))

        assertEquals(reversed, valueBeforeRefusedCut(reversed, afterCut, "CUT"))
    }

    @Test
    fun `restores a select-all cut`() {
        val all = TextFieldValue(text = "everything", selection = TextRange(0, 10))
        val empty = TextFieldValue(text = "", selection = TextRange(0))

        assertEquals(all, valueBeforeRefusedCut(all, empty, "everything"))
    }

    @Test
    fun `ignores a refused copy, which leaves the text alone`() {
        val afterCopy = before.copy(selection = TextRange(8))

        assertNull(valueBeforeRefusedCut(before, afterCopy, "CUT"))
    }

    @Test
    fun `ignores a refusal of other text`() {
        assertNull(valueBeforeRefusedCut(before, afterCut, "something else"))
        assertNull(valueBeforeRefusedCut(before, afterCut, null))
    }

    @Test
    fun `ignores typing over the selection`() {
        val typed = TextFieldValue(text = "keep x keep", selection = TextRange(6))

        assertNull(valueBeforeRefusedCut(before, typed, "CUT"))
    }

    @Test
    fun `ignores a change from a collapsed selection`() {
        val caret = TextFieldValue(text = "keep CUT keep", selection = TextRange(5))

        assertNull(valueBeforeRefusedCut(caret, afterCut, ""))
    }

    @Test
    fun `tracker restores once, then forgets the change`() {
        val tracker = TextFieldCutTracker()
        tracker.record(before = before, after = afterCut)

        assertEquals(before, tracker.valueToRestore("CUT"))
        assertNull(tracker.valueToRestore("CUT"))
    }

    @Test
    fun `tracker restores nothing before any change`() {
        assertNull(TextFieldCutTracker().valueToRestore("CUT"))
    }
}
