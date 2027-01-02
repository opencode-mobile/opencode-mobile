package dev.opencode.mobile.markdown

import kotlinx.serialization.Serializable

/** What a Link Card points at. All but the last two are GitHub pages. */
@Serializable
enum class MarkdownLinkKind {
    PullRequest,
    Issue,
    Repository,
    File,
    Folder,
    Release,
    Commit,
    Discussion,

    /** A server on this machine, the local network or a tailnet. */
    LocalServer,

    /** Any other web address. */
    Web,
}

/**
 * One web link in a message, as a Link Card shows it: [title] on top, [place] below (after the
 * name of its [kind], except for [MarkdownLinkKind.Web]), and [url] to open. Everything is read
 * from the address and the link text; the page itself is never loaded, since that would contact
 * a site nobody chose to open. Both apps read these from [MarkdownDocument.links], so the cards
 * match.
 */
@Serializable
data class MarkdownLinkPreview(
    /** The destination as written, opened on tap. */
    val url: String,
    /** The link text when it names something; else a name made from the address. */
    val title: String,
    /** Where the link leads. It starts with the real host, or names a GitHub repository. */
    val place: String,
    /** The site's own name, such as `example.com` for `docs.example.com`: its badge letter and color. */
    val site: String,
    val kind: MarkdownLinkKind,
)

/**
 * The web links in [blocks], once each, in reading order. Only `http` and `https` destinations
 * with a host count. Code is never read, since the parser makes no links inside it.
 */
fun markdownLinkPreviews(blocks: List<MarkdownBlock>): List<MarkdownLinkPreview> {
    val previews = LinkedHashMap<String, MarkdownLinkPreview>()

    fun visit(inlines: List<MarkdownInline>) {
        inlines.forEach { inline ->
            when (inline) {
                is MarkdownInline.Link -> {
                    val address = parseWebAddress(inline.destination)
                    if (address != null) {
                        previews.getOrPut(address.identity) { address.preview(plainTextFromMarkdownInlines(inline.children)) }
                    }
                }
                is MarkdownInline.Emphasis -> visit(inline.children)
                is MarkdownInline.Strong -> visit(inline.children)
                is MarkdownInline.Strikethrough -> visit(inline.children)
                is MarkdownInline.Text,
                is MarkdownInline.Code,
                is MarkdownInline.ImageAlt,
                MarkdownInline.SoftBreak,
                MarkdownInline.HardBreak,
                -> Unit
            }
        }
    }

    fun visitBlocks(blocks: List<MarkdownBlock>) {
        fun visitItems(items: List<MarkdownListItem>) =
            items.forEach {
                visit(it.inlines)
                visitBlocks(it.blocks)
            }
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Paragraph -> visit(block.inlines)
                is MarkdownBlock.Heading -> visit(block.inlines)
                is MarkdownBlock.BlockQuote -> visitBlocks(block.blocks)
                is MarkdownBlock.BulletList -> visitItems(block.items)
                is MarkdownBlock.OrderedList -> visitItems(block.items)
                is MarkdownBlock.Table -> (listOf(block.header) + block.rows).forEach { row -> row.cells.forEach { visit(it.inlines) } }
                is MarkdownBlock.CodeBlock,
                is MarkdownBlock.DiffBlock,
                MarkdownBlock.ThematicBreak,
                -> Unit
            }
        }
    }
    visitBlocks(blocks)
    return previews.values.toList()
}
