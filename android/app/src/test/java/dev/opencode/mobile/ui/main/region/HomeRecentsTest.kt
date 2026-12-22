package dev.opencode.mobile.ui.main.region

import dev.opencode.mobile.domain.home.InMemoryRecentsRemovalStore
import dev.opencode.mobile.domain.home.RecentsRemoval
import dev.opencode.mobile.domain.home.RecentsRowFacts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeRecentsTest {
    private val store = InMemoryRecentsRemovalStore()
    private var profile = "profile-a"
    private var now = 1_785_967_200_000L
    private val reported = mutableListOf<Set<String>>()
    private val logged = mutableListOf<String>()
    private val recents =
        HomeRecents(
            store = store,
            profileId = { profile },
            now = { now },
            onChange = { reported += it },
            log = { logged += it },
        )

    @Test
    fun remove_savesIdAndUpdatedTimePerProfile() {
        recents.remove("ses-1", updatedAtEpochMs = 42L)

        assertEquals(listOf(RecentsRemoval("ses-1", 42L, now)), store.load("profile-a"))
        assertTrue(recents.isRemoved("ses-1"))
        assertEquals(setOf("ses-1"), reported.last())

        profile = "profile-b"
        assertFalse(recents.isRemoved("ses-1"))
        assertTrue(store.load("profile-b").isEmpty())
    }

    @Test
    fun undo_bringsTheSessionBack_orRestoresTheEarlierRemoval() {
        val first = recents.remove("ses-1", updatedAtEpochMs = 1L)
        assertNull(first.replaced)
        recents.undo(first)
        assertFalse(recents.isRemoved("ses-1"))

        recents.remove("ses-2", updatedAtEpochMs = 1L)
        now += 1
        val again = recents.remove("ses-2", updatedAtEpochMs = 2L)
        recents.undo(again)
        assertEquals(listOf(requireNotNull(again.replaced)), store.load("profile-a"))
    }

    @Test
    fun undo_isIgnoredOnceAnotherProfileIsActive() {
        val undo = recents.remove("ses-1", updatedAtEpochMs = 1L)
        assertEquals("profile-a", undo.profileId)
        profile = "profile-b"
        recents.remove("ses-1", updatedAtEpochMs = 5L)

        recents.undo(undo)

        // profile-b keeps its own removal; profile-a keeps the one Undo was for.
        assertTrue(recents.isRemoved("ses-1"))
        assertEquals(listOf(RecentsRemoval("ses-1", 5L, now)), store.load("profile-b"))
        assertEquals(listOf(RecentsRemoval("ses-1", 1L, now)), store.load("profile-a"))
    }

    @Test
    fun reconcile_removedIdle_returnsOnceItNeedsInput() {
        val idle = RecentsRowFacts("ses-1", updatedAtEpochMs = now - 1_000L)
        recents.reconcile(listOf(idle))
        recents.remove("ses-1", updatedAtEpochMs = idle.updatedAtEpochMs)

        recents.reconcile(listOf(idle))
        assertTrue(recents.isRemoved("ses-1"))

        recents.reconcile(listOf(idle.copy(needsInput = true)))
        assertFalse(recents.isRemoved("ses-1"))
    }

    @Test
    fun forget_onOpenArchiveOrDelete() {
        recents.remove("ses-1", updatedAtEpochMs = 1L)

        recents.forget("ses-1", RecentsRestoreTrigger.Open)

        assertFalse(recents.isRemoved("ses-1"))
        assertTrue(store.load("profile-a").isEmpty())
    }

    @Test
    fun reconcile_seesChangesAcrossCalls() {
        val updated = now - 1_000L
        val idle = RecentsRowFacts("ses-1", updatedAtEpochMs = updated)
        recents.reconcile(listOf(idle))
        recents.remove("ses-1", updatedAtEpochMs = updated)

        recents.reconcile(listOf(idle))
        assertTrue(recents.isRemoved("ses-1"))

        // v1 `session.status` busy: the session becomes Running and comes back.
        recents.reconcile(listOf(idle.copy(isRunning = true)))
        assertFalse(recents.isRemoved("ses-1"))
    }

    @Test
    fun reconcile_keepsAnOldRemovalWhileASwitchShowsOtherRows() {
        val hour = 3_600_000L
        // Done a day ago, removed a day ago: both outside any Recent window.
        val done =
            RecentsRowFacts("ses-1", updatedAtEpochMs = now - 30 * hour, isUnseenFinish = true, finishedAtEpochMs = now - 30 * hour)
        now -= 25 * hour
        recents.remove("ses-1", updatedAtEpochMs = done.updatedAtEpochMs)
        now += 25 * hour

        // Switch away and back: cached rows without the session, then rows before Done loaded.
        recents.reconcile(listOf(RecentsRowFacts("ses-other", updatedAtEpochMs = now)))
        recents.reconcile(emptyList())
        recents.reconcile(listOf(done.copy(isUnseenFinish = false)))
        // The bind loads Done: it finished before the removal, so it stays removed.
        recents.reconcile(listOf(done))

        assertTrue(recents.isRemoved("ses-1"))
        assertEquals(listOf("ses-1"), store.load("profile-a").map { it.sessionId })
    }

    @Test
    fun log_namesEveryChangeWithIdsOnly() {
        val idle = RecentsRowFacts("ses-1", updatedAtEpochMs = now - 1_000L)
        recents.reconcile(listOf(idle))
        val undo = recents.remove("ses-1", updatedAtEpochMs = idle.updatedAtEpochMs)
        recents.undo(undo)
        recents.remove("ses-1", updatedAtEpochMs = idle.updatedAtEpochMs)
        recents.reconcile(listOf(idle.copy(isRunning = true)))
        recents.remove("ses-2", updatedAtEpochMs = 1L)
        recents.forget("ses-2", RecentsRestoreTrigger.Show)

        assertEquals(
            listOf(
                "recents load profile=profile-a count=0",
                "recents remove session=ses-1 replaced=0",
                "recents undo session=ses-1 replaced=0",
                "recents remove session=ses-1 replaced=0",
                "recents return session=ses-1 reason=running",
                "recents remove session=ses-2 replaced=0",
                "recents restore session=ses-2 trigger=show",
            ),
            logged,
        )
    }

    @Test
    fun removedIds_isAReadThatNeitherLoadsNorReports() {
        store.save("profile-a", listOf(RecentsRemoval("ses-1", 1L, now)))

        assertEquals(emptySet<String>(), recents.removedIds)
        assertTrue(reported.isEmpty())

        recents.forget("unknown", RecentsRestoreTrigger.Show)
        assertEquals(setOf("ses-1"), recents.removedIds)
        assertEquals(listOf(setOf("ses-1")), reported)
    }

    @Test
    fun reconcile_forgetsWhatItSawWhenTheProfileChanges() {
        // v1 Ready: no finish time, so only a finish seen happening brings it back.
        val ready = RecentsRowFacts("ses-1", updatedAtEpochMs = now, isUnseenFinish = true)
        recents.reconcile(listOf(ready.copy(isUnseenFinish = false)))
        profile = "profile-b"
        recents.remove("ses-1", updatedAtEpochMs = now)

        // profile-b never saw it unfinished, so Ready is not a change it saw.
        recents.reconcile(listOf(ready))
        assertTrue(recents.isRemoved("ses-1"))
    }
}
