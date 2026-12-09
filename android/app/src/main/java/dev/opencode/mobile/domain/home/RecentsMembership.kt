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
}

/**
 * Which sessions the Recents Home style shows (#1217), as a pure function of the rows of one
 * scope. A session is in Recent when it is not removed from Recents and it was updated within
 * the Recent window, or it is Running/Retrying, finished unseen, or Needs input. Recent is never
 * padded with older sessions, so a quiet scope shows the Recents empty state. Rows come back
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
}
