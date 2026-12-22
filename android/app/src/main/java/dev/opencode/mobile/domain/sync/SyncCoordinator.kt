package dev.opencode.mobile.domain.sync

import dev.opencode.mobile.domain.event.SyncWindowKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

/** The profile generation and connection a load started on; see [SyncCoordinator.isCurrent]. */
data class SyncLoadStamp(
    val generation: Long,
    val connection: Any?,
)

interface SyncRegistration {
    fun close()
}

/** A load the coordinator itself stopped (unregister, profile switch, preemption): not a failure. */
class SyncCancelledException(
    message: String = "sync load cancelled",
) : CancellationException(message)

interface SyncCoordinator {
    fun register(
        key: ProjectionKey,
        loader: suspend () -> Unit,
    ): SyncRegistration = register(key, LoadSpec(), loader)

    fun register(
        key: ProjectionKey,
        spec: LoadSpec,
        loader: suspend () -> Unit,
    ): SyncRegistration

    fun unregister(registration: SyncRegistration)

    fun observe(key: ProjectionKey): Flow<ProjectionState>

    /** Starts or joins a load of [key] unless it is Fresh. Never waits for SSE. */
    suspend fun ensureFresh(key: ProjectionKey)

    /**
     * Manual refresh: re-reads [key] now at Interactive priority with no head start, even while
     * SSE is down, and returns that read's failure. Retries continue in the background.
     */
    suspend fun refresh(key: ProjectionKey): Result<Unit> {
        invalidate(key)
        ensureFresh(key)
        return Result.success(Unit)
    }

    fun invalidate(key: ProjectionKey?)

    /** A scheduling pass: loads every visible key that is not Fresh. */
    fun bootstrap(reason: SyncBootstrapReason)

    fun markFocused(sessionKey: ProjectionKey.Transcript?)

    /** A frame of [key] is on screen (cache seed or earlier load). */
    fun markPainted(key: ProjectionKey) = Unit

    fun visible(
        key: ProjectionKey,
        visible: Boolean,
    )

    /**
     * Runs [block] in a Background slot (split-turn backfill, prefetch). Returns false when it was
     * preempted by Interactive work before finishing; the caller's own cancellation propagates.
     */
    suspend fun runBackground(block: suspend () -> Unit): Boolean {
        block()
        return true
    }

    /**
     * Opens a timing window of [kind] when none is open; it waits for [waitingFor] and every
     * visible key to be Fresh (at most `ResumeTiming.MAX_WINDOW_MS`).
     */
    fun openTimingWindow(
        kind: SyncWindowKind,
        waitingFor: ProjectionKey,
    ) = Unit

    /** True while Interactive or Visible work waits or runs (prefetch holds back). */
    fun hasForegroundWork(): Boolean = false

    fun beginProfileSwitch(generation: Long) = Unit

    val profileGeneration: Long
        get() = 0

    fun loadStamp(): SyncLoadStamp = SyncLoadStamp(profileGeneration, null)

    /** False once the profile changed or another connection was bound since [stamp] was taken. */
    fun isCurrent(stamp: SyncLoadStamp): Boolean = loadStamp() == stamp
}
