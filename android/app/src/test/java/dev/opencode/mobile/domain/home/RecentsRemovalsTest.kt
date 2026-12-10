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
        windowHours: Int = 24,
        at: Long = now,
        maxEntries: Int = RecentsRemovals.MAX_ENTRIES,
    ) = RecentsRemovals.reconcile(
        removals = removals,
        rows = rows.associateBy { it.id },
        previous = previous.associateBy { it.id },
        windowHours = windowHours,
        nowEpochMs = at,
        maxEntries = maxEntries,
    )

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
    fun needsInputAtRemoval_holdsWhileItStillWaits() {
        val waiting = row(needsInput = true)

        assertEquals(listOf(removal), reconcile(listOf(removal), listOf(waiting), previous = listOf(waiting)))
        // First look after launch: no previous state, so no new request was seen.
        assertEquals(listOf(removal), reconcile(listOf(removal), listOf(waiting)))
    }

    @Test
    fun needsInputAtRemoval_returnsWhenANewRequestComesAfterAQuietSpell() {
        val waiting = row(needsInput = true)
        val answered = row()

        val afterAnswer = reconcile(listOf(removal), listOf(answered), previous = listOf(waiting))
        assertEquals(listOf(removal), afterAnswer)
        assertTrue(reconcile(afterAnswer, listOf(waiting), previous = listOf(answered)).isEmpty())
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

    @Test
    fun runningAtRemoval_holdsWhileRunningEvenAsTimeUpdatedMoves() {
        val running = row(running = true)
        val stillRunning = row(running = true, updated = updatedAt + 10 * 60_000L)

        assertEquals(listOf(removal), reconcile(listOf(removal), listOf(stillRunning), previous = listOf(running)))
    }

    @Test
    fun runningAtRemoval_returnsWhenItFinishes() {
        val running = row(running = true)
        val finished = row(updated = updatedAt + 1, unseen = true, finishedAt = now)

        assertTrue(reconcile(listOf(removal), listOf(finished), previous = listOf(running)).isEmpty())
    }

    @Test
    fun runningAtRemoval_returnsWhenItFinishes_alreadySeenElsewhere_noUpdateSinceRemoval() {
        val running = row(running = true)
        // Finished, the finish already seen on another device, `time.updated` unchanged.
        val finishedSeen = row(updated = updatedAt, unseen = false)

        assertTrue(RecentsRemovals.returns(removal, finishedSeen, previous = running))
        assertTrue(reconcile(listOf(removal), listOf(finishedSeen), previous = listOf(running)).isEmpty())
    }

    @Test
    fun runningAtRemoval_returnsWhenItNeedsInput() {
        val running = row(running = true)
        assertTrue(reconcile(listOf(removal), listOf(row(running = true, needsInput = true)), previous = listOf(running)).isEmpty())
    }

    @Test
    fun prune_dropsOnceSessionAndRemovalAreOutsideTheWindow() {
        val old = RecentsRemoval("ses-1", updatedAtEpochMs = now - 30 * hour, removedAtEpochMs = now - 25 * hour)

        assertTrue(reconcile(listOf(old), listOf(row(updated = now - 30 * hour))).isEmpty())
        // Not listed any more (paged out, archived or deleted elsewhere): dropped the same way.
        assertTrue(reconcile(listOf(old), emptyList()).isEmpty())
    }

    @Test
    fun prune_keepsAFreshRemovalOfAnOldSession() {
        // An old session removed while it ran stays removed for at least the window.
        val fresh = RecentsRemoval("ses-1", updatedAtEpochMs = now - 30 * hour, removedAtEpochMs = now - hour)

        assertEquals(listOf(fresh), reconcile(listOf(fresh), listOf(row(updated = now - 30 * hour))))
        assertEquals(listOf(fresh), reconcile(listOf(fresh), emptyList()))
    }

    @Test
    fun prune_keepsWhileTheSessionNeedsAttention() {
        val old = RecentsRemoval("ses-1", updatedAtEpochMs = now - 30 * hour, removedAtEpochMs = now - 25 * hour)
        val running = row(updated = now - 30 * hour, running = true)

        assertEquals(listOf(old), reconcile(listOf(old), listOf(running), previous = listOf(running)))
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
