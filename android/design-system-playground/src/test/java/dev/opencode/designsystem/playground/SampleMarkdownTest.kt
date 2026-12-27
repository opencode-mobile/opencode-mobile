package dev.opencode.designsystem.playground

import org.junit.Assert.assertEquals
import org.junit.Test

class SampleMarkdownTest {
    @Test
    fun `a missing sample says so in its own place`() {
        assertEquals("no sample \"guide\"", sampleDocument("guide") { emptyMap() }.exceptionOrNull()?.message)
        assertEquals("no file", sampleDocument("guide") { error("no file") }.exceptionOrNull()?.message)
    }
}
