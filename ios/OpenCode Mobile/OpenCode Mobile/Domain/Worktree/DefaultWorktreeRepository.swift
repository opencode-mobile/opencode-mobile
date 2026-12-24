import Foundation

struct DefaultWorktreeRepository: WorktreeRepository {
    private let remote: any WorktreeRemote
    private let protocolProvider: @Sendable () async -> ServerProtocol
    /// Captures the server a create starts on, so its request cannot go to another one.
    private let pinConnection: (@Sendable () async throws -> PinnedServerConnection)?
    private let state = WorktreeProbeState()

    init(
        remote: any WorktreeRemote,
        protocolProvider: @escaping @Sendable () async -> ServerProtocol,
        pinConnection: (@Sendable () async throws -> PinnedServerConnection)? = nil
    ) {
        self.remote = remote
        self.protocolProvider = protocolProvider
        self.pinConnection = pinConnection
    }

    init(api: WorktreesAPIClient, activeConnectionManager: ActiveConnectionManager) {
        self.init(
            remote: api,
            protocolProvider: { await activeConnectionManager.currentProtocolOrProbe() },
            pinConnection: { try await activeConnectionManager.pinForSend() }
        )
    }

    func load(addedPath: String, projectID: String?) async -> WorktreeLoad {
        if await protocolProvider() == .v2 {
            return await loadV2(projectID)
        }
        return await loadV1(addedPath)
    }

    func loadRefreshed(addedPath: String, projectID: String?) async -> WorktreeLoad {
        let listed = await load(addedPath: addedPath, projectID: projectID)
        guard case let .loaded(_, listsSessions) = listed, !listsSessions, let projectID, !projectID.isEmpty else {
            return listed
        }
        guard await refresh(projectID: projectID) else { return listed }
        let refreshed = await refetch(projectID: projectID)
        switch refreshed {
        case .loaded, .failed:
            return refreshed
        default:
            return listed
        }
    }

    func refresh(projectID: String) async -> Bool {
        guard await protocolProvider() == .v2, !projectID.isEmpty else { return false }
        do {
            try await remote.refreshV2(projectID: projectID)
            return true
        } catch is CancellationError {
            return false
        } catch {
            return false
        }
    }

    func refetch(projectID: String) async -> WorktreeLoad {
        guard await protocolProvider() == .v2 else { return .unloaded }
        return await loadV2(projectID)
    }

    func onDisconnected() {
        state.onDisconnected()
    }

    func onConnection(key: String) {
        state.onConnection(key)
    }

    var canCreateWorktrees: Bool {
        !state.isStopped
    }

    func create(_ request: CreateWorktreeRequest) async throws -> CreatedWorktree {
        // The New session draft already pinned its whole send.
        guard let pinConnection, RequestConnectionPin.current == nil else { return try await send(request) }
        let pin: PinnedServerConnection
        do {
            pin = try await pinConnection()
        } catch {
            throw Self.createError(error)
        }
        return try await RequestConnectionPin.$current.withValue(pin.connection) { try await send(request) }
    }

    private func send(_ request: CreateWorktreeRequest) async throws -> CreatedWorktree {
        let trimmedName = request.name?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let name: String? = trimmedName.isEmpty ? nil : trimmedName
        let source = ServerPathPolicy.canonical(request.sourceDirectory)
        if await protocolProvider() == .v2 {
            let projectID = request.projectID?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            guard !projectID.isEmpty, projectID != HomeProjectGrouping.globalProjectID else {
                throw WorktreeCreateError(message: WorktreeCreateCopy.noCommitError, cause: "noProjectID")
            }
            do {
                let directory = ServerPathPolicy.canonical(
                    try await remote.createV2(projectID: projectID, from: source, name: name, branch: request.baseRef)
                )
                return CreatedWorktree(directory: directory, name: ServerPathPolicy.name(directory), branch: nil)
            } catch {
                throw Self.createError(error)
            }
        }
        let startedOn = state.currentKey
        do {
            let created = try await remote.createV1(directory: source, name: name)
            let directory = ServerPathPolicy.canonical(created.directory)
            let createdName = created.name.trimmingCharacters(in: .whitespacesAndNewlines)
            return CreatedWorktree(
                directory: directory,
                name: createdName.isEmpty ? ServerPathPolicy.name(directory) : createdName,
                branch: HomeProjectGrouping.usableBranch(created.branch)
            )
        } catch WorktreeRemoteError.http(404, _) {
            // No experimental worktree routes on this server: stop listing and creating, unless
            // another one is connected by now.
            if state.currentKey == startedOn { state.markStopped() }
            throw WorktreeCreateError(message: WorktreeCreateCopy.unsupportedError, cause: "HTTP 404")
        } catch {
            throw Self.createError(error)
        }
    }

    func baseBranches(directory: String) async throws -> [String] {
        guard await protocolProvider() == .v2 else { return [] }
        return try await remote.branchesV2(directory: ServerPathPolicy.canonical(directory))
    }

    func remove(_ request: RemoveWorktreeRequest) async throws {
        let directory = ServerPathPolicy.canonical(request.directory.trimmingCharacters(in: .whitespacesAndNewlines))
        if await protocolProvider() == .v2 {
            let projectID = request.projectID?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
            guard !projectID.isEmpty, projectID != HomeProjectGrouping.globalProjectID else {
                throw WorktreeRemoveError.unsupported
            }
            try await removeCall(notFoundMeansUnsupported: false) {
                try await remote.removeV2(projectID: projectID, directory: directory, force: request.force)
            }
            return
        }
        let projectDirectory = ServerPathPolicy.canonical(
            request.projectDirectory.trimmingCharacters(in: .whitespacesAndNewlines)
        )
        try await removeCall(notFoundMeansUnsupported: true) {
            try await remote.removeV1(projectDirectory: projectDirectory, directory: directory)
        }
    }

    private func removeCall(notFoundMeansUnsupported: Bool, _ call: () async throws -> Void) async throws {
        do {
            try await call()
        } catch is CancellationError {
            throw CancellationError()
        } catch let WorktreeRemoteError.http(statusCode, body) {
            if statusCode == 404, notFoundMeansUnsupported { throw WorktreeRemoveError.unsupported }
            let message = (Self.createError(WorktreeRemoteError.http(statusCode: statusCode, body: body))
                as? WorktreeCreateError)?.message ?? WorktreeCreateCopy.requestFailed(statusCode)
            if WorktreeErrorBody.forceRequired(body) { throw WorktreeRemoveError.forceRequired(message: message) }
            throw WorktreeRemoveError.failed(message: message, cause: "HTTP \(statusCode)")
        } catch let error as WorktreeRemoveError {
            throw error
        } catch {
            // No HTTP answer: the transport failed. Its text can name the server, so neither the
            // snackbar nor the log carries it.
            throw WorktreeRemoveError.unreachable(
                message: error.localizedDescription,
                cause: WorktreeCreateError.logCause(error)
            )
        }
    }

    /// The server's own words, else its raw body, else the status.
    static func createError(_ error: Error) -> Error {
        if error is CancellationError || error is WorktreeCreateError { return error }
        let cause = WorktreeCreateError.logCause(error)
        guard case let WorktreeRemoteError.http(statusCode, body) = error else {
            return WorktreeCreateError(message: error.localizedDescription, cause: cause)
        }
        if let message = ServerErrorMessage.bodyMessage(body) {
            return WorktreeCreateError(message: message, cause: cause)
        }
        let trimmed = body.trimmingCharacters(in: .whitespacesAndNewlines)
        if !trimmed.isEmpty { return WorktreeCreateError(message: trimmed, cause: cause) }
        return WorktreeCreateError(message: WorktreeCreateCopy.requestFailed(statusCode), cause: cause)
    }

    private func loadV2(_ projectID: String?) async -> WorktreeLoad {
        guard let projectID, !projectID.isEmpty else { return .unloaded }
        do {
            return .loaded(directories: try await remote.listV2(projectID: projectID), listsSessions: false)
        } catch is CancellationError {
            return .failed
        } catch {
            return .failed
        }
    }

    private func loadV1(_ addedPath: String) async -> WorktreeLoad {
        if state.isStopped { return .stopped }
        switch await remote.listV1(directory: addedPath) {
        case .notFound:
            state.markStopped()
            return .stopped
        case .failed:
            return .failed
        case let .ok(body):
            guard let directories = V1WorktreeListParser.parse(body) else { return .failed }
            return .loaded(directories: directories, listsSessions: true)
        }
    }
}

/// Connection-scoped V1 404 stop. A class so the repository value can mutate it.
private final class WorktreeProbeState: @unchecked Sendable {
    private let lock = NSLock()
    private var connectionKey: String?
    private var stoppedKey: String?

    var currentKey: String? {
        lock.lock()
        defer { lock.unlock() }
        return connectionKey
    }

    var isStopped: Bool {
        lock.lock()
        defer { lock.unlock() }
        return stoppedKey != nil && stoppedKey == connectionKey
    }

    func onDisconnected() {
        lock.lock()
        connectionKey = nil
        stoppedKey = nil
        lock.unlock()
    }

    func onConnection(_ key: String) {
        lock.lock()
        if connectionKey != key {
            stoppedKey = nil
            connectionKey = key
        }
        lock.unlock()
    }

    func markStopped() {
        lock.lock()
        stoppedKey = connectionKey
        lock.unlock()
    }
}
