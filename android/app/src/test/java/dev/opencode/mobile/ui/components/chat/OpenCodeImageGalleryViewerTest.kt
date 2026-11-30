package dev.opencode.mobile.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class OpenCodeImageGalleryViewerTest {
    private val two = listOf(OpenCodeGalleryImage(id = "a"), OpenCodeGalleryImage(id = "b"))

    @Test
    fun pageKeyIsTheImageIdInRange() {
        assertEquals("a", openCodeGalleryPageKey(two, 0))
        assertEquals("b", openCodeGalleryPageKey(two, 1))
    }

    @Test
    fun pageKeyPastTheEndOfAShrunkListDoesNotThrow() {
        // The viewer was on page 1 of 2 when the list shrank to one image (#1149).
        val shrunk = two.take(1)
        assertEquals(1, openCodeGalleryPageKey(shrunk, 1))
    }

    @Test
    fun indexFallbackKeyNeverCollidesWithAnImageId() {
        val numericIds = listOf(OpenCodeGalleryImage(id = "1"))
        assertNotEquals(openCodeGalleryPageKey(numericIds, 0), openCodeGalleryPageKey(numericIds, 1))
    }
}
