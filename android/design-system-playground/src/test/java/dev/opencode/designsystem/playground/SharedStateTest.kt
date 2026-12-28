package dev.opencode.designsystem.playground

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.runtime.setValue
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSDateAndTime
import dev.opencode.designsystem.components.inputs.DSDay
import dev.opencode.designsystem.components.inputs.DSTime
import dev.opencode.designsystem.playground.pages.PickedSaver
import dev.opencode.designsystem.playground.pages.chipsSaver
import dev.opencode.designsystem.spec.DSGlyph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Test

class SharedStateTest {
    private val shared = SharedState()

    /** Does what `rememberSaveable { mutableStateOf("") }` does on a page. */
    private class Text(
        registry: SaveableStateRegistry,
        key: String = "text",
    ) {
        @Suppress("UNCHECKED_CAST")
        val state = registry.consumeRestored(key) as MutableState<String>? ?: mutableStateOf("")
        val entry = registry.registerProvider(key) { state }
        var value by state
    }

    private fun text(side: Int) = Text(shared.registry(side))

    /** The same state in both copies, as the first look at them finds it. */
    private fun twins() = List(2) { text(it) }.also { shared.settle() }

    @Test
    fun `what is done in one copy is there in the other, both ways`() {
        val (a, b) = twins()
        a.value = "one"
        shared.settle()
        assertEquals("one", b.value)
        b.value = "two"
        shared.settle()
        assertEquals("two", a.value)
    }

    @Test
    fun `a value that goes back to what it was goes back in both`() {
        val (a, b) = twins()
        b.value = "one"
        shared.settle()
        b.value = ""
        shared.settle()
        assertEquals("", a.value)
    }

    @Test
    fun `a copy that comes later starts as the other one is`() {
        val a = text(0)
        a.value = "one"
        val b = text(1)
        assertEquals("one", b.value)
        assertNotSame(a.state, b.state)
        b.entry.unregister()
        a.value = "two"
        shared.settle()
        val again = text(1)
        assertEquals("two", again.value)
        again.value = "three"
        shared.settle()
        assertEquals("three", a.value)
    }

    @Test
    fun `states with one key follow their twin at the same place`() {
        val a = List(3) { text(0) }
        val b = List(3) { text(1) }
        b[1].value = "middle"
        shared.settle()
        assertEquals(listOf("", "middle", ""), a.map { it.value })
        // All that ask before any of them is kept still get their own.
        b.forEach { it.entry.unregister() }
        val asked = List(3) { (shared.registry(1).consumeRestored("text") as MutableState<*>).value }
        assertEquals(listOf("", "middle", ""), asked)
    }

    @Test
    fun `nothing moves while a finger is down`() {
        val (a, b) = twins()
        shared.held = true
        a.value = "one"
        shared.settle()
        assertEquals("", b.value)
        shared.held = false
        shared.settle()
        assertEquals("one", b.value)
    }

    @Test
    fun `what a saver keeps only starts a later copy`() {
        val scrolled = List(2) { mutableIntStateOf(0) }
        shared.registry(0).registerProvider("scroll") { listOf(scrolled[0].intValue) }
        scrolled[0].intValue = 40
        assertEquals(listOf(40), shared.registry(1).consumeRestored("scroll"))
        shared.registry(1).registerProvider("scroll") { listOf(scrolled[1].intValue) }
        shared.settle()
        assertEquals(0, scrolled[1].intValue)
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

    @Test
    fun `chips come back from what is saved, none of them too`() {
        for (count in 0..2) {
            val chips = listOf(DSChip("Ana"), DSChip("Ben", leadingIcon = DSGlyph.search)).take(count)
            val saved = with(chipsSaver) { SaverScope { true }.save(chips) }
            assertEquals(chips, chipsSaver.restore(saved!!))
        }
    }
}
