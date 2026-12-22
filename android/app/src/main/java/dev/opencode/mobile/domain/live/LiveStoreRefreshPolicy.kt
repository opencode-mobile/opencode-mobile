package dev.opencode.mobile.domain.live

internal object LiveStoreRefreshPolicy {
    /** A list's first event after quiet waits this long before its read (same on iOS). */
    const val LIST_REFRESH_SETTLE_MS = 150L

    /** Event-driven list reads start at least this far apart (same on iOS). */
    const val LIST_REFRESH_MIN_INTERVAL_MS = 1_000L
    const val STATUS_RUNNING_RECONCILE_MS = 30_000L
    const val STATUS_IDLE_CONFIRM_MS = 3_000L
    const val SUBSCRIBER_STOP_TIMEOUT_MS = 5_000L
    const val INVALIDATION_ACK_TIMEOUT_MS = 15_000L
}
