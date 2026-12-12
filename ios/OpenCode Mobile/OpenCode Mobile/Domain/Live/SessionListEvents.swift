import Foundation

/// Session list refresh timing. Android uses the same names and values.
nonisolated enum SessionListRefreshPolicy {
    /// `LIST_REFRESH_SETTLE_MS`: the first relevant event after a quiet period waits this long.
    static let settleMs: Int64 = 150
    /// `LIST_REFRESH_MIN_INTERVAL_MS`: a fetch starts no sooner than this after the previous one started.
    static let minIntervalMs: Int64 = 1_000
}

/// Whether an event concerns the Home list of `directory`.
///
/// Relevant: the session is in the list; or, for an event that can add a row (created,
/// updated, unarchived), the event's directory is the list's, or its project is the list's
/// (v2 lists a whole project), or it names neither (safe default). An event that cannot add a
/// row (delete, archive, rename, a run ending or a status change) only concerns lists that
/// already hold the session: the list that owns a session has it in its snapshot.
nonisolated enum SessionListEventFilter {
    static func isRelevant(
        _ event: OpencodeEvent,
        change: SessionListChange,
        directory: String,
        sessions: [Session],
        canAddRow: Bool = true
    ) -> Bool {
        let id: String? = switch change {
        case let .upsert(sessionID, _), let .patchTitle(sessionID, _), let .remove(sessionID): sessionID
        case .refetch: event.sessionID
        }
        if let id, sessions.contains(where: { $0.id == id }) { return true }
        guard canAddRow else { return false }
        switch change {
        case .remove, .patchTitle: return false
        case .upsert, .refetch: break
        }
        let eventDirectory = event.eventDirectory
        let eventProject = event.eventProjectID
        if let eventDirectory, eventDirectory == directory { return true }
        if let eventProject, sessions.contains(where: { $0.projectID == eventProject }) { return true }
        return eventDirectory == nil && eventProject == nil
    }
}

/// Throttle for event-driven list refetches: the first relevant event after quiet waits
/// ``SessionListRefreshPolicy/settleMs``; events during a fetch mark it dirty, and the next fetch
/// starts no sooner than ``SessionListRefreshPolicy/minIntervalMs`` after the previous one
/// started. A fetch in flight is never cancelled, so every event is reflected within about
/// 1.15 s plus one round trip at any event rate. Pure: the caller owns timers.
nonisolated struct SessionListRefreshThrottle: Equatable, Sendable {
    private(set) var inFlight = false
    private(set) var dirty = false
    private(set) var scheduledAtMs: Int64?
    private(set) var lastStartMs: Int64?
    /// When the oldest event not yet covered by a fetch arrived.
    private(set) var firstPendingEventMs: Int64?

    /// A relevant event arrived. Returns when to fetch, if a new timer is needed.
    mutating func onEvent(nowMs: Int64) -> Int64? {
        if firstPendingEventMs == nil { firstPendingEventMs = nowMs }
        if inFlight {
            dirty = true
            return nil
        }
        if scheduledAtMs != nil { return nil }
        let earliest = lastStartMs.map { $0 + SessionListRefreshPolicy.minIntervalMs } ?? nowMs
        let at = max(nowMs + SessionListRefreshPolicy.settleMs, earliest)
        scheduledAtMs = at
        return at
    }

    /// The timer fired and the fetch starts. Returns the wait from the oldest event.
    mutating func fetchStarted(nowMs: Int64) -> Int64 {
        let wait = firstPendingEventMs.map { nowMs - $0 } ?? 0
        inFlight = true
        dirty = false
        scheduledAtMs = nil
        lastStartMs = nowMs
        firstPendingEventMs = nil
        return wait
    }

    /// The fetch finished. Returns when to fetch again when events arrived meanwhile.
    mutating func fetchFinished(nowMs: Int64) -> Int64? {
        inFlight = false
        guard dirty else { return nil }
        dirty = false
        let at = max(nowMs, (lastStartMs ?? nowMs) + SessionListRefreshPolicy.minIntervalMs)
        scheduledAtMs = at
        return at
    }
}

/// Drives ``SessionListRefreshThrottle`` with a clock; `fetch` goes through the coordinator.
nonisolated final class SessionListRefreshScheduler: @unchecked Sendable {
    private let lock = NSLock()
    private let clock: any SyncClock
    private let fetch: @Sendable () async -> Void
    private let timing: ResumeTiming
    private var throttle = SessionListRefreshThrottle()
    private var timer: Task<Void, Never>?

    init(clock: any SyncClock, timing: ResumeTiming = .shared, fetch: @escaping @Sendable () async -> Void) {
        self.clock = clock
        self.timing = timing
        self.fetch = fetch
    }

    deinit {
        timer?.cancel()
    }

    func noteEvent() {
        lock.withLock {
            if let at = throttle.onEvent(nowMs: clock.nowMs()) {
                scheduleLocked(at: at)
            }
        }
    }

    func cancel() {
        lock.withLock {
            timer?.cancel()
            timer = nil
        }
    }

    private func scheduleLocked(at: Int64) {
        let delay = Int(max(0, at - clock.nowMs()))
        timer = Task.detached { [weak self, clock] in
            await clock.sleep(milliseconds: delay)
            guard !Task.isCancelled, let self else { return }
            let wait = self.lock.withLock { self.throttle.fetchStarted(nowMs: clock.nowMs()) }
            self.timing.countListRefetch(waitMs: wait)
            await self.fetch()
            self.lock.withLock {
                if let next = self.throttle.fetchFinished(nowMs: clock.nowMs()) {
                    self.scheduleLocked(at: next)
                } else {
                    self.timer = nil
                }
            }
        }
    }
}

/// In-place list patches from session events, and the merge of a REST read with patches that
/// landed while it was in flight.
nonisolated enum SessionListPatch {
    /// Applies `change` to `sessions`; nil when the list must be refetched instead.
    /// `decode` turns a v1 `info` payload into a session with the REST decoder (nil: undecodable).
    static func apply(
        _ change: SessionListChange,
        to sessions: [Session],
        limit: Int,
        decode: ([String: AnySendable]) -> Session?
    ) -> [Session]? {
        switch change {
        case .refetch:
            return nil
        case let .remove(id):
            return sessions.filter { $0.id != id }
        case let .patchTitle(id, title):
            guard let index = sessions.firstIndex(where: { $0.id == id }) else { return nil }
            var patched = sessions
            patched[index].title = title
            return patched
        case let .upsert(id, info):
            guard let session = decode(info), session.id == id else { return nil }
            var rows = sessions.filter { $0.id != id }
            // Only unarchived roots belong in a Home list.
            if session.parentID == nil, !session.isArchived {
                rows.append(session)
            }
            return Array(sortedNewestFirst(rows).prefix(max(limit, sessions.count)))
        }
    }

    /// Merges a REST read with what events changed since it started: per id the row with the
    /// newer `updatedAt` wins; ids deleted since the load started stay deleted; rows created
    /// since stay.
    /// `titles`: renames seen while the list had no rows yet, applied to the rows REST returns.
    static func merge(
        rest: [Session],
        patched: [String: Session],
        deleted: Set<String>,
        titles: [String: String] = [:]
    ) -> [Session] {
        var rows: [Session] = []
        var seen = Set<String>()
        for row in rest where !deleted.contains(row.id) {
            seen.insert(row.id)
            if let newer = patched[row.id], (newer.updatedAtEpochMs ?? 0) >= (row.updatedAtEpochMs ?? 0) {
                rows.append(newer)
            } else {
                var row = row
                if let title = titles[row.id] { row.title = title }
                rows.append(row)
            }
        }
        for (id, row) in patched where !seen.contains(id) && !deleted.contains(id) {
            rows.append(row)
        }
        return patched.isEmpty && deleted.isEmpty ? rows : sortedNewestFirst(rows)
    }

    static func sortedNewestFirst(_ sessions: [Session]) -> [Session] {
        sessions.enumerated().sorted { lhs, rhs in
            let left = lhs.element.updatedAtEpochMs ?? 0
            let right = rhs.element.updatedAtEpochMs ?? 0
            return left != right ? left > right : lhs.offset < rhs.offset
        }.map(\.element)
    }
}

/// Patches applied to one list since its current REST read started.
nonisolated final class SessionListPatchJournal: @unchecked Sendable {
    private let lock = NSLock()
    private var open = false
    private var patched: [String: Session] = [:]
    private var deleted: Set<String> = []
    /// Renames of rows the list did not hold yet (no snapshot during its first load).
    private var titles: [String: String] = [:]

    func beginLoad() {
        lock.withLock {
            open = true
            patched.removeAll()
            deleted.removeAll()
            titles.removeAll()
        }
    }

    func note(upserted: Session? = nil, deleted id: String? = nil) {
        lock.withLock {
            guard open else { return }
            if let upserted {
                patched[upserted.id] = upserted
                deleted.remove(upserted.id)
                titles.removeValue(forKey: upserted.id)
            }
            if let id {
                deleted.insert(id)
                patched.removeValue(forKey: id)
                titles.removeValue(forKey: id)
            }
        }
    }

    func noteTitle(sessionID: String, in sessions: [Session]) {
        guard let row = sessions.first(where: { $0.id == sessionID }) else { return }
        note(upserted: row)
    }

    /// A rename of a row the list does not hold yet: applied to that row when the load commits.
    func note(title: String, sessionID: String) {
        lock.withLock {
            guard open, !deleted.contains(sessionID) else { return }
            if var row = patched[sessionID] {
                row.title = title
                patched[sessionID] = row
            } else {
                titles[sessionID] = title
            }
        }
    }

    /// Ends the window and returns what it saw.
    func endLoad() -> (patched: [String: Session], deleted: Set<String>, titles: [String: String]) {
        lock.withLock {
            open = false
            let result = (patched, deleted, titles)
            patched.removeAll()
            deleted.removeAll()
            titles.removeAll()
            return result
        }
    }
}

/// Decodes a v1 session event's `info` with the same DTO and adapter as `GET /session`.
nonisolated enum SessionEventDecoder {
    static func session(fromInfo info: [String: AnySendable], adapter: SessionDomainAdapter = SessionDomainAdapter()) -> Session? {
        let object = AnySendable.dictionary(info).foundationValue
        guard JSONSerialization.isValidJSONObject(object),
              let data = try? JSONSerialization.data(withJSONObject: object),
              let dto = try? JSONDecoder().decode(SessionDTO.self, from: data)
        else { return nil }
        return adapter.session(from: dto)
    }
}

extension AnySendable {
    /// The JSONSerialization value this was read from.
    nonisolated var foundationValue: Any {
        switch self {
        case let .string(value): value
        case let .int(value): value
        case let .int64(value): value
        case let .double(value): value
        case let .bool(value): value
        case let .dictionary(value): value.mapValues(\.foundationValue)
        case let .array(value): value.map(\.foundationValue)
        case .null: NSNull()
        }
    }
}
