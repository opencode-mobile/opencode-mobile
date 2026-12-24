package dev.opencode.mobile.domain.worktree

import dev.opencode.mobile.R
import dev.opencode.mobile.data.remote.WorktreeHttpException
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogCause
import dev.opencode.mobile.domain.diagnostic.LogSafeCause
import dev.opencode.mobile.domain.text.UiText

/** A new checkout of a project. V1 ignores [projectId] and [baseRef]; V2 needs [projectId]. */
data class CreateWorktreeRequest(
    val projectId: String?,
    /** The checkout the new one is made from (v1: the project checkout the server is asked in). */
    val sourceDirectory: String,
    /** Blank lets the server name the checkout (the New session draft). */
    val name: String,
    /** V2 start ref; null starts from [sourceDirectory]'s HEAD. */
    val baseRef: String?,
)

data class CreatedWorktree(
    /** Canonical directory of the new checkout. */
    val directory: String,
    /** The name the server used, which may differ from the requested one. */
    val name: String,
    /** V1 `opencode/<name>`; null for a detached v2 checkout. */
    val branch: String?,
)

/**
 * Create failed. [text] is what the app shows: the server's own words verbatim when it gave
 * some, else keyed app text. [message] can be the server's words too, so log [logCause] instead.
 */
class WorktreeCreateError(
    override val message: String,
    val text: UiText = UiText.verbatim(message),
    /** Why, safe to log; see [worktreeLogCause]. */
    override val logCause: String = "WorktreeCreateError",
) : Exception(message),
    LogSafeCause {
    companion object {
        /** The project has no v2 id: it is not a git repository. */
        fun notGit(): WorktreeCreateError =
            WorktreeCreateError("not a git project", UiText.resource(R.string.worktree_not_git), logCause = "noProjectID")

        /** The server has no worktree create route. */
        fun unsupported(): WorktreeCreateError =
            WorktreeCreateError("unsupported", WorktreeCreateCopy.unsupported, logCause = "HTTP 404")

        /** A failure with no text of its own. */
        fun unknown(logCause: String): WorktreeCreateError =
            WorktreeCreateError("unknown error", UiText.resource(R.string.worktree_unknown_error), logCause)
    }
}

/**
 * A worktree failure for the log, without server text, URLs, paths or names: an HTTP status or
 * the error's type, without the worktree error the app wrapped it in.
 */
fun worktreeLogCause(error: Throwable): String =
    when (error) {
        is WorktreeCreateError -> error.logCause
        is WorktreeRemoveError -> error.logCause
        is WorktreeHttpException -> "HTTP ${error.statusCode}"
        else -> DiagnosticLogCause.describe(error)
    }

/**
 * Keyed error text the worktree repository throws. The form shows it inside its own keyed
 * "Couldn't create the worktree: …" message; app text of New worktree lives in strings.xml
 * (`worktree_*`).
 */
object WorktreeCreateCopy {
    val unsupported: UiText = UiText.resource(R.string.worktree_unsupported)

    /** "Request failed (HTTP 500)": the server answered [statusCode] with nothing readable. */
    fun requestFailed(statusCode: Int): UiText = UiText.resource(R.string.worktree_request_failed_http, statusCode)
}
