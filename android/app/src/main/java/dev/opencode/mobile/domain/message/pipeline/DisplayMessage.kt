package dev.opencode.mobile.domain.message

import dev.opencode.mobile.markdown.MarkdownDocument
import dev.opencode.mobile.markdown.stableMarkdownSourceHash

data class DisplayMessage(
    val message: Message,
    val renderedMarkdown: MarkdownDocument? = null,
    /**
     * True when [renderedMarkdown] is still a structure-only parse (a streaming
     * FinalPlaceholder or format-first history) whose code colors arrive with a
     * later Final or HistoryEnrichment prepare. Final must not settle-reuse these.
     */
    val awaitingTextMateUpgrade: Boolean = false,
    /**
     * Documents for the text runs of a message that shows more than one text block (text split
     * by tools, files or thoughts), keyed by block id. [renderedMarkdown] covers a sole text
     * block only. While the message streams, the run being streamed is left out.
     */
    val textRunMarkdown: Map<String, TextRunMarkdown> = emptyMap(),
) {
    val id: String get() = message.id
    val text: String get() = message.text
    val isStreaming: Boolean
        get() =
            message.parts.any { part ->
                part is MessagePart.Text && part.isStreaming
            }
}

/** One text run's document and the text it was parsed from. */
data class TextRunMarkdown(
    val textHash: Int,
    val textLength: Int,
    val document: MarkdownDocument,
    /** False while the document still waits for code colors (structure only, or a partial fence). */
    val settled: Boolean,
) {
    fun matches(plain: String): Boolean = textLength == plain.length && textHash == stableMarkdownSourceHash(plain)

    companion object {
        fun of(
            plain: String,
            document: MarkdownDocument,
            settled: Boolean,
        ): TextRunMarkdown =
            TextRunMarkdown(
                textHash = stableMarkdownSourceHash(plain),
                textLength = plain.length,
                document = document,
                settled = settled,
            )
    }
}
