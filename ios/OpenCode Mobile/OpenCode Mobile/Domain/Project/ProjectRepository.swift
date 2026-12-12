import Foundation

protocol ProjectRepository: Sendable {
    func probeServer() async throws
    func listProjects() async throws -> [Project]
    func getCurrentProject(directory: String?) async throws -> Project
}

struct UnavailableProjectRepository: ProjectRepository {
    func probeServer() async throws {}
    func listProjects() async throws -> [Project] { [] }
    func getCurrentProject(directory: String?) async throws -> Project {
        Project(id: "", worktree: directory ?? "", displayName: "")
    }
}

struct DefaultProjectRepository: ProjectRepository, Sendable {
    private let api: ProjectsAPIClient
    private let adapter: ProjectDomainAdapter
    private let activeConnectionManager: ActiveConnectionManager?
    /// v2 locations shared with the session list (#1263), so project resolution sends no
    /// `GET /api/location` the list already made. Nil reads the server every time.
    private let locations: V2LocationCache?
    private let connectionIdentity: @Sendable () -> String

    init(
        api: ProjectsAPIClient,
        adapter: ProjectDomainAdapter,
        activeConnectionManager: ActiveConnectionManager? = nil,
        locations: V2LocationCache? = nil,
        connectionIdentity: @escaping @Sendable () -> String = { "" }
    ) {
        self.api = api
        self.adapter = adapter
        self.activeConnectionManager = activeConnectionManager
        self.locations = locations
        self.connectionIdentity = connectionIdentity
    }

    func probeServer() async throws {
        do {
            if let manager = activeConnectionManager {
                _ = try await manager.probeActive()
            } else {
                let detected = try await api.detectProtocol()
                DiagnosticLog.info(.connection, "protocol=\(detected.wireValue)")
            }
        } catch {
            throw adapter.mapProbeError(error)
        }
    }

    func listProjects() async throws -> [Project] {
        try await run {
            if await activeConnectionManager?.currentProtocolOrProbe() == .v2 {
                do {
                    return try await api.listProjectsV2().map(adapter.project)
                } catch is CancellationError {
                    throw CancellationError()
                } catch {
                    // Servers detected as v2 may not serve `/api/project` (it falls through to
                    // the web UI); the unprefixed list is still there.
                    DiagnosticLog.info(.connection, "api/project unavailable; using /project")
                }
            }
            return try await api.listProjects().map(adapter.project)
        }
    }

    func getCurrentProject(directory: String?) async throws -> Project {
        try await run {
            if await activeConnectionManager?.currentProtocolOrProbe() == .v2 {
                guard let locations, let directory else {
                    return adapter.project(from: try await api.getCurrentProjectV2(directory: directory))
                }
                let api = api
                let location: V2LocationInfoDTO
                do {
                    location = try await locations.location(connection: connectionIdentity(), directory: directory) {
                        try await api.locationV2(directory: directory)
                    }
                } catch is V2LocationCache.LocationUnavailable {
                    throw ProjectsAPIError.invalidResponse
                }
                return adapter.project(from: try ProjectsAPIClient.currentProject(from: location))
            }
            return adapter.project(from: try await api.getCurrentProject(directory: directory))
        }
    }

    private func run<T>(_ work: () async throws -> T) async throws -> T {
        do {
            return try await work()
        } catch {
            throw adapter.mapProbeError(error)
        }
    }
}
