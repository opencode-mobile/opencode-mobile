package dev.opencode.mobile.domain.push

import kotlinx.serialization.Serializable

/**
 * What this phone did with each push id, so late, repeated or reordered pushes follow the
 * contract's ordering rules (#1171). Keys are `<ref>:<id>`, since ids are unique per server only.
 *
 * - A message is shown unless the one already shown under its key is newer, or a remembered clear
 *   is at least as new.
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
        val blockedByNewer = entry?.shownTime?.let { it > time } ?: false
        if (blockedByClear || blockedByNewer) return live to false
        val updated = (entry ?: Entry(touchedAt = now)).copy(shownTime = time, touchedAt = now)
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

    /** The notification under [key] was removed by the app itself, such as after a reply. */
    fun dismissed(key: String): PushLedger {
        val entry = entries[key] ?: return this
        return with(key, entry.copy(shownTime = null))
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
