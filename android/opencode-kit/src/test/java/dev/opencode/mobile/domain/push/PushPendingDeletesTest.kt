package dev.opencode.mobile.domain.push

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class PushPendingDeletesTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 1_800_000_000_000

    @Test
    fun keepsAtMostTheNewestEntries() {
        var list = PushPendingDeletes()
        repeat(PushPendingDeletes.MAX_COUNT + 5) { index ->
            list = list.add("ref-$index", "profile", callbackExpiresAtMillis = null, now = now + index)
        }
        assertEquals(PushPendingDeletes.MAX_COUNT, list.entries.size)
        assertEquals("ref-5", list.entries.first().ref)
        assertEquals("ref-${PushPendingDeletes.MAX_COUNT + 4}", list.entries.last().ref)
    }

    @Test
    fun expiresWithTheCallbackAndNeverLaterThanTheCap() {
        val list =
            PushPendingDeletes()
                .add("short", "p", callbackExpiresAtMillis = now + 2 * day, now = now)
                .add("unknown", "p", callbackExpiresAtMillis = null, now = now)
                .add("long", "p", callbackExpiresAtMillis = now + 365 * day, now = now)
        assertEquals(now + 2 * day, list.entries.first { it.ref == "short" }.expiresAtMillis)
        assertEquals(now + PushPendingDeletes.DEFAULT_RETENTION_MS, list.entries.first { it.ref == "unknown" }.expiresAtMillis)
        assertEquals(now + PushPendingDeletes.MAX_RETENTION_MS, list.entries.first { it.ref == "long" }.expiresAtMillis)
        assertEquals(listOf("unknown", "long"), list.due(now + 3 * day).map { it.ref })
        assertEquals(listOf("long"), list.expired(now + 45 * day).entries.map { it.ref })
    }

    @Test
    fun anAlreadyExpiredCallbackIsNotListed() {
        val list = PushPendingDeletes().add("gone", "p", callbackExpiresAtMillis = now - 1, now = now)
        assertTrue(list.entries.isEmpty())
    }

    @Test
    fun confirmingRemovesTheEntry() {
        val list =
            PushPendingDeletes()
                .add("ref", "p", callbackExpiresAtMillis = null, now = now)
                .add("other", "p", callbackExpiresAtMillis = null, now = now)
        assertEquals(listOf("other"), list.confirmed("ref").entries.map { it.ref })
    }

    @Test
    fun entriesSavedWithPerDestinationFlagsStillDecode() =
        runTest {
            val file = File(createTempDirectory().toFile(), "pending.json")
            file.writeText(
                """{"entries":[{"ref":"ref-1","profileId":"p","core":false,"plugin":true,""" +
                    """"forgottenAtMillis":$now,"expiresAtMillis":${now + day}}]}""",
            )
            val entries = FilePushPendingDeleteStore(file).read().entries
            assertEquals(listOf(PushPendingDeletes.Entry("ref-1", "p", now, now + day)), entries)
            file.parentFile?.deleteRecursively()
        }
}
