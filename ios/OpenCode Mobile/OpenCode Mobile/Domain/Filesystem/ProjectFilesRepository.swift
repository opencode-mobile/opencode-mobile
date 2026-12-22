import Foundation

/// Read-only File Browser access to one project worktree. Paths are relative to the worktree.
protocol ProjectFilesRepository: Sendable {
    /// Children of `relativeDirectory` (empty for the worktree root), unsorted and unfiltered.
    func listEntries(worktree: String, relativeDirectory: String) async throws -> [ProjectEntry]
    /// Server fuzzy find, files only.
    func findFiles(worktree: String, query: String, limit: Int) async throws -> [ProjectEntry]
    func readFile(worktree: String, relativePath: String) async throws -> ProjectFileContent
    /// The whole file, up to `ProjectFileLimits.maxDownloadBytes`, for sharing or saving to the device.
    func downloadFile(worktree: String, relativePath: String) async throws -> ProjectFileDownload
}

/// Routes v1 (`file`, `file/content`, `find/file`) and v2 (`api/fs/*`) behind one product API.
/// The worktree stays the directory/location on every call so v1 keeps one server instance.
nonisolated struct DefaultProjectFilesRepository: ProjectFilesRepository, Sendable {
    private let api: FilesystemAPIClient
    private let adapter: FilesystemDomainAdapter
    private let protocolProvider: @Sendable () async -> ServerProtocol

    init(
        api: FilesystemAPIClient,
        adapter: FilesystemDomainAdapter,
        activeConnectionManager: ActiveConnectionManager?
    ) {
        self.api = api
        self.adapter = adapter
        self.protocolProvider = {
            await activeConnectionManager?.currentProtocolOrProbe() ?? .v1
        }
    }

    func listEntries(worktree: String, relativeDirectory: String) async throws -> [ProjectEntry] {
        let directory = ProjectPaths.normalize(relativeDirectory)
        return try await mapErrors {
            if await protocolProvider() == .v2 {
                return try await api.listProjectEntriesV2(worktree: worktree, relativeDirectory: directory)
                    .map { adapter.projectEntry(from: $0, listingDirectory: directory) }
            }
            return try await api.listProjectEntries(worktree: worktree, relativeDirectory: directory)
                .map { adapter.projectEntry(from: $0, listingDirectory: directory) }
        }
    }

    func findFiles(worktree: String, query: String, limit: Int) async throws -> [ProjectEntry] {
        try await mapErrors {
            if await protocolProvider() == .v2 {
                return try await api.findProjectFilesV2(worktree: worktree, query: query, limit: limit)
                    .filter { $0.type != "directory" && !$0.path.hasSuffix("/") }
                    .map { adapter.projectEntry(fromFoundPath: $0.path) }
            }
            return try await api.findProjectFiles(worktree: worktree, query: query, limit: limit)
                .filter { !$0.hasSuffix("/") }
                .map { adapter.projectEntry(fromFoundPath: $0) }
        }
    }

    func readFile(worktree: String, relativePath: String) async throws -> ProjectFileContent {
        try await Self.read(api: api, protocolProvider: protocolProvider, worktree: worktree, relativePath: relativePath)
    }

    func downloadFile(worktree: String, relativePath: String) async throws -> ProjectFileDownload {
        try await Self.download(api: api, protocolProvider: protocolProvider, worktree: worktree, relativePath: relativePath)
    }

    /// Off the caller's actor and cancelled with the caller, like `read`.
    @concurrent
    private static func download(
        api: FilesystemAPIClient,
        protocolProvider: @Sendable () async -> ServerProtocol,
        worktree: String,
        relativePath: String
    ) async throws -> ProjectFileDownload {
        let path = ProjectPaths.normalize(relativePath)
        return try await mapErrors {
            if await protocolProvider() == .v2 {
                // No Range: the whole file, stopped past the download cap.
                let body = try await api.readProjectFileV2(
                    worktree: worktree,
                    relativePath: path,
                    rangeEnd: nil,
                    limit: ProjectFileLimits.maxDownloadBytes
                )
                return ProjectFileContentDecoder.download(
                    fromBytes: body.data,
                    exceededLimit: body.exceededLimit,
                    totalBytes: body.expectedContentLength,
                    mimeType: ProjectFileContentDecoder.normalizedMimeType(body.contentType)
                )
            }
            let body = try await api.readProjectFile(
                worktree: worktree,
                relativePath: path,
                limit: ProjectFileLimits.maxV1DownloadResponseBytes
            )
            if body.exceededLimit { return .tooLarge(byteCount: nil) }
            try Task.checkCancellation()
            let dto = try JSONDecoder().decode(FileContentDTO.self, from: body.data)
            return ProjectFileContentDecoder.download(fromV1: dto)
        }
    }

    /// `@concurrent` keeps streaming and decoding off the caller's actor (the Files Screen Model
    /// is MainActor) while staying a structured call, so cancelling the caller (closing a tab,
    /// popping the viewer, retrying, leaving Files) cancels the request too.
    @concurrent
    private static func read(
        api: FilesystemAPIClient,
        protocolProvider: @Sendable () async -> ServerProtocol,
        worktree: String,
        relativePath: String
    ) async throws -> ProjectFileContent {
        let path = ProjectPaths.normalize(relativePath)
        let name = ProjectPaths.name(of: path)
        return try await mapErrors {
            if await protocolProvider() == .v2 {
                return try await readV2(api: api, worktree: worktree, path: path, name: name)
            }
            let body = try await api.readProjectFile(
                worktree: worktree,
                relativePath: path,
                limit: ProjectFileLimits.maxV1ResponseBytes
            )
            // The JSON body size is not the file size, so the count stays unknown.
            if body.exceededLimit { return .tooLarge(byteCount: nil) }
            try Task.checkCancellation()
            let dto = try JSONDecoder().decode(FileContentDTO.self, from: body.data)
            return ProjectFileContentDecoder.content(fromV1: dto, fileName: name)
        }
    }

    private static func readV2(
        api: FilesystemAPIClient,
        worktree: String,
        path: String,
        name: String
    ) async throws -> ProjectFileContent {
        if ProjectPaths.isImage(name: name) {
            let body = try await api.readProjectFileV2(
                worktree: worktree,
                relativePath: path,
                rangeEnd: nil,
                limit: ProjectFileLimits.maxImageBytes
            )
            return ProjectFileContentDecoder.image(
                fromBytes: body.data,
                exceededLimit: body.exceededLimit,
                totalBytes: body.expectedContentLength,
                mimeType: ProjectFileContentDecoder.normalizedMimeType(body.contentType),
                fileName: name
            )
        }
        let limit = ProjectFileLimits.maxTextBytes
        let body = try await api.readProjectFileV2(
            worktree: worktree,
            relativePath: path,
            rangeEnd: limit - 1,
            limit: limit
        )
        let isTruncated: Bool
        let totalBytes: Int?
        if body.statusCode == 206 {
            totalBytes = ProjectFileContentDecoder.totalBytes(fromContentRange: body.contentRange)
            isTruncated = body.exceededLimit || (totalBytes.map { $0 > body.data.count } ?? false)
        } else {
            isTruncated = body.exceededLimit
            totalBytes = body.exceededLimit ? nil : body.data.count
        }
        return ProjectFileContentDecoder.content(
            fromBytes: body.data,
            isTruncated: isTruncated,
            totalBytes: totalBytes,
            mimeType: ProjectFileContentDecoder.normalizedMimeType(body.contentType)
        )
    }

    private func mapErrors<T>(_ operation: () async throws -> T) async throws -> T {
        try await Self.mapErrors(operation)
    }

    private static func mapErrors<T>(_ operation: () async throws -> T) async throws -> T {
        do {
            return try await operation()
        } catch let error as ProjectsAPIError {
            switch error {
            case .noActiveConnection: throw ProjectFilesError.noConnection
            case .invalidResponse: throw ProjectFilesError.invalidResponse
            case let .httpStatus(code, _):
                throw code == 404 ? ProjectFilesError.notFound : ProjectFilesError.server(statusCode: code)
            }
        } catch is DecodingError {
            throw ProjectFilesError.invalidResponse
        } catch let error as ProjectFilesError {
            throw error
        } catch is CancellationError {
            throw CancellationError()
        } catch let error as URLError where error.code == .cancelled {
            throw CancellationError()
        } catch {
            throw ProjectFilesError.transport
        }
    }
}
