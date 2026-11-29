package dev.opencode.mobile.ui.sessionchat.view

import dev.opencode.mobile.domain.message.MessageRole
import dev.opencode.mobile.ui.components.OpenCodeAttachmentImageSource
import dev.opencode.mobile.ui.components.OpenCodeAttachmentVariant
import dev.opencode.mobile.ui.components.OpenCodeOutgoingMessageContent
import dev.opencode.mobile.ui.sessionchat.SessionChatAttachmentItem
import dev.opencode.mobile.ui.sessionchat.SessionChatMessageItem
import dev.opencode.mobile.ui.sessionchat.SessionChatTimelineBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionChatOutgoingContentTest {
    @Test
    fun `a lone sent attachment sits above the text, as on iOS`() {
        val message =
            userMessage(
                SessionChatTimelineBlock.Text(blockID = "text", text = "These buttons don't match."),
                SessionChatTimelineBlock.Attachment(blockID = "file", attachment = image("file")),
            )

        val content = message.outgoingContent(onShowFullMessage = null)

        assertEquals(2, content.size)
        assertTrue(content[0] is OpenCodeOutgoingMessageContent.Attachment)
        assertTrue(content[1] is OpenCodeOutgoingMessageContent.Text)
    }

    @Test
    fun `text alone stays a single text block`() {
        val message = userMessage(SessionChatTimelineBlock.Text(blockID = "text", text = "Run the tests."))

        val content = message.outgoingContent(onShowFullMessage = null)

        assertEquals(listOf(OpenCodeOutgoingMessageContent.Text(text = "Run the tests.")), content)
    }

    private fun userMessage(vararg blocks: SessionChatTimelineBlock): SessionChatMessageItem =
        SessionChatMessageItem(id = "msg", role = MessageRole.User, text = "", metadataLabel = "", blocks = blocks.toList())

    private fun image(id: String): SessionChatAttachmentItem =
        SessionChatAttachmentItem(
            id = id,
            filename = "$id.png",
            variant = OpenCodeAttachmentVariant.Image,
            signature = id,
            imageSource = OpenCodeAttachmentImageSource.DataUrl("data:image/png;base64,AQID", "image/png"),
        )
}
