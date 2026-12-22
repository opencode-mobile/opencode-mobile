package dev.opencode.mobile.domain.live

import kotlinx.coroutines.channels.Channel

/**
 * Event-driven list refetch without starvation (design 5.4). The first request after a quiet
 * period waits [settleMs], then reads. Requests during a read mark it dirty; the next read starts
 * no sooner than [minIntervalMs] after the previous one started. A read in flight is never
 * cancelled, so any request is reflected within about `settle + min interval` plus one read.
 */
internal class ListRefreshThrottle(
    private val nowMs: () -> Long,
    private val wait: suspend (Long) -> Unit,
    private val settleMs: Long = LiveStoreRefreshPolicy.LIST_REFRESH_SETTLE_MS,
    private val minIntervalMs: Long = LiveStoreRefreshPolicy.LIST_REFRESH_MIN_INTERVAL_MS,
    /** One read; [eventWaitMs] is how long the oldest request it answers waited. */
    private val read: suspend (eventWaitMs: Long) -> Unit,
) {
    private val requests = Channel<Unit>(Channel.CONFLATED)
    private val lock = Any()
    private var oldestRequestMs: Long? = null

    fun request() {
        // One step with the drain in [run]: a request is either answered by the read starting
        // now (its time counted) or left for the next read (its signal and time both kept).
        synchronized(lock) {
            if (oldestRequestMs == null) oldestRequestMs = nowMs()
            requests.trySend(Unit)
        }
    }

    /** Runs reads until cancelled. */
    suspend fun run() {
        var lastStartMs: Long? = null
        for (signal in requests) {
            val sinceLast = lastStartMs?.let { nowMs() - it }
            val untilInterval = if (sinceLast == null) 0L else (minIntervalMs - sinceLast).coerceAtLeast(0L)
            wait(maxOf(settleMs, untilInterval))
            // Requests that arrived while settling are answered by this read.
            val requestedAt =
                synchronized(lock) {
                    requests.tryReceive()
                    oldestRequestMs.also { oldestRequestMs = null }
                }
            val start = nowMs()
            lastStartMs = start
            read(requestedAt?.let { start - it } ?: 0L)
        }
    }
}
