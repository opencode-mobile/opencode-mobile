package dev.opencode.mobile.domain.icon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BadgeEmojiTest {
    @Test
    fun singleEmojiSequencesAreValid() {
        listOf("🚀", "👩🏽‍💻", "🏳️‍🌈", "🇺🇦", "1️⃣", "☁️", "🖥️", "⚡️", "#⃣").forEach { emoji ->
            assertTrue(emoji, BadgeEmoji.isSingleEmoji(emoji))
        }
    }

    @Test
    fun lettersTextAndSeveralEmojiAreInvalid() {
        listOf("", "A", "1", "ab", "🚀🚀", "🇺🇦🇺", "A🚀", "é", " ").forEach { text ->
            assertFalse(text, BadgeEmoji.isSingleEmoji(text))
        }
    }

    @Test
    fun lastEmojiTakesTheLastValidGraphemeTyped() {
        assertEquals("👩🏽‍💻", BadgeEmoji.lastEmoji("🚀abc👩🏽‍💻"))
        assertEquals("🇺🇦", BadgeEmoji.lastEmoji("🚀🇺🇦x"))
        assertNull(BadgeEmoji.lastEmoji("abc"))
    }

    @Test
    fun graphemesKeepCombiningMarksAndSequencesTogether() {
        assertEquals(listOf("é", "x"), BadgeGraphemes.clusters("éx"))
        assertEquals(listOf("👩🏽‍💻", "🇺🇦", "1️⃣"), BadgeGraphemes.clusters("👩🏽‍💻🇺🇦1️⃣"))
        assertEquals("П", BadgeGraphemes.first("Проект"))
    }
}
