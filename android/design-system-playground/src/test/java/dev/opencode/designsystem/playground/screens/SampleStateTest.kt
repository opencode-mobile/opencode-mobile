package dev.opencode.designsystem.playground.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SampleStateTest {
    @Test
    fun `a value outlives whoever asked for it`() {
        val state = SampleState()
        state.value("query") { "" }.value = "harbour"
        assertEquals("harbour", state.value("query") { "" }.value)
        assertEquals("", state.value("name") { "" }.value)
    }

    @Test
    fun `reset goes back to the first state and starts a new round`() {
        val state = SampleState()
        state.value("saved") { false }.value = true
        state.cover = "menu"
        val round = state.round
        state.reset()
        assertEquals(false, state.value("saved") { false }.value)
        assertNull(state.cover)
        assertEquals(round + 1, state.round)
    }

    @Test
    fun `a tap notice says it is a demo`() {
        assertEquals("Share · demo", demoNotice("Share"))
    }
}
