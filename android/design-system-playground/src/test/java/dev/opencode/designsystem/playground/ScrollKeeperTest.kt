package dev.opencode.designsystem.playground

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScrollKeeperTest {
    private val tops = mapOf("button" to 0, "chips" to 100, "card" to 250)

    @Test
    fun `the block at the top is held, with how far it is scrolled past`() {
        assertEquals(HeldBlock("chips", 40), heldBlock(tops, 140))
        assertEquals(HeldBlock("card", 0), heldBlock(tops, 250))
        assertEquals(HeldBlock("card", 500), heldBlock(tops, 750))
    }

    @Test
    fun `an unscrolled page holds nothing`() {
        assertNull(heldBlock(tops, 0))
        assertNull(heldBlock(emptyMap<String, Int>(), 10))
    }
}
