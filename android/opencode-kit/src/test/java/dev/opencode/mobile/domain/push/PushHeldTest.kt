package dev.opencode.mobile.domain.push

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PushHeldTest {
    private val now = 1_000_000L

    private fun entry(
        id: String,
        session: String = "ses_a",
        profile: String = "profile-1",
        replySession: String = session,
        time: Long = 10,
        heldAt: Long = now,
    ) = PushHeld.Entry(
        key = PushLedger.key("ref-1", id),
        profileId = profile,
        sessionId = session,
        time = time,
        requestId = id,
        replySessionId = replySession,
        heldAt = heldAt,
        payload = id,
    )

    @Test
    fun aHeldPushIsReleasedOnceItsSessionLeavesTheScreen() {
        val held = PushHeld<String>().hold(entry("per_1"), now)
        val (stillHeld, none) = held.release(now) { _, session -> session == "ses_a" }
        assertTrue(none.isEmpty())
        val (empty, released) = stillHeld.release(now) { _, _ -> false }
        assertEquals(listOf("per_1"), released.map { it.payload })
        assertTrue(empty.entries.isEmpty())
    }

    @Test
    fun onlyTheSessionsThatLeftAreReleased() {
        val held =
            PushHeld<String>()
                .hold(entry("per_1", session = "ses_a"), now)
                .hold(entry("per_2", session = "ses_b"), now)
                .hold(entry("per_3", session = "ses_a", profile = "profile-2"), now)
        val (kept, released) = held.release(now) { profile, session -> profile == "profile-1" && session == "ses_a" }
        assertEquals(listOf("per_2", "per_3"), released.map { it.payload })
        assertEquals(listOf("per_1"), kept.entries.map { it.payload })
    }

    @Test
    fun theSamePushHeldTwiceIsKeptOnce() {
        val held = PushHeld<String>().hold(entry("per_1", time = 10), now).hold(entry("per_1", time = 20), now)
        assertEquals(listOf(20L), held.entries.map { it.time })
    }

    @Test
    fun holdingIsBoundedOldestFirst() {
        var held = PushHeld<String>()
        repeat(PushHeld.LIMIT + 3) { held = held.hold(entry("per_$it"), now) }
        assertEquals(PushHeld.LIMIT, held.entries.size)
        assertEquals("per_3", held.entries.first().payload)
    }

    @Test
    fun anEntryOlderThanTheLedgerRetentionIsDropped() {
        val held = PushHeld<String>().hold(entry("per_1", heldAt = now), now)
        val (_, released) = held.release(now + PushLedger.RETENTION_MS + 1) { _, _ -> false }
        assertTrue(released.isEmpty())
    }

    @Test
    fun dropAndForgetRefRemoveEntries() {
        val held = PushHeld<String>().hold(entry("per_1"), now).hold(entry("per_2"), now)
        assertEquals(listOf("per_2"), held.drop(PushLedger.key("ref-1", "per_1")).entries.map { it.payload })
        assertTrue(held.forgetRef("ref-1").entries.isEmpty())
        assertEquals(2, held.forgetRef("ref-10").entries.size)
    }

    @Test
    fun aReleasedPushIsPostedOnlyWhileItStillWaits() {
        assertTrue(PushHeld.shouldPost(time = 10, requestId = "per_1", clearTime = null, waiting = setOf("per_1")))
        assertFalse(PushHeld.shouldPost(time = 10, requestId = "per_1", clearTime = null, waiting = emptySet()))
        // A clear at or after its time settles it, whatever the server says.
        assertFalse(PushHeld.shouldPost(time = 10, requestId = "per_1", clearTime = 10, waiting = null))
        assertTrue(PushHeld.shouldPost(time = 10, requestId = "per_1", clearTime = 9, waiting = setOf("per_1")))
        // The server couldn't be asked: posted rather than lost.
        assertTrue(PushHeld.shouldPost(time = 10, requestId = "per_1", clearTime = null, waiting = null))
    }

    @Test
    fun decideAsksEachSessionOnceAndSkipsClearedEntries() =
        runTest {
            val asked = mutableListOf<Pair<String, String>>()
            val entries =
                listOf(
                    entry("per_1", replySession = "ses_child"),
                    entry("frm_2", replySession = "ses_child"),
                    entry("per_3", replySession = "ses_other"),
                    entry("per_4", replySession = "ses_cleared"),
                )
            val (post, settled) =
                PushHeld.decide(
                    entries,
                    clearTime = { key -> if (key.endsWith("per_4")) 20L else null },
                    waiting = { profile, session ->
                        asked += profile to session
                        when (session) {
                            "ses_child" -> setOf("per_1")
                            else -> null
                        }
                    },
                )
            assertEquals(listOf("per_1", "per_3"), post.map { it.payload })
            assertEquals(listOf("frm_2", "per_4"), settled.map { it.payload })
            assertEquals(listOf("profile-1" to "ses_child", "profile-1" to "ses_other"), asked)
        }
}
