import Foundation

/// Sync scheduling constants. Android uses the same names and values (`SyncPolicy.kt`).
nonisolated enum SyncPolicy {
    /// `LEASE_HEAD_START_MS`: a key with a painted frame waits this long for its covering SSE
    /// lease before loading, so the common fast case costs one read instead of two. A key with
    /// nothing painted loads at once. 0 disables the wait.
    static let leaseHeadStartMs = 250
    /// `MAX_CONCURRENT_LOADS`: sync loads in flight at once (one slot per load group).
    static let maxConcurrentLoads = 4
    /// Loads below ``SyncPriority/interactive`` use at most this many, so P0 always has a slot.
    static let maxNonInteractiveLoads = 3
    /// ``SyncPriority/secondary`` and ``SyncPriority/background`` together use at most this many.
    static let maxSecondaryAndBackgroundLoads = 2
    /// ``SyncPriority/background`` uses at most this many; P0 preempts it.
    static let maxBackgroundLoads = 1
    /// `SECONDARY_DEFER_MAX_MS`: P2 loads wait for the focused transcript's first frame, at most this long.
    static let secondaryDeferMaxMs = 1_000
    /// `SILENCE_RESYNC_MS`: back from Grace, a lease whose last frame (heartbeats count) is older
    /// than this gets quiet confirm reads for the keys it covers.
    static let silenceResyncMs: Int64 = 20_000
    /// `GROUP_COLLECT_MS`: the first member of an idle load group waits this long for siblings
    /// registering with it, so they share one start (one connection-wide read).
    static let groupCollectMs = 50
    /// An `sse.parse.failed` asks for confirm reads of its lease's keys at most this often.
    static let parseFailureResyncMinIntervalMs: Int64 = 30_000
}

/// Load priority. Lower raw value runs first; FIFO within one priority.
nonisolated enum SyncPriority: Int, Comparable, Sendable, CaseIterable {
    /// P0: the focused transcript's tail, manual refresh, load more, post-send reload.
    case interactive = 0
    /// P1: statuses and lists of visible projects; the focused directory's permissions and questions.
    case visible = 1
    /// P2: other visible transcripts, todos, other directories' permissions and questions.
    case secondary = 2
    /// P3: split-turn backfill, prefetch, revalidation. Preemptible.
    case background = 3

    static func < (lhs: SyncPriority, rhs: SyncPriority) -> Bool {
        lhs.rawValue < rhs.rawValue
    }

    /// The priority a key has when nothing promotes it.
    static func defaultFor(_ key: ProjectionKey, focusedDirectory: String?) -> SyncPriority {
        switch key {
        case .sessionList, .sessionStatuses:
            .visible
        case let .permissions(directory), let .questions(directory):
            directory == focusedDirectory ? .visible : .secondary
        case .todos, .transcript:
            .secondary
        }
    }
}

/// How a registered key loads. `group`: keys in one group start together and take one slot
/// (connection-wide v2 statuses, where one request answers every project).
nonisolated struct LoadSpec: Equatable, Sendable {
    var priority: SyncPriority?
    var group: String?

    init(priority: SyncPriority? = nil, group: String? = nil) {
        self.priority = priority
        self.group = group
    }
}

/// Uniform random numbers in [0, 1); injected so retry jitter is deterministic in tests.
nonisolated protocol SyncRandom: Sendable {
    func unit() -> Double
}

nonisolated struct SystemSyncRandom: SyncRandom {
    func unit() -> Double { Double.random(in: 0 ..< 1) }
}

/// REST retry: 0.5, 1, 2, 4, 8 s (cap 8 s), each ±20%. Same values on Android.
nonisolated enum SyncRetryBackoff {
    static let initialMs = 500
    static let capMs = 8_000
    static let jitterFraction = 0.2

    /// The delay before attempt `attempt + 1`, without jitter (`attempt` counts failures, from 1).
    static func baseDelayMs(attempt: Int) -> Int {
        let exponent = min(max(attempt - 1, 0), 4)
        return min(capMs, initialMs << exponent)
    }

    /// `baseDelayMs` spread by ±``jitterFraction`` with `random`.
    static func delayMs(attempt: Int, random: any SyncRandom) -> Int {
        let base = Double(baseDelayMs(attempt: attempt))
        let spread = (random.unit() * 2 - 1) * jitterFraction
        return max(0, Int((base * (1 + spread)).rounded()))
    }
}

/// HTTP failures that retrying cannot fix: the key stays stale until something asks again.
nonisolated enum SyncFailureClassifier {
    static func isTerminal(_ error: Error) -> Bool {
        guard let status = httpStatus(error) else { return false }
        return status == 401 || status == 403 || status == 404
    }

    static func httpStatus(_ error: Error) -> Int? {
        switch error {
        case let SessionError.http(statusCode, _): statusCode
        case let MessageError.http(statusCode, _): statusCode
        case let MessagesAPIError.httpStatus(statusCode, _): statusCode
        case let SessionsAPIError.httpStatus(statusCode, _): statusCode
        default: nil
        }
    }
}
