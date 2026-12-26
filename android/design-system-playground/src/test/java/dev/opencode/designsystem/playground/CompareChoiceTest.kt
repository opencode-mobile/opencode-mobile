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
}
