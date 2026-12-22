package dev.opencode.mobile.ui.sessionchat

import dev.opencode.mobile.domain.message.Message
import dev.opencode.mobile.domain.message.MessagePart
import dev.opencode.mobile.domain.message.MessageRole
import dev.opencode.mobile.domain.message.ToolStatus
import dev.opencode.mobile.markdown.MarkdownDocument
import org.junit.Assert.assertEquals

/**
 * Two assistant messages of one turn, each a markdown reply with a link and a hidden tool
 * between them, so nothing visible splits their text (#1267). Each body's text block carries
 * the document its message was prepared with, the way the display pipeline hands it over.
 */
internal fun mergedTextBodies(build: (List<MessagePart>) -> List<SessionChatTimelineBlock>): List<DisplayMessageBody> =
    listOf(
        mergedTextBody(id = "a1", textId = "t1", toolId = "todo1", text = "- **Android:** https://example.com/runs/1 (running)"),
        mergedTextBody(id = "a2", textId = "t2", toolId = "todo2", text = "Both builds finished.\n\n- **iOS:** https://example.com/runs/2"),
    ).map { (message, document) ->
        DisplayMessageBody(
            message = message,
            blocks =
                build(message.parts).map { block ->
                    if (block is SessionChatTimelineBlock.Text) block.copy(renderedMarkdown = document) else block
                },
        )
    }

internal fun mergedTextDocument(textId: String) = MarkdownDocument(sourceHash = textId.hashCode(), blocks = emptyList())

private fun mergedTextBody(
    id: String,
    textId: String,
    toolId: String,
    text: String,
): Pair<Message, MarkdownDocument> {
    val parts =
        listOf(
            MessagePart.Text(text = text, id = textId),
            MessagePart.Tool(toolName = "todowrite", status = ToolStatus.Completed, id = toolId),
        )
    return Message(id = id, role = MessageRole.Assistant, text = text, parts = parts) to mergedTextDocument(textId)
}

/** The merged turn shows each message's text as its own block, still carrying its document. */
internal fun assertMergedTextKeepsMarkdown(merged: List<DisplayMessageBody>) {
    val texts = merged.single().blocks.filterIsInstance<SessionChatTimelineBlock.Text>()
    assertEquals(listOf("p:t1", "p:t2"), texts.map { it.blockID })
    assertEquals(listOf(mergedTextDocument("t1"), mergedTextDocument("t2")), texts.map { it.renderedMarkdown })
}
