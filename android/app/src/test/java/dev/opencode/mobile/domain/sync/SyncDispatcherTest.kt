package dev.opencode.mobile.domain.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncDispatcherTest {
    private val ready: (String) -> Boolean = { true }

    @Test
    fun startsByPriorityThenArrival_withoutWaves() {
        val dispatcher = SyncDispatcher<String>()
        dispatcher.enqueue("list-a", SyncPriority.Visible)
        dispatcher.enqueue("todos", SyncPriority.Secondary)
        dispatcher.enqueue("transcript", SyncPriority.Interactive)
        dispatcher.enqueue("list-b", SyncPriority.Visible)

        val started = dispatcher.select(ready)

        assertEquals(listOf(listOf("transcript"), listOf("list-a"), listOf("list-b"), listOf("todos")), started)
    }

    @Test
    fun neverMoreThanFourLoads_andNonInteractiveLeavesOneSlot() {
        val dispatcher = SyncDispatcher<String>()
        (1..6).forEach { dispatcher.enqueue("list-$it", SyncPriority.Visible) }

        val started = dispatcher.select(ready).flatten()

        assertEquals(listOf("list-1", "list-2", "list-3"), started)
        assertEquals(3, dispatcher.runningCount())

        dispatcher.enqueue("transcript", SyncPriority.Interactive)
        assertEquals(listOf(listOf("transcript")), dispatcher.select(ready))
        assertEquals(SyncPolicy.MAX_CONCURRENT_LOADS, dispatcher.runningCount())

        dispatcher.enqueue("transcript-2", SyncPriority.Interactive)
        assertTrue(dispatcher.select(ready).isEmpty())
    }

    @Test
    fun secondaryAndBackgroundShareTwoSlots_backgroundOne() {
        val dispatcher = SyncDispatcher<String>()
        dispatcher.enqueue("bg-1", SyncPriority.Background)
        dispatcher.enqueue("bg-2", SyncPriority.Background)
        dispatcher.enqueue("secondary-1", SyncPriority.Secondary)
        dispatcher.enqueue("secondary-2", SyncPriority.Secondary)

        val started = dispatcher.select(ready).flatten()

        assertEquals(listOf("secondary-1", "secondary-2"), started)
        dispatcher.finish("secondary-1")
        assertEquals(listOf("bg-1"), dispatcher.select(ready).flatten())
        dispatcher.finish("secondary-2")
        // Background is capped at one even with a low slot free.
        assertTrue(dispatcher.select(ready).isEmpty())
        assertEquals(1, dispatcher.runningCount(SyncPriority.Background))
    }

    @Test
    fun aGroupStartsTogetherInOneSlot() {
        val dispatcher = SyncDispatcher<String>()
        dispatcher.enqueue("list-a", SyncPriority.Visible)
        dispatcher.enqueue("status-a", SyncPriority.Visible, group = "statuses")
        dispatcher.enqueue("status-b", SyncPriority.Visible, group = "statuses")
        dispatcher.enqueue("status-c", SyncPriority.Visible, group = "statuses")
        dispatcher.enqueue("list-b", SyncPriority.Visible)

        val started = dispatcher.select(ready)

        assertEquals(listOf(listOf("list-a"), listOf("status-a", "status-b", "status-c"), listOf("list-b")), started)
        assertEquals(3, dispatcher.runningCount())
        dispatcher.finish("status-a")
        dispatcher.finish("status-b")
        assertEquals(3, dispatcher.runningCount())
        dispatcher.finish("status-c")
        assertEquals(2, dispatcher.runningCount())
    }

    @Test
    fun interactiveArrivalPreemptsBackgroundOnlyWhenSlotsAreFull() {
        val dispatcher = SyncDispatcher<String>()
        dispatcher.enqueue("prefetch", SyncPriority.Background)
        dispatcher.enqueue("list-a", SyncPriority.Visible)
        dispatcher.enqueue("list-b", SyncPriority.Visible)
        dispatcher.enqueue("transcript-1", SyncPriority.Interactive)
        dispatcher.select(ready)
        assertEquals(4, dispatcher.runningCount())

        dispatcher.enqueue("transcript-2", SyncPriority.Interactive)

        assertEquals(listOf("prefetch"), dispatcher.preemptionVictims(ready))
        dispatcher.finish("prefetch")
        assertEquals(listOf(listOf("transcript-2")), dispatcher.select(ready))
    }

    @Test
    fun noPreemptionWhileASlotIsFree() {
        val dispatcher = SyncDispatcher<String>()
        dispatcher.enqueue("prefetch", SyncPriority.Background)
        dispatcher.select(ready)
        dispatcher.enqueue("transcript", SyncPriority.Interactive)

        assertTrue(dispatcher.preemptionVictims(ready).isEmpty())
    }

    @Test
    fun notReadyWorkWaitsWithoutBlockingOthers() {
        val dispatcher = SyncDispatcher<String>()
        dispatcher.enqueue("held", SyncPriority.Interactive)
        dispatcher.enqueue("list", SyncPriority.Visible)

        val started = dispatcher.select { it != "held" }

        assertEquals(listOf(listOf("list")), started)
        assertTrue(dispatcher.isPending("held"))
        assertFalse(dispatcher.isRunning("held"))
    }

    @Test
    fun requeueKeepsPlaceAndRaisesPriority() {
        val dispatcher = SyncDispatcher<String>()
        dispatcher.enqueue("a", SyncPriority.Secondary)
        dispatcher.enqueue("b", SyncPriority.Secondary)
        dispatcher.enqueue("b", SyncPriority.Interactive)

        assertEquals(listOf(listOf("b"), listOf("a")), dispatcher.select(ready))
    }
}
