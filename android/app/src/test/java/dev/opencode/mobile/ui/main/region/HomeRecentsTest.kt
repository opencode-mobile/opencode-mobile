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
    private val recents =
        HomeRecents(
            store = store,
            profileId = { profile },
            windowHours = { 24 },
            now = { now },
            onChange = { reported += it },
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
    fun reconcile_removedWhileWaiting_staysRemoved_untilANewRequest() {
        val idle = RecentsRowFacts("ses-1", updatedAtEpochMs = now - 1_000L)
        val waiting = idle.copy(needsInput = true)
        recents.reconcile(listOf(waiting), now)
        recents.remove("ses-1", updatedAtEpochMs = idle.updatedAtEpochMs)

        recents.reconcile(listOf(waiting), now)
        assertTrue(recents.isRemoved("ses-1"))
        recents.reconcile(listOf(idle), now)
        assertTrue(recents.isRemoved("ses-1"))

        recents.reconcile(listOf(waiting), now)
        assertFalse(recents.isRemoved("ses-1"))
    }

    @Test
    fun forget_onOpenArchiveOrDelete() {
        recents.remove("ses-1", updatedAtEpochMs = 1L)

        recents.forget("ses-1")

        assertFalse(recents.isRemoved("ses-1"))
        assertTrue(store.load("profile-a").isEmpty())
    }

    @Test
    fun reconcile_seesChangesAcrossCalls() {
        val updated = now - 1_000L
        val idle = RecentsRowFacts("ses-1", updatedAtEpochMs = updated)
        recents.reconcile(listOf(idle), now)
        recents.remove("ses-1", updatedAtEpochMs = updated)

        recents.reconcile(listOf(idle), now)
        assertTrue(recents.isRemoved("ses-1"))

        // v1 `session.status` busy: the session becomes Running and comes back.
        recents.reconcile(listOf(idle.copy(isRunning = true)), now)
        assertFalse(recents.isRemoved("ses-1"))
    }

    @Test
    fun reconcile_prunesWithTheClockItIsGiven_notItsOwn() {
        val hour = 3_600_000L
        val old = RecentsRowFacts("ses-1", updatedAtEpochMs = now - 30 * hour)
        recents.remove("ses-1", updatedAtEpochMs = old.updatedAtEpochMs)

        // The membership clock 25 h on: the removal is outside the window too and is dropped,
        // even though the region's own `now` has not moved.
        recents.reconcile(listOf(old), now)
        assertTrue(recents.isRemoved("ses-1"))
        recents.reconcile(listOf(old), now + 25 * hour)
        assertFalse(recents.isRemoved("ses-1"))
    }

    @Test
    fun removedIds_isAReadThatNeitherLoadsNorReports() {
        store.save("profile-a", listOf(RecentsRemoval("ses-1", 1L, now)))

        assertEquals(emptySet<String>(), recents.removedIds)
        assertTrue(reported.isEmpty())

        recents.forget("unknown")
        assertEquals(setOf("ses-1"), recents.removedIds)
        assertEquals(listOf(setOf("ses-1")), reported)
    }

    @Test
    fun reconcile_forgetsWhatItSawWhenTheProfileChanges() {
        val running = RecentsRowFacts("ses-1", updatedAtEpochMs = now, isRunning = true)
        recents.reconcile(listOf(running.copy(isRunning = false)), now)
        profile = "profile-b"
        recents.remove("ses-1", updatedAtEpochMs = now)

        // profile-b never saw it idle, so Running is not a change it saw.
        recents.reconcile(listOf(running), now)
        assertTrue(recents.isRemoved("ses-1"))
    }
}
