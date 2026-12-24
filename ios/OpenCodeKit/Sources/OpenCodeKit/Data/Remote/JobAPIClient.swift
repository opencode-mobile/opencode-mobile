import Foundation

/// v2 `Job.Info`: one background job (`GET /api/experimental/job`, `experimental.job.updated`).
/// Only the fields the app reads; every `kind` shares them, known or not.
public nonisolated struct JobInfoDTO: Decodable, Sendable, Equatable {
    public let id: String
    /// `shell`, `subagent`, `image`, `video` or `codemode`.
    public let kind: String
    /// The session that owns the job; for a `subagent` job, the session that started it.
    public let sessionID: String
    /// `running`, `completed`, `error` or `cancelled`.
    public let status: String
    /// `subagent` only: the session the job runs.
    public let childSessionID: String?
    /// `subagent` only.
    public let agent: String?
    /// `subagent` only: what it was asked to do.
    public let description: String?

    public init(
        id: String,
        kind: String,
        sessionID: String,
        status: String,
        childSessionID: String? = nil,
        agent: String? = nil,
        description: String? = nil
    ) {
        self.id = id
        self.kind = kind
        self.sessionID = sessionID
        self.status = status
        self.childSessionID = childSessionID
        self.agent = agent
        self.description = description
    }
}

public nonisolated enum JobAPIError: Error, Equatable {
    case invalidResponse
    case httpStatus(Int)
    case noActiveConnection
}

/// v2 background jobs (`/api/experimental/job`). v1 has no job routes.
public nonisolated struct JobAPIClient: Sendable {
    private let connectionProvider: @Sendable () -> ServerConnection?
    private let resolveURLSession: @Sendable () -> URLSession

    public init(
        connectionProvider: @escaping @Sendable () -> ServerConnection?,
        urlSession: URLSession? = nil
    ) {
        self.connectionProvider = connectionProvider
        self.resolveURLSession = OpenCodeURLSessions.restResolver(injected: urlSession)
    }

    /// Running background jobs of `sessionID` and every session below it.
    public func listRunning(sessionID: String) async throws -> [JobInfoDTO] {
        guard let connection = connectionProvider() else { throw JobAPIError.noActiveConnection }
        let request = connection.authorizedRequest(path: "api/experimental/job").appendingQueryItems([
            URLQueryItem(name: "sessionID", value: sessionID),
            URLQueryItem(name: "descendants", value: "true"),
            URLQueryItem(name: "status", value: "running"),
        ])
        let startedAt = OpenCodeAPITrace.start(request)
        let data: Data
        let response: URLResponse
        do {
            (data, response) = try await resolveURLSession().data(for: request)
        } catch {
            OpenCodeAPITrace.failure(request, error: error, startedAt: startedAt)
            throw error
        }
        guard let http = response as? HTTPURLResponse else {
            OpenCodeAPITrace.invalidResponse(request, startedAt: startedAt)
            throw JobAPIError.invalidResponse
        }
        OpenCodeAPITrace.finish(request, statusCode: http.statusCode, startedAt: startedAt)
        guard (200 ..< 300).contains(http.statusCode) else { throw JobAPIError.httpStatus(http.statusCode) }
        // Not `APIListEnvelope`: an answer without `data` is a failure here, not "no jobs".
        return try JSONDecoder().decode(APIDataEnvelope<[JobInfoDTO]>.self, from: data).data
    }
}
