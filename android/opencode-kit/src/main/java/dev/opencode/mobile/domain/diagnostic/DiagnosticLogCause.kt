package dev.opencode.mobile.domain.diagnostic

import io.ktor.client.plugins.ResponseException

/** An error whose type alone cannot say why it happened, so it names the reason itself. */
interface LogSafeCause {
    /** A fixed token from the code or an HTTP status. Never server text, a path, a URL or a name. */
    val logCause: String
}

/**
 * Why something failed, safe for the diagnostic log: error types and HTTP statuses. An error's
 * message can carry a URL, a path or the server's own words, so it is never read here.
 */
object DiagnosticLogCause {
    private const val MAX_DEPTH = 4

    /** `cause=MessageError.Transport <- ConnectException` */
    fun summarize(throwable: Throwable): String = "cause=" + describe(throwable)

    /** [summarize] without the `cause=` key. */
    fun describe(throwable: Throwable): String {
        val parts = mutableListOf<String>()
        val seen = mutableListOf<Throwable>()
        var current: Throwable? = throwable
        while (current != null && parts.size < MAX_DEPTH && seen.none { it === current }) {
            seen += current
            parts += frame(current)
            current = current.cause
        }
        return parts.joinToString(" <- ")
    }

    fun appendTo(
        message: String,
        throwable: Throwable?,
    ): String {
        if (throwable == null) return message
        val summary = summarize(throwable)
        return if (message.contains(summary)) message else "$message $summary"
    }

    private fun frame(error: Throwable): String {
        val name = typeName(error)
        val detail =
            when (error) {
                is LogSafeCause -> error.logCause
                is ResponseException -> "HTTP ${error.response.status.value}"
                else -> null
            }
        return if (detail == null || detail == name) name else "$name: $detail"
    }

    /** The class name with its outer classes, so `SessionError.Http` is told from `MessageError.Http`. */
    private fun typeName(error: Throwable): String =
        error.javaClass.name
            .substringAfterLast('.')
            .replace('$', '.')
}
