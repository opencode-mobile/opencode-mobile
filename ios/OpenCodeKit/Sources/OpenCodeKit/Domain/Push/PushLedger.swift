import Foundation

/// Applies the spec's ordering rules ("Order" in `specs/v2/push.md`) to pushes that can arrive
/// late, twice or out of order. Each notification key (`<ref>:<id>`, contract §5) keeps the
/// `time` of what is on screen and of the latest clear.
///
/// - A message is shown unless a clear at or after its time was seen, or a message at least as
///   new was already shown under the same key. So a push delivered twice is shown once, also
///   after its notification was answered, swiped or reconciled away.
/// - A clear removes what is on screen unless that is later than the clear.
public nonisolated struct PushLedger: Codable, Equatable, Sendable {
    /// How long a key's history is kept after its last change. The contract asks for at least an
    /// hour of clears; six hours also covers pushes a flaky network holds back for a while.
    public static let retentionMilliseconds: Int64 = 6 * 60 * 60 * 1000

    public struct Entry: Codable, Equatable, Sendable {
        /// `time` of the message on screen, nil when nothing is shown.
        public var shownTime: Int64?
        /// Newest `time` ever shown under this key; it stays after the notification is gone.
        public var seenTime: Int64?
        /// Latest `time` of a clear for this key.
        public var clearTime: Int64?
        /// When this phone last changed the entry, for expiry.
        public var touchedAt: Int64

        /// Entries written before `seenTime` existed only have `shownTime`.
        var newestSeen: Int64? {
            [seenTime, shownTime].compactMap { $0 }.max()
        }
    }

    public private(set) var entries: [String: Entry] = [:]

    public init() {}

    public static func key(ref: String, id: String) -> String {
        ref + ":" + id
    }

    /// Records a message and returns whether to show it.
    public mutating func shouldShow(key: String, time: Int64, now: Int64) -> Bool {
        expire(now: now)
        var entry = entries[key] ?? Entry(touchedAt: now)
        if let clearTime = entry.clearTime, time <= clearTime { return false }
        if let seen = entry.newestSeen, seen >= time { return false }
        entry.shownTime = time
        entry.seenTime = time
        entry.touchedAt = now
        entries[key] = entry
        return true
    }

    /// Records a clear and returns whether the notification under `key` should go.
    public mutating func shouldRemove(key: String, clearTime: Int64, now: Int64) -> Bool {
        expire(now: now)
        var entry = entries[key] ?? Entry(touchedAt: now)
        entry.clearTime = max(entry.clearTime ?? clearTime, clearTime)
        entry.touchedAt = now
        let keep = (entry.shownTime ?? Int64.min) > clearTime
        if !keep { entry.shownTime = nil }
        entries[key] = entry
        return !keep
    }

    /// The notification went away for another reason (it was answered from its button, or
    /// reconcile removed it). What it showed stays remembered, so the same push delivered again
    /// is not shown again.
    public mutating func markRemoved(key: String) {
        guard var entry = entries[key] else { return }
        entry.seenTime = entry.newestSeen
        entry.shownTime = nil
        entries[key] = entry
    }

    /// Latest `time` of a clear seen for `key`, nil when there was none.
    public func clearTime(key: String) -> Int64? {
        entries[key]?.clearTime
    }

    /// Drops every key of one server (its notifications were turned off or the profile removed).
    public mutating func removeAll(ref: String) {
        let prefix = ref + ":"
        entries = entries.filter { !$0.key.hasPrefix(prefix) }
    }

    private mutating func expire(now: Int64) {
        entries = entries.filter { now - $0.value.touchedAt <= Self.retentionMilliseconds }
    }
}

/// Where the ledger is kept. The app and its Notification Service Extension share one.
nonisolated public protocol PushLedgerStore: Sendable {
    /// Loads the ledger, lets `change` edit it, saves it, and passes back `change`'s result.
    func update<T>(_ change: (inout PushLedger) -> T) -> T
}

/// A ledger held in memory, for tests and previews.
public nonisolated final class InMemoryPushLedgerStore: PushLedgerStore, @unchecked Sendable {
    private let lock = NSLock()
    private var ledger = PushLedger()

    public init() {}

    public func update<T>(_ change: (inout PushLedger) -> T) -> T {
        lock.lock()
        defer { lock.unlock() }
        return change(&ledger)
    }
}
