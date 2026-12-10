package dev.opencode.mobile.ui.sessionchat.view

import dev.opencode.mobile.markdown.OpenCodeMarkdownParser
import dev.opencode.mobile.ui.components.linkCardsShown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionChatLinkCardsTest {
    private val document = OpenCodeMarkdownParser.parse("See https://example.com/a and https://example.com/b")

    @Test
    fun settingOnShowsTheDocumentsLinks() {
        assertEquals(
            listOf("https://example.com/a", "https://example.com/b"),
            sessionChatLinkCards(document, enabled = true).map { it.url },
        )
    }

    @Test
    fun settingOffShowsNone() {
        assertTrue(sessionChatLinkCards(document, enabled = false).isEmpty())
    }

    @Test
    fun streamingReplyShowsNoneUntilItEnds() {
        assertTrue(sessionChatLinkCards(document, enabled = true, isStreaming = true).isEmpty())
    }

    @Test
    fun plainTextShowsNone() {
        assertTrue(sessionChatLinkCards(null, enabled = true).isEmpty())
    }

    @Test
    fun threeCardsShowUntilExpanded() {
        val links = OpenCodeMarkdownParser.parse("https://example.com/1 https://example.com/2 https://example.com/3 https://example.com/4").links

        assertEquals(3, linkCardsShown(links, expanded = false).size)
        assertEquals(4, linkCardsShown(links, expanded = true).size)
    }
}
