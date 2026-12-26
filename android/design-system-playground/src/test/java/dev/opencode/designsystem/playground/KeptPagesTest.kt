package dev.opencode.designsystem.playground

import org.junit.Assert.assertEquals
import org.junit.Test

class KeptPagesTest {
    private val styles = listOf("hex", "linear", "opencode")
    private var made = 0
    private val pages = KeptPages { ++made }

    @Test
    fun `one page stays the same in another style`() {
        assertEquals(listOf(1, 1, 1), listOf(pages.one("hex"), pages.one("linear"), pages.one("hex")))
    }

    @Test
    fun `the page goes to the column of the style it showed`() {
        pages.one("hex")
        pages.one("linear")
        assertEquals(mapOf("hex" to 2, "linear" to 1, "opencode" to 3), pages.all(styles))
    }

    @Test
    fun `the column of the shown style becomes the page`() {
        val columns = pages.all(styles)
        assertEquals(columns, pages.all(styles))
        assertEquals(columns["opencode"], pages.one("opencode"))
        assertEquals(columns["opencode"], pages.one("hex"))
    }
}
