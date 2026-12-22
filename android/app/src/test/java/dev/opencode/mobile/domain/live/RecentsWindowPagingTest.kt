package dev.opencode.mobile.domain.live

import dev.opencode.mobile.domain.session.Session
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Recents in-window fill (#1217): when Recent lists one more page without a footer. */
class RecentsWindowPagingTest {
    private val cutoff = 1_000_000L
    private val page = HomeSessionPaging.PAGE_SIZE

    private fun needsMore(
        hasMore: Boolean = true,
        loadFailed: Boolean = false,
        oldest: Long? = cutoff + 1,
        loaded: Int = page,
        previousFill: Int? = null,
    ) = HomeSessionPaging.recentsWindowNeedsMore(
        hasMore = hasMore,
        loadFailed = loadFailed,
        oldestUpdatedAtEpochMs = oldest,
        loadedCount = loaded,
        previousFillCount = previousFill,
        cutoffEpochMs = cutoff,
    )

    @Test
    fun loadsMore_whileTheOldestLoadedSessionIsStillInTheWindow() {
        assertTrue(needsMore())
        // At the cutoff counts as inside.
        assertTrue(needsMore(oldest = cutoff))
    }

    @Test
    fun stops_onceTheOldestLoadedSessionIsOutsideTheWindow() {
        assertFalse(needsMore(oldest = cutoff - 1))
        assertFalse(needsMore(oldest = null))
    }

    @Test
    fun stops_whenTheServerHasNoMoreOrTheLoadFailed() {
        assertFalse(needsMore(hasMore = false))
        assertFalse(needsMore(loadFailed = true))
    }

    @Test
    fun stops_atTheMaxPages() {
        val max = page * HomeSessionWindows.MAX_SEEDED_PAGES
        assertTrue(needsMore(loaded = max - 1))
        assertFalse(needsMore(loaded = max))
    }

    @Test
    fun stops_whenTheLastFillDidNotGrowTheList() {
        assertFalse(needsMore(loaded = page, previousFill = page))
        assertTrue(needsMore(loaded = 2 * page, previousFill = page))
    }

    @Test
    fun snapshot_cachePaintNeverAsks_liveListUsesItsOldestSession() {
        val sessions =
            List(page) { index -> Session(id = "ses-$index", title = "S$index", updatedAtEpochMs = cutoff + index) }
        val live = SessionListSnapshot(sessions = sessions, hasMore = true)

        assertTrue(HomeSessionPaging.recentsWindowNeedsMore(live, previousFillCount = null, cutoffEpochMs = cutoff))
        assertFalse(HomeSessionPaging.recentsWindowNeedsMore(live.copy(isFromCache = true), null, cutoff))
        assertFalse(HomeSessionPaging.recentsWindowNeedsMore(live, null, cutoffEpochMs = cutoff + 1))
    }
}
