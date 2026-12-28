package dev.opencode.designsystem.playground

import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.SaverScope
import dev.opencode.designsystem.components.inputs.DSDateAndTime
import dev.opencode.designsystem.components.inputs.DSDay
import dev.opencode.designsystem.components.inputs.DSTime
import dev.opencode.designsystem.playground.pages.PickedSaver
import org.junit.Assert.assertEquals
import org.junit.Test

class ComparedPagesTest {
    private val styles = listOf("hex", "linear", "opencode")
    private val pages = ComparedPages {}

    /** Does what `rememberSaveable { mutableStateOf("") }` does on a page. */
    private fun ComparedPage<Unit>.text(): MutableState<String> {
        @Suppress("UNCHECKED_CAST")
        val state = registry.consumeRestored("text") as MutableState<String>? ?: mutableStateOf("")
        registry.registerProvider("text") { state }
        return state
    }

    private fun columns(shown: String) = pages.all(styles, shown).mapValues { it.value.text() }

    private fun Map<String, MutableState<String>>.words() = styles.map { getValue(it).value }

    @Test
    fun `columns keep what was done on them while the window is narrow`() {
        val before = columns("hex")
        before.getValue("hex").value = "a"
        before.getValue("linear").value = "b"
        assertEquals("a", pages.one("hex").text().value)
        assertEquals(listOf("a", "b", ""), columns("linear").words())
    }

    @Test
    fun `the style shown last gets what was done on the narrow page and the first keeps its own`() {
        columns("hex").getValue("hex").value = "a"
        pages.one("hex").text().value = "c"
        pages.one("linear")
        assertEquals(listOf("a", "c", ""), columns("linear").words())
    }

    @Test
    fun `a narrow start is the first thing done`() {
        pages.one("linear").text().value = "c"
        assertEquals(listOf("", "c", ""), columns("linear").words())
    }

    @Test
    fun `a copy has its own state of the same kind`() {
        val page = ComparedPage(null, Unit)
        val count = mutableIntStateOf(1)
        page.registry.registerProvider("count") { count }
        val edits = page.edits()
        val copy = edits.registry().consumeRestored("count") as MutableIntState
        copy.intValue = 5
        assertEquals(1, count.intValue)
        assertEquals(1, (edits.registry().consumeRestored("count") as MutableIntState).intValue)
    }

    @Test
    fun `scrolling is not something done`() {
        fun edits(scrolled: Int) = ComparedPage(null, Unit).apply { registry.registerProvider("scroll") { scrolled } }.edits()
        assertEquals(true, edits(0).sameAs(edits(40)))
    }

    @Test
    fun `a chosen day, range and time come back from what is saved`() {
        val day = DSDay(2025, 6, 14)
        for (picked in listOf(
            DSDateAndTime(),
            DSDateAndTime(day),
            DSDateAndTime(day, DSDay(2025, 7, 1), DSTime(9, 5)),
            DSDateAndTime(time = DSTime(0, 0)),
        )) {
            val saved = with(PickedSaver) { SaverScope { true }.save(picked) }
            assertEquals(picked, PickedSaver.restore(saved!!))
        }
    }
}
