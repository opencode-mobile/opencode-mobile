package dev.opencode.mobile.domain.session

import dev.opencode.mobile.domain.diagnostic.LogSafeCause
import kotlinx.serialization.json.JsonObject

data class Session(
    val id: String,
    val title: String,
    val slug: String? = null,
    val projectId: String? = null,
    val directory: String? = null,
    val parentId: String? = null,
    val cost: Double? = null,
    val tokens: dev.opencode.mobile.domain.message.MessageTokenUsage? = null,
    val createdAtEpochMs: Long? = null,
    val updatedAtEpochMs: Long? = null,
    val archivedAtEpochMs: Long? = null,
    val revert: SessionRevert? = null,
    /** v2 only: when the latest run ended. */
    val idleAtEpochMs: Long? = null,
    /** v2 only: server read watermark. */
    val viewedAtEpochMs: Long? = null,
    /** v2 only: how the latest run ended. */
    val idleOutcome: SessionIdleOutcome? = null,
    /** v2 only: the agent a subagent session runs (`general`, `explore`). */
    val agentName: String? = null,
) {
    val isArchived: Boolean
        get() = archivedAtEpochMs != null

    /** Server-tracked unread: a run ended after the last view acknowledgement. */
    val isServerUnread: Boolean
        get() {
            val idle = idleAtEpochMs ?: return false
            val viewed = viewedAtEpochMs ?: return true
            return idle > viewed
        }

    /** Applies a view acknowledgement for [idleAtEpochMs]; the watermark only moves forward. */
    fun withViewed(idleAtEpochMs: Long): Session {
        val next = maxOf(viewedAtEpochMs ?: idleAtEpochMs, idleAtEpochMs)
        return if (next == viewedAtEpochMs) this else copy(viewedAtEpochMs = next)
    }
}

enum class SessionIdleOutcome {
    Succeeded,
    Failed,
    Interrupted,
    ;

    companion object {
        fun fromWire(value: String?): SessionIdleOutcome? =
            when (value?.trim()?.lowercase()) {
                "succeeded" -> Succeeded
                "failed" -> Failed
                "interrupted" -> Interrupted
                else -> null
            }
    }
}

data class SessionRevert(
    val messageId: String,
    val partId: String? = null,
    val snapshot: String? = null,
    val diff: String? = null,
)

fun List<Session>.activeSessions(): List<Session> = filterNot { it.isArchived }

fun List<Session>.rootSessions(): List<Session> = filter { it.parentId == null }

data class SessionSummary(
    val id: String,
    val title: String,
    /** What the row shows for a busy session; null while it is idle. */
    val busyStatus: SessionBusyStatus? = null,
    val updatedAtEpochMs: Long? = null,
    val isReady: Boolean = false,
    val statusStale: Boolean = false,
    /** v2 only: outcome of an unread finished run; null when read, running, or on v1. */
    val unreadOutcome: SessionIdleOutcome? = null,
    /** Directory the session runs in. Null when the row should use the added project path. */
    val directory: String? = null,
    /** v2 `time.idle`: when the last run ended; null on v1 or before the first run ends. */
    val idleAtEpochMs: Long? = null,
)

data class SessionStatus(
    val sessionId: String,
    val raw: Map<String, String> = emptyMap(),
)

sealed class SessionActivity {
    data object Idle : SessionActivity()

    data object Running : SessionActivity()

    data class Retrying(
        val attempt: Int? = null,
        val nextAtMs: Long? = null,
        val message: String? = null,
        val errorType: String? = null,
        val actionLabel: String? = null,
        val actionLink: String? = null,
    ) : SessionActivity() {

        /** Live countdown card. Content-filter retries stay a caption only. */
        fun retryCard(): SessionRetryCard? {
            if (errorType.equals("provider.content-filter", ignoreCase = true)) return null
            val at = nextAtMs ?: return null
            return SessionRetryCard(
                message = message?.trim()?.take(80)?.takeIf { it.isNotEmpty() },
                attempt = attempt,
                nextAtMs = at,
                actionLabel = actionLabel?.trim()?.takeIf { it.isNotEmpty() },
                actionLink = actionLink?.trim()?.takeIf { it.isNotEmpty() },
            )
        }
    }

    /** For the diagnostic log, without the server's retry text. */
    val logName: String
        get() =
            when (this) {
                Idle -> "idle"
                Running -> "running"
                is Retrying -> "retrying"
            }

    fun isBusy(): Boolean = this is Running || this is Retrying

    /** The busy state a session row shows, without the server's retry text. */
    fun busyStatus(): SessionBusyStatus? =
        when (this) {
            Idle -> null
            Running -> SessionBusyStatus.Running
            is Retrying -> SessionBusyStatus.Retrying(attempt)
        }
}

/**
 * What a session row says about a busy session. Typed, so rows map it to their status pill
 * without reading text, and equal while only the server's retry reason changes.
 */
sealed interface SessionBusyStatus {
    data object Running : SessionBusyStatus

    data class Retrying(
        val attempt: Int?,
    ) : SessionBusyStatus
}

enum class SessionActivitySource {
    Server,
    Optimistic,
    Cached,
}

data class SessionActivityEntry(
    val activity: SessionActivity,
    val source: SessionActivitySource,
    val observedAtMs: Long,
)

data class SessionActivitySnapshot(
    val entries: Map<String, SessionActivityEntry> = emptyMap(),
    val seeded: Boolean = false,
    val fromCache: Boolean = false,
) {
    /**
     * Session whose activity Home shows for each root row with a busy family, by root id (#981).
     *
     * The opencode desktop home row is working when the session or any descendant is in the
     * active set. A parent blocked on a child is working even when its own step is idle. This
     * walks the busy entries only, so its cost is busy entries × parent depth, never the
     * whole list. [rootOf] maps a session to its root, or null when its parent chain is not
     * known yet (that entry is skipped). Running beats Retrying, a fresh entry beats a Cached
     * one, and on a tie the root itself wins. Roots whose family is idle are absent; their
     * rows keep their own idle path.
     */
    fun homeActivityByRoot(rootOf: (String) -> String?): Map<String, String> {
        val best = mutableMapOf<String, Pick>()
        for ((id, entry) in entries) {
            if (!entry.activity.isBusy() || visibleEntry(id) == null) continue
            val rootId = rootOf(id) ?: continue
            val rank = entry.activity.homeRank()
            val fresh = entry.source != SessionActivitySource.Cached
            val current = best[rootId]
            if (current == null) {
                best[rootId] = Pick(id, rank, fresh)
                continue
            }
            val preferRoot = id == rootId && fresh == current.fresh
            if (rank > current.rank || (rank == current.rank && fresh && !current.fresh) || (rank == current.rank && preferRoot)) {
                best[rootId] = Pick(id, rank, fresh)
            }
        }
        return best.mapValues { it.value.sessionId }
    }

    /** Busy session ids Home can show: every busy entry once status is seeded or cached. */
    fun busySessionIds(): List<String> = entries.keys.filter { id -> visibleEntry(id)?.activity?.isBusy() == true }

    private class Pick(
        val sessionId: String,
        val rank: Int,
        val fresh: Boolean,
    )

    private fun visibleEntry(sessionId: String): SessionActivityEntry? {
        val entry = entries[sessionId] ?: return null
        if (seeded || fromCache || entry.source == SessionActivitySource.Cached) return entry
        return null
    }
}

private fun SessionActivity.homeRank(): Int =
    when (this) {
        SessionActivity.Running -> 2
        is SessionActivity.Retrying -> 1
        SessionActivity.Idle -> 0
    }

fun SessionStatus.toSessionActivity(): SessionActivity =
    when (raw["type"]?.lowercase()) {
        "busy", "running" -> SessionActivity.Running
        "retry" ->
            SessionActivity.Retrying(
                attempt = raw["attempt"]?.toIntOrNull(),
                nextAtMs =
                    raw["next"]?.toLongOrNull()
                        ?: raw["nextAt"]?.toLongOrNull()
                        ?: raw["nextAtMs"]?.toLongOrNull(),
                message = raw["message"],
                errorType = raw["errorType"],
                actionLabel = raw["actionLabel"],
                actionLink = raw["actionLink"],
            )
        else -> SessionActivity.Idle
    }

enum class SessionTodoStatus {
    Pending,
    InProgress,
    Completed,
    Cancelled,
    ;

    companion object {
        fun fromRaw(raw: String): SessionTodoStatus =
            when (raw.lowercase()) {
                "in_progress", "in-progress", "inprogress" -> InProgress
                "completed", "complete", "done" -> Completed
                "cancelled", "canceled" -> Cancelled
                else -> Pending
            }
    }
}

data class SessionTodo(
    /** List order is identity; no server id. */
    val position: Int,
    val content: String,
    val status: SessionTodoStatus,
    val priority: String,
)

object SessionTodoList {
    fun completedCount(todos: List<SessionTodo>): Int = todos.count { it.status == SessionTodoStatus.Completed }

    fun isFinished(todos: List<SessionTodo>): Boolean =
        todos.isNotEmpty() &&
            todos.all {
                it.status == SessionTodoStatus.Completed || it.status == SessionTodoStatus.Cancelled
            }

    fun activePreview(todos: List<SessionTodo>): SessionTodo? =
        todos.firstOrNull { it.status == SessionTodoStatus.InProgress }
            ?: todos.firstOrNull { it.status == SessionTodoStatus.Pending }
            ?: todos.lastOrNull { it.status == SessionTodoStatus.Completed }
            ?: todos.firstOrNull()

    /** Visible while non-empty and not fully finished, including after idle. */
    fun isVisible(todos: List<SessionTodo>): Boolean = todos.isNotEmpty() && !isFinished(todos)

    /** Hold the all-done pill only after this presentation already showed an unfinished list. */
    fun shouldHoldFinished(
        sawUnfinished: Boolean,
        todos: List<SessionTodo>,
    ): Boolean = sawUnfinished && isFinished(todos)
}

enum class FileDiffStatus {
    Added,
    Deleted,
    Modified,
}

data class FileDiff(
    val path: String,
    val patch: String?,
    val additions: Int,
    val deletions: Int,
    val status: FileDiffStatus,
    /** [patch] holds only the first [UnifiedPatch.PREVIEW_CHARS] of a larger diff, cut at a line end. */
    val isPatchTruncated: Boolean = false,
)

/** One uncommitted working-copy change reported by the server VCS status endpoint. */
data class VcsFileStatus(
    val path: String,
    val status: FileDiffStatus,
    val additions: Int,
    val deletions: Int,
)

data class VcsInfo(
    val currentBranch: String?,
    val defaultBranch: String?,
    /**
     * False while the server has not detected the folder's VCS yet: v2 answers without a
     * `provider` (or with an empty branch) right after a restart, and permanently for non-git
     * folders. Ask again later rather than treat the branch as missing.
     */
    val isSettled: Boolean = true,
) {
    val supportsGit: Boolean
        get() = currentBranch != null || defaultBranch != null

    val hasDistinctMainBranch: Boolean
        get() = currentBranch != null && defaultBranch != null && currentBranch != defaultBranch
}

enum class VcsDiffMode(
    val wireValue: String,
) {
    WorkingTree("git"),
    MainBranch("branch"),
    ;

    val v2WireValue: String
        get() =
            when (this) {
                WorkingTree -> "working"
                MainBranch -> "branch"
            }
}

enum class PermissionDecision {
    AllowOnce,

    /** Allow and save the request's `always` patterns (v1 `always`, v2 `decision: "always"`). */
    AlwaysAllow,
    Deny,
}

/**
 * The note sent with a permission reply: only a [PermissionDecision.Deny] carries one, trimmed;
 * blank means none, so the wire body leaves `message` out.
 */
internal fun permissionReplyNote(
    decision: PermissionDecision,
    message: String?,
): String? = message?.trim()?.takeIf { decision == PermissionDecision.Deny && it.isNotEmpty() }

/** One file an edit/write permission would change, from the request metadata. */
data class PermissionFileChange(
    val path: String,
    val additions: Int,
    val deletions: Int,
)

data class PermissionRequest(
    val id: String,
    val sessionId: String,
    val permission: String,
    val patterns: List<String>,
    val metadata: JsonObject,
    val always: List<String>,
    val toolMessageId: String?,
    val toolCallId: String?,
) {
    /** Files an edit/write would change; empty for other permissions. */
    val fileChanges: List<PermissionFileChange>
        get() = PermissionFileChanges.from(metadata)
}

data class QuestionOption(
    val label: String,
    val description: String,
    val value: String = label,
)

data class QuestionInfo(
    val question: String,
    val header: String,
    val options: List<QuestionOption>,
    val multiple: Boolean = false,
    val custom: Boolean = true,
    val fieldKey: String? = null,
    /** Form multiselect bounds (`minItems` / `maxItems`); null means unbounded. */
    val minSelections: Int? = null,
    val maxSelections: Int? = null,
)

data class QuestionRequest(
    val id: String,
    val sessionId: String,
    val questions: List<QuestionInfo>,
    val toolMessageId: String?,
    val toolCallId: String?,
)

sealed class SessionError : Exception() {
    data class Transport(
        override val cause: Throwable,
    ) : SessionError()

    data class Http(
        val statusCode: Int,
        override val message: String?,
        /** Raw response body, when it was read. */
        val body: String? = null,
    ) : SessionError(),
        LogSafeCause {
        override val logCause: String get() = "HTTP $statusCode"
    }

    data class Decoding(
        override val cause: Throwable,
    ) : SessionError()
}
