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
        minRows: Int = RecentsMembership.MIN_ROWS,
    ): List<String> =
        RecentsMembership
            .select(
                rows = rows,
                facts = { it },
                windowHours = windowHours,
                nowEpochMs = now,
                removedIds = removed,
                minRows = minRows,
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
    fun minFive_fillsWithMostRecentlyUpdatedWhenFewerQualify() {
        val rows =
            listOf(
                row("recent", hoursAgo = 1),
                row("a", hoursAgo = 50),
                row("b", hoursAgo = 60),
                row("c", hoursAgo = 70),
                row("d", hoursAgo = 80),
                row("e", hoursAgo = 90),
            )

        assertEquals(listOf("recent", "a", "b", "c", "d"), select(rows))
    }

    @Test
    fun minFive_showsEveryRowWhenTheScopeHasFewer() {
        val rows = listOf(row("a", hoursAgo = 50), row("b", hoursAgo = 60))

        assertEquals(listOf("a", "b"), select(rows))
    }

    @Test
    fun minFive_keepsNewestFirstAcrossQualifiedAndFillRows() {
        // An old attention row qualifies; fill rows are newer than it.
        val rows =
            listOf(
                row("old-running", hoursAgo = 500, running = true),
                row("fill-1", hoursAgo = 30),
                row("fill-2", hoursAgo = 40),
            )

        assertEquals(listOf("fill-1", "fill-2", "old-running"), select(rows))
    }

    @Test
    fun removed_leavesRecentAndNeverFills() {
        val rows = (1..7).map { row("s-$it", hoursAgo = it.toLong() * 10) }

        // s-1, s-2 qualify (10 h, 20 h); s-1 is removed, so the fill takes s-3…s-6, never s-1.
        assertEquals(listOf("s-2", "s-3", "s-4", "s-5", "s-6"), select(rows, removed = setOf("s-1")))
    }

    @Test
    fun empty_whenEverySessionIsRemoved() {
        val rows = listOf(row("a", hoursAgo = 1), row("b", hoursAgo = 2))

        assertTrue(select(rows, removed = setOf("a", "b")).isEmpty())
    }

    @Test
    fun unknownUpdateTime_neverCountsAsRecentButCanFill() {
        val rows = listOf(RecentsRowFacts(id = "undated", updatedAtEpochMs = null), row("dated", hoursAgo = 1))

        assertEquals(listOf("dated"), select(rows, minRows = 1))
        assertEquals(listOf("dated", "undated"), select(rows, minRows = 2))
    }
}
