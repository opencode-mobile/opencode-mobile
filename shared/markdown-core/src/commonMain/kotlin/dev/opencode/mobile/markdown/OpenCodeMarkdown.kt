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
        val inlines: List<MarkdownInline>,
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
    ) : MarkdownBlock

    @Serializable
    @SerialName("thematicBreak")
    data object ThematicBreak : MarkdownBlock
}

@Serializable
data class MarkdownListItem(
    val inlines: List<MarkdownInline>,
)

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

object OpenCodeMarkdownDetector {
    private val blockPattern =
        Regex(
            pattern =
                """(?m)(^#{1,6}\s)|(^\s*[-*+]\s+)|(^\s*\d+[.)]\s+)|(^>\s)|(^```)|(^~~~)|(^\s*\|.+\|\s*$)|(^\s{4,}\S)|(^\s*(-{3,}|\*{3,}|_{3,})\s*$)""",
        )
    private val inlinePattern =
        Regex(
            pattern =
                """(`[^`]+`)|(!?\[[^]]+]\([^)]+\))|(https?://\S+)|(<(https?://[^>\s]+)>)|(\*\*[^*\n]+\*\*)|(__[^_\n]+__)|((^|[^\*])\*[^*\n]+\*($|[^\*]))|((^|[^_])_[^_\n]+_($|[^_]))""",
        )

    fun shouldRender(text: String): Boolean = blockPattern.containsMatchIn(text) || inlinePattern.containsMatchIn(text)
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

        val diagnostics = mutableListOf<MarkdownDiagnostic>()
        val lines = markdown.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val blocks = mutableListOf<MarkdownBlock>()
        var index = 0

        while (index < lines.size) {
            val line = lines[index]
            if (line.isBlank()) {
                index += 1
                continue
            }

            val fenced =
                parseFence(
                    lines = lines,
                    start = index,
                    codeHighlighter = codeHighlighter,
                )
            if (fenced != null) {
                blocks += fenced.block
                diagnostics += fenced.diagnostics
                index = fenced.nextIndex
                continue
            }

            val table = parseTable(lines, index, diagnostics)
            if (table != null) {
                blocks += table.block
                index = table.nextIndex
                continue
            }

            val heading = headingRegex.find(line)
            if (heading != null) {
                val level = heading.groupValues[1].length.coerceIn(1, 6)
                val content = heading.groupValues[2].trim()
                val parsed = parseInlines(content)
                blocks += MarkdownBlock.Heading(level = level, inlines = parsed.inlines)
                diagnostics += parsed.diagnostics
                index += 1
                continue
            }

            if (thematicBreakRegex.matches(line.trim())) {
                blocks += MarkdownBlock.ThematicBreak
                index += 1
                continue
            }

            if (line.trimStart().startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (index < lines.size && lines[index].trimStart().startsWith(">")) {
                    quoteLines += lines[index].trimStart().removePrefix(">").trimStart()
                    index += 1
                }
                val parsed = parseInlines(quoteLines.joinToString("\n"))
                blocks += MarkdownBlock.BlockQuote(parsed.inlines)
                diagnostics += parsed.diagnostics
                continue
            }

            val unordered = unorderedRegex.find(line)
            if (unordered != null) {
                val items = mutableListOf<MarkdownListItem>()
                while (index < lines.size) {
                    val match = unorderedRegex.find(lines[index]) ?: break
                    val parsed = parseInlines(match.groupValues[1].trim())
                    items += MarkdownListItem(parsed.inlines)
                    diagnostics += parsed.diagnostics
                    index += 1
                }
                blocks += MarkdownBlock.BulletList(items)
                continue
            }

            val ordered = orderedRegex.find(line)
            if (ordered != null) {
                val items = mutableListOf<MarkdownListItem>()
                val start = ordered.groupValues[1].toIntOrNull() ?: 1
                while (index < lines.size) {
                    val match = orderedRegex.find(lines[index]) ?: break
                    val parsed = parseInlines(match.groupValues[2].trim())
                    items += MarkdownListItem(parsed.inlines)
                    diagnostics += parsed.diagnostics
                    index += 1
                }
                blocks += MarkdownBlock.OrderedList(start = start, items = items)
                continue
            }

            val paragraphLines = mutableListOf<String>()
            while (index < lines.size && lines[index].isNotBlank() && !startsBlock(lines, index)) {
                val paragraphLine = lines[index]
                if (rawHtmlRegex.containsMatchIn(paragraphLine)) {
                    diagnostics +=
                        MarkdownDiagnostic(
                            MarkdownDiagnosticKind.RawHtmlLiteral,
                            "Raw HTML was rendered as literal text.",
                        )
                }
                paragraphLines += paragraphLine
                index += 1
            }
            val parsed = parseInlines(paragraphLines.joinToString("\n"))
            blocks += MarkdownBlock.Paragraph(parsed.inlines)
            diagnostics += parsed.diagnostics
        }

        return MarkdownDocument(
            sourceHash = stableMarkdownSourceHash(markdown),
            blocks = blocks,
            diagnostics = diagnostics.distinct(),
            direction = markdownTextDirection(blocks),
            links = markdownLinkPreviews(blocks),
        )
    }

    /**
     * [prefix], the start of a longer text cut part way through its last line, with the inline
     * markers that line leaves open closed, so [parse] renders it as it renders the whole text up
     * to the cut: bold, italic, inline code, and link and image text or destinations (#1043).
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
     * digit (`snake_case`), or before a space is literal text. Strikethrough is not parsed, so
     * `~~` stays as it is. An opener on an earlier line of the same paragraph is not closed.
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
        if (line.isBlank() || thematicBreakRegex.matches(line.trim())) return null
        if (line.trimStart().startsWith("|")) return null
        headingRegex.find(line)?.let { return it.groups[2]?.range?.first }
        val trimmed = line.length - line.trimStart().length
        if (line.startsWith(">", trimmed)) {
            var start = trimmed + 1
            while (start < line.length && line[start].isWhitespace()) start += 1
            return start
        }
        unorderedRegex.find(line)?.let { return it.groups[1]?.range?.first }
        orderedRegex.find(line)?.let { return it.groups[2]?.range?.first }
        return 0
    }

    /**
     * Walks [text] as [parseInlines] does. At the first marker it finds no closer for, closes it
     * when [closing], else drops it.
     */
    private fun closeInlines(
        text: String,
        closing: Boolean,
    ): String {
        var index = 0
        while (index < text.length) {
            when {
                text[index] == '`' -> {
                    val end = text.indexOf('`', index + 1)
                    if (end > index) {
                        index = end + 1
                    } else if (isLiteralOpener(text, index, 1)) {
                        index += 1
                    } else {
                        // Code is not markdown: nothing in it is repaired.
                        return closeOrDrop(text, index, "`", closing) { it }
                    }
                }
                text.startsWith("![", index) -> {
                    val closeLabel = text.indexOf("](", index + 2)
                    val closeUrl = if (closeLabel >= 0) text.indexOf(')', closeLabel + 2) else -1
                    if (closeUrl >= 0) {
                        index = closeUrl + 1
                    } else {
                        val alt = if (closeLabel >= 0) text.substring(index + 2, closeLabel) else text.substring(index + 2)
                        val before = text.substring(0, index)
                        // Only the alt text shows and the image is never loaded, so a cut
                        // destination still gives the same image.
                        return when {
                            alt.isBlank() -> before.trimEnd()
                            !closing -> before + alt
                            closeLabel >= 0 -> "$text)"
                            else -> "$text]()"
                        }
                    }
                }
                text[index] == '<' && looksLikeAngleAutolink(text, index) -> {
                    val close = text.indexOf('>', index + 1)
                    index = if (close > index + 1) close + 1 else index + 1
                }
                text[index] == '[' -> {
                    val closeLabel = text.indexOf("](", index + 1)
                    val closeUrl = if (closeLabel >= 0) text.indexOf(')', closeLabel + 2) else -1
                    if (closeUrl >= 0) {
                        index = closeUrl + 1
                    } else {
                        // A cut link has no destination to keep: its text shows plain.
                        val before = text.substring(0, index)
                        return if (closeLabel >= 0) {
                            before + text.substring(index + 1, closeLabel)
                        } else {
                            before + closeInlines(text.substring(index + 1), closing)
                        }
                    }
                }
                looksLikeBareAutolink(text, index) -> {
                    index = matchBareAutolink(text, index)?.endIndex ?: (index + 1)
                }
                text.startsWith("**", index) || text.startsWith("__", index) -> {
                    val marker = text.substring(index, index + 2)
                    val end = text.indexOf(marker, index + 2)
                    if (end > index) {
                        index = end + 2
                    } else if (isLiteralOpener(text, index, 2)) {
                        index += 2
                    } else {
                        return closeOrDrop(text, index, marker, closing) { closeInlines(it, closing = true) }
                    }
                }
                text[index] == '*' || text[index] == '_' -> {
                    val marker = text.substring(index, index + 1)
                    val end = text.indexOf(marker, index + 1)
                    if (end > index + 1) {
                        index = end + 1
                    } else if (isLiteralOpener(text, index, 1)) {
                        index += 1
                    } else {
                        return closeOrDrop(text, index, marker, closing) { closeInlines(it, closing = true) }
                    }
                }
                else -> index += 1
            }
        }
        return text
    }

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
     * Closes the [marker] at [index] at the end of [text], after [closeInner] closed what it
     * contains, when [parseInlines] then pairs the two; else drops the inner openers, then the
     * marker itself.
     */
    private fun closeOrDrop(
        text: String,
        index: Int,
        marker: String,
        closing: Boolean,
        closeInner: (String) -> String,
    ): String {
        val before = text.substring(0, index)
        val inner = text.substring(index + marker.length)
        if (inner.isBlank()) return before.trimEnd()
        if (!closing) return before + closeInlines(inner, closing = false)
        val closedInner = closeInner(inner)
        for (candidateInner in listOf(closedInner, closeInlines(inner, closing = false))) {
            val candidate = before + marker + candidateInner + marker
            if (candidate.indexOf(marker, index + marker.length) == candidate.length - marker.length) return candidate
        }
        return before + closedInner
    }

    private fun startsBlock(
        lines: List<String>,
        index: Int,
    ): Boolean {
        val line = lines[index]
        return line.isBlank() ||
            fenceRegex.containsMatchIn(line) ||
            headingRegex.containsMatchIn(line) ||
            thematicBreakRegex.matches(line.trim()) ||
            line.trimStart().startsWith(">") ||
            unorderedRegex.containsMatchIn(line) ||
            orderedRegex.containsMatchIn(line) ||
            isTableStart(lines, index)
    }

    private fun parseFence(
        lines: List<String>,
        start: Int,
        codeHighlighter: OpenCodeCodeHighlighter,
    ): ParseResult? {
        val match = fenceRegex.find(lines[start]) ?: return null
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
            content += line
            index += 1
        }
        val nextIndex = if (index < lines.size) index + 1 else index
        val code = content.joinToString("\n")
        val syntaxHighlight = codeHighlighter.highlight(normalizedLanguage, code)
        val diagnostics = mutableListOf<MarkdownDiagnostic>()
        if (normalizedLanguage != null && !codeHighlighter.supportsLanguage(normalizedLanguage)) {
            diagnostics +=
                MarkdownDiagnostic(
                    MarkdownDiagnosticKind.UnsupportedLanguage,
                    "No highlighter is registered for '$normalizedLanguage'.",
                )
        }
        diagnostics += syntaxHighlight.diagnostics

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
        return ParseResult(
            block = block,
            nextIndex = nextIndex,
            diagnostics = diagnostics,
        )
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
        diagnostics: MutableList<MarkdownDiagnostic>,
    ): TableResult? {
        if (!isTableStart(lines, start)) return null
        val headerCells = splitTableRow(lines[start])
        val rows = mutableListOf<MarkdownTableRow>()
        var index = start + 2
        while (index < lines.size && lines[index].contains("|") && lines[index].isNotBlank()) {
            rows += parseTableRow(lines[index], diagnostics)
            index += 1
        }
        return TableResult(
            block =
                MarkdownBlock.Table(
                    header = MarkdownTableRow(headerCells.map { MarkdownTableCell(parseInlines(it).inlines) }),
                    rows = rows,
                ),
            nextIndex = index,
        )
    }

    private fun parseTableRow(
        line: String,
        diagnostics: MutableList<MarkdownDiagnostic>,
    ): MarkdownTableRow {
        val cells =
            splitTableRow(line).map { cell ->
                val parsed = parseInlines(cell)
                diagnostics += parsed.diagnostics
                MarkdownTableCell(parsed.inlines)
            }
        return MarkdownTableRow(cells)
    }

    private fun splitTableRow(line: String): List<String> =
        line.trim().trim('|').split('|').map { it.trim() }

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
                text.startsWith("**", index) || text.startsWith("__", index) -> {
                    val marker = text.substring(index, index + 2)
                    val end = text.indexOf(marker, index + 2)
                    if (end > index) {
                        flushText()
                        inlines += MarkdownInline.Strong(parseInlines(text.substring(index + 2, end)).inlines)
                        index = end + 2
                    } else {
                        buffer.append(text[index])
                        index += 1
                    }
                }
                text[index] == '*' || text[index] == '_' -> {
                    val marker = text[index]
                    val end = text.indexOf(marker, index + 1)
                    if (end > index + 1) {
                        flushText()
                        inlines += MarkdownInline.Emphasis(parseInlines(text.substring(index + 1, end)).inlines)
                        index = end + 1
                    } else {
                        buffer.append(text[index])
                        index += 1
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
        val diagnostics: List<MarkdownDiagnostic> = emptyList(),
    )

    private data class TableResult(
        val block: MarkdownBlock.Table,
        val nextIndex: Int,
    )

    private val headingRegex = Regex("""^\s*(#{1,6})\s+(.+?)\s*#*\s*$""")
    private val unorderedRegex = Regex("""^\s*[-*+]\s+(.+)$""")
    private val orderedRegex = Regex("""^\s*(\d+)[.)]\s+(.+)$""")
    private val fenceRegex = Regex("""^\s*(```|~~~)\s*([^`]*)$""")
    private val thematicBreakRegex = Regex("""^\s*(-{3,}|\*{3,}|_{3,})\s*$""")
    private val tableSeparatorRegex = Regex("""^\|?\s*:?-{3,}:?\s*(\|\s*:?-{3,}:?\s*)+\|?$""")
    private val partialTableSeparatorRegex = Regex("""^\|(\s*:?-*:?\s*\|)*\s*:?-*:?\s*$""")
    private val rawHtmlRegex = Regex("""</?[A-Za-z][^>]*>""")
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

fun MarkdownDocument.isLikelyExpandable(): Boolean {
    val visualLines =
        blocks.sumOf { block ->
            when (block) {
                is MarkdownBlock.CodeBlock -> block.lines.size + 1
                is MarkdownBlock.DiffBlock -> block.lines.size + 1
                is MarkdownBlock.Table -> block.rows.size + 2
                is MarkdownBlock.BulletList -> block.items.size
                is MarkdownBlock.OrderedList -> block.items.size
                is MarkdownBlock.BlockQuote -> 2
                is MarkdownBlock.Heading -> 2
                is MarkdownBlock.Paragraph -> 1
                MarkdownBlock.ThematicBreak -> 1
            }
        }
    return visualLines > 6 || blocks.any { it is MarkdownBlock.CodeBlock && it.code.length > 420 }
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
