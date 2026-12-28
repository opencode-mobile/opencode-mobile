package dev.opencode.mobile.markdown

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class MarkdownParseRequest(
    val markdown: String,
    val variant: String = "standalone",
    /**
     * When true, parse block structure with empty code spans (no highlighting). Used for
     * structure-first streaming first paint; otherwise fences are colored by highlight-core.
     */
    val structureOnly: Boolean = false,
)

@Serializable
data class MarkdownDocument(
    val renderTreeVersion: Int = 1,
    val sourceHash: Int,
    val blocks: List<MarkdownBlock>,
    val diagnostics: List<MarkdownDiagnostic> = emptyList(),
    /**
     * The text's own direction, "rtl" or "ltr", from its first letter outside code; null when it
     * has none. The apps lay the message out in this direction, so an English reply reads left
     * to right in a right-to-left app and an Arabic reply right to left in a left-to-right one.
     */
    val direction: String? = null,
    /** The web links in the text, once each, in reading order; the apps show them as Link Cards. */
    val links: List<MarkdownLinkPreview> = emptyList(),
)

@Serializable
sealed interface MarkdownBlock {
    @Serializable
    @SerialName("paragraph")
    data class Paragraph(
        val inlines: List<MarkdownInline>,
    ) : MarkdownBlock

    @Serializable
    @SerialName("heading")
    data class Heading(
        val level: Int,
        val inlines: List<MarkdownInline>,
    ) : MarkdownBlock

    @Serializable
    @SerialName("blockquote")
    data class BlockQuote(
        val blocks: List<MarkdownBlock>,
    ) : MarkdownBlock

    @Serializable
    @SerialName("bulletList")
    data class BulletList(
        val items: List<MarkdownListItem>,
    ) : MarkdownBlock

    @Serializable
    @SerialName("orderedList")
    data class OrderedList(
        val start: Int,
        val items: List<MarkdownListItem>,
    ) : MarkdownBlock

    @Serializable
    @SerialName("codeBlock")
    data class CodeBlock(
        val language: String?,
        val code: String,
        val lines: List<String>,
        val spans: List<CodeSpan>,
    ) : MarkdownBlock

    @Serializable
    @SerialName("diffBlock")
    data class DiffBlock(
        val language: String?,
        val lines: List<DiffLine>,
    ) : MarkdownBlock

    @Serializable
    @SerialName("table")
    data class Table(
        val header: MarkdownTableRow,
        val rows: List<MarkdownTableRow>,
        /** One per header cell, from the delimiter row. */
        val alignments: List<MarkdownTableAlignment> = emptyList(),
    ) : MarkdownBlock

    @Serializable
    @SerialName("thematicBreak")
    data object ThematicBreak : MarkdownBlock
}

@Serializable
data class MarkdownListItem(
    /** The item's first paragraph; empty when it starts with another kind of block. */
    val inlines: List<MarkdownInline>,
    /** What follows inside the item: nested lists, code, further paragraphs. */
    val blocks: List<MarkdownBlock> = emptyList(),
    /** Whether a task item (`- [x]`) is done; null for an ordinary item. */
    val checked: Boolean? = null,
)

@Serializable
enum class MarkdownTableAlignment {
    Start,
    Center,
    End,
}

@Serializable
data class MarkdownTableRow(
    val cells: List<MarkdownTableCell>,
)

@Serializable
data class MarkdownTableCell(
    val inlines: List<MarkdownInline>,
)

@Serializable
sealed interface MarkdownInline {
    @Serializable
    @SerialName("text")
    data class Text(
        val text: String,
    ) : MarkdownInline

    @Serializable
    @SerialName("emphasis")
    data class Emphasis(
        val children: List<MarkdownInline>,
    ) : MarkdownInline

    @Serializable
    @SerialName("strong")
    data class Strong(
        val children: List<MarkdownInline>,
    ) : MarkdownInline

    @Serializable
    @SerialName("strikethrough")
    data class Strikethrough(
        val children: List<MarkdownInline>,
    ) : MarkdownInline

    @Serializable
    @SerialName("code")
    data class Code(
        val code: String,
    ) : MarkdownInline

    @Serializable
    @SerialName("link")
    data class Link(
        val destination: String,
        val children: List<MarkdownInline>,
    ) : MarkdownInline

    @Serializable
    @SerialName("imageAlt")
    data class ImageAlt(
        val alt: String,
    ) : MarkdownInline

    @Serializable
    @SerialName("softBreak")
    data object SoftBreak : MarkdownInline

    @Serializable
    @SerialName("hardBreak")
    data object HardBreak : MarkdownInline
}

@Serializable
data class CodeSpan(
    val start: Int,
    val end: Int,
    val role: CodeTokenRole,
)

@Serializable
data class DiffLine(
    val kind: DiffLineKind,
    val text: String,
    val spans: List<CodeSpan>,
)

@Serializable
enum class DiffLineKind {
    Context,
    Added,
    Deleted,
    Header,
}

@Serializable
enum class CodeTokenRole {
    Plain,
    Comment,
    Keyword,
    String,
    Number,
    Type,
    Function,
    Property,
    Variable,
    Constant,
    Operator,
    Punctuation,
    Tag,
    Attribute,
    Inserted,
    Deleted,
    Warning,
    Critical,
}

@Serializable
data class MarkdownDiagnostic(
    val kind: MarkdownDiagnosticKind,
    val message: String,
)

@Serializable
enum class MarkdownDiagnosticKind {
    RawHtmlLiteral,
    ImageOmitted,
    MalformedTable,
    UnsupportedLanguage,
    HighlighterFallback,
    HighlighterBackendFallback,
}

object OpenCodeMarkdownJson {
    val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            classDiscriminator = "type"
        }

    fun parseMarkdownJson(requestJson: String): String {
        val request = json.decodeFromString<MarkdownParseRequest>(requestJson)
        val codeHighlighter =
            if (request.structureOnly) OpenCodeStructureOnlyHighlighter else OpenCodeHighlightCoreCodeHighlighter
        return json.encodeToString(
            OpenCodeMarkdownParser.parse(
                markdown = request.markdown,
                codeHighlighter = codeHighlighter,
            ),
        )
    }
}

object OpenCodeMarkdownParser {
    /**
     * Parses [markdown] into blocks, coloring code fences with [codeHighlighter]. Pass
     * [OpenCodeStructureOnlyHighlighter] for block structure without spans.
     */
    fun parse(
        markdown: String,
        codeHighlighter: OpenCodeCodeHighlighter = OpenCodeHighlightCoreCodeHighlighter,
    ): MarkdownDocument {
        if (markdown.isBlank()) {
            return MarkdownDocument(sourceHash = stableMarkdownSourceHash(markdown), blocks = emptyList())
        }

        val context = BlockContext(codeHighlighter)
        val lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val blocks = parseBlocks(lines, context, depth = 0)
        return MarkdownDocument(
            sourceHash = stableMarkdownSourceHash(markdown),
            blocks = blocks,
            diagnostics = context.diagnostics.distinct(),
            direction = markdownTextDirection(blocks),
            links = markdownLinkPreviews(blocks),
        )
    }

    private class BlockContext(
        val codeHighlighter: OpenCodeCodeHighlighter,
        val diagnostics: MutableList<MarkdownDiagnostic> = mutableListOf(),
    ) {
        fun inlines(text: String): List<MarkdownInline> {
            val parsed = parseInlines(text)
            diagnostics += parsed.diagnostics
            return parsed.inlines
        }
    }

    /** The blocks in [lines]; list items and quotes hold their own, parsed the same way. */
    private fun parseBlocks(
        lines: List<String>,
        context: BlockContext,
        depth: Int,
    ): List<MarkdownBlock> {
        if (depth >= MAX_BLOCK_DEPTH) {
            return listOf(MarkdownBlock.Paragraph(context.inlines(lines.joinToString("\n").trim())))
        }
        val blocks = mutableListOf<MarkdownBlock>()
        var index = 0
        while (index < lines.size) {
            val line = lines[index]
            if (line.isBlank()) {
                index += 1
                continue
            }

            val parsed =
                parseFence(lines, index, context)
                    ?: parseTable(lines, index, context)
                    ?: parseHeading(line, index, context)
                    ?: parseThematicBreak(line, index)
                    ?: parseQuote(lines, index, context, depth)
                    ?: parseList(lines, index, context, depth)
                    ?: parseParagraph(lines, index, context, depth)
            blocks += parsed.block
            index = parsed.nextIndex
        }
        return blocks
    }

    private fun parseHeading(
        line: String,
        index: Int,
        context: BlockContext,
    ): ParseResult? {
        val heading = headingRegex.find(line) ?: return null
        val level = heading.groupValues[1].length.coerceIn(1, 6)
        val inlines = context.inlines(heading.groupValues[2].trim())
        return ParseResult(MarkdownBlock.Heading(level = level, inlines = inlines), nextIndex = index + 1)
    }

    private fun parseThematicBreak(
        line: String,
        index: Int,
    ): ParseResult? =
        if (isThematicBreak(line)) ParseResult(MarkdownBlock.ThematicBreak, nextIndex = index + 1) else null

    /** Three or more of one of `-`, `*`, `_`, with any spaces between: `---`, `* * *`. */
    private fun isThematicBreak(line: String): Boolean {
        val marks = line.filterNot { it.isWhitespace() }
        return marks.length >= 3 && marks[0] in "-*_" && marks.all { it == marks[0] }
    }

    private fun parseQuote(
        lines: List<String>,
        start: Int,
        context: BlockContext,
        depth: Int,
    ): ParseResult? {
        if (!lines[start].trimStart().startsWith(">")) return null
        val content = mutableListOf<String>()
        var index = start
        while (index < lines.size && lines[index].trimStart().startsWith(">")) {
            // One space after the marker belongs to it; more is the content's own indentation.
            content += lines[index].trimStart().removePrefix(">").removePrefix(" ")
            index += 1
        }
        return ParseResult(MarkdownBlock.BlockQuote(parseBlocks(content, context, depth + 1)), nextIndex = index)
    }

    private fun parseParagraph(
        lines: List<String>,
        start: Int,
        context: BlockContext,
        depth: Int,
    ): ParseResult {
        val paragraph = mutableListOf<String>()
        var index = start
        // The first line is the paragraph's even if it looks like a block no parser took.
        while (index < lines.size && (index == start || !startsBlock(lines, index))) {
            val line = lines[index]
            if (rawHtmlRegex.containsMatchIn(line)) {
                context.diagnostics +=
                    MarkdownDiagnostic(
                        MarkdownDiagnosticKind.RawHtmlLiteral,
                        "Raw HTML was rendered as literal text.",
                    )
            }
            // In a list item or quote, indentation only places the line in it.
            paragraph += if (depth > 0) line.trimStart() else line
            index += 1
        }
        return ParseResult(MarkdownBlock.Paragraph(context.inlines(paragraph.joinToString("\n"))), nextIndex = index)
    }

    /** One list marker line: `- item`, `12. item`. Widths are in columns. */
    private class ListMarker(
        val indent: Int,
        /** The number of an ordered item; null for a bullet. */
        val number: Int?,
        val contentOffset: Int,
        val content: String,
    )

    private fun listMarker(line: String): ListMarker? {
        if (isThematicBreak(line)) return null
        val match = listItemRegex.find(line) ?: return null
        val (indentation, marker, gap, content) = match.destructured
        val indent = columns(indentation)
        val gapWidth = columns(gap).let { if (it > MAX_MARKER_GAP) 1 else it }
        return ListMarker(
            indent = indent,
            number = if (marker.length > 1) marker.dropLast(1).toIntOrNull() ?: 1 else null,
            contentOffset = indent + marker.length + gapWidth,
            content = content,
        )
    }

    /**
     * A list and everything inside its items. Items may be apart by blank lines. After a blank
     * line a number that neither continues the count nor repeats the first starts a list of its
     * own, so it shows as written.
     */
    private fun parseList(
        lines: List<String>,
        start: Int,
        context: BlockContext,
        depth: Int,
    ): ParseResult? {
        val first = listMarker(lines[start]) ?: return null
        val items = mutableListOf<MarkdownListItem>()
        var marker: ListMarker = first
        var index = start
        while (true) {
            val end = listItemEnd(lines, index, marker)
            items += parseListItem(marker, lines.subList(index + 1, end), context, depth)
            index = end
            var next = end
            while (next < lines.size && lines[next].isBlank()) next += 1
            val sibling = lines.getOrNull(next)?.let(::listMarker) ?: break
            if ((sibling.number == null) != (first.number == null)) break
            if (next > end && first.number != null && sibling.number != first.number && sibling.number != first.number + items.size) break
            marker = sibling
            index = next
        }
        val block =
            if (first.number != null) {
                MarkdownBlock.OrderedList(start = first.number, items = items)
            } else {
                MarkdownBlock.BulletList(items)
            }
        return ParseResult(block, nextIndex = index)
    }

    /**
     * The line after the last one inside the item that [marker] opens at [start]. A line is
     * inside when it is indented to the item's text, or by two columns: agents often indent by
     * two under `1.`. A fence opened inside keeps its lines whatever their indentation.
     */
    private fun listItemEnd(
        lines: List<String>,
        start: Int,
        marker: ListMarker,
    ): Int {
        val childIndent = minOf(marker.contentOffset, marker.indent + MIN_CHILD_INDENT)
        var fence = fenceRegex.find(marker.content)?.groupValues?.get(1)
        var end = start + 1
        var index = start + 1
        while (index < lines.size) {
            val line = lines[index]
            val opened = fence
            if (opened != null) {
                if (line.closesFence(opened)) fence = null
                end = index + 1
            } else if (line.isNotBlank()) {
                if (columns(line.takeWhile { it.isWhitespace() }) < childIndent) break
                fence = fenceRegex.find(line)?.groupValues?.get(1)
                end = index + 1
            }
            index += 1
        }
        return end
    }

    private fun parseListItem(
        marker: ListMarker,
        childLines: List<String>,
        context: BlockContext,
        depth: Int,
    ): MarkdownListItem {
        val task = taskRegex.find(marker.content)
        val content = task?.groupValues?.get(2) ?: marker.content
        // The first child line sets how far all of them move back, so deeper ones stay deeper.
        val childIndent =
            childLines.firstOrNull { it.isNotBlank() }?.let { line -> columns(line.takeWhile { it.isWhitespace() }) } ?: 0
        val dedent = minOf(childIndent, marker.contentOffset)
        val lines = listOf(if (childLines.isEmpty()) content.trim() else content) + childLines.map { dropIndent(it, dedent) }
        val blocks = parseBlocks(lines, context, depth + 1)
        val lead = blocks.firstOrNull() as? MarkdownBlock.Paragraph
        return MarkdownListItem(
            inlines = lead?.inlines.orEmpty(),
            blocks = if (lead != null) blocks.drop(1) else blocks,
            checked = task?.let { it.groupValues[1] != " " },
        )
    }

    /** The columns [whitespace] takes, with tab stops every four. */
    private fun columns(whitespace: String): Int =
        whitespace.fold(0) { column, char -> if (char == '\t') column + TAB_STOP - column % TAB_STOP else column + 1 }

    /** [line] without its first [count] columns of whitespace, or all it has when that is less. */
    private fun dropIndent(
        line: String,
        count: Int,
    ): String {
        var column = 0
        var index = 0
        while (column < count && index < line.length && line[index].isWhitespace()) {
            column += if (line[index] == '\t') TAB_STOP - column % TAB_STOP else 1
            index += 1
        }
        return " ".repeat((column - count).coerceAtLeast(0)) + line.substring(index)
    }

    /**
     * [prefix], the start of a longer text cut part way through its last line, with the inline
     * markers that line leaves open closed, so [parse] renders it as it renders the whole text up
     * to the cut: bold, italic, strikethrough, inline code, and link and image text or destinations (#1043).
     *
     * A marker is open when this parser finds no closer for it in the prefix; the whole text is
     * taken to close it after the cut. Its closer goes at the end of the prefix, inner markers
     * first, so the caller can put "…" after it. Where a closer cannot give the same rendering
     * the opener is dropped instead: a link whose text or destination was cut shows its text
     * plain, since its destination is unknown or incomplete.
     *
     * Only the last line's inline markers are repaired, and only as this parser reads them: a
     * last line inside a code fence, a fence line or a table row is returned unchanged; markers
     * in inline code are not markers; an opener after a backslash (`\*`), after a letter or
     * digit (`snake_case`), or before a space is literal text. An opener on an earlier line of
     * the same paragraph is not closed.
     */
    fun closeMarkersLeftOpen(prefix: String): String {
        val lineStart = prefix.lastIndexOf('\n') + 1
        if (isInFence(prefix, lineStart)) return prefix
        val line = prefix.substring(lineStart)
        val contentStart = inlineContentStart(line) ?: return prefix
        return prefix.substring(0, lineStart + contentStart) +
            closeInlines(line.substring(contentStart), closing = true)
    }

    /** Whether the line at [lineStart] is a fence line or inside a fence, as [parse] reads fences. */
    private fun isInFence(
        text: String,
        lineStart: Int,
    ): Boolean {
        var fence: String? = null
        var start = 0
        while (true) {
            val end = text.indexOf('\n', start).let { if (it < 0) text.length else it }
            val line = text.substring(start, end)
            val opened = fence
            if (opened != null) {
                if (start == lineStart) return true
                if (line.closesFence(opened)) fence = null
            } else {
                val match = fenceRegex.find(line)
                if (match != null) {
                    if (start == lineStart) return true
                    fence = match.groupValues[1]
                }
            }
            if (start >= lineStart || end >= text.length) return false
            start = end + 1
        }
    }

    /** Where [parse] starts reading inlines in [line], or null when it reads none to repair. */
    private fun inlineContentStart(line: String): Int? {
        if (line.isBlank() || isThematicBreak(line)) return null
        if (line.trimStart().startsWith("|")) return null
        headingRegex.find(line)?.let { return it.groups[2]?.range?.first }
        val marker = nestedMarkersRegex.find(line)
        if (marker != null) return marker.range.last + 1
        return 0
    }

    /**
     * Walks [text] as [parseInlines] does. At the first marker it finds no closer for, closes it
     * and what it contains when [closing]; else drops it and every later one. A marker of a kind
     * in [open], already open around [text], is dropped too: it cannot nest in itself. So calls
     * nest no deeper than there are kinds of marker, however many openers the text has.
     */
    private fun closeInlines(
        text: String,
        closing: Boolean,
        open: Set<String> = emptySet(),
    ): String {
        val emphasis = EmphasisScanner(text)
        // The text so far without the dropped markers; what follows [copied] is not in it yet.
        val kept = StringBuilder()
        var copied = 0
        var labelsClose = true
        var index = 0

        fun before(end: Int) = kept.toString() + text.substring(copied, end)

        fun drop(length: Int) {
            kept.append(text, copied, index)
            index += length
            copied = index
        }
        while (index < text.length) {
            when {
                isEscape(text, index) -> index += 2
                text[index] == '`' -> {
                    val end = text.indexOf('`', index + 1)
                    if (end > index) {
                        index = end + 1
                    } else if (isLiteralOpener(text, index, 1)) {
                        index += 1
                    } else if (text.isBlankFrom(index + 1)) {
                        return before(index).trimEnd()
                    } else if (closing) {
                        // Code is not markdown: nothing in it is repaired.
                        return closeOrDrop(before(index), "`", text.substring(index + 1)) { it }
                    } else {
                        drop(1)
                    }
                }
                text.startsWith("![", index) -> {
                    val closeLabel = text.indexOf("](", index + 2)
                    val closeUrl = if (closeLabel >= 0) text.indexOf(')', closeLabel + 2) else -1
                    if (closeUrl >= 0) {
                        index = closeUrl + 1
                    } else {
                        val alt = if (closeLabel >= 0) text.substring(index + 2, closeLabel) else text.substring(index + 2)
                        // Only the alt text shows and the image is never loaded, so a cut
                        // destination still gives the same image.
                        return when {
                            alt.isBlank() -> before(index).trimEnd()
                            !closing -> before(index) + alt
                            closeLabel >= 0 -> before(text.length) + ")"
                            else -> before(text.length) + "]()"
                        }
                    }
                }
                text[index] == '<' && looksLikeAngleAutolink(text, index) -> {
                    val close = text.indexOf('>', index + 1)
                    index = if (close > index + 1) close + 1 else index + 1
                }
                text[index] == '[' -> {
                    val closeLabel = if (labelsClose) text.indexOf("](", index + 1) else -1
                    labelsClose = closeLabel >= 0
                    val closeUrl = if (closeLabel >= 0) text.indexOf(')', closeLabel + 2) else -1
                    if (closeUrl >= 0) {
                        index = closeUrl + 1
                    } else if (closeLabel >= 0) {
                        // A cut link has no destination to keep: its text shows plain.
                        return before(index) + text.substring(index + 1, closeLabel)
                    } else {
                        drop(1)
                    }
                }
                looksLikeBareAutolink(text, index) -> {
                    index = matchBareAutolink(text, index)?.endIndex ?: (index + 1)
                }
                text[index] in EMPHASIS_CHARS -> {
                    val marker = emphasis.markerAt(index)
                    val end = marker?.let { emphasis.closingMarker(it, index) } ?: -1
                    if (marker == null) {
                        index = emphasis.runEnd(index)
                    } else if (end > index) {
                        index = end + marker.length
                    } else if (isLiteralOpener(text, index, marker.length)) {
                        index += marker.length
                    } else if (text.isBlankFrom(index + marker.length)) {
                        return before(index).trimEnd()
                    } else if (closing && marker !in open) {
                        return closeOrDrop(before(index), marker, text.substring(index + marker.length)) {
                            closeInlines(it, closing = true, open = open + marker)
                        }
                    } else {
                        drop(marker.length)
                    }
                }
                else -> index += 1
            }
        }
        return before(text.length)
    }

    private fun String.isBlankFrom(start: Int): Boolean = (start until length).all { this[it].isWhitespace() }

    /**
     * An opener with no closer that is read as text rather than as cut: escaped, or for
     * emphasis, inside a word or followed by a space.
     */
    private fun isLiteralOpener(
        text: String,
        index: Int,
        length: Int,
    ): Boolean {
        val previous = text.getOrNull(index - 1)
        val next = text.getOrNull(index + length)
        if (previous == '\\') return true
        if (text[index] == '`') return false
        if (previous != null && previous.isLetterOrDigit()) return true
        return next != null && next.isWhitespace()
    }

    /**
     * [before], [marker] and [inner] with the marker closed at the end, after [closeInner] closed
     * what it contains, when [parseInlines] then pairs the two; else with the inner openers
     * dropped, or without the marker itself.
     */
    private fun closeOrDrop(
        before: String,
        marker: String,
        inner: String,
        closeInner: (String) -> String,
    ): String {
        val closedInner = closeInner(inner)
        for (candidateInner in listOf(closedInner, closeInlines(inner, closing = false))) {
            val candidate = before + marker + candidateInner + marker
            val end =
                if (marker == "`") {
                    candidate.indexOf(marker, before.length + 1)
                } else {
                    EmphasisScanner(candidate).closingMarker(marker, before.length)
                }
            if (end == candidate.length - marker.length) return candidate
        }
        return before + closedInner
    }

    /**
     * Finds the emphasis markers in one [text] and what closes them. A kind of marker found
     * unclosed once is not looked for again, so a text of openers is read a bounded number of times.
     */
    private class EmphasisScanner(
        private val text: String,
    ) {
        private val unclosed = mutableSetOf<String>()

        /**
         * The bold, italic or strikethrough marker at [index], the longest that fits; null when
         * there is none, as in a run too long to be one.
         */
        fun markerAt(index: Int): String? {
            val char = text[index]
            val run = if (char in EMPHASIS_CHARS) runEnd(index) - index else 0
            return when {
                run == 0 || run > MAX_EMPHASIS_RUN -> null
                char == '~' -> if (run == 2) "~~" else null
                else -> if (run >= 2) "$char$char" else "$char"
            }
        }

        /** Where the run of one repeated character at [index] ends. */
        fun runEnd(index: Int): Int {
            var end = index + 1
            while (end < text.length && text[end] == text[index]) end += 1
            return end
        }

        /**
         * Where the [marker] that closes the one opened at [open] starts, or -1 when the one at
         * [open] opens nothing. As in CommonMark, an opener has text right after it and a closer
         * right before it, and an underscore inside a word (`snake_case`) is neither. Markers in
         * inline code and escaped ones are text. In a run of three, a two-character marker takes
         * the last two, so `**bold *it***` closes the inner one first.
         */
        fun closingMarker(
            marker: String,
            open: Int,
        ): Int {
            val char = marker[0]
            val from = open + marker.length
            if (marker in unclosed || from >= text.length || text[from].isWhitespace()) return -1
            if (char == '_' && text.getOrNull(open - 1)?.isLetterOrDigit() == true) return -1
            var codeCanOpen = true
            // The rest of the opening run closes nothing.
            var index = if (text[from] == char) runEnd(from) else from
            while (index < text.length) {
                when {
                    isEscape(text, index) -> index += 2
                    text[index] == '`' && codeCanOpen -> {
                        val end = text.indexOf('`', index + 1)
                        if (end < 0) codeCanOpen = false
                        index = if (end < 0) index + 1 else end + 1
                    }
                    text[index] == char -> {
                        val end = runEnd(index)
                        if (closes(marker, index, end)) return end - marker.length
                        index = end
                    }
                    else -> index += 1
                }
            }
            unclosed += marker
            return -1
        }

        /** Whether the run from [start] to [end] can close [marker]. */
        private fun closes(
            marker: String,
            start: Int,
            end: Int,
        ): Boolean {
            val run = end - start
            val fits =
                when {
                    marker == "~~" -> run == 2
                    marker.length == 1 -> run == 1 || run == MAX_EMPHASIS_RUN
                    else -> run == 2 || run == MAX_EMPHASIS_RUN
                }
            if (!fits || text[start - 1].isWhitespace()) return false
            return marker[0] != '_' || text.getOrNull(end)?.isLetterOrDigit() != true
        }
    }

    /** A backslash that makes the punctuation after it plain text. */
    private fun isEscape(
        text: String,
        index: Int,
    ): Boolean = text[index] == '\\' && index + 1 < text.length && text[index + 1] in escapablePunctuation

    private fun startsBlock(
        lines: List<String>,
        index: Int,
    ): Boolean {
        val line = lines[index]
        return line.isBlank() ||
            fenceRegex.containsMatchIn(line) ||
            headingRegex.containsMatchIn(line) ||
            isThematicBreak(line) ||
            line.trimStart().startsWith(">") ||
            listItemRegex.containsMatchIn(line) ||
            isTableStart(lines, index)
    }

    private fun parseFence(
        lines: List<String>,
        start: Int,
        context: BlockContext,
    ): ParseResult? {
        val codeHighlighter = context.codeHighlighter
        val match = fenceRegex.find(lines[start]) ?: return null
        val indent = columns(lines[start].takeWhile { it.isWhitespace() })
        val marker = match.groupValues[1]
        val language = match.groupValues[2].trim().takeIf { it.isNotBlank() }?.substringBefore(' ')
        val normalizedLanguage = language?.lowercase()
        val content = mutableListOf<String>()
        var index = start + 1
        while (index < lines.size) {
            val line = lines[index]
            if (line.closesFence(marker)) {
                break
            }
            // An indented fence indents its code with it.
            content += if (indent > 0) dropIndent(line, indent) else line
            index += 1
        }
        val nextIndex = if (index < lines.size) index + 1 else index
        val code = content.joinToString("\n")
        val syntaxHighlight = codeHighlighter.highlight(normalizedLanguage, code)
        if (normalizedLanguage != null && !codeHighlighter.supportsLanguage(normalizedLanguage)) {
            context.diagnostics +=
                MarkdownDiagnostic(
                    MarkdownDiagnosticKind.UnsupportedLanguage,
                    "No highlighter is registered for '$normalizedLanguage'.",
                )
        }
        context.diagnostics += syntaxHighlight.diagnostics

        val block =
            if (normalizedLanguage == "diff" || normalizedLanguage == "patch") {
                MarkdownBlock.DiffBlock(
                    language = normalizedLanguage,
                    lines = content.map { line -> parseDiffLine(line) },
                )
            } else {
                MarkdownBlock.CodeBlock(
                    language = normalizedLanguage,
                    code = code,
                    lines = content,
                    spans = syntaxHighlight.spans,
                )
            }
        return ParseResult(block = block, nextIndex = nextIndex)
    }

    private fun parseDiffLine(line: String): DiffLine {
        val kind =
            when {
                line.startsWith("+++") || line.startsWith("---") || line.startsWith("@@") -> DiffLineKind.Header
                line.startsWith("+") -> DiffLineKind.Added
                line.startsWith("-") -> DiffLineKind.Deleted
                else -> DiffLineKind.Context
            }
        val role =
            when (kind) {
                DiffLineKind.Added -> CodeTokenRole.Inserted
                DiffLineKind.Deleted -> CodeTokenRole.Deleted
                DiffLineKind.Header -> CodeTokenRole.Warning
                DiffLineKind.Context -> CodeTokenRole.Plain
            }
        return DiffLine(kind = kind, text = line, spans = listOf(CodeSpan(0, line.length, role)))
    }

    private fun parseTable(
        lines: List<String>,
        start: Int,
        context: BlockContext,
    ): ParseResult? {
        if (!isTableStart(lines, start)) return null

        fun row(line: String) = MarkdownTableRow(splitTableRow(line).map { MarkdownTableCell(context.inlines(it)) })

        val header = row(lines[start])
        val rows = mutableListOf<MarkdownTableRow>()
        var index = start + 2
        while (index < lines.size && lines[index].contains("|") && lines[index].isNotBlank()) {
            rows += row(lines[index])
            index += 1
        }
        val delimiters = splitTableRow(lines[start + 1])
        return ParseResult(
            block =
                MarkdownBlock.Table(
                    header = header,
                    rows = rows,
                    alignments = header.cells.indices.map { columnAlignment(delimiters.getOrNull(it).orEmpty()) },
                ),
            nextIndex = index,
        )
    }

    /** `:---:` centers a column and `---:` ends it; anything else, unfinished too, starts it. */
    private fun columnAlignment(delimiter: String): MarkdownTableAlignment =
        when {
            !delimiter.endsWith(":") || '-' !in delimiter -> MarkdownTableAlignment.Start
            delimiter.startsWith(":") -> MarkdownTableAlignment.Center
            else -> MarkdownTableAlignment.End
        }

    /** The cells of [line]; an escaped pipe (`\|`) is text in its cell. */
    private fun splitTableRow(line: String): List<String> {
        val row = line.trim().trimStart('|')
        val cells = mutableListOf<String>()
        val cell = StringBuilder()
        var index = 0
        while (index < row.length) {
            when {
                row.startsWith("\\|", index) -> {
                    cell.append('|')
                    index += 1
                }
                row[index] == '|' -> {
                    cells += cell.toString().trim()
                    cell.clear()
                }
                else -> cell.append(row[index])
            }
            index += 1
        }
        // Closing pipes end the last cell instead of opening another.
        if (cell.isNotBlank() || cells.isEmpty()) cells += cell.toString().trim()
        return cells
    }

    private fun isTableStart(
        lines: List<String>,
        index: Int,
    ): Boolean {
        if (index + 1 >= lines.size) return false
        val header = lines[index]
        val separator = lines[index + 1].trim()
        if (header.contains("|") && tableSeparatorRegex.matches(separator)) return true
        return isStreamingTableHeader(header, separator, isLastLine = index + 1 == lines.lastIndex)
    }

    /**
     * A streamed table shows its header as soon as the delimiter row starts
     * arriving (`| File | Lines |` then `|`, `| --`, ...), instead of raw pipes
     * until the delimiter row is complete. Only the source's final line can be
     * an unfinished delimiter row, so completed Markdown is unaffected.
     */
    private fun isStreamingTableHeader(
        header: String,
        separator: String,
        isLastLine: Boolean,
    ): Boolean =
        isLastLine &&
            header.trim().startsWith("|") &&
            splitTableRow(header).any { it.isNotEmpty() } &&
            partialTableSeparatorRegex.matches(separator)

    private fun parseInlines(text: String): InlineResult {
        val diagnostics = mutableListOf<MarkdownDiagnostic>()
        val inlines = mutableListOf<MarkdownInline>()
        val buffer = StringBuilder()
        val emphasis = EmphasisScanner(text)
        var index = 0

        fun flushText() {
            if (buffer.isNotEmpty()) {
                inlines += MarkdownInline.Text(buffer.toString())
                buffer.clear()
            }
        }

        while (index < text.length) {
            when {
                text.startsWith("  \n", index) -> {
                    flushText()
                    inlines += MarkdownInline.HardBreak
                    index += 3
                }
                text.startsWith("\\\n", index) -> {
                    flushText()
                    inlines += MarkdownInline.HardBreak
                    index += 2
                }
                isEscape(text, index) -> {
                    buffer.append(text[index + 1])
                    index += 2
                }
                text[index] == '\n' -> {
                    flushText()
                    inlines += MarkdownInline.SoftBreak
                    index += 1
                }
                text[index] == '`' -> {
                    val end = text.indexOf('`', index + 1)
                    if (end > index) {
                        flushText()
                        inlines += MarkdownInline.Code(text.substring(index + 1, end))
                        index = end + 1
                    } else {
                        buffer.append(text[index])
                        index += 1
                    }
                }
                text.startsWith("![", index) -> {
                    val closeLabel = text.indexOf("](", index + 2)
                    val closeUrl = if (closeLabel >= 0) text.indexOf(')', closeLabel + 2) else -1
                    if (closeLabel >= 0 && closeUrl >= 0) {
                        flushText()
                        inlines += MarkdownInline.ImageAlt(text.substring(index + 2, closeLabel))
                        diagnostics += MarkdownDiagnostic(MarkdownDiagnosticKind.ImageOmitted, "Markdown image was not loaded.")
                        index = closeUrl + 1
                    } else {
                        buffer.append(text[index])
                        index += 1
                    }
                }
                text[index] == '<' && looksLikeAngleAutolink(text, index) -> {
                    val close = text.indexOf('>', index + 1)
                    if (close > index + 1) {
                        val destination = text.substring(index + 1, close)
                        flushText()
                        inlines +=
                            MarkdownInline.Link(
                                destination = destination,
                                children = listOf(MarkdownInline.Text(destination)),
                            )
                        index = close + 1
                    } else {
                        buffer.append(text[index])
                        index += 1
                    }
                }
                text[index] == '[' -> {
                    val closeLabel = text.indexOf("](", index + 1)
                    val closeUrl = if (closeLabel >= 0) text.indexOf(')', closeLabel + 2) else -1
                    if (closeLabel >= 0 && closeUrl >= 0) {
                        val destination = text.substring(closeLabel + 2, closeUrl)
                        flushText()
                        inlines +=
                            MarkdownInline.Link(
                                destination = destination,
                                children = parseInlines(text.substring(index + 1, closeLabel)).inlines,
                            )
                        index = closeUrl + 1
                    } else {
                        buffer.append(text[index])
                        index += 1
                    }
                }
                looksLikeBareAutolink(text, index) -> {
                    val match = matchBareAutolink(text, index)
                    if (match != null) {
                        flushText()
                        inlines +=
                            MarkdownInline.Link(
                                destination = match.url,
                                children = listOf(MarkdownInline.Text(match.url)),
                            )
                        index = match.endIndex
                    } else {
                        buffer.append(text[index])
                        index += 1
                    }
                }
                text[index] in EMPHASIS_CHARS -> {
                    val marker = emphasis.markerAt(index)
                    val end = marker?.let { emphasis.closingMarker(it, index) } ?: -1
                    if (marker != null && end > index) {
                        val children = parseInlines(text.substring(index + marker.length, end)).inlines
                        flushText()
                        inlines +=
                            when {
                                marker == "~~" -> MarkdownInline.Strikethrough(children)
                                marker.length == 2 -> MarkdownInline.Strong(children)
                                else -> MarkdownInline.Emphasis(children)
                            }
                        index = end + marker.length
                    } else {
                        val next = if (marker != null) index + marker.length else emphasis.runEnd(index)
                        buffer.append(text, index, next)
                        index = next
                    }
                }
                else -> {
                    buffer.append(text[index])
                    index += 1
                }
            }
        }
        flushText()
        return InlineResult(inlines = inlines, diagnostics = diagnostics)
    }

    private data class InlineResult(
        val inlines: List<MarkdownInline>,
        val diagnostics: List<MarkdownDiagnostic> = emptyList(),
    )

    private data class ParseResult(
        val block: MarkdownBlock,
        val nextIndex: Int,
    )

    private val headingRegex = Regex("""^\s*(#{1,6})\s+(.+?)\s*#*\s*$""")
    private val listItemRegex = Regex("""^(\s*)([-*+]|\d+[.)])(\s+)(.+)$""")

    /** `[ ] text` or `[x] text`; alone while the text is still streaming. */
    private val taskRegex = Regex("""^\[([ xX])](?:\s+(.*))?$""")

    /** The quote, list and task markers a line starts with, nested ones too. */
    private val nestedMarkersRegex = Regex("""^\s*(?:(?:>|[-*+]\s|\d+[.)]\s)\s*)+(?:\[[ xX]]\s+)?""")
    private val fenceRegex = Regex("""^\s*(```|~~~)\s*([^`]*)$""")
    private val tableSeparatorRegex = Regex("""^\|?\s*:?-+:?\s*(\|\s*:?-+:?\s*)+\|?$""")
    private val partialTableSeparatorRegex = Regex("""^\|(\s*:?-*:?\s*\|)*\s*:?-*:?\s*$""")
    private val rawHtmlRegex = Regex("""</?[A-Za-z][^>]*>""")
    private const val MAX_BLOCK_DEPTH = 12
    private const val TAB_STOP = 4
    private const val MIN_CHILD_INDENT = 2
    private const val MAX_MARKER_GAP = 4
    private const val EMPHASIS_CHARS = "*_~"

    /** Bold and italic together, `***both***`. */
    private const val MAX_EMPHASIS_RUN = 3
    private const val ESCAPABLE = "!\"#$%&'()*+,-./:;<=>?@[\\]^_`{|}~"
    private val escapablePunctuation = ESCAPABLE.toSet()
    private val autolinkTrailingPunctuation = setOf('.', ',', ';', ':', '!', '?', ')', ']', '}', '>', '\'', '"')

    private fun String.closesFence(marker: String): Boolean {
        val trimmed = trim()
        return trimmed.length >= marker.length && trimmed.all { char -> char == marker.first() }
    }

    private fun looksLikeAngleAutolink(
        text: String,
        index: Int,
    ): Boolean =
        text.startsWith("<http://", index, ignoreCase = true) ||
            text.startsWith("<https://", index, ignoreCase = true)

    private fun looksLikeBareAutolink(
        text: String,
        index: Int,
    ): Boolean {
        if (index > 0) {
            val previous = text[index - 1]
            if (previous.isLetterOrDigit() || previous == '/' || previous == '_' || previous == '-') {
                return false
            }
        }
        return text.startsWith("http://", index, ignoreCase = true) ||
            text.startsWith("https://", index, ignoreCase = true)
    }

    private fun matchBareAutolink(
        text: String,
        start: Int,
    ): BareAutolinkMatch? {
        var end = start
        while (end < text.length) {
            val char = text[end]
            if (char.isWhitespace() || char == '`' || char == '<' || char == '>') break
            end += 1
        }
        var urlEnd = end
        while (urlEnd > start && text[urlEnd - 1] in autolinkTrailingPunctuation) {
            urlEnd -= 1
        }
        val url = text.substring(start, urlEnd)
        val schemeSeparator = url.indexOf("://")
        if (schemeSeparator < 0 || schemeSeparator + 3 >= url.length) return null
        return BareAutolinkMatch(url = url, endIndex = urlEnd)
    }

    private data class BareAutolinkMatch(
        val url: String,
        val endIndex: Int,
    )
}

fun MarkdownDocument.isLikelyExpandable(): Boolean =
    visualLines(blocks) > 6 || blocks.codeBlocks().any { it.code.length > 420 }

private fun visualLines(blocks: List<MarkdownBlock>): Int =
    blocks.sumOf { block ->
        when (block) {
            is MarkdownBlock.CodeBlock -> block.lines.size + 1
            is MarkdownBlock.DiffBlock -> block.lines.size + 1
            is MarkdownBlock.Table -> block.rows.size + 2
            is MarkdownBlock.BulletList -> block.items.sumOf { 1 + visualLines(it.blocks) }
            is MarkdownBlock.OrderedList -> block.items.sumOf { 1 + visualLines(it.blocks) }
            is MarkdownBlock.BlockQuote -> 1 + visualLines(block.blocks)
            is MarkdownBlock.Heading -> 2
            is MarkdownBlock.Paragraph -> 1
            MarkdownBlock.ThematicBreak -> 1
        }
    }

/** Every code block in reading order, those inside list items and quotes too. */
fun List<MarkdownBlock>.codeBlocks(): List<MarkdownBlock.CodeBlock> =
    flatMap { block ->
        when (block) {
            is MarkdownBlock.CodeBlock -> listOf(block)
            is MarkdownBlock.BulletList -> block.items.flatMap { it.blocks.codeBlocks() }
            is MarkdownBlock.OrderedList -> block.items.flatMap { it.blocks.codeBlocks() }
            is MarkdownBlock.BlockQuote -> block.blocks.codeBlocks()
            else -> emptyList()
        }
    }

/** The same blocks with each code block replaced; [transform] gets its place in [codeBlocks]. */
fun List<MarkdownBlock>.mapCodeBlocks(transform: (index: Int, block: MarkdownBlock.CodeBlock) -> MarkdownBlock.CodeBlock): List<MarkdownBlock> {
    var index = 0

    fun map(blocks: List<MarkdownBlock>): List<MarkdownBlock> {
        fun items(items: List<MarkdownListItem>) = items.map { it.copy(blocks = map(it.blocks)) }
        return blocks.map { block ->
            when (block) {
                is MarkdownBlock.CodeBlock -> transform(index++, block)
                is MarkdownBlock.BulletList -> block.copy(items = items(block.items))
                is MarkdownBlock.OrderedList -> block.copy(items = items(block.items))
                is MarkdownBlock.BlockQuote -> block.copy(blocks = map(block.blocks))
                else -> block
            }
        }
    }
    return map(this)
}

fun stableMarkdownSourceHash(markdown: String): Int {
    var hash = 0x811c9dc5.toInt()
    for (byte in markdown.encodeToByteArray()) {
        hash = hash xor byte.toInt()
        hash *= 0x01000193
    }
    return hash
}

fun plainTextFromMarkdownInlines(inlines: List<MarkdownInline>): String =
    buildString {
        appendPlainMarkdownInlines(inlines)
    }

private fun StringBuilder.appendPlainMarkdownInlines(inlines: List<MarkdownInline>) {
    inlines.forEach { inline ->
        when (inline) {
            is MarkdownInline.Text -> append(inline.text)
            is MarkdownInline.Code -> append(inline.code)
            is MarkdownInline.Emphasis -> appendPlainMarkdownInlines(inline.children)
            is MarkdownInline.Strong -> appendPlainMarkdownInlines(inline.children)
            is MarkdownInline.Strikethrough -> appendPlainMarkdownInlines(inline.children)
            is MarkdownInline.Link -> {
                val start = length
                appendPlainMarkdownInlines(inline.children)
                if (length == start) append(inline.destination)
            }
            is MarkdownInline.ImageAlt -> append("[image: ${inline.alt}]")
            MarkdownInline.SoftBreak -> append('\n')
            MarkdownInline.HardBreak -> append('\n')
        }
    }
}
