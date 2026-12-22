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

/** Why a removed session came back to Recent; [token] is its diagnostic log value. */
enum class RecentsReturnReason(
    val token: String,
) {
    Running("running"),
    NeedsInput("needs-input"),
    RunEnded("run-ended"),
    Updated("updated"),
    Finished("finished"),
}

/** One [RecentsRemovals.reconcile]: the removals that hold, and the sessions that came back. */
data class RecentsReconcile(
    val removals: List<RecentsRemoval>,
    val returned: Map<String, RecentsReturnReason>,
)

/**
 * Pure rules for Remove from Recents (#1217): adding, forgetting, the rules that bring a removed
 * session back, and the cap that keeps storage small.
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
     * Removals that still hold after the latest rows, and why each other one came back. [rows]
     * are the sessions Home lists now; [previous] what the last call saw, so a change (idle to
     * Running, not finished to finished unseen) is told apart from a state the session already
     * had when it was removed.
     *
     * A removed session comes back when its `time.updated` moves past the stored value, it
     * runs (Running/Retrying) or Needs input, or it finishes unseen after the removal. Only an
     * idle session can be removed, so running or waiting since is a change after the removal.
     * Opening the session, Show in Recents, archive and delete come back through [forget].
     *
     * Nothing is dropped for age or for missing from [rows] (#1275). Home's rows are not the
     * whole truth: a server switch paints cached rows before the Done state loads, and for a
     * moment the rows can be another server's. Pruning on them brought removed sessions back.
     * [maxEntries] bounds storage instead.
     */
    fun reconcile(
        removals: List<RecentsRemoval>,
        rows: Map<String, RecentsRowFacts>,
        previous: Map<String, RecentsRowFacts>,
        maxEntries: Int = MAX_ENTRIES,
    ): RecentsReconcile {
        if (removals.isEmpty()) return RecentsReconcile(removals, emptyMap())
        val returned = mutableMapOf<String, RecentsReturnReason>()
        val kept =
            removals.filter { removal ->
                val row = rows[removal.sessionId] ?: return@filter true
                val reason = returnReason(removal, row, previous[removal.sessionId]) ?: return@filter true
                returned[removal.sessionId] = reason
                false
            }
        return RecentsReconcile(cap(kept, maxEntries), returned)
    }

    /** Whether [row] brings [removal]'s session back to Recent. */
    fun returns(
        removal: RecentsRemoval,
        row: RecentsRowFacts,
        previous: RecentsRowFacts?,
    ): Boolean = returnReason(removal, row, previous) != null

    /** Why [row] brings [removal]'s session back to Recent, or null when it stays removed. */
    fun returnReason(
        removal: RecentsRemoval,
        row: RecentsRowFacts,
        previous: RecentsRowFacts?,
    ): RecentsReturnReason? {
        // An active session cannot be removed, so running or waiting now started after the
        // removal: it comes back, also on the first look after launch.
        if (row.isRunning) return RecentsReturnReason.Running
        if (row.needsInput) return RecentsReturnReason.NeedsInput
        // A run that ends after the removal brings the session back, even when the finish was
        // already seen elsewhere and `time.updated` did not move past the stored value. Also
        // covers a removal saved before active sessions could no longer be removed.
        if (previous?.isRunning == true) return RecentsReturnReason.RunEnded
        if ((row.updatedAtEpochMs ?: Long.MIN_VALUE) > removal.updatedAtEpochMs) return RecentsReturnReason.Updated
        if (row.isUnseenFinish) {
            val finishedAt = row.finishedAtEpochMs
            if (finishedAt != null) return RecentsReturnReason.Finished.takeIf { finishedAt > removal.removedAtEpochMs }
            // No finish time (v1): only a finish seen happening counts.
            if (previous != null && !previous.isUnseenFinish) return RecentsReturnReason.Finished
        }
        return null
    }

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
