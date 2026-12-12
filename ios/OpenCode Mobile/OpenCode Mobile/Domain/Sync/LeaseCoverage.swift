import Foundation

/// Which SSE lease covers which key, and whether a key's snapshot is confirmed by it.
///
/// A logical clock, so no wall time is involved: `seq` increases on every lease transition and
/// every load start. A key is confirmed when its last successful load started after the lease
/// covering it went live (and the lease stayed live since). An unconfirmed key that has been
/// loaded gets exactly one quiet re-read per `(key, liveSinceSeq)` pair, so there are no
/// catch-up loops.
nonisolated struct LeaseCoverage: Sendable {
    struct Transition: Equatable, Sendable {
        var wentLive: [String] = []
        var dropped: [String] = []

        var isEmpty: Bool { wentLive.isEmpty && dropped.isEmpty }
    }

    private(set) var seq: UInt64 = 0
    private(set) var requiredTargets: [String] = []
    private var liveSince: [String: UInt64] = [:]
    /// Start seq of each key's last successful load.
    private var lastLoadStart: [ProjectionKey: UInt64] = [:]
    /// The `liveSince` a confirm read was already asked for, per key.
    private var confirmAskedFor: [ProjectionKey: UInt64] = [:]

    var liveTargets: Set<String> { Set(liveSince.keys) }

    /// Applies the connection's required and live targets; returns what changed.
    mutating func update(required: [String], live: [String]) -> Transition {
        requiredTargets = required
        let nowLive = Set(live).intersection(required)
        var transition = Transition()
        for target in liveSince.keys.sorted() where !nowLive.contains(target) {
            seq &+= 1
            liveSince.removeValue(forKey: target)
            transition.dropped.append(target)
        }
        for target in required where nowLive.contains(target) && liveSince[target] == nil {
            seq &+= 1
            liveSince[target] = seq
            transition.wentLive.append(target)
        }
        return transition
    }

    /// Stamps a load start.
    mutating func beginLoad() -> UInt64 {
        seq &+= 1
        return seq
    }

    mutating func loadSucceeded(_ key: ProjectionKey, startSeq: UInt64) {
        lastLoadStart[key] = max(lastLoadStart[key] ?? 0, startSeq)
    }

    func coveringTarget(for key: ProjectionKey) -> String? {
        SseSubscribeTargets.coveringKey(requiredKeys: requiredTargets, directory: key.directory)
    }

    /// The lease covering `key` is live.
    func isCovered(_ key: ProjectionKey) -> Bool {
        guard let target = coveringTarget(for: key) else { return false }
        return liveSince[target] != nil
    }

    func covers(_ key: ProjectionKey, target: String) -> Bool {
        coveringTarget(for: key) == target
    }

    func isConfirmed(_ key: ProjectionKey) -> Bool {
        guard let target = coveringTarget(for: key),
              let since = liveSince[target],
              let start = lastLoadStart[key]
        else { return false }
        return start > since
    }

    /// The key was loaded, its lease is live but went live after that load started, and no
    /// confirm read was asked for this lease-live transition yet.
    func needsConfirm(_ key: ProjectionKey) -> Bool {
        guard let target = coveringTarget(for: key),
              let since = liveSince[target],
              let start = lastLoadStart[key]
        else { return false }
        return start < since && confirmAskedFor[key] != since
    }

    mutating func noteConfirmAsked(_ key: ProjectionKey) {
        guard let target = coveringTarget(for: key), let since = liveSince[target] else { return }
        confirmAskedFor[key] = since
    }

    /// Makes every loaded key covered by `target` due for one more confirm read (silence after
    /// Grace, a frame that failed to parse).
    mutating func requireReread(coveredBy target: String) {
        for key in Array(lastLoadStart.keys) where covers(key, target: target) {
            lastLoadStart[key] = 0
            confirmAskedFor.removeValue(forKey: key)
        }
    }

    /// Every loaded key is due one confirm read once its lease is live and REST may run (path
    /// lost: whatever happened meanwhile may be missing).
    mutating func requireRereadAll() {
        for key in Array(lastLoadStart.keys) {
            lastLoadStart[key] = 0
            confirmAskedFor.removeValue(forKey: key)
        }
    }

    mutating func forget(_ key: ProjectionKey) {
        lastLoadStart.removeValue(forKey: key)
        confirmAskedFor.removeValue(forKey: key)
    }

    mutating func forgetAllLoads() {
        lastLoadStart.removeAll()
        confirmAskedFor.removeAll()
    }
}
