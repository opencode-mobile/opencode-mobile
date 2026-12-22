package dev.opencode.mobile.domain.live

import dev.opencode.mobile.domain.event.OpencodeEvent
import dev.opencode.mobile.domain.event.SessionListChange
import dev.opencode.mobile.domain.session.Session
import kotlinx.serialization.json.JsonObject

/** How one directory's session list reacts to a session event. Pure; the store applies the result. */
internal object SessionListEvents {
    /**
     * Whether an event concerns the list of [directory] (same rule as iOS
     * `SessionListEventFilter.isRelevant`). The session is in the list: always. Otherwise only an
     * event that can add a row (created, updated, unarchived; [canAddRow]) concerns the list,
     * when it names [directory], names the list's project (v2 lists a whole project), or names
     * neither (the safe default). A delete, archive, rename, run end or status change only
     * concerns lists that already hold the session: the list that owns it has it.
     */
    fun concerns(
        event: OpencodeEvent,
        change: SessionListChange,
        directory: String,
        snapshot: SessionListSnapshot?,
        canAddRow: Boolean = true,
    ): Boolean {
        val sessions = snapshot?.sessions.orEmpty()
        val sessionId =
            when (change) {
                is SessionListChange.Upsert -> change.sessionId
                is SessionListChange.PatchTitle -> change.sessionId
                is SessionListChange.Remove -> change.sessionId
                SessionListChange.Refetch -> event.sessionId
            }
        if (sessionId != null && sessions.any { it.id == sessionId }) return true
        if (!canAddRow) return false
        if (change is SessionListChange.Remove || change is SessionListChange.PatchTitle) return false
        val eventDirectory = event.directory
        val eventProject = event.projectId
        if (eventDirectory != null && sameDirectory(eventDirectory, directory)) return true
        if (eventProject != null &&
            (snapshot?.projectId == eventProject || sessions.any { it.projectId == eventProject })
        ) {
            return true
        }
        return eventDirectory == null && eventProject == null
    }

    sealed interface Patch {
        data class Applied(
            val sessions: List<Session>,
            val hasMore: Boolean,
            /** The row now in the list, for the in-flight merge; null when one was removed. */
            val upserted: Session?,
            val removedId: String?,
        ) : Patch

        /** Nothing in this list changes. */
        data object Ignored : Patch

        /** The event cannot be applied here: read the list. */
        data object Refetch : Patch
    }

    /**
     * Applies [change] to [sessions] in place. An upsert keeps an unarchived root session,
     * re-sorts by update time, and trims to [windowSize]; an archived one leaves. A removal or
     * rename of a session not in the list is ignored. A payload that does not decode reads.
     */
    fun apply(
        change: SessionListChange,
        sessions: List<Session>,
        hasMore: Boolean,
        windowSize: Int,
        decode: (JsonObject) -> Session?,
    ): Patch =
        when (change) {
            SessionListChange.Refetch -> Patch.Refetch
            is SessionListChange.Remove ->
                if (sessions.none { it.id == change.sessionId }) {
                    Patch.Ignored
                } else {
                    Patch.Applied(sessions.filterNot { it.id == change.sessionId }, hasMore, upserted = null, removedId = change.sessionId)
                }
            is SessionListChange.PatchTitle -> {
                val current = sessions.firstOrNull { it.id == change.sessionId }
                if (current == null || current.title == change.title) {
                    Patch.Ignored
                } else {
                    val patched = current.copy(title = change.title)
                    Patch.Applied(sessions.map { if (it.id == patched.id) patched else it }, hasMore, upserted = patched, removedId = null)
                }
            }
            is SessionListChange.Upsert -> upsert(change, sessions, hasMore, windowSize, decode)
        }

    private fun upsert(
        change: SessionListChange.Upsert,
        sessions: List<Session>,
        hasMore: Boolean,
        windowSize: Int,
        decode: (JsonObject) -> Session?,
    ): Patch {
        val session = decode(change.info)?.takeIf { it.id == change.sessionId } ?: return Patch.Refetch
        val present = sessions.any { it.id == session.id }
        if (session.parentId != null) return Patch.Ignored
        if (session.isArchived) {
            if (!present) return Patch.Ignored
            return Patch.Applied(sessions.filterNot { it.id == session.id }, hasMore, upserted = null, removedId = session.id)
        }
        val merged = sortedNewestFirst(sessions.filterNot { it.id == session.id } + session)
        val trimmed = merged.take(windowSize.coerceAtLeast(1))
        if (session !in trimmed) return Patch.Ignored
        return Patch.Applied(trimmed, hasMore || merged.size > trimmed.size, upserted = session, removedId = null)
    }

    private fun sortedNewestFirst(sessions: List<Session>): List<Session> =
        sessions.sortedWith(compareByDescending<Session, Long?>(nullsFirst()) { it.updatedAtEpochMs ?: it.createdAtEpochMs })

    private fun sameDirectory(
        a: String,
        b: String,
    ): Boolean = a.trim().trimEnd('/') == b.trim().trimEnd('/')
}

/**
 * Rows patched from events while a list read was in flight. A read's rows yield to a patched row
 * with a newer update time, and ids removed since the read started stay removed.
 */
internal class SessionListPatchLedger {
    private val lock = Any()
    private val patched = HashMap<String, Session>()
    private val removed = HashSet<String>()
    private val titles = HashMap<String, String>()

    fun beginRead() {
        synchronized(lock) {
            patched.clear()
            removed.clear()
            titles.clear()
        }
    }

    /** A rename during the read of a list that had no row to patch yet: applied on commit. */
    fun noteTitle(
        sessionId: String,
        title: String,
    ) {
        synchronized(lock) { titles[sessionId] = title }
    }

    fun notePatched(session: Session) {
        synchronized(lock) {
            patched[session.id] = session
            removed.remove(session.id)
        }
    }

    fun noteRemoved(sessionId: String) {
        synchronized(lock) {
            removed += sessionId
            patched.remove(sessionId)
            titles.remove(sessionId)
        }
    }

    /** [rest] with the newer of each patched row, renames applied, and without removed ids. */
    fun merge(rest: List<Session>): List<Session> =
        synchronized(lock) {
            rest
                .filterNot { it.id in removed }
                .map { row ->
                    val live = patched[row.id]
                    val newer =
                        if (live != null && (live.updatedAtEpochMs ?: Long.MIN_VALUE) > (row.updatedAtEpochMs ?: Long.MIN_VALUE)) {
                            live
                        } else {
                            row
                        }
                    titles[row.id]?.let { title -> newer.copy(title = title) } ?: newer
                }
        }
}
