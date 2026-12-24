import Foundation

/// What a line of the Server Health activity feed is about.
nonisolated enum ServerHealthActivityKind: String, Equatable, Sendable {
    /// Live updates connected, the first time or after a drop.
    case live
    /// One failed health check, or a run of them.
    case check
    /// Live updates failed or dropped.
    case stream
    /// The server process changed.
    case restart
}

/// What came back, in the terms the screen and the copied report both use.
nonisolated enum ServerHealthActivityResult: Equatable, Sendable {
    case http(Int)
    case noResponse
    case noConnection
    /// The server answered that it is not healthy.
    case unhealthy
    case unexpectedResponse
    /// The idle watchdog fired: no heartbeat or data for 45 s.
    case heartbeatStall
    case streamEnded
}

/// One line of the activity feed. Repeats of one failure share a line, with their `count`.
nonisolated struct ServerHealthActivityEntry: Equatable, Sendable, Identifiable {
    let id: String
    let kind: ServerHealthActivityKind
    let firstAtMs: Int64
    let lastAtMs: Int64
    let count: Int
    /// Checks and stream failures. Nil on a drop no failed attempt explains.
    let category: ServerHealthFailureCategory?
    /// Nil on failures recorded before details were kept.
    let detail: ServerHealthFailureDetail?
    /// The state change that came with this line, when there was one.
    let fromState: ServerHealthConnectionState?
    let toState: ServerHealthConnectionState?
    /// Live lines after a drop: how long live updates were away.
    let recoveryMs: Int64?
    /// Restarts.
    let version: String?
    let previousVersion: String?

    init(
        id: String = "",
        kind: ServerHealthActivityKind,
        firstAtMs: Int64,
        lastAtMs: Int64? = nil,
        count: Int = 1,
        category: ServerHealthFailureCategory? = nil,
        detail: ServerHealthFailureDetail? = nil,
        fromState: ServerHealthConnectionState? = nil,
        toState: ServerHealthConnectionState? = nil,
        recoveryMs: Int64? = nil,
        version: String? = nil,
        previousVersion: String? = nil
    ) {
        self.id = id
        self.kind = kind
        self.firstAtMs = firstAtMs
        self.lastAtMs = lastAtMs ?? firstAtMs
        self.count = count
        self.category = category
        self.detail = detail
        self.fromState = fromState
        self.toState = toState
        self.recoveryMs = recoveryMs
        self.version = version
        self.previousVersion = previousVersion
    }

    var isFailure: Bool {
        category != nil
    }

    /// Nil for lines that are not failures.
    var result: ServerHealthActivityResult? {
        guard let category else { return nil }
        if let status = detail?.httpStatus, !(200 ..< 300).contains(status) {
            return .http(status)
        }
        switch (kind, category) {
        case (_, .heartbeat): return .heartbeatStall
        case (_, .timeout): return .noResponse
        case (_, .network): return .noConnection
        case (.stream, .server): return .streamEnded
        case (_, .server): return .unhealthy
        case (_, .auth), (_, .other): return .unexpectedResponse
        }
    }

    fileprivate func with(id: String) -> ServerHealthActivityEntry {
        ServerHealthActivityEntry(
            id: id, kind: kind, firstAtMs: firstAtMs, lastAtMs: lastAtMs, count: count, category: category, detail: detail,
            fromState: fromState, toState: toState, recoveryMs: recoveryMs, version: version, previousVersion: previousVersion
        )
    }

    fileprivate func repeated(atMs: Int64, count more: Int = 1, detail newDetail: ServerHealthFailureDetail?) -> ServerHealthActivityEntry {
        ServerHealthActivityEntry(
            id: id, kind: kind, firstAtMs: firstAtMs, lastAtMs: atMs, count: count + more, category: category,
            detail: newDetail ?? detail, fromState: fromState, toState: toState, recoveryMs: recoveryMs,
            version: version, previousVersion: previousVersion
        )
    }

    fileprivate func with(from: ServerHealthConnectionState, to: ServerHealthConnectionState) -> ServerHealthActivityEntry {
        ServerHealthActivityEntry(
            id: id, kind: kind, firstAtMs: firstAtMs, lastAtMs: lastAtMs, count: count, category: category, detail: detail,
            fromState: from, toState: to, recoveryMs: recoveryMs, version: version, previousVersion: previousVersion
        )
    }
}

/// The filter chips above the activity feed.
nonisolated enum ServerHealthActivityFilter: String, CaseIterable, Equatable, Hashable, Sendable {
    case all
    case errors
    case connection
    case restarts

    func matches(_ entry: ServerHealthActivityEntry) -> Bool {
        switch self {
        case .all: true
        case .errors: entry.isFailure
        case .connection: entry.kind == .live || entry.kind == .stream
        case .restarts: entry.kind == .restart
        }
    }
}

/// Builds the activity feed from recorded checks and events. Pure: no clock, no store.
nonisolated enum ServerHealthActivityBuilder {
    /// Failed checks further apart than three ping intervals are separate incidents.
    static let checkRunGapMs: Int64 = 90_000
    /// A state change this close to a failed attempt is that attempt's doing.
    static let stateMatchWindowMs: Int64 = 2_000

    private struct Transition {
        let atMs: Int64
        let from: ServerHealthConnectionState
        let to: ServerHealthConnectionState
    }

    /// Lines for `rangeStartMs ... nowMs`, newest first. `events` may start with the state before the range.
    static func build(
        pings: [ServerHealthPing],
        events: [ServerHealthEvent],
        rangeStartMs: Int64,
        nowMs: Int64
    ) -> [ServerHealthActivityEntry] {
        func inRange(_ atMs: Int64) -> Bool { atMs >= rangeStartMs && atMs <= nowMs }
        let ordered = events.enumerated()
            .sorted { $0.element.atMs == $1.element.atMs ? $0.offset < $1.offset : $0.element.atMs < $1.element.atMs }
            .map(\.element)

        let recorded = Self.transitions(in: ordered, nowMs: nowMs)
        let transitions = recorded.filter { $0.atMs >= rangeStartMs }
        // Oldest first; the order of the appends is the order of lines that share a time.
        var entries = streamEntries(failures: ordered.filter { $0.kind == .failure && inRange($0.atMs) }, transitions: transitions)
        entries += checkEntries(pings: pings.filter { inRange($0.atMs) }.sorted { $0.atMs < $1.atMs })
        for event in ordered where event.kind == .restart && inRange(event.atMs) {
            entries.append(ServerHealthActivityEntry(
                kind: .restart,
                firstAtMs: event.atMs,
                version: event.value.isEmpty ? nil : event.value,
                previousVersion: event.detail
            ))
        }
        // From the whole record: a drop from before the range still has its full length.
        entries += liveEntries(transitions: recorded).filter { $0.firstAtMs >= rangeStartMs }

        var seen: [String: Int] = [:]
        return entries.enumerated()
            .sorted { $0.element.firstAtMs == $1.element.firstAtMs ? $0.offset > $1.offset : $0.element.firstAtMs > $1.element.firstAtMs }
            .map { _, entry in
                let base = "\(entry.kind.rawValue)-\(entry.firstAtMs)"
                let ordinal = seen[base, default: 0]
                seen[base] = ordinal + 1
                return entry.with(id: ordinal == 0 ? base : "\(base)-\(ordinal)")
            }
    }

    /// Every recorded state change up to `nowMs`, oldest first.
    private static func transitions(in ordered: [ServerHealthEvent], nowMs: Int64) -> [Transition] {
        var current: ServerHealthConnectionState = .stopped
        var result: [Transition] = []
        for event in ordered where event.atMs <= nowMs {
            guard let state = event.connectionState, state != current else { continue }
            result.append(Transition(atMs: event.atMs, from: current, to: state))
            current = state
        }
        return result
    }

    private static func isDrop(_ transition: Transition) -> Bool {
        transition.from == .live && transition.to != .live && transition.to != .stopped
    }

    /// One line per stretch of same failures between two live (or stopped) moments, then a line
    /// for every drop that no failed attempt explains.
    private static func streamEntries(failures: [ServerHealthEvent], transitions: [Transition]) -> [ServerHealthActivityEntry] {
        let boundaries = transitions.filter { $0.to == .live || $0.to == .stopped }.map(\.atMs)
        var entries: [ServerHealthActivityEntry] = []
        var lastStretch = -1
        for failure in failures {
            guard let category = failure.failureCategory, let run = failure.failureRun else { continue }
            let detail = run.detail
            let stretch = boundaries.filter { $0 <= failure.atMs }.count
            if let last = entries.last, stretch == lastStretch, last.category == category,
               last.detail?.httpStatus == detail?.httpStatus {
                entries[entries.count - 1] = last.repeated(atMs: failure.atMs, count: run.count, detail: detail)
            } else {
                entries.append(ServerHealthActivityEntry(
                    kind: .stream,
                    firstAtMs: run.firstAtMs,
                    lastAtMs: failure.atMs,
                    count: run.count,
                    category: category,
                    detail: detail
                ))
            }
            lastStretch = stretch
        }

        var explained: Set<Int> = []
        for index in entries.indices {
            let entry = entries[index]
            let match = transitions.enumerated()
                .filter { offset, transition in
                    !explained.contains(offset) && transition.to != .live && transition.to != .stopped
                        && abs(transition.atMs - entry.firstAtMs) <= stateMatchWindowMs
                }
                // A drop from live wins over a later change such as reconnecting to offline,
                // so one incident stays one line.
                .min { lhs, rhs in
                    let lhsDrop = isDrop(lhs.element), rhsDrop = isDrop(rhs.element)
                    if lhsDrop != rhsDrop { return lhsDrop }
                    return abs(lhs.element.atMs - entry.firstAtMs) < abs(rhs.element.atMs - entry.firstAtMs)
                }
            if let match {
                explained.insert(match.offset)
                entries[index] = entry.with(from: match.element.from, to: match.element.to)
            }
        }
        for (offset, transition) in transitions.enumerated() where isDrop(transition) && !explained.contains(offset) {
            entries.append(ServerHealthActivityEntry(
                kind: .stream,
                firstAtMs: transition.atMs,
                fromState: transition.from,
                toState: transition.to
            ))
        }
        return entries.sorted { $0.firstAtMs < $1.firstAtMs }
    }

    /// Consecutive failed checks of one category and status share a line. `pings` are oldest first.
    private static func checkEntries(pings: [ServerHealthPing]) -> [ServerHealthActivityEntry] {
        var entries: [ServerHealthActivityEntry] = []
        var run: ServerHealthActivityEntry?
        for ping in pings {
            guard let category = ping.failure else {
                if let run { entries.append(run) }
                run = nil
                continue
            }
            if let current = run, current.category == category, current.detail?.httpStatus == ping.detail?.httpStatus,
               ping.atMs - current.lastAtMs <= checkRunGapMs {
                run = current.repeated(atMs: ping.atMs, detail: ping.detail)
            } else {
                if let run { entries.append(run) }
                run = ServerHealthActivityEntry(kind: .check, firstAtMs: ping.atMs, category: category, detail: ping.detail)
            }
        }
        if let run { entries.append(run) }
        return entries
    }

    /// A line each time live updates connect, with the time away when it follows a drop.
    private static func liveEntries(transitions: [Transition]) -> [ServerHealthActivityEntry] {
        var entries: [ServerHealthActivityEntry] = []
        var droppedAt: Int64?
        for transition in transitions {
            if isDrop(transition) {
                droppedAt = droppedAt ?? transition.atMs
            } else if transition.to == .stopped {
                droppedAt = nil
            } else if transition.to == .live {
                entries.append(ServerHealthActivityEntry(
                    kind: .live,
                    firstAtMs: transition.atMs,
                    fromState: transition.from,
                    toState: .live,
                    recoveryMs: droppedAt.map { transition.atMs - $0 }
                ))
                droppedAt = nil
            }
        }
        return entries
    }
}

/// What the summary card says under the status chip.
nonisolated struct ServerHealthSummary: Equatable, Sendable {
    /// When the shown status began. Nil when the record does not say.
    let sinceMs: Int64?
    /// The live-updates failure behind a troubled status.
    let cause: ServerHealthActivityEntry?
    /// Failed checks since `sinceMs`, for a troubled status.
    let failedChecksSince: Int

    static let none = ServerHealthSummary(sinceMs: nil, cause: nil, failedChecksSince: 0)

    /// `events` and `pings` are the loaded record; `activity` is the feed for the same record.
    static func build(
        status: ServerHealthConnectionState,
        pings: [ServerHealthPing],
        events: [ServerHealthEvent],
        activity: [ServerHealthActivityEntry]
    ) -> ServerHealthSummary {
        let latest = events.enumerated()
            .filter { $0.element.kind == .state }
            .max { $0.element.atMs == $1.element.atMs ? $0.offset < $1.offset : $0.element.atMs < $1.element.atMs }?
            .element
        guard let latest, latest.connectionState == status else { return .none }
        guard status.isTrouble else {
            return ServerHealthSummary(sinceMs: latest.atMs, cause: nil, failedChecksSince: 0)
        }
        // The feed is newest first, so this is the latest failure of the current trouble.
        let cause = activity.first {
            $0.kind == .stream && $0.isFailure && $0.lastAtMs >= latest.atMs - ServerHealthActivityBuilder.stateMatchWindowMs
        }
        return ServerHealthSummary(
            sinceMs: latest.atMs,
            cause: cause,
            failedChecksSince: pings.filter { $0.failure != nil && $0.atMs >= latest.atMs }.count
        )
    }
}
