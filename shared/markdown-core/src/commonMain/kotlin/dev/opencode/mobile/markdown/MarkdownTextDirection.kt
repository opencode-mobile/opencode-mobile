package dev.opencode.mobile.markdown

/**
 * "rtl" or "ltr" from the first letter in [blocks] outside code blocks, diffs and inline code,
 * like the Unicode first-strong rule; null when there is no letter. Code doesn't count: an
 * Arabic sentence about `formatMoney()` is still right to left.
 */
fun markdownTextDirection(blocks: List<MarkdownBlock>): String? {
    for (block in blocks) {
        val found =
            when (block) {
                is MarkdownBlock.Paragraph -> inlinesDirection(block.inlines)
                is MarkdownBlock.Heading -> inlinesDirection(block.inlines)
                is MarkdownBlock.BlockQuote -> markdownTextDirection(block.blocks)
                is MarkdownBlock.BulletList -> itemsDirection(block.items)
                is MarkdownBlock.OrderedList -> itemsDirection(block.items)
                is MarkdownBlock.Table ->
                    (listOf(block.header) + block.rows).firstNotNullOfOrNull { row ->
                        row.cells.firstNotNullOfOrNull { inlinesDirection(it.inlines) }
                    }
                else -> null
            }
        if (found != null) return found
    }
    return null
}

private fun itemsDirection(items: List<MarkdownListItem>): String? =
    items.firstNotNullOfOrNull { inlinesDirection(it.inlines) ?: markdownTextDirection(it.blocks) }

private fun inlinesDirection(inlines: List<MarkdownInline>): String? {
    for (inline in inlines) {
        val found =
            when (inline) {
                is MarkdownInline.Text -> textDirection(inline.text)
                is MarkdownInline.Emphasis -> inlinesDirection(inline.children)
                is MarkdownInline.Strong -> inlinesDirection(inline.children)
                is MarkdownInline.Strikethrough -> inlinesDirection(inline.children)
                is MarkdownInline.Link -> inlinesDirection(inline.children)
                is MarkdownInline.ImageAlt -> textDirection(inline.alt)
                else -> null
            }
        if (found != null) return found
    }
    return null
}

internal fun textDirection(text: String): String? {
    for (ch in text) {
        if (isRightToLeft(ch)) return "rtl"
        if (ch.isLetter()) return "ltr"
    }
    return null
}

// Hebrew, Arabic, Syriac, Thaana, NKo, Samaritan, Mandaic and the Arabic extensions and
// presentation forms.
private fun isRightToLeft(ch: Char): Boolean =
    ch in '\u0590'..'\u08FF' || ch in '\uFB1D'..'\uFDFF' || ch in '\uFE70'..'\uFEFF'
