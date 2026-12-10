package dev.opencode.mobile.markdown

import kotlinx.serialization.Serializable

/**
 * One web link in a message, as a Link Card shows it: [title] on top, [displayUrl] below, and
 * [url] to open. Both apps read these from [MarkdownDocument.links], so the cards match.
 */
@Serializable
data class MarkdownLinkPreview(
    /** The destination as written, opened on tap. */
    val url: String,
    /** The host without `www.`, lowercased. */
    val host: String,
    /** The link text when it says more than the address; else a name made from the address. */
    val title: String,
    /** The address without its scheme or trailing slash. */
    val displayUrl: String,
)

/**
 * The web links in [blocks], once each, in reading order. Only `http` and `https` destinations
 * with a host count; code is never read, since the parser makes no links inside it.
 */
fun markdownLinkPreviews(blocks: List<MarkdownBlock>): List<MarkdownLinkPreview> {
    val previews = LinkedHashMap<String, MarkdownLinkPreview>()

    fun visit(inlines: List<MarkdownInline>) {
        inlines.forEach { inline ->
            when (inline) {
                is MarkdownInline.Link -> {
                    val preview = linkPreview(inline.destination, plainTextFromMarkdownInlines(inline.children))
                    if (preview != null) previews.getOrPut(linkIdentity(preview)) { preview }
                }
                is MarkdownInline.Emphasis -> visit(inline.children)
                is MarkdownInline.Strong -> visit(inline.children)
                is MarkdownInline.Text,
                is MarkdownInline.Code,
                is MarkdownInline.ImageAlt,
                MarkdownInline.SoftBreak,
                MarkdownInline.HardBreak,
                -> Unit
            }
        }
    }

    blocks.forEach { block ->
        when (block) {
            is MarkdownBlock.Paragraph -> visit(block.inlines)
            is MarkdownBlock.Heading -> visit(block.inlines)
            is MarkdownBlock.BlockQuote -> visit(block.inlines)
            is MarkdownBlock.BulletList -> block.items.forEach { visit(it.inlines) }
            is MarkdownBlock.OrderedList -> block.items.forEach { visit(it.inlines) }
            is MarkdownBlock.Table -> (listOf(block.header) + block.rows).forEach { row -> row.cells.forEach { visit(it.inlines) } }
            is MarkdownBlock.CodeBlock,
            is MarkdownBlock.DiffBlock,
            MarkdownBlock.ThematicBreak,
            -> Unit
        }
    }
    return previews.values.toList()
}

private val webSchemes = listOf("https://", "http://")

/** The preview for [destination], or null when it is not a web address with a host. */
internal fun linkPreview(
    destination: String,
    linkText: String,
): MarkdownLinkPreview? {
    val url = destination.trim()
    val scheme = webSchemes.firstOrNull { url.startsWith(it, ignoreCase = true) } ?: return null
    val rest = url.substring(scheme.length)
    val authority = rest.substringBefore('/').substringBefore('?').substringBefore('#')
    val hostPort = authority.substringAfterLast('@')
    val host = hostPort.substringBefore(':').lowercase().removePrefix("www.")
    if (host.isEmpty() || host.any { it.isWhitespace() }) return null

    val displayUrl = displayUrlOf(rest)
    return MarkdownLinkPreview(
        url = url,
        host = host,
        title = titleOf(linkText.trim(), displayUrl, host, rest),
        displayUrl = displayUrl,
    )
}

private fun displayUrlOf(withoutScheme: String): String {
    var shown = withoutScheme
    if (shown.startsWith("www.", ignoreCase = true)) shown = shown.substring(4)
    return shown.trimEnd('/')
}

/** Link text unless it only repeats the address; otherwise a name made from the address. */
private fun titleOf(
    linkText: String,
    displayUrl: String,
    host: String,
    withoutScheme: String,
): String {
    val textIsAddress =
        linkText.isEmpty() ||
            linkText.equals(displayUrl, ignoreCase = true) ||
            displayUrlOf(linkText.substringAfter("://")).equals(displayUrl, ignoreCase = true)
    if (!textIsAddress) return linkText
    return gitHubTitle(host, withoutScheme) ?: host
}

/** `owner/repo #123` for GitHub issues and pull requests, `owner/repo` for a repository. */
private fun gitHubTitle(
    host: String,
    withoutScheme: String,
): String? {
    if (host != "github.com") return null
    val segments =
        withoutScheme
            .substringAfter('/', "")
            .substringBefore('?')
            .substringBefore('#')
            .split('/')
            .filter { it.isNotEmpty() }
    if (segments.size < 2) return null
    val repository = "${segments[0]}/${segments[1]}"
    if (segments.size >= 4 && segments[2] in setOf("issues", "pull") && segments[3].all { it.isDigit() }) {
        return "$repository #${segments[3]}"
    }
    return if (segments.size == 2) repository else null
}

/** Two spellings of one address share a card: scheme, `www.`, case of the host, a trailing slash. */
private fun linkIdentity(preview: MarkdownLinkPreview): String {
    val path = preview.displayUrl.substringAfter('/', "")
    return preview.host + "/" + path
}
