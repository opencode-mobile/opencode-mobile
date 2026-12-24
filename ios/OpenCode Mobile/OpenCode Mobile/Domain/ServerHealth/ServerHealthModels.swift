import Foundation

/// How the live connection to a server stood at a moment, as Server Health records it.
/// Raw values are the persisted strings and match Android.
nonisolated enum ServerHealthConnectionState: String, CaseIterable, Equatable, Sendable {
    case live
    case connecting
    case reconnecting
    case offline
    case authFailed
    /// Not measured: the app is in the background, the stream is stopped, or no profile is active.
    case stopped

    init(_ state: EventStreamConnectionState) {
        switch state {
        case .idle: self = .stopped
        case .connecting: self = .connecting
        case .connected: self = .live
        case .disconnected: self = .offline
        case .reconnecting: self = .reconnecting
        case .authFailed: self = .authFailed
        }
    }

    /// Time in these states counts as trouble in a bucket. `connecting` is neutral.
    var isTrouble: Bool {
        self == .reconnecting || self == .offline || self == .authFailed
    }
}

/// Why a check or a stream attempt failed. Raw values are the persisted strings and match Android.
nonisolated enum ServerHealthFailureCategory: String, CaseIterable, Equatable, Sendable {
    /// Transport errors that are not timeouts.
    case network
    /// Connect or request timeouts, and the SSE first-frame (handshake) timeout.
    case timeout
    /// The idle watchdog fired: no heartbeat or data for 45 s.
    case heartbeat
    /// HTTP 5xx, health said `healthy: false`, or the server ended the stream.
    case server
    /// HTTP 401 or 403.
    case auth
    /// Any other HTTP status, or a body that does not decode.
    case other
}

/// What a failed check or live-updates attempt asked for and what came back. Identifiers and
/// error text only: never a body, a header, or a credential. Persisted as JSON with the keys
/// `request`, `status` and `error`, the same on Android.
nonisolated struct ServerHealthFailureDetail: Equatable, Sendable, Codable {
    /// In UTF-16 units, as on Android.
    static let maxErrorLength = 300
    /// Ends error text that was cut, within `maxErrorLength`.
    static let cutMark = "…"

    /// Method and path, such as "GET /api/info".
    let request: String?
    let httpStatus: Int?
    /// One line of transport error text, with credentials stripped.
    let error: String?

    private enum CodingKeys: String, CodingKey {
        case request
        case httpStatus = "status"
        case error
    }

    init(request: String? = nil, httpStatus: Int? = nil, error: String? = nil) {
        self.request = request
        self.httpStatus = httpStatus
        self.error = error.flatMap(Self.cleaned)
    }

    /// The path only: a query can carry a project directory.
    static func request(path: String) -> String {
        "GET /" + path.prefix { $0 != "?" && $0 != "#" }.drop { $0 == "/" }
    }

    /// "NSURLErrorDomain:-1001: The request timed out." English like the rest of a copied
    /// report, so never `localizedDescription`, which follows the device language. Errors without
    /// a text here keep their domain and code.
    static func errorText(_ error: Error) -> String {
        if let handshake = error as? SseHandshakeError {
            return "SseHandshakeError: \(handshake.reason.rawValue)"
        }
        var nsError = error as NSError
        if nsError.domain != NSURLErrorDomain, let underlying = nsError.userInfo[NSUnderlyingErrorKey] as? NSError,
           underlying.domain == NSURLErrorDomain {
            nsError = underlying
        }
        let text: String? = switch nsError.domain {
        case NSURLErrorDomain: urlErrorTexts[nsError.code]
        case NSPOSIXErrorDomain: String(cString: strerror(Int32(clamping: nsError.code)))
        default: nil
        }
        return ["\(nsError.domain):\(nsError.code)", text].compactMap { $0 }.joined(separator: ": ")
    }

    private static let urlErrorTexts: [Int: String] = [
        NSURLErrorBadURL: "Bad URL",
        NSURLErrorTimedOut: "The request timed out.",
        NSURLErrorCannotFindHost: "A server with the specified hostname could not be found.",
        NSURLErrorCannotConnectToHost: "Could not connect to the server.",
        NSURLErrorNetworkConnectionLost: "The network connection was lost.",
        NSURLErrorDNSLookupFailed: "The host name could not be looked up.",
        NSURLErrorNotConnectedToInternet: "The Internet connection appears to be offline.",
        NSURLErrorBadServerResponse: "The server's response was not valid.",
        NSURLErrorCannotParseResponse: "The response could not be parsed.",
        NSURLErrorInternationalRoamingOff: "International roaming is off.",
        NSURLErrorDataNotAllowed: "Mobile data is not allowed.",
        NSURLErrorAppTransportSecurityRequiresSecureConnection: "App Transport Security requires a secure connection.",
        NSURLErrorSecureConnectionFailed: "A secure connection could not be made.",
        NSURLErrorServerCertificateHasBadDate: "The server certificate has expired or is not valid yet.",
        NSURLErrorServerCertificateUntrusted: "The server certificate is not trusted.",
        NSURLErrorServerCertificateHasUnknownRoot: "The server certificate has an unknown root.",
        NSURLErrorServerCertificateNotYetValid: "The server certificate is not valid yet."
    ]

    var isEmpty: Bool {
        request == nil && httpStatus == nil && error == nil
    }

    /// The stored form; nil when there is nothing to store.
    var encoded: String? {
        guard !isEmpty else { return nil }
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.sortedKeys, .withoutEscapingSlashes]
        guard let data = try? encoder.encode(self) else { return nil }
        return String(data: data, encoding: .utf8)
    }

    /// Nil for nil, for text that is not a stored detail, and for an empty one.
    static func decode(_ raw: String?) -> ServerHealthFailureDetail? {
        guard let raw, let data = raw.data(using: .utf8),
              let detail = try? JSONDecoder().decode(ServerHealthFailureDetail.self, from: data),
              !detail.isEmpty
        else { return nil }
        return detail
    }

    /// The stored form of a failure row. `count` and `first` are absent on a single failure.
    private struct StoredRun: Codable {
        let count: Int?
        let error: String?
        let first: Int64?
        let request: String?
        let status: Int?
    }

    /// The stored form of `run`, recorded at `atMs`.
    fileprivate static func encodeRun(_ run: ServerHealthFailureRun, atMs: Int64) -> String? {
        guard run.count > 1 else { return run.detail?.encoded }
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.sortedKeys, .withoutEscapingSlashes]
        let stored = StoredRun(
            count: run.count,
            error: run.detail?.error,
            first: run.firstAtMs == atMs ? nil : run.firstAtMs,
            request: run.detail?.request,
            status: run.detail?.httpStatus
        )
        guard let data = try? encoder.encode(stored) else { return nil }
        return String(data: data, encoding: .utf8)
    }

    fileprivate static func decodeRun(_ raw: String?, atMs: Int64) -> ServerHealthFailureRun {
        let stored = raw.flatMap { try? JSONDecoder().decode(StoredRun.self, from: Data($0.utf8)) }
        return ServerHealthFailureRun(detail: decode(raw), count: stored?.count ?? 1, firstAtMs: stored?.first ?? atMs)
    }

    private static func cleaned(_ text: String) -> String? {
        let oneLine = text
            .split(whereSeparator: \.isNewline)
            .map { $0.trimmingCharacters(in: .whitespaces) }
            .filter { !$0.isEmpty }
            .joined(separator: " ")
        // A URL keeps nothing from its query or fragment on: either can carry a project directory.
        let withoutQueries = oneLine.replacingOccurrences(
            of: #"(\b[A-Za-z][A-Za-z0-9+.-]*://[^\s"'<>?#]*)[?#][^\s"'<>]*"#,
            with: "$1",
            options: .regularExpression
        )
        let redacted = DiagnosticLogRedactor.redact(withoutQueries)
        guard !redacted.isEmpty else { return nil }
        guard redacted.utf16.count > maxErrorLength else { return redacted }
        // By whole characters, so never inside an emoji.
        var length = cutMark.utf16.count
        let kept = redacted.prefix { character in
            length += character.utf16.count
            return length <= maxErrorLength
        }
        return kept + cutMark
    }
}

/// Failed live-updates attempts of one kind that share a recorded row; the row's time is the last one's.
nonisolated struct ServerHealthFailureRun: Equatable, Sendable {
    /// The latest attempt's.
    let detail: ServerHealthFailureDetail?
    let count: Int
    let firstAtMs: Int64
}

/// One health check against the server. Exactly one of `latencyMs` and `failure` is set.
nonisolated struct ServerHealthPing: Equatable, Sendable {
    let profileID: String
    let atMs: Int64
    let latencyMs: Int?
    let failure: ServerHealthFailureCategory?
    let pid: Int?
    let version: String?
    /// Failed checks only, and nil on checks recorded before details were kept.
    let detail: ServerHealthFailureDetail?

    init(
        profileID: String,
        atMs: Int64,
        latencyMs: Int?,
        failure: ServerHealthFailureCategory?,
        pid: Int?,
        version: String?,
        detail: ServerHealthFailureDetail? = nil
    ) {
        self.profileID = profileID
        self.atMs = atMs
        self.latencyMs = latencyMs
        self.failure = failure
        self.pid = pid
        self.version = version
        self.detail = detail
    }

    static func success(profileID: String, atMs: Int64, latencyMs: Int, pid: Int? = nil, version: String? = nil) -> ServerHealthPing {
        ServerHealthPing(profileID: profileID, atMs: atMs, latencyMs: latencyMs, failure: nil, pid: pid, version: version)
    }

    static func failed(
        profileID: String,
        atMs: Int64,
        failure: ServerHealthFailureCategory,
        detail: ServerHealthFailureDetail? = nil
    ) -> ServerHealthPing {
        ServerHealthPing(profileID: profileID, atMs: atMs, latencyMs: nil, failure: failure, pid: nil, version: nil, detail: detail)
    }
}

nonisolated enum ServerHealthEventKind: String, CaseIterable, Equatable, Sendable {
    /// `value` is a `ServerHealthConnectionState` raw value.
    case state
    /// `value` is a `ServerHealthFailureCategory` raw value; live-updates failures only.
    /// `detail` is an encoded `ServerHealthFailureRun`.
    case failure
    /// `value` is the new version or ""; `detail` is the previous version.
    case restart
}

nonisolated struct ServerHealthEvent: Equatable, Sendable {
    let profileID: String
    let atMs: Int64
    let kind: ServerHealthEventKind
    let value: String
    let detail: String?

    init(profileID: String, atMs: Int64, kind: ServerHealthEventKind, value: String, detail: String? = nil) {
        self.profileID = profileID
        self.atMs = atMs
        self.kind = kind
        self.value = value
        self.detail = detail
    }

    static func state(_ state: ServerHealthConnectionState, profileID: String, atMs: Int64) -> ServerHealthEvent {
        ServerHealthEvent(profileID: profileID, atMs: atMs, kind: .state, value: state.rawValue)
    }

    static func failure(
        _ category: ServerHealthFailureCategory,
        detail: ServerHealthFailureDetail? = nil,
        profileID: String,
        atMs: Int64,
        count: Int = 1,
        firstAtMs: Int64? = nil
    ) -> ServerHealthEvent {
        let run = ServerHealthFailureRun(detail: detail, count: count, firstAtMs: firstAtMs ?? atMs)
        return ServerHealthEvent(
            profileID: profileID,
            atMs: atMs,
            kind: .failure,
            value: category.rawValue,
            detail: ServerHealthFailureDetail.encodeRun(run, atMs: atMs)
        )
    }

    static func restart(version: String?, previousVersion: String?, profileID: String, atMs: Int64) -> ServerHealthEvent {
        ServerHealthEvent(profileID: profileID, atMs: atMs, kind: .restart, value: version ?? "", detail: previousVersion)
    }

    var connectionState: ServerHealthConnectionState? {
        kind == .state ? ServerHealthConnectionState(rawValue: value) : nil
    }

    var failureCategory: ServerHealthFailureCategory? {
        kind == .failure ? ServerHealthFailureCategory(rawValue: value) : nil
    }

    var failureRun: ServerHealthFailureRun? {
        kind == .failure ? ServerHealthFailureDetail.decodeRun(detail, atMs: atMs) : nil
    }

    var failureDetail: ServerHealthFailureDetail? {
        failureRun?.detail
    }
}

/// The server process a successful check saw, for restart detection.
nonisolated struct ServerHealthProcessIdentity: Equatable, Sendable {
    let pid: Int?
    let version: String?
}

/// What the monitor knows right now about the active profile.
nonisolated struct ServerHealthLiveStatus: Equatable, Sendable {
    var profileID: String?
    var state: ServerHealthConnectionState
    /// Latency of the most recent check if it succeeded, else nil.
    var lastPingMs: Int?
    var lastVersion: String?
    var liveTargets: Int
    var requiredTargets: Int

    static let stopped = ServerHealthLiveStatus(
        profileID: nil,
        state: .stopped,
        lastPingMs: nil,
        lastVersion: nil,
        liveTargets: 0,
        requiredTargets: 0
    )
}

nonisolated enum ServerHealthRange: String, CaseIterable, Equatable, Hashable, Sendable {
    case hour
    case day
    case week

    var durationMs: Int64 {
        switch self {
        case .hour: 60 * 60_000
        case .day: 24 * 60 * 60_000
        case .week: 7 * 24 * 60 * 60_000
        }
    }

    var bucketCount: Int {
        switch self {
        case .hour: 60
        case .day: 96
        case .week: 84
        }
    }
}

nonisolated enum ServerHealthBucketCondition: String, Equatable, Sendable {
    case live
    case degraded
    case down
    case unobserved
}

nonisolated struct ServerHealthBucket: Equatable, Sendable {
    let startMs: Int64
    let endMs: Int64
    let medianMs: Int?
    let p95Ms: Int?
    let drops: Int
    let checks: Int
    let failedChecks: Int
    let condition: ServerHealthBucketCondition
}

nonisolated struct ServerHealthFailureCount: Equatable, Sendable {
    let category: ServerHealthFailureCategory
    let count: Int
}

nonisolated struct ServerHealthRestart: Equatable, Sendable {
    let atMs: Int64
    let version: String?
    let previousVersion: String?
}

nonisolated struct ServerHealthReport: Equatable, Sendable {
    let range: ServerHealthRange
    let rangeStartMs: Int64
    let nowMs: Int64
    let observedMs: Int64
    let liveMs: Int64
    let uptimePercent: Double?
    let drops: Int
    let medianRecoveryMs: Int64?
    let meanTimeBetweenDropsMs: Int64?
    let checks: Int
    let failedChecks: Int
    let errorRatePercent: Double?
    let p50LatencyMs: Int?
    let p95LatencyMs: Int?
    let failuresByCategory: [ServerHealthFailureCount]
    let restarts: [ServerHealthRestart]
    let lastRestartAtMs: Int64?
    let buckets: [ServerHealthBucket]
    /// `buckets` without closed-app time: none at the ends, and one unobserved bucket per gap between.
    let openBuckets: [ServerHealthBucket]
    /// Newest first, at most `ServerHealthReportBuilder.activityLimit` lines.
    let activity: [ServerHealthActivityEntry]
    /// Lines in the range before the limit.
    let activityTotal: Int
    /// No checks and no events in the whole loaded window.
    let isEmpty: Bool
}

/// The Servers page summary under the active profile's card.
nonisolated struct ServerHealthQuickView: Equatable, Sendable {
    let state: ServerHealthConnectionState
    let currentPingMs: Int?
    let recentPings: [Int?]
    /// Over the last 24 hours.
    let uptimePercent: Double?
    /// Drops over the last 24 hours.
    let reconnects: Int
}

nonisolated enum ServerHealthRetention {
    static let windowMs: Int64 = 7 * 24 * 60 * 60_000
    static let pruneIntervalMs: Int64 = 60 * 60_000
}
