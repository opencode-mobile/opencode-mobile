package dev.opencode.mobile.domain.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class RecentsRemovalsTest {
    private val now = 1_785_967_200_000L
    private val hour = TimeUnit.HOURS.toMillis(1)
    private val updatedAt = now - 2 * hour
    private val removal = RecentsRemoval(sessionId = "ses-1", updatedAtEpochMs = updatedAt, removedAtEpochMs = now - hour)

    private fun row(
        updated: Long = updatedAt,
        running: Boolean = false,
        unseen: Boolean = false,
        finishedAt: Long? = null,
        needsInput: Boolean = false,
    ) = RecentsRowFacts(
        id = "ses-1",
        updatedAtEpochMs = updated,
        isRunning = running,
        isUnseenFinish = unseen,
        finishedAtEpochMs = finishedAt,
        needsInput = needsInput,
    )

    private fun reconcile(
        removals: List<RecentsRemoval>,
        rows: List<RecentsRowFacts>,
        previous: List<RecentsRowFacts> = emptyList(),
        maxEntries: Int = RecentsRemovals.MAX_ENTRIES,
    ) = RecentsRemovals
        .reconcile(
            removals = removals,
            rows = rows.associateBy { it.id },
            previous = previous.associateBy { it.id },
            maxEntries = maxEntries,
        ).removals

    @Test
    fun holds_whileNothingChanged() {
        assertEquals(listOf(removal), reconcile(listOf(removal), listOf(row()), previous = listOf(row())))
    }

    @Test
    fun returns_whenTimeUpdatedMovesPastTheStoredValue() {
        assertTrue(reconcile(listOf(removal), listOf(row(updated = updatedAt + 1))).isEmpty())
    }

    @Test
    fun returns_whenItBecomesRunning() {
        assertTrue(reconcile(listOf(removal), listOf(row(running = true)), previous = listOf(row())).isEmpty())
    }

    @Test
    fun returns_whenItStartsToNeedInput() {
        assertTrue(reconcile(listOf(removal), listOf(row(needsInput = true)), previous = listOf(row())).isEmpty())
        // Even while it runs.
        assertTrue(
            reconcile(listOf(removal), listOf(row(running = true, needsInput = true)), previous = listOf(row(running = true))).isEmpty(),
        )
    }

    @Test
    fun returns_whenFirstSeenRunningOrWaitingAfterLaunch() {
        // Only an idle session can be removed: running or waiting on the first look is new.
        assertTrue(reconcile(listOf(removal), listOf(row(running = true))).isEmpty())
        assertTrue(reconcile(listOf(removal), listOf(row(needsInput = true))).isEmpty())
    }

    @Test
    fun returns_whenItFinishesUnseenAfterTheRemoval_v2FinishTime() {
        assertTrue(reconcile(listOf(removal), listOf(row(unseen = true, finishedAt = now - 1))).isEmpty())
    }

    @Test
    fun holds_whenItWasAlreadyUnseenAtRemoval_v2FinishTime() {
        val unseenBefore = row(unseen = true, finishedAt = removal.removedAtEpochMs - 1)
        assertEquals(listOf(removal), reconcile(listOf(removal), listOf(unseenBefore), previous = listOf(unseenBefore)))
    }

    @Test
    fun returns_whenItFinishesUnseen_v1SeenHappening() {
        assertTrue(reconcile(listOf(removal), listOf(row(unseen = true)), previous = listOf(row(running = true))).isEmpty())
    }

    @Test
    fun holds_whenV1ReadyWasAlreadyThereOrNotSeenHappening() {
        assertEquals(listOf(removal), reconcile(listOf(removal), listOf(row(unseen = true)), previous = listOf(row(unseen = true))))
        // First look after launch: no previous state, so no finish was seen.
        assertEquals(listOf(removal), reconcile(listOf(removal), listOf(row(unseen = true))))
    }

    // A run seen ending brings the session back; this also covers a removal saved while the
    // session ran, before active sessions could no longer be removed.
    @Test
    fun returns_whenARunEnds() {
        val running = row(running = true)
        val finished = row(updated = updatedAt + 1, unseen = true, finishedAt = now)

        assertTrue(reconcile(listOf(removal), listOf(finished), previous = listOf(running)).isEmpty())
    }

    @Test
    fun returns_whenARunEnds_alreadySeenElsewhere_noUpdateSinceRemoval() {
        val running = row(running = true)
        // Finished, the finish already seen on another device, `time.updated` unchanged.
        val finishedSeen = row(updated = updatedAt, unseen = false)

        assertTrue(RecentsRemovals.returns(removal, finishedSeen, previous = running))
        assertTrue(reconcile(listOf(removal), listOf(finishedSeen), previous = listOf(running)).isEmpty())
    }

    // #1275: Home's rows are cached, paged, or another server's during a switch, and Done
    // loads after the paint. None of that may drop a removal.
    @Test
    fun keeps_anOldRemovalWhenTheSessionIsNotListed() {
        val old = RecentsRemoval("ses-1", updatedAtEpochMs = now - 30 * hour, removedAtEpochMs = now - 25 * hour)

        assertEquals(listOf(old), reconcile(listOf(old), emptyList()))
        assertEquals(listOf(old), reconcile(listOf(old), listOf(row().copy(id = "ses-other"))))
    }

    @Test
    fun keeps_anOldRemovalWhileTheSessionLooksIdle() {
        val old = RecentsRemoval("ses-1", updatedAtEpochMs = now - 30 * hour, removedAtEpochMs = now - 25 * hour)
        // Done before the removal, painted from cache before the Done state loaded.
        val beforeDone = row(updated = now - 30 * hour)
        val done = row(updated = now - 30 * hour, unseen = true, finishedAt = old.removedAtEpochMs - 1)

        assertEquals(listOf(old), reconcile(listOf(old), listOf(beforeDone)))
        assertEquals(listOf(old), reconcile(listOf(old), listOf(done), previous = listOf(beforeDone)))
    }

    @Test
    fun reconcile_reportsWhyEachSessionCameBack() {
        val other = removal.copy(sessionId = "ses-2")
        val result =
            RecentsRemovals.reconcile(
                removals = listOf(removal, other),
                rows = listOf(row(updated = updatedAt + 1), row(needsInput = true).copy(id = "ses-2")).associateBy { it.id },
                previous = emptyMap(),
            )

        assertTrue(result.removals.isEmpty())
        assertEquals(mapOf("ses-1" to RecentsReturnReason.Updated, "ses-2" to RecentsReturnReason.NeedsInput), result.returned)
    }

    @Test
    fun cap_keepsTheNewestRemovals() {
        val removals = (1..10).map { RecentsRemoval("ses-$it", updatedAtEpochMs = now, removedAtEpochMs = now - (10 - it)) }

        val capped = reconcile(removals, emptyList(), maxEntries = 3)

        assertEquals(listOf("ses-8", "ses-9", "ses-10"), capped.map { it.sessionId })
    }

    @Test
    fun add_replacesAnEarlierRemovalAndCaps() {
        val first = RecentsRemoval("a", updatedAtEpochMs = 1, removedAtEpochMs = 1)
        val again = RecentsRemoval("a", updatedAtEpochMs = 2, removedAtEpochMs = 2)
        val other = RecentsRemoval("b", updatedAtEpochMs = 3, removedAtEpochMs = 3)

        assertEquals(listOf(again), RecentsRemovals.add(listOf(first), again))
        assertEquals(listOf(again, other), RecentsRemovals.add(listOf(first, again), other, maxEntries = 2))
        assertEquals(500, RecentsRemovals.MAX_ENTRIES)
    }

    @Test
    fun forget_bringsTheSessionBack() {
        val other = removal.copy(sessionId = "ses-2")
        assertEquals(listOf(other), RecentsRemovals.forget(listOf(removal, other), "ses-1"))
    }

    @Test
    fun returns_isFalseForAnUnchangedIdleRow() {
        assertFalse(RecentsRemovals.returns(removal, row(), previous = row()))
    }
}
