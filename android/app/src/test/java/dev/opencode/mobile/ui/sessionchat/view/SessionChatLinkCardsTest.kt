package dev.opencode.mobile.ui.sessionchat.view

import dev.opencode.mobile.markdown.OpenCodeMarkdownParser
import dev.opencode.mobile.ui.components.linkCardsShown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionChatLinkCardsTest {
    private val document = documentLinking(1..2)

    @Test
    fun settingOnShowsTheDocumentsLinks() {
        assertEquals(
            listOf("https://github.com/example/app/pull/1", "https://github.com/example/app/pull/2"),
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
        val links = documentLinking(1..4).links

        assertEquals(3, linkCardsShown(links, expanded = false).size)
        assertEquals(4, linkCardsShown(links, expanded = true).size)
    }

    private fun documentLinking(pulls: IntRange) =
        OpenCodeMarkdownParser.parse(pulls.joinToString(" and ") { "https://github.com/example/app/pull/$it" })
}
