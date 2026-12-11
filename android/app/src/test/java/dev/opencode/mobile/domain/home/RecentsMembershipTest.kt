package dev.opencode.mobile.domain.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class RecentsMembershipTest {
    private val now = 1_785_967_200_000L
    private val hour = TimeUnit.HOURS.toMillis(1)

    private fun row(
        id: String,
        hoursAgo: Long,
        running: Boolean = false,
        unseen: Boolean = false,
        needsInput: Boolean = false,
    ) = RecentsRowFacts(
        id = id,
        updatedAtEpochMs = now - hoursAgo * hour,
        isRunning = running,
        isUnseenFinish = unseen,
        needsInput = needsInput,
    )

    private fun select(
        rows: List<RecentsRowFacts>,
        windowHours: Int = 24,
        removed: Set<String> = emptySet(),
    ): List<String> =
        RecentsMembership
            .select(
                rows = rows,
                facts = { it },
                windowHours = windowHours,
                nowEpochMs = now,
                removedIds = removed,
            ).map { it.id }

    @Test
    fun window_keepsUpdatesInsideTheWindowAndLeavesOlderOnes() {
        val rows = (1..8).map { row("in-$it", hoursAgo = it.toLong()) } + row("old", hoursAgo = 30)

        assertEquals((1..8).map { "in-$it" }, select(rows, windowHours = 24))
    }

    @Test
    fun window_edgeIsInclusive() {
        val rows = (0 until 5).map { row("r-$it", hoursAgo = 1) } + row("edge", hoursAgo = 4) + row("past", hoursAgo = 5)

        assertEquals(listOf("r-0", "r-1", "r-2", "r-3", "r-4", "edge"), select(rows, windowHours = 4))
    }

    @Test
    fun attention_keepsOldRunningUnseenAndNeedsInputSessions() {
        val rows =
            (1..5).map { row("new-$it", hoursAgo = it.toLong()) } +
                listOf(
                    row("old-running", hoursAgo = 100, running = true),
                    row("old-unseen", hoursAgo = 200, unseen = true),
                    row("old-input", hoursAgo = 300, needsInput = true),
                    row("old-idle", hoursAgo = 400),
                )

        val selected = select(rows)

        assertEquals((1..5).map { "new-$it" } + listOf("old-running", "old-unseen", "old-input"), selected)
    }

    @Test
    fun neverPadsWithOlderSessions() {
        val rows = listOf(row("recent", hoursAgo = 1), row("a", hoursAgo = 50), row("b", hoursAgo = 60))

        assertEquals(listOf("recent"), select(rows))
    }

    @Test
    fun empty_whenNothingIsRecent() {
        val rows = listOf(row("a", hoursAgo = 50), row("b", hoursAgo = 60))

        assertTrue(select(rows).isEmpty())
    }

    @Test
    fun removed_leavesRecent() {
        val rows = (1..7).map { row("s-$it", hoursAgo = it.toLong() * 10) }

        // s-1, s-2 qualify (10 h, 20 h); s-1 is removed.
        assertEquals(listOf("s-2"), select(rows, removed = setOf("s-1")))
    }

    @Test
    fun removed_leavesRecentEvenWhileItNeedsInputOrRuns() {
        val rows = listOf(row("waiting", hoursAgo = 1, needsInput = true), row("busy", hoursAgo = 1, running = true))

        assertTrue(select(rows, removed = setOf("waiting", "busy")).isEmpty())
    }

    @Test
    fun empty_whenEverySessionIsRemoved() {
        val rows = listOf(row("a", hoursAgo = 1), row("b", hoursAgo = 2))

        assertTrue(select(rows, removed = setOf("a", "b")).isEmpty())
    }

    @Test
    fun unknownUpdateTime_neverCountsAsRecent() {
        val rows = listOf(RecentsRowFacts(id = "undated", updatedAtEpochMs = null), row("dated", hoursAgo = 1))

        assertEquals(listOf("dated"), select(rows))
    }

    private fun earlier(
        rows: List<RecentsRowFacts>,
        windowHours: Int = 24,
        limit: Int = RecentsMembership.EARLIER_LIMIT,
    ): List<String> =
        RecentsMembership
            .earlier(rows = rows, facts = { it }, windowHours = windowHours, nowEpochMs = now, limit = limit)
            .map { it.id }

    @Test
    fun earlier_listsAtMostTheLimitNewestFirst() {
        val rows = listOf(row("d", 90), row("a", 30), row("c", 70), row("b", 50), row("e", 100))

        assertEquals(listOf("a", "b", "c"), earlier(rows))
        assertEquals(listOf("a"), earlier(rows, limit = 1))
    }

    @Test
    fun earlier_leavesOutRowsInsideTheWindow() {
        val rows = listOf(row("in", 2), row("edge", 24), row("out", 25))

        assertEquals(listOf("out"), earlier(rows, windowHours = 24))
    }

    @Test
    fun earlier_leavesOutAttentionRows() {
        val rows =
            listOf(
                row("running", 40, running = true),
                row("unseen", 41, unseen = true),
                row("input", 42, needsInput = true),
                row("quiet", 50),
            )

        assertEquals(listOf("quiet"), earlier(rows))
    }

    @Test
    fun earlier_leavesOutRowsWithNoUpdateTime() {
        val rows = listOf(RecentsRowFacts(id = "undated", updatedAtEpochMs = null), row("old", 30))

        assertEquals(listOf("old"), earlier(rows))
    }

    @Test
    fun activeReason_isRunningOrNeedsInput_needsInputWins() {
        assertEquals(null, row("idle", 1).activeReason)
        assertEquals(null, row("unseen", 1, unseen = true).activeReason)
        assertEquals(RecentsActiveReason.Running, row("run", 1, running = true).activeReason)
        assertEquals(RecentsActiveReason.NeedsInput, row("ask", 1, needsInput = true).activeReason)
        assertEquals(RecentsActiveReason.NeedsInput, row("both", 1, running = true, needsInput = true).activeReason)
    }

    @Test
    fun earlier_isEmptyWhenEverythingIsRecent() {
        assertTrue(earlier(listOf(row("a", 1), row("b", 2))).isEmpty())
    }

    private fun cleared(
        rows: List<RecentsRowFacts>,
        removed: Set<String>,
    ): Int =
        RecentsMembership.clearedCount(
            rows = rows,
            facts = { it },
            windowHours = 24,
            nowEpochMs = now,
            removedIds = removed,
        )

    @Test
    fun clearedCount_countsSessionsRemovedInsideTheWindow() {
        val rows = listOf(row("a", 1), row("b", 5), row("old", 40))

        assertEquals(2, cleared(rows, removed = setOf("a", "b")))
    }

    @Test
    fun clearedCount_ignoresRemovalsOutsideTheWindow() {
        val rows = listOf(row("old", 40), row("older", 90))

        assertEquals(0, cleared(rows, removed = setOf("old", "older")))
    }

    @Test
    fun clearedCount_isZeroForAQuietScopeWithNoRemovals() {
        assertEquals(0, cleared(listOf(row("old", 40)), removed = emptySet()))
    }
}
