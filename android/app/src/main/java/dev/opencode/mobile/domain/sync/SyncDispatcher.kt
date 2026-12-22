package dev.opencode.mobile.domain.sync

/**
 * The sync queue: one priority queue, FIFO within a priority, no waves. Pure bookkeeping; the
 * coordinator launches what [select] returns and reports back through [finish].
 *
 * Limits ([SyncPolicy]): at most [maxConcurrent] slots; non-interactive work uses at most
 * [maxNonInteractive], so Interactive always has one; Secondary plus Background at most
 * [maxSecondaryAndBackground]; Background at most [maxBackground]. Work sharing a group starts
 * together and takes one slot.
 *
 * Not thread-safe: the coordinator calls it under its lock.
 */
internal class SyncDispatcher<K : Any>(
    private val maxConcurrent: Int = SyncPolicy.MAX_CONCURRENT_LOADS,
    private val maxNonInteractive: Int = SyncPolicy.MAX_NON_INTERACTIVE_LOADS,
    private val maxSecondaryAndBackground: Int = SyncPolicy.MAX_SECONDARY_AND_BACKGROUND_LOADS,
    private val maxBackground: Int = SyncPolicy.MAX_BACKGROUND_LOADS,
) {
    data class Pending<K>(
        val id: K,
        val priority: SyncPriority,
        val group: String?,
        val order: Long,
    )

    private class Slot<K>(
        val priority: SyncPriority,
        val members: MutableSet<K>,
    )

    private var order = 0L
    private val pending = LinkedHashMap<K, Pending<K>>()
    private val slotOf = HashMap<K, Slot<K>>()
    private val slots = LinkedHashSet<Slot<K>>()

    /** Queues [id], or updates its priority and group when it already waits (keeping its place). */
    fun enqueue(
        id: K,
        priority: SyncPriority,
        group: String? = null,
    ) {
        val existing = pending[id]
        pending[id] =
            if (existing == null) {
                Pending(id, priority, group, ++order)
            } else {
                existing.copy(priority = minOf(existing.priority, priority), group = group)
            }
    }

    /** Sets the priority of queued [id]; a no-op when it is not queued. */
    fun reprioritize(
        id: K,
        priority: SyncPriority,
    ) {
        pending[id]?.let { pending[id] = it.copy(priority = priority) }
    }

    fun remove(id: K) {
        pending.remove(id)
    }

    fun isPending(id: K): Boolean = id in pending

    fun isRunning(id: K): Boolean = id in slotOf

    fun pendingIds(): List<K> = pending.keys.toList()

    fun runningCount(): Int = slots.size

    fun runningCount(priority: SyncPriority): Int = slots.count { it.priority == priority }

    /**
     * Starts what fits, in priority then arrival order. Each inner list is one slot (a group
     * starts all its ready members together). Only ids [isReady] accepts are considered.
     */
    fun select(isReady: (K) -> Boolean): List<List<K>> {
        val started = mutableListOf<List<K>>()
        val candidates =
            pending.values
                .filter { isReady(it.id) }
                .sortedWith(compareBy<Pending<K>>({ it.priority.ordinal }, { it.order }))
        for (candidate in candidates) {
            if (candidate.id !in pending) continue
            if (!fits(candidate.priority)) continue
            val members =
                if (candidate.group == null) {
                    listOf(candidate.id)
                } else {
                    // The whole group goes with its first ready member: one connection-wide read
                    // answers all of them, so a sibling's own head start does not hold it back.
                    pending.values
                        .filter { it.group == candidate.group }
                        .sortedBy { it.order }
                        .map { it.id }
                }
            val slot = Slot(candidate.priority, members.toMutableSet())
            slots += slot
            members.forEach { id ->
                pending.remove(id)
                slotOf[id] = slot
            }
            started += members
        }
        return started
    }

    /**
     * Running Background work to cancel so ready Interactive work can start: only when every
     * slot is taken. Preempted ids are not re-queued here.
     */
    fun preemptionVictims(isReady: (K) -> Boolean): List<K> {
        val interactiveWaiting = pending.values.count { it.priority == SyncPriority.Interactive && isReady(it.id) }
        if (interactiveWaiting == 0 || slots.size < maxConcurrent) return emptyList()
        return slots
            .filter { it.priority == SyncPriority.Background }
            .take(interactiveWaiting)
            .flatMap { it.members }
    }

    /** [id] stopped running; its slot frees when the last member of its group stops. */
    fun finish(id: K) {
        val slot = slotOf.remove(id) ?: return
        slot.members.remove(id)
        if (slot.members.isEmpty()) slots.remove(slot)
    }

    fun clear() {
        pending.clear()
        slotOf.clear()
        slots.clear()
    }

    private fun fits(priority: SyncPriority): Boolean {
        if (slots.size >= maxConcurrent) return false
        if (priority == SyncPriority.Interactive) return true
        if (slots.count { it.priority != SyncPriority.Interactive } >= maxNonInteractive) return false
        if (priority == SyncPriority.Visible) return true
        val lowSlots = slots.count { it.priority == SyncPriority.Secondary || it.priority == SyncPriority.Background }
        if (lowSlots >= maxSecondaryAndBackground) return false
        if (priority == SyncPriority.Secondary) return true
        return slots.count { it.priority == SyncPriority.Background } < maxBackground
    }
}
