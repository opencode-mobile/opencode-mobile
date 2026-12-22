package dev.opencode.mobile.network

import java.util.concurrent.atomic.AtomicLong

/**
 * When the last REST response and the last SSE frame arrived, process-wide. A slow SSE connect
 * only rebuilds the REST pool when neither arrived recently: otherwise the pool is demonstrably
 * healthy and rebuilding it would cancel unrelated reads in flight.
 */
class NetworkActivity(
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    private val lastRestResponseMs = AtomicLong(NEVER)
    private val lastSseFrameMs = AtomicLong(NEVER)

    fun markRestResponse() = lastRestResponseMs.set(nowMs())

    fun markSseFrame() = lastSseFrameMs.set(nowMs())

    /** True when no REST response and no SSE frame arrived within [quietWindowMs]. */
    fun shouldRebuildRestPool(quietWindowMs: Long = REBUILD_QUIET_WINDOW_MS): Boolean {
        val now = nowMs()
        val recentRest = lastRestResponseMs.get().let { it != NEVER && now - it < quietWindowMs }
        val recentSse = lastSseFrameMs.get().let { it != NEVER && now - it < quietWindowMs }
        return !recentRest && !recentSse
    }

    companion object {
        const val REBUILD_QUIET_WINDOW_MS = 5_000L
        private const val NEVER = Long.MIN_VALUE

        /** The process's activity clock, marked by the REST clients and the SSE reader. */
        val shared = NetworkActivity()
    }
}
