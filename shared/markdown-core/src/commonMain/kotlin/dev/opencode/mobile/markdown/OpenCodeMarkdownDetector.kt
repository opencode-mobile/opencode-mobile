package dev.opencode.mobile.markdown

/**
 * Whether a text has anything Rendered Markdown would draw differently from plain text. It runs
 * on every message and on every frame of a streaming one, so it reads the text in two passes with
 * no regular expression: each character is looked at a bounded number of times, whatever the text.
 *
 * A block marker starts a line: a heading (`# `), a list item (`- `, `1. `), a quote (`> `), a
 * fence, a table row (`| a |`), a thematic break (`---`), or four or more characters of
 * indentation. An inline marker is a code span, a link or image, a bare `http(s)://` link, or
 * `*`/`_` emphasis, `**`/`__` bold and `~~` strikethrough closed on the same line.
 *
 * Whitespace is space and `\t`..`\r`. Lines end at `\n`, `\r\n`, `\r`, U+0085, U+2028 and U+2029.
 */
object OpenCodeMarkdownDetector {
    fun shouldRender(text: String): Boolean = hasBlockMarker(text) || hasInlineMarker(text)

    private fun hasBlockMarker(text: String): Boolean {
        val length = text.length
        var lineStart = 0
        // Where the last indentation run read ended. Blank lines share one run, so it is read once.
        var checkedContent = -1
        while (lineStart < length) {
            val first = text[lineStart]
            when (first) {
                '#' -> {
                    var end = lineStart + 1
                    while (end < length && end - lineStart <= MAX_HEADING_LEVEL && text[end] == '#') end += 1
                    if (end - lineStart <= MAX_HEADING_LEVEL && isSpaceAt(text, end)) return true
                }
                '>' -> if (isSpaceAt(text, lineStart + 1)) return true
                '`' -> if (text.startsWith("```", lineStart)) return true
                '~' -> if (text.startsWith("~~~", lineStart)) return true
            }
            var content = lineStart
            if (isSpace(first)) {
                if (lineStart < checkedContent) {
                    content = checkedContent
                } else {
                    while (content < length && isSpace(text[content])) content += 1
                }
                if (content - lineStart >= CODE_INDENT && content < length) return true
            }
            if (content != checkedContent) {
                checkedContent = content
                if (content < length && startsIndentableBlock(text, content)) return true
            }
            lineStart = nextLineStart(text, lineStart)
        }
        return false
    }

    /** A list item, thematic break or table row at [start], the first character after a line's indentation. */
    private fun startsIndentableBlock(
        text: String,
        start: Int,
    ): Boolean {
        val length = text.length
        val first = text[start]
        when {
            first == '-' || first == '*' || first == '+' || first == '_' -> {
                if (first != '_' && isSpaceAt(text, start + 1)) return true
                if (first != '+') {
                    var end = start + 1
                    while (end < length && text[end] == first) end += 1
                    if (end - start >= THEMATIC_BREAK_LENGTH && restOfLineIsBlank(text, end)) return true
                }
            }
            first in '0'..'9' -> {
                var end = start + 1
                while (end < length && text[end] in '0'..'9') end += 1
                if (end < length && (text[end] == '.' || text[end] == ')') && isSpaceAt(text, end + 1)) return true
            }
            first == '|' -> {
                var end = start + 1
                while (end < length && !isLineEnd(text[end])) end += 1
                var last = end - 1
                while (last > start && isSpace(text[last])) last -= 1
                // A second pipe ends the row, with something between the two.
                if (last > start + 1 && text[last] == '|') return true
            }
        }
        return false
    }

    private fun hasInlineMarker(text: String): Boolean {
        val length = text.length
        // The first `]` and `)` at or after the last place each was looked for, so many unclosed
        // `[` share one search instead of each reading to the end of the text.
        var closeBracket = -1
        var closeParen = -1
        var index = 0
        while (index < length) {
            when (val char = text[index]) {
                // A lone last backtick reads to the end once; there is none after it to read again.
                '`' -> if (text.indexOf('`', index + 1) > index + 1) return true
                '[' -> {
                    if (closeBracket <= index) closeBracket = indexOfOrLength(text, ']', index + 1)
                    val label = closeBracket
                    if (label > index + 1 && label + 2 < length && text[label + 1] == '(') {
                        if (closeParen < label + 2) closeParen = indexOfOrLength(text, ')', label + 2)
                        if (closeParen > label + 2 && closeParen < length) return true
                    }
                }
                'h' -> if (startsBareLink(text, index)) return true
                '*', '_' -> if (startsEmphasis(text, index, char)) return true
                '~' -> if (startsDoubled(text, index, char)) return true
            }
            index += 1
        }
        return false
    }

    /** `http://` or `https://` at [index] with at least one character of address. */
    private fun startsBareLink(
        text: String,
        index: Int,
    ): Boolean {
        if (!text.startsWith("http", index)) return false
        var at = index + 4
        if (at < text.length && text[at] == 's') at += 1
        if (!text.startsWith("://", at)) return false
        return at + 3 < text.length && !isSpace(text[at + 3])
    }

    /** Bold (`**a**`) or emphasis (`*a*`) opened by the [marker] at [index] and closed on its line. */
    private fun startsEmphasis(
        text: String,
        index: Int,
        marker: Char,
    ): Boolean {
        if (startsDoubled(text, index, marker)) return true
        val length = text.length
        var close = index + 1
        // Emphasis opens with a single marker and closes with a single one.
        if (index > 0 && text[index - 1] == marker) return false
        while (close < length && text[close] != marker && text[close] != '\n') close += 1
        if (close == index + 1 || close >= length || text[close] != marker) return false
        return close + 1 == length || text[close + 1] != marker
    }

    /** Two [marker]s at [index], text without one, and two more on the same line: `**a**`, `~~a~~`. */
    private fun startsDoubled(
        text: String,
        index: Int,
        marker: Char,
    ): Boolean {
        val length = text.length
        if (index + 1 >= length || text[index + 1] != marker) return false
        var close = index + 2
        while (close < length && text[close] != marker && text[close] != '\n') close += 1
        return close > index + 2 && close + 1 < length && text[close] == marker && text[close + 1] == marker
    }

    private fun nextLineStart(
        text: String,
        from: Int,
    ): Int {
        val length = text.length
        var index = from
        while (index < length) {
            val char = text[index]
            index += 1
            if (isLineEnd(char)) {
                // `\r\n` is one line end.
                if (char == '\r' && index < length && text[index] == '\n') index += 1
                return index
            }
        }
        return length
    }

    /** Only whitespace from [from] to the end of its line. */
    private fun restOfLineIsBlank(
        text: String,
        from: Int,
    ): Boolean {
        var index = from
        while (index < text.length) {
            val char = text[index]
            if (isLineEnd(char)) return true
            if (!isSpace(char)) return false
            index += 1
        }
        return true
    }

    private fun indexOfOrLength(
        text: String,
        char: Char,
        from: Int,
    ): Int = text.indexOf(char, from).let { if (it < 0) text.length else it }

    private fun isSpaceAt(
        text: String,
        index: Int,
    ): Boolean = index < text.length && isSpace(text[index])

    private fun isSpace(char: Char): Boolean = char == ' ' || char in '\t'..'\r'

    private fun isLineEnd(char: Char): Boolean = char == '\n' || char == '\r' || char == '\u0085' || char == '\u2028' || char == '\u2029'

    private const val MAX_HEADING_LEVEL = 6
    private const val CODE_INDENT = 4
    private const val THEMATIC_BREAK_LENGTH = 3
}
