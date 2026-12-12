import Foundation

nonisolated struct LiveConnectionConfig: Equatable, Sendable {
    struct Identity: Equatable, Hashable, Sendable {
        let profileID: String
        let connectionIdentity: String
        let serverProtocol: ServerProtocol
        let credentialFingerprint: String

        init(
            profileID: String,
            connectionIdentity: String,
            serverProtocol: ServerProtocol,
            credentialFingerprint: String = ""
        ) {
            self.profileID = profileID
            self.connectionIdentity = connectionIdentity
            self.serverProtocol = serverProtocol
            self.credentialFingerprint = credentialFingerprint
        }
    }

    let profileID: String
    let connectionIdentity: String
    let serverProtocol: ServerProtocol
    let directories: [String]
    let credentialFingerprint: String

    init(
        profileID: String,
        connectionIdentity: String,
        serverProtocol: ServerProtocol,
        directories: [String],
        credentialFingerprint: String = ""
    ) {
        self.profileID = profileID
        self.connectionIdentity = connectionIdentity
        self.serverProtocol = serverProtocol
        self.directories = directories
        self.credentialFingerprint = credentialFingerprint
    }

    var identity: Identity {
        Identity(
            profileID: profileID,
            connectionIdentity: connectionIdentity,
            serverProtocol: serverProtocol,
            credentialFingerprint: credentialFingerprint
        )
    }

    func with(serverProtocol: ServerProtocol) -> LiveConnectionConfig {
        LiveConnectionConfig(
            profileID: profileID,
            connectionIdentity: connectionIdentity,
            serverProtocol: serverProtocol,
            directories: directories,
            credentialFingerprint: credentialFingerprint
        )
    }
}

nonisolated struct LiveConnectionSnapshot: Equatable, Sendable {
    var config: LiveConnectionConfig? = nil
    var generation: UInt64 = 0
    var connectionState: EventStreamConnectionState = .idle
    var requiredTargets: [String] = []
    var liveTargets: [String] = []
}

/// Transport authority for foreground SSE. `ForegroundEventStream` stays the
/// caller-facing occupancy seam; this snapshot is what later phases query.
nonisolated protocol LiveConnection: ForegroundEventStream {
    var snapshot: LiveConnectionSnapshot { get }
    func snapshotUpdates() -> AsyncStream<LiveConnectionSnapshot>
    /// Milliseconds since the live lease `targetKey` last delivered a frame (heartbeats count);
    /// nil when it is not live or unknown.
    func lastFrameAgeMs(targetKey: String) -> Int64?
}

extension LiveConnection {
    func lastFrameAgeMs(targetKey _: String) -> Int64? { nil }
}

extension LiveConnectionSnapshot {
    nonisolated var isReachable: Bool {
        connectionState == .connecting
            || connectionState == .connected
            || connectionState == .reconnecting
    }

    /// Every required SSE lease is actually up. Connecting/Reconnecting are not live.
    nonisolated var isFullyLive: Bool {
        !requiredTargets.isEmpty && requiredTargets.allSatisfy { liveTargets.contains($0) }
    }

    /// The lease covering state read for `directory` is live (see `SseSubscribeTargets.covering`).
    nonisolated func isCoveredLive(directory: String) -> Bool {
        guard let target = SseSubscribeTargets.coveringKey(requiredKeys: requiredTargets, directory: directory) else {
            return false
        }
        return liveTargets.contains(target)
    }
}

/// REST may run: the app is not stopped and the stream does not report rejected credentials.
/// `Grace` counts (the stream is still up by design). SSE liveness is never required: a key
/// loaded before its lease went live is confirmed later (see `LeaseCoverage`).
nonisolated func canAttemptRest(
    occupancy: StreamOccupancy,
    snapshot: LiveConnectionSnapshot,
    pathReady: Bool = true
) -> Bool {
    occupancy != .stopped && pathReady && snapshot.connectionState != .authFailed
}

extension ForegroundEventStream {
    func asLiveConnection() -> any LiveConnection {
        if let live = self as? any LiveConnection {
            return live
        }
        return AdaptedLiveConnection(stream: self)
    }
}

nonisolated final class AdaptedLiveConnection: LiveConnection, @unchecked Sendable {
    private let stream: any ForegroundEventStream

    init(stream: any ForegroundEventStream) {
        self.stream = stream
    }

    var connectionState: EventStreamConnectionState { stream.connectionState }

    func connectionStateUpdates() -> AsyncStream<EventStreamConnectionState> {
        stream.connectionStateUpdates()
    }

    func events() -> AsyncStream<OpencodeEvent> {
        stream.events()
    }

    func start() { stream.start() }

    func stop() async { await stream.stop() }

    func onReconnectWake() { stream.onReconnectWake() }

    var snapshot: LiveConnectionSnapshot {
        LiveConnectionSnapshot(connectionState: stream.connectionState)
    }

    func snapshotUpdates() -> AsyncStream<LiveConnectionSnapshot> {
        AsyncStream { continuation in
            continuation.yield(snapshot)
            continuation.finish()
        }
    }
}
