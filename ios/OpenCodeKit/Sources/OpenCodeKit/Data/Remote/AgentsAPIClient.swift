import Foundation

public nonisolated enum AgentsAPIError: Error {
    case invalidResponse
    case httpStatus(Int, String?)
    case noActiveConnection
}

public nonisolated struct AgentsAPIClient: Sendable {
    private let connectionProvider: @Sendable () -> ServerConnection?
    private let resolveURLSession: @Sendable () -> URLSession
    private let decoder = JSONDecoder()

    public init(
        connectionProvider: @escaping @Sendable () -> ServerConnection?,
        urlSession: URLSession? = nil
    ) {
        self.connectionProvider = connectionProvider
        self.resolveURLSession = OpenCodeURLSessions.restResolver(injected: urlSession)
    }

    public func resolvedURLSession() -> URLSession {
        resolveURLSession()
    }

    public func listAgents(directory: String? = nil) async throws -> [AgentDTO] {
        try await get(path: "agent", directory: directory)
    }

    public func listAgentsV2(directory: String? = nil) async throws -> [V2AgentDTO] {
        let envelope: APIListEnvelope<V2AgentDTO> = try await get(
            path: "api/agent",
            locationDirectory: directory
        )
        return envelope.data
    }

    /// v2 `PATCH /api/experimental/config {agents: {<id>: {model}}}`: sets the agent's default
    /// model in the global config, or clears it with `nil`. Answers 204.
    public func setAgentModelV2(agentID: String, model: String?) async throws {
        var request = try requireConnection().authorizedRequest(path: "api/experimental/config", method: "PATCH")
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.httpBody = try JSONSerialization.data(
            withJSONObject: ["agents": [agentID: ["model": model.map { $0 as Any } ?? NSNull()]]],
            options: [.sortedKeys]
        )
        _ = try await data(for: request)
    }

    private func requireConnection() throws -> ServerConnection {
        guard let connection = connectionProvider() else {
            throw AgentsAPIError.noActiveConnection
        }
        return connection
    }

    private func get<T: Decodable>(
        path: String,
        directory: String? = nil,
        locationDirectory: String? = nil
    ) async throws -> T {
        let data = try await data(
            for: try requireConnection().authorizedRequest(
                path: path,
                directory: directory,
                locationDirectory: locationDirectory
            )
        )
        return try decoder.decode(T.self, from: data)
    }

    private func data(for request: URLRequest) async throws -> Data {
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
            throw AgentsAPIError.invalidResponse
        }
        OpenCodeAPITrace.finish(request, statusCode: http.statusCode, startedAt: startedAt)
        guard (200 ..< 300).contains(http.statusCode) else {
            let message = String(data: data, encoding: .utf8)
            throw AgentsAPIError.httpStatus(http.statusCode, message)
        }
        return data
    }
}
