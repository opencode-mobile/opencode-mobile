import Foundation

/// One session as Recent reads it (#1217).
nonisolated struct RecentsCandidate: Equatable, Sendable {
    let id: String
    let updatedAtEpochMs: Int64?
    /// Running or Retrying, itself or through a busy child.
    let isBusy: Bool
    /// Finished and not seen yet: v2 server unread, v1 local Ready.
    let isUnseen: Bool
    /// A permission or question waits on the user.
    let needsInput: Bool
    /// When the unseen run finished, where the server says (v2 `time.idle`). Nil on v1.
    let finishedAtEpochMs: Int64?

    init(
        id: String,
        updatedAtEpochMs: Int64?,
        isBusy: Bool = false,
        isUnseen: Bool = false,
        needsInput: Bool = false,
        finishedAtEpochMs: Int64? = nil
    ) {
        self.id = id
        self.updatedAtEpochMs = updatedAtEpochMs
        self.isBusy = isBusy
        self.isUnseen = isUnseen
        self.needsInput = needsInput
        self.finishedAtEpochMs = finishedAtEpochMs
    }

    /// Keeps a session in Recent whatever its age.
    var isAttention: Bool { isBusy || isUnseen || needsInput }

    /// Why the session cannot be removed from Recents now; nil when it can.
    var activeReason: RecentsActiveReason? {
        if needsInput { return .needsInput }
        if isBusy { return .running }
        return nil
    }
}

/// An active session stays in Recents: one that runs (Running or Retrying) or needs input cannot
/// be removed from Recents. Needs input wins when both hold, as in the row's status.
nonisolated enum RecentsActiveReason: Equatable, Sendable {
    case running
    case needsInput
}

/// A session the user removed from Recents on this device, with its `time.updated` then.
nonisolated struct RecentsRemoval: Codable, Hashable, Sendable {
    let sessionId: String
    /// The session's `time.updated` at removal.
    var updatedAtMs: Int64?
    let removedAtMs: Int64
}

/// Which sessions the Recents Home style lists, in order (#1217).
nonisolated enum RecentsMembership {
    /// In Recent on its own: updated within the window, or attention.
    static func qualifies(_ candidate: RecentsCandidate, cutoffEpochMs: Int64) -> Bool {
        candidate.isAttention || (candidate.updatedAtEpochMs ?? Int64.min) >= cutoffEpochMs
    }

    /// The return rules that read only the session as it is now: its `time.updated` moved past
    /// the stored value, or its unseen run finished after the removal. Running, needing input,
    /// (without a finish time) becoming unseen since the removal, and the user opening the
    /// session are handled by ``RecentsRemovalStore``.
    static func hasReturned(_ candidate: RecentsCandidate, removal: RecentsRemoval) -> Bool {
        if let updated = candidate.updatedAtEpochMs, updated > (removal.updatedAtMs ?? Int64.min) {
            return true
        }
        if candidate.isUnseen, let finished = candidate.finishedAtEpochMs, finished > removal.removedAtMs {
            return true
        }
        return false
    }

    /// Removed from Recents and not back yet.
    static func isHidden(_ candidate: RecentsCandidate, removal: RecentsRemoval?) -> Bool {
        guard let removal else { return false }
        return !hasReturned(candidate, removal: removal)
    }

    /// All sessions' "Removed from Recents" label: removed, not back yet, and updated inside the
    /// window. Attention alone (running, unseen, needs input) does not show it.
    static func showsRemovedLabel(_ candidate: RecentsCandidate, removal: RecentsRemoval?, cutoffEpochMs: Int64) -> Bool {
        isHidden(candidate, removal: removal) && (candidate.updatedAtEpochMs ?? Int64.min) >= cutoffEpochMs
    }

    /// The Recent rows of `items` (one scope, children already rolled up), newest update first:
    /// only sessions that qualify and are not removed. Recent is never padded with older sessions,
    /// so a quiet scope shows the Recents empty state.
    static func members<Item>(
        _ items: [Item],
        candidate: (Item) -> RecentsCandidate,
        removals: [String: RecentsRemoval],
        windowHours: Int,
        nowEpochMs: Int64
    ) -> [Item] {
        let cutoff = RecentWindow.cutoffEpochMs(windowHours: windowHours, nowEpochMs: nowEpochMs)
        let shown = items.enumerated()
            .map { (index: $0.offset, item: $0.element, candidate: candidate($0.element)) }
            .filter { !isHidden($0.candidate, removal: removals[$0.candidate.id]) }
            .sorted { lhs, rhs in
                let left = lhs.candidate.updatedAtEpochMs ?? Int64.min
                let right = rhs.candidate.updatedAtEpochMs ?? Int64.min
                return left != right ? left > right : lhs.index < rhs.index
            }
        return shown
            .filter { qualifies($0.candidate, cutoffEpochMs: cutoff) }
            .map(\.item)
    }

    /// How many sessions of `items` the user removed from Recents while they were still inside the
    /// Recent window. An empty Recent with any of these was cleared by hand: it says so ("All
    /// clear") and lists no Earlier sessions. Zero means Recent is empty because the scope was
    /// quiet, which keeps the Earlier section.
    static func clearedCount<Item>(
        _ items: [Item],
        candidate: (Item) -> RecentsCandidate,
        removals: [String: RecentsRemoval],
        windowHours: Int,
        nowEpochMs: Int64
    ) -> Int {
        guard !removals.isEmpty else { return 0 }
        let cutoff = RecentWindow.cutoffEpochMs(windowHours: windowHours, nowEpochMs: nowEpochMs)
        return items.reduce(0) { count, item in
            let current = candidate(item)
            return showsRemovedLabel(current, removal: removals[current.id], cutoffEpochMs: cutoff) ? count + 1 : count
        }
    }

    /// What an empty Recent lists under Earlier (#1217): the newest `limit` sessions that are out
    /// of Recent by age alone, updated before the window and not needing attention. Sessions
    /// removed from Recents but still inside the window stay out, as do sessions with no update
    /// time.
    static func earlier<Item>(
        _ items: [Item],
        candidate: (Item) -> RecentsCandidate,
        windowHours: Int,
        nowEpochMs: Int64,
        limit: Int = 3
    ) -> [Item] {
        let cutoff = RecentWindow.cutoffEpochMs(windowHours: windowHours, nowEpochMs: nowEpochMs)
        return items.enumerated()
            .compactMap { entry -> (index: Int, item: Item, updated: Int64)? in
                let candidate = candidate(entry.element)
                guard !candidate.isAttention, let updated = candidate.updatedAtEpochMs, updated < cutoff else { return nil }
                return (entry.offset, entry.element, updated)
            }
            .sorted { $0.updated != $1.updated ? $0.updated > $1.updated : $0.index < $1.index }
            .prefix(max(limit, 0))
            .map(\.item)
    }
}
