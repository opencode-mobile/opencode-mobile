package dev.opencode.mobile.domain.sync

import dev.opencode.mobile.domain.message.MessageError
import dev.opencode.mobile.domain.session.SessionError
import io.ktor.client.plugins.ResponseException

/**
 * Failures that are terminal for a key: retrying cannot help, so the coordinator stops and the
 * store surfaces them. 401/403 (credentials) and 404 (missing session or route). Same rule as
 * iOS `SyncFailureClassifier`. Stores wrap their read failures, so the cause chain is searched.
 */
internal object SyncFailureClassifier {
    fun isTerminal(error: Throwable): Boolean = httpStatus(error)?.let { it == 401 || it == 403 || it == 404 } == true

    fun httpStatus(error: Throwable): Int? {
        var current: Throwable? = error
        var depth = 0
        while (current != null && depth < MAX_CAUSE_DEPTH) {
            when (current) {
                is SessionError.Http -> return current.statusCode
                is MessageError.Http -> return current.statusCode
                is ResponseException -> return current.response.status.value
            }
            current = current.cause
            depth += 1
        }
        return null
    }

    private const val MAX_CAUSE_DEPTH = 8
}
