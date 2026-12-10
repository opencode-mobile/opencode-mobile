package dev.opencode.mobile.domain.home

/**
 * One "Remove from Recents" (#1217): local to the device and the Connection Profile. Keeps the
 * session's `time.updated` at removal, so a newer update brings it back.
 */
data class RecentsRemoval(
    val sessionId: String,
    val updatedAtEpochMs: Long,
    val removedAtEpochMs: Long,
)

/**
 * What Undo of one Remove from Recents puts back: [sessionId] in the Connection Profile
 * [profileId] it was removed in, with the earlier removal it [replaced], if any.
 */
data class RecentsRemovalUndo(
    val profileId: String,
    val sessionId: String,
    val replaced: RecentsRemoval?,
)

/** Saved removals per Connection Profile; no server call. */
interface RecentsRemovalStore {
    fun load(profileId: String): List<RecentsRemoval>

    fun save(
        profileId: String,
        removals: List<RecentsRemoval>,
    )

    /** The Connection Profile was deleted: its removals go too. */
    fun clear(profileId: String)
}

class InMemoryRecentsRemovalStore : RecentsRemovalStore {
    private val byProfile = mutableMapOf<String, List<RecentsRemoval>>()

    override fun load(profileId: String): List<RecentsRemoval> = byProfile[profileId].orEmpty()

    override fun save(
        profileId: String,
        removals: List<RecentsRemoval>,
    ) {
        byProfile[profileId] = removals.toList()
    }

    override fun clear(profileId: String) {
        byProfile.remove(profileId)
    }
}

/**
 * Pure rules for Remove from Recents (#1217): adding, forgetting, the rules that bring a removed
 * session back, and the bounds that keep storage small.
 */
object RecentsRemovals {
    /** About 500 removals per Connection Profile; the oldest removals go first. */
    const val MAX_ENTRIES: Int = 500

    /** [removal] replaces any earlier removal of the same session. */
    fun add(
        removals: List<RecentsRemoval>,
        removal: RecentsRemoval,
        maxEntries: Int = MAX_ENTRIES,
    ): List<RecentsRemoval> = cap(removals.filterNot { it.sessionId == removal.sessionId } + removal, maxEntries)

    /** The session comes back (opened, Show in Recents, undo) or is gone (archived, deleted). */
    fun forget(
        removals: List<RecentsRemoval>,
        sessionId: String,
    ): List<RecentsRemoval> = removals.filterNot { it.sessionId == sessionId }

    /**
     * Removals that still hold after the latest rows. [rows] are the sessions Home lists now;
     * [previous] what the last call saw, so a change (idle to Running, not finished to finished
     * unseen) is told apart from a state the session already had when it was removed.
     *
     * A removed session comes back when its `time.updated` moves past the stored value, it
     * becomes Running/Retrying, it finishes unseen after the removal, or it starts to Need input.
     * Removing a running or waiting session holds until that changes. Opening the session comes
     * back through [forget].
     *
     * A removal is dropped once both the session's update and the removal are outside the Recent
     * window and the session needs no attention. Requiring the removal itself to be older than
     * the window keeps a removed session that ages out from coming straight back.
     */
    fun reconcile(
        removals: List<RecentsRemoval>,
        rows: Map<String, RecentsRowFacts>,
        previous: Map<String, RecentsRowFacts>,
        windowHours: Int,
        nowEpochMs: Long,
        maxEntries: Int = MAX_ENTRIES,
    ): List<RecentsRemoval> {
        if (removals.isEmpty()) return removals
        val cutoff = RecentWindow.cutoffEpochMs(windowHours, nowEpochMs)
        val kept =
            removals.filter { removal ->
                val row = rows[removal.sessionId]
                if (row == null) {
                    !(removal.updatedAtEpochMs < cutoff && removal.removedAtEpochMs < cutoff)
                } else {
                    !returns(removal, row, previous[removal.sessionId]) && !expired(removal, row, cutoff)
                }
            }
        return cap(kept, maxEntries)
    }

    /** Whether [row] brings [removal]'s session back to Recent. */
    fun returns(
        removal: RecentsRemoval,
        row: RecentsRowFacts,
        previous: RecentsRowFacts?,
    ): Boolean {
        // Like Running: only starting to wait counts, so a session removed while it waits stays
        // removed until a new request comes after a quiet spell.
        if (row.needsInput && previous != null && !previous.needsInput) return true
        if (row.isRunning) {
            // A run moves `time.updated` as it goes; only starting one counts while it runs, so a
            // session removed while running stays removed until it finishes or starts to wait.
            return previous != null && !previous.isRunning
        }
        // A run that ends after the removal brings the session back, even when the finish was
        // already seen elsewhere and `time.updated` did not move past the stored value.
        if (previous?.isRunning == true) return true
        if ((row.updatedAtEpochMs ?: Long.MIN_VALUE) > removal.updatedAtEpochMs) return true
        if (row.isUnseenFinish) {
            val finishedAt = row.finishedAtEpochMs
            if (finishedAt != null) return finishedAt > removal.removedAtEpochMs
            // No finish time (v1): only a finish seen happening counts.
            if (previous != null && !previous.isUnseenFinish) return true
        }
        return false
    }

    private fun expired(
        removal: RecentsRemoval,
        row: RecentsRowFacts,
        cutoff: Long,
    ): Boolean =
        !row.isAttention &&
            (row.updatedAtEpochMs ?: Long.MIN_VALUE) < cutoff &&
            removal.removedAtEpochMs < cutoff

    private fun cap(
        removals: List<RecentsRemoval>,
        maxEntries: Int,
    ): List<RecentsRemoval> =
        if (removals.size <= maxEntries) {
            removals
        } else {
            removals.sortedByDescending { it.removedAtEpochMs }.take(maxEntries).sortedBy { it.removedAtEpochMs }
        }
}
