package dev.opencode.mobile.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class ComposerAttachmentTrayRulesTest {
    private fun visible(count: Int): Int {
        val content = 48 * count + 8 * (count - 1)
        return ComposerAttachmentTrayRules.visibleHeight(contentHeight = content, count = count, spacing = 8)
    }

    @Test
    fun upToTwoAttachments_showInFull() {
        assertEquals(48, visible(1))
        assertEquals(104, visible(2))
    }

    @Test
    fun moreAttachments_stopAtTwoAndAHalfRows() {
        assertEquals(136, visible(3))
        assertEquals(136, visible(14))
        assertEquals(136, visible(100))
    }
}
