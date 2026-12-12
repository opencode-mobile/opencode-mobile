import Foundation

/// Which transcripts Home warms up after its lists are fresh (#1263): running (busy in the
/// status store) or unread first, then the most recently updated; only in hot directories (at most ``maxHotDirectories``); never one
/// already prefetched this visit. Pure.
nonisolated enum TranscriptPrefetchPolicy {
    /// Directories whose transcripts may be prefetched at once.
    static let maxHotDirectories = 8

    struct Candidate: Equatable, Sendable {
        let session: Session
        let directory: String
        var isRunning = false

        /// Running or unread: ranked ahead of the rest.
        var isUrgent: Bool { isRunning || session.isServerUnread }
    }

    static func pick(
        _ candidates: [Candidate],
        hotDirectories: [String],
        alreadyPrefetched: Set<String>,
        budget: Int
    ) -> [Candidate] {
        guard budget > 0 else { return [] }
        let hot = Set(hotDirectories.prefix(maxHotDirectories))
        var seen = Set<String>()
        let eligible = candidates.filter { candidate in
            hot.contains(candidate.directory)
                && candidate.session.parentID == nil
                && !alreadyPrefetched.contains(candidate.session.id)
                && seen.insert(candidate.session.id).inserted
        }
        let ranked = eligible.enumerated().sorted { lhs, rhs in
            if lhs.element.isUrgent != rhs.element.isUrgent { return lhs.element.isUrgent }
            let left = lhs.element.session
            let right = rhs.element.session
            let leftUpdated = left.updatedAtEpochMs ?? 0
            let rightUpdated = right.updatedAtEpochMs ?? 0
            if leftUpdated != rightUpdated { return leftUpdated > rightUpdated }
            return lhs.offset < rhs.offset
        }.map(\.element)
        return Array(ranked.prefix(budget))
    }

    /// Hot: the server instance already runs for `directory`. v1: its own `event` lease is
    /// live (the global fallback does not count). v2: the one stream is live.
    static func isHot(directory: String, snapshot: LiveConnectionSnapshot) -> Bool {
        guard let target = SseSubscribeTargets.coveringKey(requiredKeys: snapshot.requiredTargets, directory: directory),
              target != SseSubscribeTargets.v1GlobalPath
        else { return false }
        return snapshot.liveTargets.contains(target)
    }

    /// The cached transcript was fetched against this `updatedAt` or a newer one.
    static func isFresh(fetchedAgainst: Int64?, session: Session) -> Bool {
        guard let fetchedAgainst, let updated = session.updatedAtEpochMs else { return false }
        return fetchedAgainst >= updated
    }

    /// The cached transcript is at least as new as the session.
    static func isCacheCurrent(_ cached: [Message]?, session: Session) -> Bool {
        guard let cached, !cached.isEmpty, let updated = session.updatedAtEpochMs else { return false }
        let newest = cached.compactMap { max($0.sentAtEpochMs ?? 0, $0.completedAtEpochMs ?? 0) }.max() ?? 0
        return newest >= updated
    }
}

/// Bounded prefetch: after a Home list is fresh and no P0 or P1 work waits, warms up to
/// ``MessageHistoryPaging/prefetchCount`` transcripts per foreground, one at a time as P3 work
/// (a P0 load preempts it), with a tail of ``MessageHistoryPaging/prefetchLimit`` written to the
/// Session Cache. Skipped on a constrained (Low Data Mode) network.
nonisolated final class TranscriptPrefetcher: @unchecked Sendable {
    typealias Prefetch = @Sendable (_ session: Session, _ directory: String) async throws -> Void

    private let lock = NSLock()
    private let coordinator: any SyncCoordinator
    private let isHot: @Sendable (String) -> Bool
    private let isConstrained: @Sendable () -> Bool
    private let prefetch: Prefetch
    private var candidates: [String: [TranscriptPrefetchPolicy.Candidate]] = [:]
    /// Busy sessions per directory, from the status store.
    private var running: [String: Set<String>] = [:]
    /// `sessionID|updatedAt` already prefetched (bounded), so each state is read at most once.
    private var done: Set<String> = []
    private var doneOrder: [String] = []
    /// Running sessions already prefetched during this run: every event of a running session
    /// moves its `updatedAt`, so it is read once while it runs and once more after it stops.
    private var prefetchedWhileRunning: Set<String> = []
    private static let maxRemembered = 256
    private var runner: Task<Void, Never>?
    /// Every directory Home lists now; a pass waits until each has live rows.
    private var observed: Set<String> = []
    /// Re-offers once the P0/P1 work that made an offer skip has drained.
    private var idleWatcher: Task<Void, Never>?
    private var signals: Task<Void, Never>?

    init(
        coordinator: any SyncCoordinator,
        worldSignals: any WorldSignals,
        isHot: @escaping @Sendable (String) -> Bool,
        isConstrained: @escaping @Sendable () -> Bool,
        prefetch: @escaping Prefetch
    ) {
        self.coordinator = coordinator
        self.isHot = isHot
        self.isConstrained = isConstrained
        self.prefetch = prefetch
        // Back on screen from Grace or Stopped is a new visit. Occupancy, not `signals()`, so
        // this never takes the signal backlog meant for the sync coordinator.
        let occupancy = worldSignals.occupancyUpdates()
        signals = Task.detached { [weak self] in
            var previous: StreamOccupancy?
            for await next in occupancy {
                defer { previous = next }
                if next == .active, let previous, previous != .active {
                    self?.beginVisit()
                }
            }
        }
    }

    deinit {
        signals?.cancel()
        runner?.cancel()
        idleWatcher?.cancel()
    }

    /// A new Home visit (foreground): look again.
    func beginVisit() {
        lock.withLock { offerLocked() }
    }

    /// The status store published `busy` for `directory`.
    func activity(directory: String, busy: Set<String>) {
        lock.withLock {
            let previous = running[directory] ?? []
            running[directory] = busy
            // A session that stopped running may be read once more for its final state.
            prefetchedWhileRunning.subtract(previous.subtracting(busy))
            // Busy or idle changed: Android re-offers on every Home row emission, which
            // carries the status.
            if previous != busy { offerLocked() }
        }
    }

    /// A Home list for `directory` published: its live rows, or nil for a cache seed or a
    /// failed load. `observed` is every directory Home lists now. Offers only once every
    /// observed list is live and none failed (same rule as Android).
    func listRows(directory: String, sessions: [Session]?, observed: Set<String>) {
        lock.withLock {
            self.observed = observed
            candidates = candidates.filter { observed.contains($0.key) }
            guard let sessions else {
                candidates.removeValue(forKey: directory)
                return
            }
            candidates[directory] = sessions.map { .init(session: $0, directory: directory) }
            let busy = running[directory] ?? []
            prefetchedWhileRunning.subtract(sessions.map(\.id).filter { !busy.contains($0) })
            offerLocked()
        }
    }

    /// One observed list published live `sessions` (tests and single-list callers).
    func listFresh(directory: String, sessions: [Session]) {
        listRows(directory: directory, sessions: sessions, observed: observed.union([directory]))
    }

    /// No pass is running (tests wait on it).
    var isIdle: Bool { lock.withLock { runner == nil } }

    /// Starts a pass when allowed; otherwise skips: the next emission offers again. Skipped
    /// while a pass runs, on a constrained network (Low Data Mode), while P0/P1 sync work is
    /// queued, running or in its lease head start, and until every observed list is live.
    private func offerLocked() {
        guard runner == nil, !isConstrained(), !candidates.isEmpty,
              observed.allSatisfy({ candidates[$0] != nil })
        else { return }
        guard !coordinator.hasPendingWork(atOrAbove: .visible) else {
            // A list publishes from inside its own load, so the work it belongs to is still
            // running here. That load ending is the next "emission": offer once more then.
            guard idleWatcher == nil else { return }
            let coordinator = coordinator
            idleWatcher = Task.detached { [weak self] in
                await coordinator.waitForIdle(atOrAbove: .visible)
                guard let self else { return }
                self.lock.withLock {
                    self.idleWatcher = nil
                    if !Task.isCancelled { self.offerLocked() }
                }
            }
            return
        }
        runner = Task.detached { [weak self] in
            await self?.runPass()
            self?.lock.withLock { self?.runner = nil }
        }
    }

    func cancel() {
        lock.withLock {
            runner?.cancel()
            runner = nil
        }
    }

    /// Up to ``MessageHistoryPaging/prefetchCount`` reads, one at a time, as P3 work.
    private func runPass() async {
        var budget = MessageHistoryPaging.prefetchCount
        var pickedThisRun: Set<String> = []
        while !Task.isCancelled, !isConstrained() {
            let next: TranscriptPrefetchPolicy.Candidate? = lock.withLock {
                let all = candidates.values.flatMap { $0 }.map { candidate in
                    var ranked = candidate
                    ranked.isRunning = running[candidate.directory]?.contains(candidate.session.id) ?? false
                    return ranked
                }
                let excluded = Set(all.filter { candidate in
                    done.contains(Self.mark(candidate))
                        || (candidate.isRunning && prefetchedWhileRunning.contains(candidate.session.id))
                }.map(\.session.id)).union(pickedThisRun)
                let hot = candidates.keys.sorted().filter(isHot)
                return TranscriptPrefetchPolicy.pick(all, hotDirectories: hot, alreadyPrefetched: excluded, budget: budget).first
            }
            guard let next else { return }
            pickedThisRun.insert(next.session.id)
            budget -= 1
            let prefetch = prefetch
            let outcome = await coordinator.runBackground {
                try await prefetch(next.session, next.directory)
            }
            switch outcome {
            case .finished:
                break
            case .preempted:
                // Cancelled or preempted by P0 work: stop; the next fresh list starts over.
                return
            case let .failed(errorType):
                // Same as Android: log it (identifiers only) and go on with the next candidate.
                DiagnosticLog.warning(.chat, "prefetch failed session=\(next.session.id) error=\(errorType)")
                continue
            }
            lock.withLock {
                let mark = Self.mark(next)
                if done.insert(mark).inserted { doneOrder.append(mark) }
                while doneOrder.count > Self.maxRemembered { done.remove(doneOrder.removeFirst()) }
                if next.isRunning { prefetchedWhileRunning.insert(next.session.id) }
            }
        }
    }

    private static func mark(_ candidate: TranscriptPrefetchPolicy.Candidate) -> String {
        "\(candidate.session.id)|\(candidate.session.updatedAtEpochMs.map(String.init) ?? "-")"
    }
}
