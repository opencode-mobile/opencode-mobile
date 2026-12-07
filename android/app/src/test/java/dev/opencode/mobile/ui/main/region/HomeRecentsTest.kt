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
        val replaced = recents.remove("ses-1", updatedAtEpochMs = 1L)
        assertNull(replaced)
        recents.undo("ses-1", replaced)
        assertFalse(recents.isRemoved("ses-1"))

        recents.remove("ses-2", updatedAtEpochMs = 1L)
        now += 1
        val earlier = recents.remove("ses-2", updatedAtEpochMs = 2L)
        recents.undo("ses-2", earlier)
        assertEquals(listOf(earlier), store.load("profile-a"))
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
        recents.reconcile(listOf(idle))
        recents.remove("ses-1", updatedAtEpochMs = updated)

        recents.reconcile(listOf(idle))
        assertTrue(recents.isRemoved("ses-1"))

        // v1 `session.status` busy: the session becomes Running and comes back.
        recents.reconcile(listOf(idle.copy(isRunning = true)))
        assertFalse(recents.isRemoved("ses-1"))
    }

    @Test
    fun reconcile_forgetsWhatItSawWhenTheProfileChanges() {
        val running = RecentsRowFacts("ses-1", updatedAtEpochMs = now, isRunning = true)
        recents.reconcile(listOf(running.copy(isRunning = false)))
        profile = "profile-b"
        recents.remove("ses-1", updatedAtEpochMs = now)

        // profile-b never saw it idle, so Running is not a change it saw.
        recents.reconcile(listOf(running))
        assertTrue(recents.isRemoved("ses-1"))
    }
}
