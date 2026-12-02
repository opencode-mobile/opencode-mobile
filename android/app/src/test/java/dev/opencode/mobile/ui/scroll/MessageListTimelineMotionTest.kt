package dev.opencode.mobile.ui.scroll

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageListTimelineMotionTest {
    @Test
    fun arrivalKeys_firstLoad_arrivesNothing() {
        assertEquals(emptySet<String>(), messageListArrivalKeys(emptyList(), listOf("a", "b", "c")))
    }

    @Test
    fun arrivalKeys_appendAtNewestEdge_arrives() {
        assertEquals(setOf("c"), messageListArrivalKeys(listOf("a", "b"), listOf("a", "b", "c")))
    }

    @Test
    fun arrivalKeys_messageAndIndicator_bothArrive() {
        assertEquals(
            setOf("c", "indicator"),
            messageListArrivalKeys(listOf("a", "b"), listOf("a", "b", "c", "indicator")),
        )
    }

    @Test
    fun arrivalKeys_onlyNewestEdgeArrives() {
        assertEquals(
            setOf("d", "e"),
            messageListArrivalKeys(listOf("a"), listOf("a", "b", "c", "d", "e")),
        )
    }

    @Test
    fun arrivalKeys_olderPrepend_arrivesNothing() {
        assertEquals(
            emptySet<String>(),
            messageListArrivalKeys(listOf("c", "d"), listOf("a", "b", "c", "d")),
        )
    }

    @Test
    fun arrivalKeys_olderPrependWithAppend_arrivesOnlyTheNewRow() {
        assertEquals(
            setOf("e"),
            messageListArrivalKeys(listOf("c", "d"), listOf("a", "b", "c", "d", "e")),
        )
    }

    @Test
    fun arrivalKeys_replacedKey_arrivesNothing() {
        // A server echo under a new ID replaces the optimistic row: same message, no second fade.
        assertEquals(
            emptySet<String>(),
            messageListArrivalKeys(listOf("a", "pending-1"), listOf("a", "msg-1")),
        )
    }

    @Test
    fun arrivals_beforeSettle_ignoreNewKeys() {
        val arrivals = MessageListArrivals()
        arrivals.update(listOf("a"), following = true)
        arrivals.update(listOf("a", "b"), following = true)
        assertFalse(arrivals.consume("b"))
    }

    @Test
    fun arrivals_whileFollowing_handOutEachKeyOnce() {
        val arrivals = MessageListArrivals()
        arrivals.update(listOf("a"), following = true)
        arrivals.settled = true
        arrivals.update(listOf("a", "b"), following = true)
        assertTrue(arrivals.consume("b"))
        assertFalse(arrivals.consume("b"))
        assertFalse(arrivals.consume("a"))
    }

    @Test
    fun arrivals_awayFromEnd_ignoreNewKeys() {
        val arrivals = MessageListArrivals()
        arrivals.update(listOf("a"), following = true)
        arrivals.settled = true
        arrivals.update(listOf("a", "b"), following = false)
        assertFalse(arrivals.consume("b"))
    }

    @Test
    fun arrivals_removedBeforeShown_dropped() {
        val arrivals = MessageListArrivals()
        arrivals.update(listOf("a"), following = true)
        arrivals.settled = true
        arrivals.update(listOf("a", "indicator"), following = true)
        arrivals.update(listOf("a"), following = true)
        assertFalse(arrivals.consume("indicator"))
    }
}
