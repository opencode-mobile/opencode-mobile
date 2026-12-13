package dev.opencode.mobile.ui.main.region

import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.home.RecentsRemoval
import dev.opencode.mobile.domain.home.RecentsRemovalStore
import dev.opencode.mobile.domain.home.RecentsRemovalUndo
import dev.opencode.mobile.domain.home.RecentsRemovals
import dev.opencode.mobile.domain.home.RecentsRowFacts

/** What brought a removed session back outside the return rules; [token] is its log value. */
internal enum class RecentsRestoreTrigger(
    val token: String,
) {
    /** The user opened the session. */
    Open("open"),

    /** Show in Recents from the session sheet. */
    Show("show"),

    /** Archived or deleted: the removal is not needed any more. */
    Gone("gone"),
}

/**
 * Remove from Recents (#1217) for the active Connection Profile: the saved removals, the rules
 * that bring a session back, and undo. Local to the device; nothing goes to the server. Reports
 * the removed session ids through [onChange] synchronously, in the same call as the write.
 * Every change to the removals goes to [log] with session ids only.
 */
internal class HomeRecents(
    private val store: RecentsRemovalStore,
    private val profileId: () -> String,
    private val now: () -> Long,
    private val onChange: (Set<String>) -> Unit,
    private val log: (String) -> Unit = { DiagnosticLog.info(DiagnosticLogArea.Session, it) },
) {
    private var loadedProfileId: String? = null
    private var removals: List<RecentsRemoval> = emptyList()

    /** What the last [reconcile] saw, so changes are told apart from states held at removal. */
    private var previousFacts: Map<String, RecentsRowFacts> = emptyMap()

    /**
     * Removed session ids of the profile loaded last. A read only: it neither loads another
     * profile nor reports a change; the next write or [reconcile] does.
     */
    val removedIds: Set<String>
        get() = if (loadedProfileId == profileId()) removals.mapTo(HashSet()) { it.sessionId } else emptySet()

    fun isRemoved(sessionId: String): Boolean = sessionId in removedIds

    /**
     * Removes [sessionId] now; returns what [undo] needs to put it back. The screen model offers
     * this only for an idle session ([RecentsRowFacts.activeReason] is null).
     */
    fun remove(
        sessionId: String,
        updatedAtEpochMs: Long?,
    ): RecentsRemovalUndo {
        ensureProfile()
        val replaced = removals.firstOrNull { it.sessionId == sessionId }
        log("recents remove session=$sessionId replaced=${if (replaced == null) 0 else 1}")
        write(
            RecentsRemovals.add(
                removals,
                RecentsRemoval(
                    sessionId = sessionId,
                    updatedAtEpochMs = updatedAtEpochMs ?: 0L,
                    removedAtEpochMs = now(),
                ),
            ),
        )
        return RecentsRemovalUndo(profileId = loadedProfileId.orEmpty(), sessionId = sessionId, replaced = replaced)
    }

    /**
     * Undo of a [remove]: the session is back, or holds its earlier removal. Ignored once another
     * Connection Profile is active, so it never writes into that profile.
     */
    fun undo(undo: RecentsRemovalUndo) {
        if (undo.profileId != profileId()) {
            log("recents undo skipped session=${undo.sessionId} reason=other-profile")
            return
        }
        ensureProfile()
        log("recents undo session=${undo.sessionId} replaced=${if (undo.replaced == null) 0 else 1}")
        val without = RecentsRemovals.forget(removals, undo.sessionId)
        write(if (undo.replaced == null) without else RecentsRemovals.add(without, undo.replaced))
    }

    /** The session is back in Recents (opened, Show in Recents) or gone (archived, deleted). */
    fun forget(
        sessionId: String,
        trigger: RecentsRestoreTrigger,
    ) {
        ensureProfile()
        if (removals.none { it.sessionId == sessionId }) return
        log("recents restore session=$sessionId trigger=${trigger.token}")
        write(RecentsRemovals.forget(removals, sessionId))
    }

    /** Applies the return rules to the rows Home lists now. */
    fun reconcile(rows: List<RecentsRowFacts>) {
        ensureProfile()
        val byId = rows.associateBy { it.id }
        val next = RecentsRemovals.reconcile(removals = removals, rows = byId, previous = previousFacts)
        previousFacts = byId
        next.returned.forEach { (sessionId, reason) -> log("recents return session=$sessionId reason=${reason.token}") }
        if (next.removals != removals) write(next.removals)
    }

    /**
     * Loads and reports the shown profile's removals now, when it changed. A server switch calls
     * this in the same step as its first paint, so removed sessions never show for a frame.
     */
    fun showProfile() = ensureProfile()

    /** Loads the active profile's removals when it changed since the last call. */
    private fun ensureProfile() {
        val id = profileId()
        if (id == loadedProfileId) return
        loadedProfileId = id
        previousFacts = emptyMap()
        removals = if (id.isEmpty()) emptyList() else store.load(id)
        log("recents load profile=${id.ifEmpty { "none" }} count=${removals.size}")
        onChange(removals.mapTo(HashSet()) { it.sessionId })
    }

    private fun write(next: List<RecentsRemoval>) {
        removals = next
        loadedProfileId?.takeIf { it.isNotEmpty() }?.let { store.save(it, next) }
        onChange(next.mapTo(HashSet()) { it.sessionId })
    }
}
