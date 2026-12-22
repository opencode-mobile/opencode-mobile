package dev.opencode.mobile.domain.live

import dev.opencode.mobile.domain.session.Session

data class SessionListSnapshot(
    val sessions: List<Session>,
    val isFromCache: Boolean = false,
    /**
     * True when the latest server load for this directory failed. [sessions] then holds
     * whatever was known before (cache or an earlier load) and [isFromCache] is true.
     * The next successful load publishes with this cleared.
     */
    val loadFailed: Boolean = false,
    /** The server filled Home's window, so [SessionLiveStore.loadMore] may list older sessions. */
    val hasMore: Boolean = false,
    /** v2: the project the list covers (every worktree of it); null for a directory list. */
    val projectId: String? = null,
)

/** Home lists sessions a window at a time (#981): one page first, one more per load-more. */
object HomeSessionPaging {
    const val PAGE_SIZE = 50

    /**
     * Recents style (#1217): whether a directory's window should grow by one page so Recent does
     * not miss sessions updated within the Recent window. True while the server has more and even
     * the oldest loaded session is inside the window ([cutoffEpochMs] or later). Stops after a
     * failed load, at [HomeSessionWindows.MAX_SEEDED_PAGES] pages, and when the last fill did not
     * grow the list ([previousFillCount]: sessions loaded when the last fill started).
     */
    fun recentsWindowNeedsMore(
        hasMore: Boolean,
        loadFailed: Boolean,
        oldestUpdatedAtEpochMs: Long?,
        loadedCount: Int,
        previousFillCount: Int?,
        cutoffEpochMs: Long,
    ): Boolean {
        if (!hasMore || loadFailed) return false
        if (oldestUpdatedAtEpochMs == null || oldestUpdatedAtEpochMs < cutoffEpochMs) return false
        if (loadedCount >= PAGE_SIZE * HomeSessionWindows.MAX_SEEDED_PAGES) return false
        if (previousFillCount != null && loadedCount <= previousFillCount) return false
        return true
    }

    /** [recentsWindowNeedsMore] for a live [snapshot]; a cache paint never asks for more. */
    fun recentsWindowNeedsMore(
        snapshot: SessionListSnapshot,
        previousFillCount: Int?,
        cutoffEpochMs: Long,
    ): Boolean =
        !snapshot.isFromCache &&
            recentsWindowNeedsMore(
                hasMore = snapshot.hasMore,
                loadFailed = snapshot.loadFailed,
                oldestUpdatedAtEpochMs = snapshot.sessions.mapNotNull { it.updatedAtEpochMs }.minOrNull(),
                loadedCount = snapshot.sessions.size,
                previousFillCount = previousFillCount,
                cutoffEpochMs = cutoffEpochMs,
            )
}
