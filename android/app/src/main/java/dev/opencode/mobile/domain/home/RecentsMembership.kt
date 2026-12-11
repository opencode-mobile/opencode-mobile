package dev.opencode.mobile.domain.home

/** What Recent needs to know about one root session row (#1217). */
data class RecentsRowFacts(
    val id: String,
    val updatedAtEpochMs: Long?,
    /** Running or Retrying (a busy child already rolled up to its root). */
    val isRunning: Boolean = false,
    /** Finished and not yet seen: v2 server unread, or the v1 local Ready store. */
    val isUnseenFinish: Boolean = false,
    /** When the session last went idle (v2 `time.idle`); null when the server does not say. */
    val finishedAtEpochMs: Long? = null,
    /** A pending permission or question waits on the user. */
    val needsInput: Boolean = false,
) {
    /** Keeps the session in Recent whatever its age. */
    val isAttention: Boolean get() = isRunning || isUnseenFinish || needsInput

    /** Why the session cannot be removed from Recents now; null when it can. */
    val activeReason: RecentsActiveReason?
        get() =
            when {
                needsInput -> RecentsActiveReason.NeedsInput
                isRunning -> RecentsActiveReason.Running
                else -> null
            }
}

/**
 * An active session stays in Recents: one that runs (Running or Retrying) or Needs input cannot
 * be removed from Recents. Needs input wins when both hold, as in the row's status.
 */
enum class RecentsActiveReason {
    Running,
    NeedsInput,
}

/**
 * Which sessions the Recents Home style shows (#1217), as a pure function of the rows of one
 * scope. A session is in Recent when it is not removed from Recents and it was updated within
 * the Recent window, or it is Running/Retrying, finished unseen, or Needs input. Recent is never
 * padded with older sessions; a quiet scope lists [earlier] ones under their own header, and a
 * scope the user cleared ([clearedCount]) lists none. Rows come back
 * newest update first.
 */
object RecentsMembership {
    fun <T> select(
        rows: List<T>,
        facts: (T) -> RecentsRowFacts,
        windowHours: Int,
        nowEpochMs: Long,
        removedIds: Set<String> = emptySet(),
    ): List<T> {
        if (rows.isEmpty()) return emptyList()
        val cutoff = RecentWindow.cutoffEpochMs(windowHours, nowEpochMs)
        val newestFirst = rows.sortedByDescending { facts(it).updatedAtEpochMs ?: Long.MIN_VALUE }
        val candidates = newestFirst.filterNot { facts(it).id in removedIds }
        return candidates.filter { row ->
            val fact = facts(row)
            fact.isAttention || (fact.updatedAtEpochMs ?: Long.MIN_VALUE) >= cutoff
        }
    }

    /**
     * How many sessions of [rows] the user removed from Recents while they were still inside the
     * Recent window. An empty Recent with any of these was cleared by hand: it says so ("All
     * clear") and lists no Earlier sessions. Zero means Recent is empty because the scope was
     * quiet, which keeps the Earlier section.
     */
    fun <T> clearedCount(
        rows: List<T>,
        facts: (T) -> RecentsRowFacts,
        windowHours: Int,
        nowEpochMs: Long,
        removedIds: Set<String>,
    ): Int {
        if (rows.isEmpty() || removedIds.isEmpty()) return 0
        val cutoff = RecentWindow.cutoffEpochMs(windowHours, nowEpochMs)
        return rows.count { row ->
            val fact = facts(row)
            fact.id in removedIds && (fact.updatedAtEpochMs ?: Long.MIN_VALUE) >= cutoff
        }
    }

    /** How many older sessions an empty Recent lists under Earlier. */
    const val EARLIER_LIMIT: Int = 3

    /**
     * The newest sessions that age alone keeps out of Recent, for the Earlier section of an empty
     * Recent: updated before the window's cutoff, not attention, newest first, at most [limit].
     * A session with no update time is left out. A session removed from Recents but updated
     * inside the window is inside the window, so it is never listed here.
     */
    fun <T> earlier(
        rows: List<T>,
        facts: (T) -> RecentsRowFacts,
        windowHours: Int,
        nowEpochMs: Long,
        limit: Int = EARLIER_LIMIT,
    ): List<T> {
        if (rows.isEmpty() || limit <= 0) return emptyList()
        val cutoff = RecentWindow.cutoffEpochMs(windowHours, nowEpochMs)
        return rows
            .filter { row ->
                val fact = facts(row)
                val updatedAt = fact.updatedAtEpochMs
                updatedAt != null && updatedAt < cutoff && !fact.isAttention
            }.sortedByDescending { facts(it).updatedAtEpochMs }
            .take(limit)
    }
}
