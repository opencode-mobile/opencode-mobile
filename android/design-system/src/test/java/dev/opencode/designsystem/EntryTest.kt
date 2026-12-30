package dev.opencode.designsystem

import dev.opencode.designsystem.components.actions.grown
import dev.opencode.designsystem.components.actions.resisted
import dev.opencode.designsystem.components.actions.staysOpen
import dev.opencode.designsystem.components.feedback.DSInlineNoticeTone
import dev.opencode.designsystem.components.feedback.DSStatusNotice
import dev.opencode.designsystem.components.feedback.byUrgency
import dev.opencode.designsystem.components.feedback.pullFor
import dev.opencode.designsystem.components.inputs.ChipStep
import dev.opencode.designsystem.components.inputs.DSPickerOption
import dev.opencode.designsystem.components.inputs.chipChoice
import dev.opencode.designsystem.components.inputs.chipLines
import dev.opencode.designsystem.components.inputs.choosable
import dev.opencode.designsystem.components.inputs.codeDigits
import dev.opencode.designsystem.components.inputs.newTokens
import dev.opencode.designsystem.components.inputs.startingWith
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EntryTest {
    @Test
    fun `typed names become chips once`() {
        assertEquals(listOf("Jo", "Robin"), newTokens(" Jo, Robin,,jo ", listOf("Alma")))
        assertEquals("one there already", emptyList<String>(), newTokens("alma", listOf("Alma")))
        assertEquals(emptyList<String>(), newTokens("  ", emptyList()))
    }

    @Test
    fun `chips wrap, and the text gets a line when too little is left`() {
        assertEquals("nothing but text", listOf(emptyList<Int>()), chipLines(emptyList(), 300, 4, 120))
        assertEquals(listOf(listOf(0, 1)), chipLines(listOf(60, 60), 300, 4, 120))
        assertEquals("less than the least", listOf(listOf(0, 1), emptyList()), chipLines(listOf(90, 90), 300, 4, 120))
        assertEquals(listOf(listOf(0), listOf(1)), chipLines(listOf(290, 60), 300, 4, 120))
        assertEquals("wider than the line", listOf(listOf(0), emptyList()), chipLines(listOf(400), 300, 4, 120))
    }

    @Test
    fun `a chip is chosen before it goes`() {
        assertEquals("the first key only chooses", 2, chipChoice(null, 3, ChipStep.Remove))
        assertEquals(2, chipChoice(null, 3, ChipStep.Start))
        assertNull("nothing after the text", chipChoice(null, 3, ChipStep.End))
        assertEquals("the one after it", 1, chipChoice(1, 3, ChipStep.Remove))
        assertNull("it was the last", chipChoice(2, 3, ChipStep.Remove))
        assertEquals("the first stays", 0, chipChoice(0, 3, ChipStep.Start))
        assertNull("past the last is the text", chipChoice(2, 3, ChipStep.End))
        assertNull(chipChoice(null, 0, ChipStep.Remove))
    }

    @Test
    fun `a code takes digits of any script from what is pasted`() {
        assertEquals("246813", codeDigits("Your code: 246-813.", 6))
        assertEquals("1234", codeDigits("1234567", 4))
        assertEquals("120", codeDigits("١٢٠", 6))
    }

    @Test
    fun `picker keys pass over what cannot be chosen`() {
        val options =
            listOf("30 min" to false, "45 min" to true, "1 hour" to false, "2 hours" to true).map {
                DSPickerOption(it.first, enabled = it.second)
            }
        assertEquals(3, options.choosable(2, 1, at = 1))
        assertEquals("nothing that way", 1, options.choosable(0, -1, at = 1))
        assertEquals(1, options.choosable(0, 1, at = 3))
        assertEquals(3, options.startingWith("2 H"))
        assertNull("only a disabled one", options.startingWith("1"))
    }

    @Test
    fun `a swiped row opens past half its actions or when fast`() {
        assertTrue(staysOpen(now = -80f, from = 0f, width = 150, fast = false))
        assertFalse(staysOpen(now = -70f, from = 0f, width = 150, fast = false))
        assertTrue("fast", staysOpen(now = -20f, from = 0f, width = 150, fast = true))
        assertFalse("fast on its way back", staysOpen(now = -100f, from = -150f, width = 150, fast = true))
        assertTrue("slow and not half way back", staysOpen(now = -100f, from = -150f, width = 150, fast = false))
    }

    @Test
    fun `a row dragged past closed opens the other side past half or when fast`() {
        for (side in listOf(1f, -1f)) {
            assertTrue("slow", staysOpen(now = -80f * side, from = 120f * side, width = 120, fast = false))
            assertTrue("fast", staysOpen(now = -80f * side, from = 120f * side, width = 120, fast = true))
            assertTrue("fast and not half way", staysOpen(now = -30f * side, from = 120f * side, width = 120, fast = true))
            assertFalse("slow and not half way", staysOpen(now = -30f * side, from = 120f * side, width = 120, fast = false))
        }
        assertFalse("nothing on the other side", staysOpen(now = 0f, from = 120f, width = 0, fast = true))
    }

    @Test
    fun `a row resists past its actions`() {
        assertEquals(-100f, resisted(-100f, 150), 0f)
        assertEquals(-160f, resisted(-230f, 150), 0f)
        assertEquals(160f, resisted(230f, 150), 0f)
    }

    @Test
    fun `actions fill the room the row leaves, and the outermost alone when it is to be done`() {
        val widths = listOf(80, 72)
        // Trailing: the first is next to the row, the last at the edge.
        assertEquals("at rest, and under the corners", listOf(92, 72), grown(widths, 152, 12, 400, inner = 0, outer = 1, committed = false))
        assertEquals("further", listOf(102, 82), grown(widths, 172, 12, 400, inner = 0, outer = 1, committed = false))
        assertEquals("committed", listOf(0, 312), grown(widths, 300, 12, 400, inner = 0, outer = 1, committed = true))
        assertEquals("all the way", listOf(0, 400), grown(widths, 400, 12, 400, inner = 0, outer = 1, committed = true))
        assertEquals(emptyList<Int>(), grown(emptyList(), 0, 12, 400, 0, -1, false))
    }

    @Test
    fun `a pull gives way less and less`() {
        assertEquals(0f, pullFor(-10f), 0f)
        assertTrue(pullFor(20f) in 15f..20f)
        assertTrue("far enough", pullFor(120f) >= 72f)
        assertTrue("never past its end", pullFor(2000f) <= 120f)
    }

    @Test
    fun `notices stand by urgency, and those of one tone as they came`() {
        val notices =
            listOf(
                DSInlineNoticeTone.neutral,
                DSInlineNoticeTone.info,
                DSInlineNoticeTone.danger,
                DSInlineNoticeTone.info,
                DSInlineNoticeTone.warning,
                DSInlineNoticeTone.success,
            ).mapIndexed { index, tone -> DSStatusNotice(id = index, title = null, tone = tone) }
        assertEquals(listOf(2, 4, 1, 3, 5, 0), notices.byUrgency().map { it.id })
    }
}
