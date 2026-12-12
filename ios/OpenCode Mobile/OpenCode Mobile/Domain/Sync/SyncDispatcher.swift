import Foundation

/// One priority queue for sync work, FIFO within a priority, with no barriers between classes.
///
/// Slots: at most ``SyncPolicy/maxConcurrentLoads`` run at once. Work below P0 uses at most
/// ``SyncPolicy/maxNonInteractiveLoads``, P2 and P3 together ``SyncPolicy/maxSecondaryAndBackgroundLoads``,
/// P3 ``SyncPolicy/maxBackgroundLoads``. Members of one load group start together and take one
/// slot. Pure: the coordinator owns the tasks and asks this what to start next.
nonisolated struct SyncDispatcher<ID: Hashable & Sendable>: Sendable {
    struct Limits: Equatable, Sendable {
        var maxConcurrent = SyncPolicy.maxConcurrentLoads
        var maxNonInteractive = SyncPolicy.maxNonInteractiveLoads
        var maxSecondary = SyncPolicy.maxSecondaryAndBackgroundLoads
        var maxBackground = SyncPolicy.maxBackgroundLoads
    }

    /// Work the caller should start now. Every member runs; the slot frees when all finished.
    struct Start: Equatable, Sendable {
        let slot: UInt64
        let members: [ID]
        let priority: SyncPriority
    }

    private struct Entry: Sendable {
        var members: [ID]
        var priority: SyncPriority
        let group: String?
        let order: UInt64
    }

    private struct Running: Sendable {
        let priority: SyncPriority
        var members: Set<ID>
    }

    let limits: Limits
    private var queue: [Entry] = []
    private var running: [UInt64: Running] = [:]
    private var nextOrder: UInt64 = 0
    private var nextSlot: UInt64 = 0

    init(limits: Limits = Limits()) {
        self.limits = limits
    }

    var runningCount: Int { running.count }
    var queuedCount: Int { queue.reduce(0) { $0 + $1.members.count } }

    func isQueued(_ id: ID) -> Bool {
        queue.contains { $0.members.contains(id) }
    }

    func runningCount(at priority: SyncPriority) -> Int {
        running.values.filter { $0.priority == priority }.count
    }

    /// Queued or running work at `priority` or more urgent.
    func hasWork(atOrAbove priority: SyncPriority) -> Bool {
        queue.contains { $0.priority <= priority } || running.values.contains { $0.priority <= priority }
    }

    /// Queues `id`. Already queued: moves it up to `priority` when that is more urgent. A group
    /// joins its queued entry. Returns false when it was already queued.
    @discardableResult
    mutating func enqueue(_ id: ID, priority: SyncPriority, group: String? = nil) -> Bool {
        if let index = queue.firstIndex(where: { $0.members.contains(id) }) {
            if priority < queue[index].priority {
                queue[index].priority = priority
            }
            return false
        }
        if let group, let index = queue.firstIndex(where: { $0.group == group }) {
            queue[index].members.append(id)
            queue[index].priority = min(queue[index].priority, priority)
            return true
        }
        nextOrder &+= 1
        queue.append(Entry(members: [id], priority: priority, group: group, order: nextOrder))
        return true
    }

    /// Changes a queued item's priority (focus gained or lost). Running work keeps its slot.
    mutating func reprioritize(_ id: ID, to priority: SyncPriority) {
        guard let index = queue.firstIndex(where: { $0.members.contains(id) }) else { return }
        queue[index].priority = priority
    }

    mutating func remove(_ id: ID) {
        guard let index = queue.firstIndex(where: { $0.members.contains(id) }) else { return }
        queue[index].members.removeAll { $0 == id }
        if queue[index].members.isEmpty {
            queue.remove(at: index)
        }
    }

    /// Takes everything that may start now, most urgent first. `deferSecondary` holds P2 back
    /// (the focused transcript has not painted yet).
    mutating func takeStartable(deferSecondary: Bool = false, groupReady: (String) -> Bool = { _ in true }) -> [Start] {
        var started: [Start] = []
        let ordered = queue.sorted { ($0.priority, $0.order) < ($1.priority, $1.order) }
        var taken = Set<UInt64>()
        for entry in ordered {
            if deferSecondary, entry.priority == .secondary { continue }
            if let group = entry.group, !groupReady(group) { continue }
            guard hasCapacity(for: entry.priority) else { continue }
            nextSlot &+= 1
            running[nextSlot] = Running(priority: entry.priority, members: Set(entry.members))
            started.append(Start(slot: nextSlot, members: entry.members, priority: entry.priority))
            taken.insert(entry.order)
        }
        queue.removeAll { taken.contains($0.order) }
        return started
    }

    /// Background work to cancel so queued P0 work gets a slot: running P3 members, while P0
    /// waits and no slot is free for it.
    func preemptionVictims() -> [ID] {
        guard queue.contains(where: { $0.priority == .interactive }),
              !hasCapacity(for: .interactive)
        else { return [] }
        return running.values.filter { $0.priority == .background }.flatMap(\.members)
    }

    /// One member of `slot` finished (any outcome). The slot frees when its last member does.
    mutating func finish(slot: UInt64, member: ID) {
        guard var entry = running[slot] else { return }
        entry.members.remove(member)
        if entry.members.isEmpty {
            running.removeValue(forKey: slot)
        } else {
            running[slot] = entry
        }
    }

    /// Forgets queued and running work (profile switch). Running tasks still call `finish`.
    mutating func reset() {
        queue.removeAll()
        running.removeAll()
    }

    private func hasCapacity(for priority: SyncPriority) -> Bool {
        let all = running.values
        guard all.count < limits.maxConcurrent else { return false }
        if priority == .interactive { return true }
        let nonInteractive = all.filter { $0.priority != .interactive }.count
        guard nonInteractive < limits.maxNonInteractive else { return false }
        if priority == .visible { return true }
        let secondary = all.filter { $0.priority >= .secondary }.count
        guard secondary < limits.maxSecondary else { return false }
        if priority == .secondary { return true }
        return all.filter { $0.priority == .background }.count < limits.maxBackground
    }
}
