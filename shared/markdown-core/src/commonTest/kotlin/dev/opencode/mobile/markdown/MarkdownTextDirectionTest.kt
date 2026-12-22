package dev.opencode.mobile.markdown

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MarkdownTextDirectionTest {
    private fun direction(markdown: String): String? = OpenCodeMarkdownParser.parse(markdown).direction

    @Test
    fun englishIsLeftToRight() {
        assertEquals("ltr", direction("# How formatting works\n\nIt divides by 100."))
    }

    @Test
    fun arabicIsRightToLeftEvenAfterInlineCode() {
        assertEquals("rtl", direction("`formatMoney()` تقسم على 100."))
    }

    @Test
    fun hebrewInAListIsRightToLeft() {
        assertEquals("rtl", direction("1. 42\n2. שלום"))
    }

    @Test
    fun codeAloneHasNoDirection() {
        assertNull(direction("```ts\nconst x = 1\n```"))
    }

    @Test
    fun theFirstLetterDecides() {
        assertEquals("ltr", direction("OK, تم."))
    }
}
