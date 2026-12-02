package dev.opencode.mobile.domain.push

/**
 * Permission and question pushes that were not shown because their session was on screen (#1176).
 * When the user leaves that session without answering, the app posts them after all.
 *
 * Bounded: at most [LIMIT] entries, the oldest dropped first, and none kept past
 * [PushLedger.RETENTION_MS]. [T] is what the platform needs to post the notification later.
 */
data class PushHeld<T>(
    val entries: List<Entry<T>> = emptyList(),
) {
    data class Entry<T>(
        /** `<ref>:<id>`, the ledger key. */
        val key: String,
        val profileId: String,
        val sessionId: String,
        /** The message's `time`. */
        val time: Long,
        /** The permission or form id the server lists while it waits. */
        val requestId: String,
        val replySessionId: String,
        /** When this phone held it, for expiry. */
        val heldAt: Long,
        val payload: T,
    )

    /** Holds [entry], replacing one with the same key. */
    fun hold(
        entry: Entry<T>,
        now: Long,
    ): PushHeld<T> {
        val kept = live(now).filter { it.key != entry.key }
        return PushHeld((kept + entry).takeLast(LIMIT))
    }

    /**
     * Takes out every entry whose session is no longer on screen. [onScreen] says whether a
     * profile's session still is.
     */
    fun release(
        now: Long,
        onScreen: (profileId: String, sessionId: String) -> Boolean,
    ): Pair<PushHeld<T>, List<Entry<T>>> {
        val (stay, leave) = live(now).partition { onScreen(it.profileId, it.sessionId) }
        return PushHeld(stay) to leave
    }

    /** A clear or an answer settled [key]: nothing to post for it. */
    fun drop(key: String): PushHeld<T> = PushHeld(entries.filter { it.key != key })

    /** Drops everything held for [ref]. */
    fun forgetRef(ref: String): PushHeld<T> = PushHeld(entries.filter { !it.key.startsWith("$ref:") })

    private fun live(now: Long): List<Entry<T>> = entries.filter { now - it.heldAt <= PushLedger.RETENTION_MS }

    companion object {
        const val LIMIT = 16

        /**
         * Whether a released entry is posted. Not after a clear at or after its time; not when the
         * server says the request no longer waits. When the server couldn't be asked ([waiting]
         * null) it is posted: a lost request costs more than a stale notification, which the next
         * clear or reconcile removes.
         */
        fun shouldPost(
            time: Long,
            requestId: String,
            clearTime: Long?,
            waiting: Set<String>?,
        ): Boolean {
            if (clearTime != null && clearTime >= time) return false
            return waiting == null || requestId in waiting
        }

        /**
         * Splits released [entries] into those to post and those already settled. The server is
         * asked once per profile and reply session, and only for entries no clear settled.
         * [waiting] returns null when the server couldn't be asked.
         */
        suspend fun <T> decide(
            entries: List<Entry<T>>,
            clearTime: suspend (key: String) -> Long?,
            waiting: suspend (profileId: String, replySessionId: String) -> Set<String>?,
        ): Pair<List<Entry<T>>, List<Entry<T>>> {
            val unsettled = entries.filter { entry -> clearTime(entry.key)?.let { it >= entry.time } != true }
            val answers = mutableMapOf<Pair<String, String>, Set<String>?>()
            for (entry in unsettled) {
                val scope = entry.profileId to entry.replySessionId
                if (scope !in answers) answers[scope] = waiting(entry.profileId, entry.replySessionId)
            }
            return entries.partition { entry ->
                entry in unsettled &&
                    shouldPost(entry.time, entry.requestId, clearTime = null, waiting = answers[entry.profileId to entry.replySessionId])
            }
        }
    }
}
