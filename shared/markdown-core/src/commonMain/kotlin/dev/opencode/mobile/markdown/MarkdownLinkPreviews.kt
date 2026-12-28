package dev.opencode.mobile.markdown

import kotlinx.serialization.Serializable

/** What a Link Card points at. */
@Serializable
enum class MarkdownLinkKind {
    PullRequest,
    Issue,
}

/**
 * One pull request or issue linked in a message, as a Link Card shows it: [title] on top, its
 * [kind] and [host] below, and [url] to open. Both apps read these from [MarkdownDocument.links],
 * so the cards match.
 */
@Serializable
data class MarkdownLinkPreview(
    /** The destination as written, opened on tap. */
    val url: String,
    /** The host without `www.`, lowercased. */
    val host: String,
    /** The link text when it says more than the address; else `owner/repo #123`. */
    val title: String,
    val kind: MarkdownLinkKind,
)

/**
 * The GitHub pull requests and issues linked in [blocks], once each, in reading order. Other
 * links stay in the text only: a card would repeat what the text already says. Code is never
 * read, since the parser makes no links inside it.
 */
fun markdownLinkPreviews(blocks: List<MarkdownBlock>): List<MarkdownLinkPreview> {
    val previews = LinkedHashMap<String, MarkdownLinkPreview>()

    fun visit(inlines: List<MarkdownInline>) {
        inlines.forEach { inline ->
            when (inline) {
                is MarkdownInline.Link -> {
                    val target = gitHubTarget(inline.destination)
                    if (target != null) {
                        previews.getOrPut(target.identity) { target.preview(plainTextFromMarkdownInlines(inline.children)) }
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

private const val GITHUB_HOST = "github.com"

private class GitHubTarget(
    val url: String,
    val repository: String,
    val number: String,
    val kind: MarkdownLinkKind,
) {
    /** One card per pull request or issue, whichever page of it is linked. */
    val identity = "${repository.lowercase()}/$kind/$number"

    /** Link text that is itself an address names nothing, so the card names the target. */
    fun preview(linkText: String): MarkdownLinkPreview {
        val text = linkText.trim()
        val named = text.isNotEmpty() && !text.contains("$GITHUB_HOST/", ignoreCase = true)
        return MarkdownLinkPreview(
            url = url,
            host = GITHUB_HOST,
            title = if (named) text else "$repository #$number",
            kind = kind,
        )
    }
}

/** The pull request or issue [destination] opens, at any page of it; null for any other address. */
private fun gitHubTarget(destination: String): GitHubTarget? {
    val url = destination.trim()
    val scheme = listOf("https://", "http://").firstOrNull { url.startsWith(it, ignoreCase = true) } ?: return null
    val address = url.substring(scheme.length).substringBefore('?').substringBefore('#')
    if (address.substringBefore('/').lowercase().removePrefix("www.") != GITHUB_HOST) return null
    val segments = address.split('/').drop(1).filter { it.isNotEmpty() }
    if (segments.size < 4) return null
    val (owner, repository, page, number) = segments
    val kind =
        when (page) {
            "pull" -> MarkdownLinkKind.PullRequest
            "issues" -> MarkdownLinkKind.Issue
            else -> return null
        }
    if (!number.all { it in '0'..'9' }) return null
    return GitHubTarget(url, "$owner/$repository", number, kind)
}
