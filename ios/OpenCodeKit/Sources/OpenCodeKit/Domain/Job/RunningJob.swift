import Foundation

/// A background job that still runs on a v2 server: a shell, a subagent, a script.
public nonisolated struct RunningJob: Equatable, Sendable, Identifiable {
    public let id: String
    /// The session that started it.
    public let sessionID: String
    /// A subagent job's own session; nil for every other kind.
    public let childSessionID: String?
    public let agentName: String?
    public let description: String?

    public init(
        id: String,
        sessionID: String,
        childSessionID: String? = nil,
        agentName: String? = nil,
        description: String? = nil
    ) {
        self.id = id
        self.sessionID = sessionID
        self.childSessionID = childSessionID
        self.agentName = agentName
        self.description = description
    }

    /// The session whose work this is: a subagent job belongs to the child it runs.
    public var workSessionID: String { childSessionID ?? sessionID }
}

/// One `experimental.job.updated` event.
public nonisolated enum RunningJobUpdate: Equatable, Sendable {
    case running(RunningJob)
    /// Completed, failed, cancelled, or a status the app does not know.
    case ended(id: String)
}

public nonisolated enum RunningJobAdapter {
    public static let updatedEvent = "experimental.job.updated"

    /// Nil when the job no longer runs.
    public static func job(from dto: JobInfoDTO) -> RunningJob? {
        guard dto.status == "running" else { return nil }
        let isSubagent = dto.kind == "subagent"
        func subagentField(_ value: String?) -> String? {
            guard isSubagent, let value, !value.isEmpty else { return nil }
            return value
        }
        return RunningJob(
            id: dto.id,
            sessionID: dto.sessionID,
            childSessionID: subagentField(dto.childSessionID),
            agentName: subagentField(dto.agent),
            description: subagentField(dto.description)
        )
    }

    public static func update(from dto: JobInfoDTO) -> RunningJobUpdate {
        job(from: dto).map(RunningJobUpdate.running) ?? .ended(id: dto.id)
    }
}

public nonisolated extension [RunningJob] {
    /// The jobs after `update`: running adds or replaces, anything else removes.
    func applying(_ update: RunningJobUpdate) -> [RunningJob] {
        switch update {
        case .running(let job):
            guard contains(where: { $0.id == job.id }) else { return self + [job] }
            return map { $0.id == job.id ? job : $0 }
        case .ended(let id):
            return filter { $0.id != id }
        }
    }
}
