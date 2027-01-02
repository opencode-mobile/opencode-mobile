package dev.opencode.mobile.ui.components.input

import dev.opencode.mobile.ui.components.ComposerAttachmentTileRules
import dev.opencode.mobile.ui.components.composerAttachmentViewedAfterRemoving
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ComposerAttachmentTileRulesTest {
    private fun visible(vararg spans: Int): Int = ComposerAttachmentTileRules.visibleCount(spans.toList(), columns = 5)

    @Test
    fun attachmentsThatFit_allShow() {
        assertEquals(1, visible(1))
        assertEquals(5, visible(1, 1, 1, 1, 1))
        assertEquals(4, visible(1, 2, 1, 1))
    }

    @Test
    fun moreAttachments_leaveRoomForShowAll() {
        assertEquals(4, visible(1, 1, 1, 1, 1, 1))
        assertEquals(3, visible(1, 2, 1, 1, 1))
        assertEquals(2, visible(2, 2, 2))
        assertEquals(2, visible(1, 2, 2, 1))
        assertEquals(4, visible(*IntArray(100) { 1 }))
    }

    @Test
    fun tilesFillTheRow() {
        listOf(272f, 342f, 364f, 700f).forEach { width ->
            val columns = ComposerAttachmentTileRules.columns(width)
            val row = ComposerAttachmentTileRules.tileWidth(width, columns) * columns + ComposerAttachmentTileRules.SPACING * (columns - 1)
            assertEquals(width, row, 0.01f)
        }
    }

    @Test
    fun wideComposers_showMoreColumns() {
        assertEquals(5, ComposerAttachmentTileRules.columns(272f))
        assertEquals(5, ComposerAttachmentTileRules.columns(364f))
        assertEquals(9, ComposerAttachmentTileRules.columns(700f))
    }

    @Test
    fun removingTheViewedPicture_showsTheOneThatTakesItsPlace() {
        val ids = listOf("a", "b", "c")
        assertEquals("b", composerAttachmentViewedAfterRemoving(ids, "a"))
        assertEquals("b", composerAttachmentViewedAfterRemoving(ids, "c"))
        assertNull(composerAttachmentViewedAfterRemoving(listOf("a"), "a"))
    }
}
