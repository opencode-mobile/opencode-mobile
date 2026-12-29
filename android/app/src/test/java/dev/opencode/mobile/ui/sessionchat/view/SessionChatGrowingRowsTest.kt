package dev.opencode.mobile.ui.sessionchat.view

import dev.opencode.mobile.domain.message.MessageRole
import dev.opencode.mobile.ui.sessionchat.SessionChatMessageItem
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionChatGrowingRowsTest {
    private val prompt = row("prompt", MessageRole.User)
    private val reply = row("reply", MessageRole.Assistant)

    @Test
    fun newestReplyGrows() {
        assertEquals(setOf("reply"), sessionChatGrowingRowIds(listOf(prompt, reply)))
        assertEquals(emptySet<String>(), sessionChatGrowingRowIds(emptyList()))
    }

    @Test
    fun replyKeepsGrowingAbovePromptsSentWhileItRuns() {
        val notice = row("notice", MessageRole.Notice)
        val firstSteer = row("steer-1", MessageRole.User)
        val secondSteer = row("steer-2", MessageRole.User)
        val rows = listOf(prompt, reply, notice, firstSteer, secondSteer)

        assertEquals(setOf("steer-2", "reply"), sessionChatGrowingRowIds(rows))
    }

    private fun row(
        id: String,
        role: MessageRole,
    ) = SessionChatMessageItem(id = id, role = role, text = id, metadataLabel = "")
}
