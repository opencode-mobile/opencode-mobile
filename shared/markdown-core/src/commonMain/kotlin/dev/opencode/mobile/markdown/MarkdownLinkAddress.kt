package dev.opencode.mobile.markdown

private const val GITHUB_HOST = "github.com"

/** A longer host loses its start, never its end: the end says whose site it is. */
private const val MAX_HOST_LENGTH = 34

private const val CRUMB = " › "

/** An `http(s)` address taken apart for its Link Card. */
internal class WebAddress(
    private val url: String,
    /** Lowercased, without sign-in data, port or `www.`. */
    private val host: String,
    /** [host] with its port. */
    private val hostAndPort: String,
    private val path: String,
    /** Query and fragment, with their marks. */
    private val suffix: String,
) {
    private val segments = path.split('/').filter { it.isNotEmpty() }
    private val gitHub = if (host == GITHUB_HOST) gitHubPage(segments) else null

    /**
     * One card per pull request or issue, whichever page of it is linked. Other addresses share a
     * card when they differ only by scheme, `www.`, case of the host, or a trailing slash.
     */
    val identity: String =
        when (gitHub?.kind) {
            MarkdownLinkKind.PullRequest, MarkdownLinkKind.Issue -> "${gitHub.kind} ${gitHub.name.lowercase()}"
            else -> hostAndPort + path.trimEnd('/') + suffix
        }

    fun preview(linkText: String): MarkdownLinkPreview {
        val text = linkText.trim().takeUnless { isAddress(it) || it.lowercase() in emptyLinkTexts }
        return when {
            gitHub != null -> preview(text ?: gitHub.name, gitHub.place, gitHub.kind)
            isLocal(host) -> preview(text ?: hostAndPort, hostAndPort + path.trimEnd('/'), MarkdownLinkKind.LocalServer)
            else -> webPreview(text)
        }
    }

    private fun webPreview(text: String?): MarkdownLinkPreview {
        val names = segments.map(::readableName)
        val named = if (text == null) names.indexOfLast { it != null } else -1
        val crumbs = if (text == null) segments.take(named.coerceAtLeast(0)) else segments
        val shownHost = if (hostAndPort.length > MAX_HOST_LENGTH) "…" + hostAndPort.takeLast(MAX_HOST_LENGTH - 1) else hostAndPort
        return preview(
            title = text ?: names.getOrNull(named) ?: hostAndPort,
            place = (listOf(shownHost) + crumbs.filterIndexed { index, _ -> names[index] != null }.map(::decoded)).joinToString(CRUMB),
            kind = MarkdownLinkKind.Web,
        )
    }

    private fun preview(
        title: String,
        place: String,
        kind: MarkdownLinkKind,
    ) = MarkdownLinkPreview(url = url, title = title, place = place, site = siteName(host), kind = kind)
}

/** [destination] taken apart, or null when it is not `http(s)` with a host. */
internal fun parseWebAddress(destination: String): WebAddress? {
    val url = destination.trim()
    val scheme = listOf("https://", "http://").firstOrNull { url.startsWith(it, ignoreCase = true) } ?: return null
    val rest = url.substring(scheme.length)
    val authority = rest.takeWhile { it !in "/?#\\" }
    // What precedes an @ is sign-in data: it can hold a password or pose as another site.
    val hostAndPort = authority.substringAfterLast('@').lowercase().removePrefix("www.")
    val host = if (hostAndPort.startsWith('[')) hostAndPort.substringBefore(']') + "]" else hostAndPort.substringBefore(':').trimEnd('.')
    if (host.isEmpty() || host.any { it.isWhitespace() || isHidden(it) }) return null
    val path = rest.substring(authority.length).takeWhile { it !in "?#" }
    // Browsers read a backslash in the path as a slash.
    return WebAddress(url, host, hostAndPort, path.replace('\\', '/'), rest.substring(authority.length + path.length))
}

/** Link texts that name nothing, in lower case. */
private val emptyLinkTexts =
    setOf("", "here", "click here", "link", "this", "this link", "this page", "page", "source", "url", "website", "more", "read more")

private val addressText = Regex("""(https?://\S*|(www\.)?[\w-]+(\.[\w-]+)+(:\d+)?/\S*|www\.\S+)""", RegexOption.IGNORE_CASE)

/** A host alone, told from names such as `Node.js` and `README.md` by its ending. */
private val bareHost = Regex("""([\w-]+\.)+(com|org|net|io|dev|app|ai|co|edu|gov|info|me)(\.[a-z]{2})?(:\d+)?""", RegexOption.IGNORE_CASE)

/** Link text that is itself an address names nothing, and could name another site. */
private fun isAddress(text: String): Boolean = addressText.matches(text) || bareHost.matches(text)

private class GitHubPage(
    val name: String,
    val place: String,
    val kind: MarkdownLinkKind,
)

/** The GitHub page at [segments] of its path, or null for one with no card of its own. */
private fun gitHubPage(segments: List<String>): GitHubPage? {
    if (segments.size < 2) return null
    val repository = "${segments[0]}/${segments[1]}"
    if (segments.size == 2) return GitHubPage(repository, GITHUB_HOST, MarkdownLinkKind.Repository)
    val target = segments.getOrNull(3) ?: return null
    val isNumber = target.all { it in '0'..'9' }
    val last = decoded(segments.last())
    return when (segments[2]) {
        "pull" -> GitHubPage("$repository #$target", GITHUB_HOST, MarkdownLinkKind.PullRequest).takeIf { isNumber }
        "issues" -> GitHubPage("$repository #$target", GITHUB_HOST, MarkdownLinkKind.Issue).takeIf { isNumber }
        "discussions" -> GitHubPage("#$target", repository, MarkdownLinkKind.Discussion).takeIf { isNumber }
        "commit" -> GitHubPage(target.take(7), repository, MarkdownLinkKind.Commit)
        "releases" -> GitHubPage(last, repository, MarkdownLinkKind.Release).takeIf { target == "tag" && segments.size > 4 }
        "blob" -> GitHubPage(last, repository, MarkdownLinkKind.File).takeIf { segments.size > 4 }
        "tree" -> GitHubPage("$last/", repository, MarkdownLinkKind.Folder).takeIf { segments.size > 4 }
        else -> null
    }
}

/** Loopback, link-local and unique local addresses. */
private val localIpv6 = Regex("""^\[(::1\]|fe[89ab][0-9a-f]:|f[cd][0-9a-f]{2}:)""")

private fun isLocal(host: String): Boolean {
    if (host.startsWith('[')) return localIpv6.containsMatchIn(host)
    if ('.' !in host || host.endsWith(".local") || host.endsWith(".ts.net")) return true
    val parts = host.split('.').map { it.toIntOrNull() ?: return false }
    if (parts.size != 4) return false
    val (first, second) = parts
    return first == 127 ||
        first == 10 ||
        (first == 192 && second == 168) ||
        (first == 172 && second in 16..31) ||
        (first == 100 && second in 64..127)
}

private val sharedSecondLevels = setOf("co", "com", "org", "net", "ac", "gov", "edu")

/** `example.com` for `docs.example.com`, and `example.co.uk` for `docs.example.co.uk`. */
private fun siteName(host: String): String {
    if (host.startsWith('[')) return host.trim('[', ']')
    val labels = host.split('.')
    if (labels.last().toIntOrNull() != null) return host
    val hasSharedEnding = labels.size > 2 && labels.last().length == 2 && labels[labels.size - 2] in sharedSecondLevels
    return labels.takeLast(if (hasSharedEnding) 3 else 2).joinToString(".")
}

private val pageExtension = Regex("""\.(html?|php|aspx?|md)$""", RegexOption.IGNORE_CASE)
private val language = Regex("""[a-z]{2}([-_][a-z]{2})?""", RegexOption.IGNORE_CASE)
private val wordBreak = Regex("""[-_+\s]+""")

/** `Getting started` for `getting-started.html`; null for an id, a date, a language or an index page. */
private fun readableName(segment: String): String? {
    val name = decoded(segment).replace(pageExtension, "")
    if (language.matches(name) || name.lowercase() in setOf("index", "default", "home")) return null
    val words = name.split(wordBreak).filter { it.isNotEmpty() }
    val kept = words.dropWhile(::isId).dropLastWhile(::isId).joinToString(" ")
    if (kept.count { it.isLetter() } < 2) return null
    return kept.replaceFirstChar { it.uppercase() }
}

private fun isId(word: String): Boolean {
    val hasDigit = word.any { it.isDigit() }
    val isHex = word.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
    return word.length > 24 ||
        (hasDigit && word.length >= 7 && isHex) ||
        (hasDigit && word.length >= 10) ||
        (word.length >= 5 && word.all { it.isDigit() })
}

/** [segment] with its percent escapes read, or as written when they hide something or are not text. */
private fun decoded(segment: String): String {
    if ('%' !in segment) return segment.filterNot(::isHidden)
    val bytes = mutableListOf<Byte>()
    var index = 0
    while (index < segment.length) {
        val escape = if (segment[index] == '%') segment.drop(index + 1).take(2) else ""
        val value = escape.takeIf { it.length == 2 }?.toIntOrNull(16)
        if (value != null) {
            bytes += value.toByte()
            index += 3
        } else {
            // Up to the next escape, so a surrogate pair stays whole.
            val end = segment.indexOf('%', index + 1).takeIf { it >= 0 } ?: segment.length
            segment.substring(index, end).encodeToByteArray().forEach { bytes += it }
            index = end
        }
    }
    val text = bytes.toByteArray().decodeToString()
    return if (text.any { it == '\uFFFD' || isHidden(it) }) segment.filterNot(::isHidden) else text
}

/** Control and format characters, such as the ones that reverse text to disguise an address. */
private fun isHidden(char: Char): Boolean = char.category == CharCategory.CONTROL || char.category == CharCategory.FORMAT
