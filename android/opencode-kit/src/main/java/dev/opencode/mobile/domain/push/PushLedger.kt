package dev.opencode.mobile.domain.push

import kotlinx.serialization.Serializable

/**
 * What this phone did with each push id, so late, repeated or reordered pushes follow the
 * contract's ordering rules (#1171). Keys are `<ref>:<id>`, since ids are unique per server only.
 *
 * - A message is shown unless one at least as new was already shown under its key, or a remembered
 *   clear is at least as new. So a push delivered twice is shown once, also after its notification
 *   was answered, swiped or reconciled away.
 * - A clear removes the shown notification unless that one is newer than the clear.
 * - Entries are dropped [RETENTION_MS] after they were last touched; the contract needs an hour.
 */
@Serializable
data class PushLedger(
    val entries: Map<String, Entry> = emptyMap(),
) {
    @Serializable
    data class Entry(
        /** `time` of the notification on screen, or null when none is. */
        val shownTime: Long? = null,
        /** Newest `time` ever shown under this key; it stays after the notification is gone. */
        val seenTime: Long? = null,
        /** Newest `time` of a clear for this key, or null when there was none. */
        val clearTime: Long? = null,
        /** When this phone last changed the entry, for expiry. */
        val touchedAt: Long,
    )

    /** Applies a message; the result says whether to show it. */
    fun message(
        key: String,
        time: Long,
        now: Long,
    ): Pair<PushLedger, Boolean> {
        val live = expired(now)
        val entry = live.entries[key]
        val blockedByClear = entry?.clearTime?.let { it >= time } ?: false
        // Entries written before `seenTime` existed only have `shownTime`.
        val newestSeen = listOfNotNull(entry?.seenTime, entry?.shownTime).maxOrNull()
        val alreadySeen = newestSeen?.let { it >= time } ?: false
        if (blockedByClear || alreadySeen) return live to false
        val updated = (entry ?: Entry(touchedAt = now)).copy(shownTime = time, seenTime = time, touchedAt = now)
        return live.with(key, updated) to true
    }

    /** Applies a clear; the result says whether to remove the notification under [key]. */
    fun clear(
        key: String,
        time: Long,
        now: Long,
    ): Pair<PushLedger, Boolean> {
        val live = expired(now)
        val entry = live.entries[key] ?: Entry(touchedAt = now)
        val clearTime = maxOf(time, entry.clearTime ?: Long.MIN_VALUE)
        val keepShown = entry.shownTime != null && entry.shownTime > time
        val updated = entry.copy(clearTime = clearTime, shownTime = if (keepShown) entry.shownTime else null, touchedAt = now)
        return live.with(key, updated) to !keepShown
    }

    /**
     * The notification under [key] was removed by the app itself, such as after a reply. What it
     * showed stays remembered, so the same push delivered again is not shown again.
     */
    fun dismissed(key: String): PushLedger {
        val entry = entries[key] ?: return this
        val seen = listOfNotNull(entry.seenTime, entry.shownTime).maxOrNull()
        return with(key, entry.copy(shownTime = null, seenTime = seen))
    }

    /** Drops everything recorded for [ref]. */
    fun forgetRef(ref: String): PushLedger = PushLedger(entries.filterKeys { !it.startsWith("$ref:") })

    fun shownTime(key: String): Long? = entries[key]?.shownTime

    fun clearTime(key: String): Long? = entries[key]?.clearTime

    private fun with(
        key: String,
        entry: Entry,
    ): PushLedger = PushLedger(entries + (key to entry))

    private fun expired(now: Long): PushLedger {
        val kept = entries.filterValues { now - it.touchedAt <= RETENTION_MS }
        return if (kept.size == entries.size) this else PushLedger(kept)
    }

    companion object {
        /** Six hours: well past the contract's hour, and still small. */
        const val RETENTION_MS = 6L * 60 * 60 * 1000

        fun key(
            ref: String,
            id: String,
        ): String = "$ref:$id"
    }
}
