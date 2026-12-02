package dev.opencode.mobile.domain.push

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PushPendingDeletesTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 1_800_000_000_000

    @Test
    fun keepsAtMostTheNewestEntries() {
        var list = PushPendingDeletes()
        repeat(PushPendingDeletes.MAX_COUNT + 5) { index ->
            list = list.add("ref-$index", "profile", core = true, plugin = false, callbackExpiresAtMillis = null, now = now + index)
        }
        assertEquals(PushPendingDeletes.MAX_COUNT, list.entries.size)
        assertEquals("ref-5", list.entries.first().ref)
        assertEquals("ref-${PushPendingDeletes.MAX_COUNT + 4}", list.entries.last().ref)
    }

    @Test
    fun expiresWithTheCallbackAndNeverLaterThanTheCap() {
        val list =
            PushPendingDeletes()
                .add("short", "p", core = true, plugin = false, callbackExpiresAtMillis = now + 2 * day, now = now)
                .add("unknown", "p", core = true, plugin = false, callbackExpiresAtMillis = null, now = now)
                .add("long", "p", core = true, plugin = false, callbackExpiresAtMillis = now + 365 * day, now = now)
        assertEquals(now + 2 * day, list.entries.first { it.ref == "short" }.expiresAtMillis)
        assertEquals(now + PushPendingDeletes.DEFAULT_RETENTION_MS, list.entries.first { it.ref == "unknown" }.expiresAtMillis)
        assertEquals(now + PushPendingDeletes.MAX_RETENTION_MS, list.entries.first { it.ref == "long" }.expiresAtMillis)
        assertEquals(listOf("unknown", "long"), list.due(now + 3 * day).map { it.ref })
        assertEquals(listOf("long"), list.expired(now + 45 * day).entries.map { it.ref })
    }

    @Test
    fun anAlreadyExpiredCallbackOrNothingLeftIsNotListed() {
        val list =
            PushPendingDeletes()
                .add("gone", "p", core = true, plugin = false, callbackExpiresAtMillis = now - 1, now = now)
                .add("told", "p", core = false, plugin = false, callbackExpiresAtMillis = null, now = now)
        assertTrue(list.entries.isEmpty())
    }

    @Test
    fun confirmingOnePathKeepsTheOther() {
        val list = PushPendingDeletes().add("ref", "p", core = true, plugin = true, callbackExpiresAtMillis = null, now = now)
        val coreDone = list.confirmed("ref", core = true, plugin = false)
        assertEquals(false, coreDone.entries.single().core)
        assertEquals(true, coreDone.entries.single().plugin)
        assertTrue(coreDone.confirmed("ref", core = false, plugin = true).entries.isEmpty())
    }
}
