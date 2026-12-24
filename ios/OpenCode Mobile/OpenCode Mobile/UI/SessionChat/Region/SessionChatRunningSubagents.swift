import Foundation

/// Sessions below the open one that count as running subagents (#1353): their own run is
/// active, or they or a session below them own a running background job. Reads the part of the
/// session tree that needs. Empty while the server reports no jobs (v1, no route, a failed
/// read), so the rows then come from the transcript alone.
@MainActor
final class SessionChatRunningSubagents {
    typealias SessionsReader = @Sendable (_ sessionID: String) async throws -> [Session]
    typealias SessionReader = @Sendable (_ sessionID: String) async throws -> Session

    var onChange: (() -> Void)?

    private(set) var state: [SessionChatRunningSubagent] = []

    private var sessionID: String
    private let jobRepository: any SessionJobRepository
    private let listChildSessions: SessionsReader
    private let getSession: SessionReader
    private var jobs: SessionRunningJobs?
    private var busySessionIDs: Set<String> = []
    /// What was read of the session tree, by session id.
    private var sessions: [String: Session] = [:]
    /// Sessions that could not be read; tried again after the next job list.
    private var unreadable: Set<String> = []
    /// The job list revision the open session's children were read for.
    private var childrenRevision: Int?
    private var tree: RunningSubagentTree?
    private var jobsTask: Task<Void, Never>?
    private var readTask: Task<Void, Never>?

    init(
        sessionID: String,
        jobRepository: any SessionJobRepository,
        listChildSessions: @escaping SessionsReader,
        getSession: @escaping SessionReader
    ) {
        self.sessionID = sessionID
        self.jobRepository = jobRepository
        self.listChildSessions = listChildSessions
        self.getSession = getSession
    }

    func start() {
        guard jobsTask == nil, !OptimisticSessionCreate.isPlaceholder(sessionID) else { return }
        childrenRevision = nil
        let updates = jobRepository.runningJobs(sessionID: sessionID)
        jobsTask = Task { [weak self] in
            for await jobs in updates {
                guard !Task.isCancelled else { return }
                self?.apply(jobs)
            }
        }
    }

    func stop() {
        jobsTask?.cancel()
        jobsTask = nil
        readTask?.cancel()
        readTask = nil
    }

    func rebind(sessionID: String) {
        guard sessionID != self.sessionID else { return }
        stop()
        self.sessionID = sessionID
        jobs = nil
        sessions = [:]
        unreadable = []
        recompute()
    }

    /// The sessions whose own run is active. The screen calls this while it publishes, so it
    /// does not call `onChange` itself.
    func setBusy(_ ids: Set<String>) {
        guard ids != busySessionIDs else { return }
        busySessionIDs = ids
        recompute()
        readTreeIfNeeded()
    }

    private func apply(_ jobs: SessionRunningJobs?) {
        self.jobs = jobs
        recomputeAndNotify()
        readTreeIfNeeded()
    }

    private func recomputeAndNotify() {
        let before = state
        recompute()
        if state != before { onChange?() }
    }

    private func recompute() {
        guard let jobs else {
            tree = nil
            state = []
            return
        }
        let tree = RunningSubagentTree(
            openSessionID: sessionID,
            jobs: jobs.jobs,
            busySessionIDs: busySessionIDs,
            parents: sessions.mapValues(\.parentID)
        )
        self.tree = tree
        state = tree.running
            .map { id in
                let session = sessions[id]
                let job = jobs.jobs.first { $0.childSessionID == id }
                let title = session.flatMap { $0.title.isEmpty ? nil : $0.title }
                return SessionChatRunningSubagent(
                    sessionID: id,
                    parentID: tree.parents[id] ?? nil,
                    title: title ?? job?.description,
                    agentName: session?.agentName ?? job?.agentName,
                    startedAtMs: session?.createdAtEpochMs
                )
            }
            .sorted { ($0.startedAtMs ?? .max, $0.sessionID) < ($1.startedAtMs ?? .max, $1.sessionID) }
    }

    private func readTreeIfNeeded() {
        guard readTask == nil, jobsTask != nil, jobs != nil else { return }
        readTask = Task { [weak self] in await self?.readTree() }
    }

    /// Reads the open session's children once per job list, then the parents still missing.
    private func readTree() async {
        while !Task.isCancelled, let revision = jobs?.revision {
            if childrenRevision != revision {
                unreadable = []
                let sessionID = sessionID
                let children = await read(sessionID, with: listChildSessions)
                guard !Task.isCancelled else { return }
                childrenRevision = revision
                for child in children { sessions[child.id] = child }
            } else if let id = tree?.unknown.subtracting(unreadable).first {
                let read = await read(id) { [getSession] in [try await getSession($0)] }
                guard !Task.isCancelled else { return }
                if let session = read.first { sessions[id] = session } else { unreadable.insert(id) }
            } else {
                break
            }
            recomputeAndNotify()
        }
        if !Task.isCancelled { readTask = nil }
    }

    private func read(_ id: String, with request: SessionsReader) async -> [Session] {
        do {
            return try await request(id)
        } catch {
            if !Task.isCancelled {
                DiagnosticLog.warning(.chat, "subagent tree read failed session=\(id) cause=\(type(of: error))")
            }
            return []
        }
    }
}
