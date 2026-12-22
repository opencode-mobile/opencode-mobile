package dev.opencode.mobile.domain.sync

/** Scheduling constants of the sync coordinator. Same names and values on iOS. */
object SyncPolicy {
    /** A key with a painted frame waits this long for its covering lease before loading. 0 disables. */
    const val LEASE_HEAD_START_MS = 250L

    /** Concurrent loads overall. Non-interactive loads use at most 3, so Interactive always has a slot. */
    const val MAX_CONCURRENT_LOADS = 4
    const val MAX_NON_INTERACTIVE_LOADS = 3
    const val MAX_SECONDARY_AND_BACKGROUND_LOADS = 2
    const val MAX_BACKGROUND_LOADS = 1

    /**
     * The first member of an idle load group waits this long for siblings registering with it
     * (v2 statuses of every project at a cold start), so they share one start and one request.
     */
    const val GROUP_COLLECT_MS = 50L

    /** Secondary keys wait for the focused transcript's first frame at most this long. */
    const val SECONDARY_DEFER_MAX_MS = 1_000L

    /** Returning from Grace: a covering lease silent this long gets quiet confirm reads. */
    const val SILENCE_RESYNC_MS = 20_000L

    /** `sse.parse.failed` re-reads the delivering lease's keys at most once per this window. */
    const val PARSE_FAILURE_RESYNC_MIN_INTERVAL_MS = 30_000L
}

/** P0..P3 of the sync queue. FIFO within a priority, no barriers between them. */
enum class SyncPriority {
    /** Focused transcript tail, manual refresh, load more, post-send reload. */
    Interactive,

    /** Statuses and lists of visible projects; permissions and questions of the focused directory. */
    Visible,

    /** Other visible transcripts, todos, permissions and questions of other directories. */
    Secondary,

    /** Split-turn backfill, prefetch, location revalidation. Preemptible. */
    Background,
}

/**
 * How a key loads. [priority] null derives it from the key and the focus. Keys sharing a [group]
 * start together and take one slot (a connection-wide read every member shares).
 */
data class LoadSpec(
    val priority: SyncPriority? = null,
    val group: String? = null,
)
