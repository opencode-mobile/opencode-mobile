package dev.opencode.mobile.domain.live

import dev.opencode.mobile.domain.connection.ServerCapabilities
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.session.SessionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** A finished, unread session to mark read, with the run end it acknowledges on v2. */
data class SessionReadTarget(
    val sessionId: String,
    /** v2 `time.idle` of the unread run; null on v1, where the local Ready store owns read state. */
    val idleAtEpochMs: Long?,
)

/** What a Mark as read did. */
data class SessionReadResult(
    /** Sessions now read. */
    val markedIds: List<String>,
    /** Sessions the server did not accept; they stay unread. */
    val failedIds: List<String> = emptyList(),
    /**
     * What Undo puts back; null where read state cannot go back. v2 servers keep the newest
     * view only (`time.viewed` never moves back), so only v1's local read state has Undo.
     */
    val undo: SessionReadyMarks? = null,
)

/**
 * Mark as read on Home: clears the unread status of finished sessions without opening them,
 * through the same read paths as opening Session Chat. v2 servers own read state, so it posts
 * the view (`POST /api/session/{id}/view`) and applies it to the lists at once; v1 drops the local
 * Ready record of this device. A session outside the Recent window then leaves Recent; one inside
 * it stays, read.
 */
class SessionReadMarker(
    private val sessionRepository: SessionRepository,
    private val sessionLiveStore: SessionLiveStore,
    private val sessionReadyStore: SessionReadyStore,
    private val capabilities: () -> ServerCapabilities,
) {
    /**
     * Marks [targets] read. [isCurrent] says whether the profile the caller listed them for is
     * still the bound one; once it is not, the rest is skipped and nothing local changes, so a
     * request that returns after a switch cannot mark the next server's lists.
     */
    suspend fun markRead(
        targets: List<SessionReadTarget>,
        isCurrent: () -> Boolean = { true },
    ): SessionReadResult {
        if (targets.isEmpty()) return SessionReadResult(markedIds = emptyList())
        currentCoroutineContext().ensureActive()
        if (!isCurrent()) {
            log("markRead skipped count=${targets.size} reason=other-profile")
            return SessionReadResult(markedIds = emptyList())
        }
        if (!capabilities().supportsSessionViewed) {
            val marks = sessionReadyStore.markRead(targets.map { it.sessionId })
            return SessionReadResult(markedIds = marks.sessionIds, undo = marks)
        }
        val marked = mutableListOf<String>()
        val failed = mutableListOf<String>()
        for (target in targets) {
            currentCoroutineContext().ensureActive()
            val idle = target.idleAtEpochMs
            if (idle == null) {
                // Server unread needs a run end; a row without one has nothing to acknowledge.
                log("markRead skipped session=${target.sessionId} reason=no-idle")
                continue
            }
            try {
                sessionRepository.markSessionViewed(target.sessionId, idle)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                currentCoroutineContext().ensureActive()
                if (!isCurrent()) break
                log("markRead failed session=${target.sessionId} error=${error::class.simpleName}")
                failed += target.sessionId
                continue
            }
            currentCoroutineContext().ensureActive()
            if (!isCurrent()) {
                log("markRead stopped session=${target.sessionId} reason=other-profile")
                break
            }
            sessionLiveStore.applySessionViewed(target.sessionId, idle)
            marked += target.sessionId
        }
        return SessionReadResult(markedIds = marked, failedIds = failed)
    }

    /** Undo of a v1 Mark as read; returns how many sessions are unread again. */
    fun undo(marks: SessionReadyMarks): Int = sessionReadyStore.restoreRead(marks)

    private fun log(message: String) {
        DiagnosticLog.info(DiagnosticLogArea.Session, "sessionRead $message")
    }
}
