import Foundation

/// The running background jobs below one session.
nonisolated struct SessionRunningJobs: Equatable, Sendable {
    var jobs: [RunningJob]
    /// Goes up with every list the server answered, so readers can retry what failed before it.
    var revision: Int
}

nonisolated protocol SessionJobRepository: Sendable {
    /// Running background jobs of `sessionID` and every session below it, live while iterated.
    /// Events are not filtered by session, so a job of an unrelated session can be among them.
    /// Nil while the server cannot say: v1, a v2 release without the route, or a failed read.
    func runningJobs(sessionID: String) -> AsyncStream<SessionRunningJobs?>
}

/// No job data. Screen Model tests and previews use this when they do not pass a repository.
nonisolated struct UnavailableSessionJobRepository: SessionJobRepository {
    func runningJobs(sessionID _: String) -> AsyncStream<SessionRunningJobs?> {
        AsyncStream { $0.finish() }
    }
}

/// `GET /api/experimental/job` on start and on every stream (re)connect, which a return to the
/// foreground causes too, and `experimental.job.updated` in between.
nonisolated struct DefaultSessionJobRepository: SessionJobRepository {
    private static let reconnectEvents: Set<String> = ["server.connected", "stream.reconnected"]

    private let api: JobAPIClient
    private let eventStream: any ForegroundEventStream
    private let isV2: @Sendable () async -> Bool

    init(api: JobAPIClient, eventStream: any ForegroundEventStream, isV2: @escaping @Sendable () async -> Bool) {
        self.api = api
        self.eventStream = eventStream
        self.isV2 = isV2
    }

    init(api: JobAPIClient, eventStream: any ForegroundEventStream, activeConnectionManager: ActiveConnectionManager) {
        self.init(api: api, eventStream: eventStream) {
            await activeConnectionManager.currentProtocolOrProbe() == .v2
        }
    }

    func runningJobs(sessionID: String) -> AsyncStream<SessionRunningJobs?> {
        AsyncStream { continuation in
            let task = Task {
                // Subscribe first: events sent while the list loads apply after its answer.
                let events = eventStream.events()
                var revision = 0
                func refreshed() async -> SessionRunningJobs? {
                    guard let jobs = await list(sessionID: sessionID) else { return nil }
                    revision += 1
                    return SessionRunningJobs(jobs: jobs, revision: revision)
                }
                var known = await refreshed()
                continuation.yield(known)
                for await event in events {
                    if Task.isCancelled { break }
                    let before = known
                    if Self.reconnectEvents.contains(event.type) {
                        known = await refreshed()
                    } else if let update = Self.update(from: event) {
                        if let held = known {
                            known = SessionRunningJobs(jobs: held.jobs.applying(update), revision: held.revision)
                        } else if case .running(let job) = update {
                            // A server that announces a job has jobs, whatever happened to the list.
                            known = SessionRunningJobs(jobs: [job], revision: revision)
                        }
                    }
                    if known != before { continuation.yield(known) }
                }
                continuation.finish()
            }
            continuation.onTermination = { _ in task.cancel() }
        }
    }

    /// Nil, dropping what was held, when the server is v1, has no job route, or the read failed.
    private func list(sessionID: String) async -> [RunningJob]? {
        guard await isV2() else { return nil }
        do {
            let jobs = try await api.listRunning(sessionID: sessionID).compactMap(RunningJobAdapter.job(from:))
            DiagnosticLog.info(.chat, "jobs refresh success session=\(sessionID) running=\(jobs.count)")
            return jobs
        } catch {
            guard !Task.isCancelled else { return nil }
            DiagnosticLog.warning(.chat, "jobs refresh failed session=\(sessionID) cause=\(Self.logCause(error))")
            return nil
        }
    }

    private static func update(from event: OpencodeEvent) -> RunningJobUpdate? {
        guard event.type == RunningJobAdapter.updatedEvent,
              let info = event.rawProperties?["info"]?.dictionaryValue,
              let id = info["id"]?.stringValue,
              let kind = info["kind"]?.stringValue,
              let sessionID = info["sessionID"]?.stringValue,
              let status = info["status"]?.stringValue
        else { return nil }
        return RunningJobAdapter.update(from: JobInfoDTO(
            id: id,
            kind: kind,
            sessionID: sessionID,
            status: status,
            childSessionID: info["childSessionID"]?.stringValue,
            agent: info["agent"]?.stringValue,
            description: info["description"]?.stringValue
        ))
    }

    /// An HTTP status or the error's type: its message can carry server text or an address.
    private static func logCause(_ error: any Error) -> String {
        if case JobAPIError.httpStatus(let status) = error { return "HTTP_\(status)" }
        return String(describing: type(of: error))
    }
}
