package dev.opencode.designsystem.playground

import org.junit.Assert.assertEquals
import org.junit.Test

class CompareChoiceTest {
    private val styles = listOf("hex", "linear", "opencode")

    @Test
    fun `it starts with the current style and the one after it`() {
        assertEquals("linear" to "opencode", CompareChoice.start("linear", styles).let { it.a to it.b })
        assertEquals("opencode" to "hex", CompareChoice.start("opencode", styles).let { it.a to it.b })
    }

    @Test
    fun `picking the other one's style swaps them`() {
        val start = CompareChoice("hex", "linear")
        assertEquals("linear" to "hex", start.pickA("linear").let { it.a to it.b })
        assertEquals("linear" to "hex", start.pickB("hex").let { it.a to it.b })
        assertEquals("hex" to "opencode", start.pickB("opencode").let { it.a to it.b })
    }

    @Test
    fun `a pick leaves the one that is drawn`() {
        val showsB = CompareChoice("hex", "linear", showsB = true)
        assertEquals("opencode", showsB.pickB("opencode").shown)
        assertEquals("linear", showsB.pickA("opencode").shown)
    }

    @Test
    fun `a new current style becomes A and is drawn`() {
        val showsB = CompareChoice("hex", "linear", showsB = true)
        assertEquals(CompareChoice("opencode", "linear", current = "opencode"), showsB.following("opencode"))
        assertEquals(CompareChoice("linear", "hex", current = "linear"), showsB.following("linear"))
    }

    @Test
    fun `the same current style changes nothing`() {
        val picked = CompareChoice("hex", "linear").pickA("opencode")
        assertEquals(picked, picked.following("hex"))
    }

    @Test
    fun `steps go round and past the other one's style`() {
        val start = CompareChoice("hex", "linear")
        assertEquals("opencode", start.step(ofB = false, 1, styles).a)
        assertEquals("opencode", start.step(ofB = false, -1, styles).a)
        assertEquals("opencode", start.step(ofB = true, 1, styles).b)
        assertEquals("linear", start.step(ofB = true, 1, styles).step(ofB = true, 1, styles).b)
        assertEquals("hex", start.step(ofB = true, 1, styles).a)
    }

    @Test
    fun `a full round of steps shows every style but the other one's`() {
        val all = bundledLibrary().styles.map { it.id }
        val start = CompareChoice.start(all.first(), all)
        val seen = generateSequence(start) { it.step(ofB = true, 1, all) }.take(all.size - 1).map { it.b }.toList()
        assertEquals(all - start.a, seen)
        assertEquals(start, seen.indices.fold(start) { choice, _ -> choice.step(ofB = true, -1, all) })
    }
}
