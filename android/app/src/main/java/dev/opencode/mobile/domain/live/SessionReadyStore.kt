package dev.opencode.mobile.domain.live

import kotlinx.coroutines.flow.Flow

interface SessionReadyStore {
    fun observeReadyIds(directory: String): Flow<Set<String>>

    fun notifyPromptSent(
        sessionId: String,
        directory: String,
    )

    fun setFocusedSession(
        sessionId: String?,
        directory: String? = null,
    )

    /**
     * Clears focus only while [sessionId] still owns it. A leaving Session Chat calls this
     * after the next screen may already have focused another session (child, parent, fork).
     */
    fun releaseFocusedSession(sessionId: String)

    /**
     * Mark as read on Home (v1 local read state): drops the Ready records of [sessionIds], as
     * opening Session Chat does. Returns what it dropped, so Undo can put it back.
     */
    fun markRead(sessionIds: Collection<String>): SessionReadyMarks = SessionReadyMarks(profileId = "", records = emptyList())

    /**
     * Undo of [markRead]: puts the dropped Ready records back when the same profile is bound and
     * the session has not been opened (even if closed again), marked again, watched, or expired
     * since. Returns how many came back.
     */
    fun restoreRead(marks: SessionReadyMarks): Int = 0

    fun bindProfile(profileId: String?)

    /** Drops [profileId]'s stored Ready and watch records; a removed profile leaves nothing behind. */
    fun forgetProfile(profileId: String) = Unit

    fun clearCache()
}

/** Ready records a Mark as read dropped, kept for its Undo. */
data class SessionReadyMarks(
    val profileId: String,
    val records: List<Record>,
    /** Which mark this is; Undo only restores sessions this mark is still the latest for. */
    val generation: Long = 0L,
) {
    data class Record(
        val sessionId: String,
        val directory: String,
        val readyAtEpochMs: Long,
    )

    val sessionIds: List<String> get() = records.map { it.sessionId }
}

object EmptySessionReadyStore : SessionReadyStore {
    override fun observeReadyIds(directory: String): Flow<Set<String>> = kotlinx.coroutines.flow.flowOf(emptySet())

    override fun notifyPromptSent(
        sessionId: String,
        directory: String,
    ) = Unit

    override fun setFocusedSession(
        sessionId: String?,
        directory: String?,
    ) = Unit

    override fun releaseFocusedSession(sessionId: String) = Unit

    override fun bindProfile(profileId: String?) = Unit

    override fun clearCache() = Unit
}
