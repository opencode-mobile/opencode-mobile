package dev.opencode.mobile.domain.feedback

import dev.opencode.mobile.SourceCode

/**
 * GitHub addresses for feedback (#1151): the search that finds a filed report, the issue
 * template chooser, and issue forms pre-filled from a draft. A form carries only the message
 * and app, OS, device and server facts: never the server address, profile name, logs or screenshot.
 */
object FeedbackGitHubLinks {
    const val ISSUES_URL = "${SourceCode.URL}/issues"
    const val CHOOSER_URL = "$ISSUES_URL/new/choose"

    /** Shown under the issue row: the repository, without the scheme. */
    const val REPOSITORY_LABEL = "github.com/${SourceCode.REPOSITORY}"

    const val PLATFORM = "Android"
    const val MAX_TITLE_LENGTH = 60
    const val MAX_BODY_MESSAGE_LENGTH = 1500

    /** Longest percent-encoded body value, so the whole form URL stays within what GitHub accepts. */
    const val MAX_ENCODED_BODY = 6000

    private const val BUG_TEMPLATE = "bug_report.yml"
    private const val IDEA_TEMPLATE = "feature_request.yml"
    private const val ELLIPSIS = "…"

    /** Finds the public issue whose body carries the full [reportId]. */
    fun searchUrl(reportId: String): String = "$ISSUES_URL?q=" + percentEncode("\"$reportId\" in:body")

    /** A new issue form for [kind], filled from the draft [message] and [metadata]. */
    fun newIssueUrl(
        kind: FeedbackKind,
        message: String,
        metadata: FeedbackMetadata,
    ): String {
        val body = issueBody(message, metadata)
        val query =
            when (kind) {
                FeedbackKind.Bug ->
                    listOf(
                        "template" to BUG_TEMPLATE,
                        "title" to issueTitle(message),
                        "platform" to PLATFORM,
                        "version" to "${metadata.version} (${metadata.build})",
                        "what-happened" to body,
                    )
                FeedbackKind.Feedback ->
                    listOf(
                        "template" to IDEA_TEMPLATE,
                        "title" to issueTitle(message),
                        "problem" to body,
                    )
            }
        return "$ISSUES_URL/new?" + query.joinToString("&") { (key, value) -> "$key=${percentEncode(value)}" }
    }

    /** First line of [message], whitespace collapsed, at most [MAX_TITLE_LENGTH] characters. */
    fun issueTitle(message: String): String {
        val line =
            message
                .trim()
                .lineSequence()
                .firstOrNull()
                .orEmpty()
                .split(WHITESPACE)
                .filter { it.isNotEmpty() }
                .joinToString(" ")
        if (line.length <= MAX_TITLE_LENGTH) return line
        return line.safeTake(MAX_TITLE_LENGTH - ELLIPSIS.length).trimEnd() + ELLIPSIS
    }

    /**
     * The message (at most [MAX_BODY_MESSAGE_LENGTH] characters), a blank line, then
     * `App <version> (<build>) · <os> · <device>` and the server version and protocol when known.
     * With no message, only the facts line.
     */
    fun issueBody(
        message: String,
        metadata: FeedbackMetadata,
    ): String {
        val server =
            listOfNotNull(metadata.serverVersion, metadata.serverProtocol)
                .takeIf { it.isNotEmpty() }
                ?.joinToString(" ", prefix = "server ")
        val facts =
            listOfNotNull(
                "App ${metadata.version} (${metadata.build})",
                metadata.osVersion,
                metadata.device,
                server,
            ).joinToString(" · ")
        val text = fitEncoded(message.trim().safeTake(MAX_BODY_MESSAGE_LENGTH), facts)
        return if (text.isEmpty()) facts else "$text\n\n$facts"
    }

    /**
     * Drops whole code points from the end of [text] until the percent-encoded body
     * (`text`, a blank line, [facts]) is at most [MAX_ENCODED_BODY] characters. [facts] is never cut.
     */
    private fun fitEncoded(
        text: String,
        facts: String,
    ): String {
        val fixed = percentEncode("\n\n$facts").length
        var encoded = percentEncode(text).length
        var end = text.length
        while (end > 0 && fixed + encoded > MAX_ENCODED_BODY) {
            val start = text.offsetByCodePoints(end, -1)
            encoded -= percentEncode(text.substring(start, end)).length
            end = start
        }
        return text.substring(0, end)
    }

    /** True for an https link on github.com, the only issue links the app opens. */
    fun isGitHubUrl(url: String): Boolean {
        val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return false
        return uri.scheme.equals("https", ignoreCase = true) && uri.host.equals("github.com", ignoreCase = true)
    }

    /** RFC 3986 percent-encoding of UTF-8 bytes; only unreserved characters stay as they are. */
    fun percentEncode(value: String): String =
        buildString {
            value.toByteArray(Charsets.UTF_8).forEach { byte ->
                val char = (byte.toInt() and 0xFF).toChar()
                if (char.isUnreserved()) {
                    append(char)
                } else {
                    append('%')
                    append(HEX[(byte.toInt() shr 4) and 0x0F])
                    append(HEX[byte.toInt() and 0x0F])
                }
            }
        }

    private fun Char.isUnreserved(): Boolean = this in 'A'..'Z' || this in 'a'..'z' || this in '0'..'9' || this in "-._~"

    /** Takes up to [count] characters without splitting a surrogate pair. */
    private fun String.safeTake(count: Int): String {
        if (length <= count) return this
        val end = if (this[count - 1].isHighSurrogate()) count - 1 else count
        return substring(0, end)
    }

    private val WHITESPACE = Regex("\\s+")
    private const val HEX = "0123456789ABCDEF"
}
