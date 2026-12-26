package dev.opencode.mobile.domain.sessioncache

import dev.opencode.mobile.domain.home.ResolvedHomePath
import dev.opencode.mobile.domain.home.WorktreeLayout
import dev.opencode.mobile.domain.message.Message
import dev.opencode.mobile.domain.session.Session
import dev.opencode.mobile.domain.session.SessionActivity
import dev.opencode.mobile.domain.session.SessionListScope

/**
 * Deep Session Cache module used by Live Store, MessageSync, Settings, Clear All
 * Data, and remove-project. Persistence details stay behind [SessionCacheStore].
 */
data class SessionActivityCacheEntry(
    val sessionId: String,
    val activity: SessionActivity,
    val observedAtMs: Long,
)

interface SessionCache {
    suspend fun seedSessions(worktree: String): List<Session>?

    /** Cached list for [worktree] under [connectionId] (a Connection Profile id), bound or not. */
    suspend fun seedSessions(
        worktree: String,
        connectionId: String,
    ): List<Session>? = null

    suspend fun rememberSessions(
        worktree: String,
        sessions: List<Session>,
    )

    suspend fun seedActivity(directory: String): List<SessionActivityCacheEntry>?

    /** Cached activity of [directory] under [connectionId] (a Connection Profile id), bound or not. */
    suspend fun seedActivity(
        directory: String,
        connectionId: String,
    ): List<SessionActivityCacheEntry>? = null

    suspend fun rememberActivity(
        directory: String,
        entries: List<SessionActivityCacheEntry>,
    )

    /**
     * Root of each busy sub-session [worktree] last showed, so a cached paint marks the root
     * running without looking its children up again. [connectionId] as for [seedProjectResolution].
     */
    suspend fun seedBusyRoots(
        worktree: String,
        connectionId: String? = null,
    ): Map<String, String>? = null

    /** Queued like [rememberProjectResolution]. */
    fun rememberBusyRoots(
        worktree: String,
        roots: Map<String, String>,
    ) = Unit

    /**
     * The server project [worktree] last resolved to, so a cold Home groups it as the live one
     * will. [connectionId] reads another profile's entry (a switch before its server is bound).
     */
    suspend fun seedProjectResolution(
        worktree: String,
        connectionId: String? = null,
    ): ResolvedHomePath? = null

    /**
     * Queues the write under the connection active now and returns; writes land in call order,
     * and a purge of the worktree or connection drops one still queued.
     */
    fun rememberProjectResolution(
        worktree: String,
        resolution: ResolvedHomePath,
    ) = Unit

    /**
     * The worktrees [worktree] last listed and their branches, so a cold Home labels rows as
     * the live load will. [connectionId] reads another profile's entry, as for resolutions.
     */
    suspend fun seedWorktreeLayout(
        worktree: String,
        connectionId: String? = null,
    ): WorktreeLayout? = null

    /** Queued like [rememberProjectResolution]: call order, dropped by a purge while queued. */
    fun rememberWorktreeLayout(
        worktree: String,
        layout: WorktreeLayout,
    ) = Unit

    /** v2: the list scope [worktree] last resolved to, so a cold start lists without `GET /api/location`. */
    suspend fun seedListScope(worktree: String): SessionListScope? = null

    /** Queued like [rememberProjectResolution]. */
    fun rememberListScope(
        worktree: String,
        scope: SessionListScope,
    ) = Unit

    /**
     * The session `updatedAt` [sessionId]'s cached transcript was fetched against, or null when
     * unknown. Unlike the newest message's time this matches on v1 (where `time.updated` trails
     * the last message) and for empty transcripts. Same record as iOS `TranscriptFreshness`.
     */
    suspend fun seedTranscriptFreshness(
        sessionId: String,
        worktree: String,
    ): Long? = null

    suspend fun rememberTranscriptFreshness(
        sessionId: String,
        worktree: String,
        updatedAtEpochMs: Long,
    ) = Unit

    fun openMessages(
        sessionId: String,
        worktree: String,
    ): SessionMessageCacheHandle

    suspend fun purgeWorktree(
        serverBaseUrl: String,
        worktree: String,
    )

    /** Everything cached for one removed Connection Profile, under its id and under its URL. */
    suspend fun purgeConnection(
        profileId: String,
        serverBaseUrl: String,
    ) = Unit

    suspend fun clearAll()

    suspend fun estimatedSizeBytes(): Long
}

interface SessionMessageCacheHandle {
    suspend fun seed(): List<Message>?

    fun note(messages: List<Message>)

    suspend fun flush()

    fun close()
}
