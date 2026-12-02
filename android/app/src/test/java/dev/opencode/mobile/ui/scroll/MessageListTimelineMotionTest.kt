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
    fun tracker_beforeSettle_ignoresNewKeys() {
        val tracker = MessageListArrivalTracker()
        tracker.commit(listOf("a"))
        assertEquals(emptySet<Any>(), tracker.arrivalsFor(listOf("a", "b"), following = true))
    }

    @Test
    fun tracker_firstSnapshot_arrivesNothing() {
        val tracker = MessageListArrivalTracker()
        tracker.settled = true
        assertEquals(emptySet<Any>(), tracker.arrivalsFor(listOf("a", "b"), following = true))
    }

    @Test
    fun tracker_whileFollowing_newKeyArrives() {
        val tracker = MessageListArrivalTracker()
        tracker.commit(listOf("a"))
        tracker.settled = true
        assertEquals(setOf<Any>("b"), tracker.arrivalsFor(listOf("a", "b"), following = true))
    }

    @Test
    fun tracker_awayFromEnd_ignoresNewKeys() {
        val tracker = MessageListArrivalTracker()
        tracker.commit(listOf("a"))
        tracker.settled = true
        assertEquals(emptySet<Any>(), tracker.arrivalsFor(listOf("a", "b"), following = false))
    }

    @Test
    fun tracker_discardedComposition_comparesAgainstLastCommit() {
        // A composition for ["a", "b"] that never committed must not hide "b" from the next one.
        val tracker = MessageListArrivalTracker()
        tracker.commit(listOf("a"))
        tracker.settled = true
        tracker.arrivalsFor(listOf("a", "b"), following = true)
        assertEquals(setOf<Any>("b", "c"), tracker.arrivalsFor(listOf("a", "b", "c"), following = true))
    }

    @Test
    fun arrivals_playOncePerRow() {
        val tracker = MessageListArrivalTracker()
        tracker.commit(listOf("a"))
        tracker.settled = true
        val arrivals = MessageListArrivals(tracker.arrivalsFor(listOf("a", "b"), following = true), tracker)
        assertTrue(arrivals.isArriving("b"))
        assertFalse(arrivals.isArriving("a"))
        arrivals.markPlayed("b")
        assertFalse(arrivals.isArriving("b"))
    }

    @Test
    fun tracker_forgetsPlayedRowsThatLeft() {
        val tracker = MessageListArrivalTracker()
        tracker.markPlayed("indicator")
        tracker.commit(listOf("a"))
        assertFalse(tracker.hasPlayed("indicator"))
    }
}
