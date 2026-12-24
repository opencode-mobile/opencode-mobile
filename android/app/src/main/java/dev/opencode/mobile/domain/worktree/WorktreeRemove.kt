package dev.opencode.mobile.domain.worktree

import dev.opencode.mobile.domain.diagnostic.LogSafeCause
import dev.opencode.mobile.domain.text.UiText

/** Removes a checkout other than the main one. V2 needs [projectId]; V1 asks in [projectDirectory]. */
data class RemoveWorktreeRequest(
    val projectId: String?,
    /** The project's main checkout: v1 sends it as `?directory=`. */
    val projectDirectory: String,
    val directory: String,
    /** V2: remove even with uncommitted changes. V1 always does. */
    val force: Boolean,
)

/**
 * Remove failed; [message] is the server's own text when it gave one. [text] is what the app
 * shows: that text verbatim, or keyed app text when the server gave nothing readable. Neither
 * belongs in the log; [logCause] does (see [worktreeLogCause]).
 */
sealed class WorktreeRemoveError(
    override val message: String,
    val text: UiText = UiText.verbatim(message),
    override val logCause: String,
) : Exception(message),
    LogSafeCause {
    /** V2 refused because the checkout has uncommitted changes and the request did not force. */
    class ForceRequired(
        message: String,
    ) : WorktreeRemoveError(message, logCause = "forceRequired")

    /** The server has no worktree remove route, or the project has no v2 id. */
    class Unsupported : WorktreeRemoveError("unsupported", WorktreeCreateCopy.unsupported, logCause = "unsupported")

    class Failed(
        message: String,
        text: UiText = UiText.verbatim(message),
        logCause: String = "failed",
    ) : WorktreeRemoveError(message, text, logCause)

    /** The request got no answer (offline, connection dropped); [message] is transport detail. */
    class Unreachable(
        message: String,
        logCause: String = "unreachable",
    ) : WorktreeRemoveError(message, logCause = logCause)
}
