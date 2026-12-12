import Foundation

struct V2SessionRemote: SessionRemote, Sendable {
    private let api: SessionsAPIClient
    private let adapter: SessionDomainAdapter
    /// Listable scope per directory, so a warm list read sends no location call.
    let locations: V2LocationCache
    /// One `GET /api/session/active` per refresh, shared by every directory's status load.
    private let activeSessions: CoalescedRead<[SessionStatus]>

    init(
        api: SessionsAPIClient,
        adapter: SessionDomainAdapter,
        locations: V2LocationCache = V2LocationCache(),
        activeSessions: CoalescedRead<[SessionStatus]> = CoalescedRead()
    ) {
        self.api = api
        self.adapter = adapter
        self.locations = locations
        self.activeSessions = activeSessions
    }

    func listPendingPermissions(directory: String?) async throws -> [PermissionRequest] {
        try await api.listPendingPermissionsV2(directory: directory).map { adapter.permissionRequest(from: $0) }
    }

    func listPendingQuestions(directory: String?) async throws -> [QuestionRequest] {
        try await api.listPendingFormsV2(directory: directory).map { adapter.questionRequest(from: $0) }
    }

    func listSessions(directory: String?) async throws -> [Session] {
        try await listSessions(directory: directory, archived: false)
    }

    /// Callers gate on `supportsArchivedSessions`.
    func listArchivedSessions(directory: String?) async throws -> [Session] {
        try await listSessions(directory: directory, archived: true)
    }

    private func listSessions(directory: String?, archived: Bool) async throws -> [Session] {
        let projectID = try await listableProjectID(directory: directory)
        return try await api.listSessionsV2(
            directory: projectID == nil ? directory : nil,
            projectID: projectID,
            archived: archived
        ).map { adapter.session(from: $0) }
    }

    /// Same project or directory as `listSessions`: one newest-first page of unarchived roots.
    func listRootSessionsWindow(directory: String, limit: Int) async throws -> SessionWindow {
        // The first list answered (or failed): location reads held for it may go.
        defer { locations.noteListed(directory: directory) }
        let projectID = try await listableProjectID(directory: directory)
        let listed = try await api.listSessionsPageV2(
            directory: projectID == nil ? directory : nil,
            parentID: SessionsAPIClient.v2RootSessionsParentID,
            projectID: projectID,
            archived: false,
            limit: limit
        ).map { adapter.session(from: $0) }
        return SessionWindow.fromReply(listed, limit: limit)
    }

    /// Same project or directory as `listSessions`, narrowed on the server to unarchived root
    /// sessions whose title matches, then filtered again here.
    func searchSessions(query: String, directory: String?) async throws -> [Session] {
        let projectID = try await listableProjectID(directory: directory)
        let sessions = try await api.listSessionsV2(
            directory: projectID == nil ? directory : nil,
            parentID: SessionsAPIClient.v2RootSessionsParentID,
            projectID: projectID,
            archived: false,
            search: SessionTitleSearch.normalizedQuery(query)
        ).map { adapter.session(from: $0) }
        return SessionTitleSearch.searchResults(sessions, query: query)
    }

    /// The project to list for `directory` (nil: list by directory). Cached and persisted; a
    /// transport failure with nothing known fails the read so it retries rather than listing
    /// another scope. Any other failure (an older server without the route) lists by directory.
    private func listableProjectID(directory: String?) async throws -> String? {
        guard let directory else { return nil }
        let api = api
        let scope = try await locations.scope(connection: api.connectionIdentity, directory: directory) {
            try await api.locationForSessionList(directory: directory)
        }
        switch scope {
        case let .project(id): return id
        case .directory: return nil
        }
    }

    /// Drops cached locations: connection change, `worktree.updated`, manual refresh.
    func invalidateLocations(directory: String? = nil) {
        locations.invalidate(directory: directory)
    }

    func invalidateListScopes(directory: String?) {
        invalidateLocations(directory: directory)
    }

    static func isTransport(_ error: Error) -> Bool {
        V2LocationCache.isTransport(error)
    }

    static func listableProjectID(_ location: V2LocationInfoDTO) -> String? {
        V2LocationCache.listableProjectID(location)
    }

    func createSession(parentID: String?, title: String?, directory: String?) async throws -> Session {
        var created = adapter.session(from: try await api.createSessionV2(directory: directory, title: title, parentID: parentID))
        if let title, !title.isEmpty, created.title != title {
            created.title = title
        } else if created.title.isEmpty {
            created.title = OptimisticSessionCreate.placeholderTitle
        }
        return created
    }

    /// Connection-wide: concurrent callers (one per directory) share one request.
    func getAllSessionStatuses(directory _: String?) async throws -> [SessionStatus] {
        let api = api
        let adapter = adapter
        return try await activeSessions.read {
            adapter.sessionStatuses(fromActive: try await api.getActiveSessionsV2())
        }
    }

    func getSession(id: String, directory _: String?) async throws -> Session {
        adapter.session(from: try await api.getSessionV2(id: id))
    }

    func updateSession(id: String, title: String?, directory _: String?) async throws -> Session {
        guard let title, !title.isEmpty else {
            throw SessionError.transport("V2 rename requires a title")
        }
        try await api.renameSessionV2(id: id, title: title)
        var renamed = adapter.session(from: try await api.getSessionV2(id: id))
        renamed.title = title
        return renamed
    }

    /// Callers gate on `supportsSessionArchive`; servers before 2.1.0 would ignore the field.
    func archiveSession(id: String, directory _: String?) async throws -> Session {
        try await api.setSessionArchivedV2(id: id, archived: true)
        var archived = adapter.session(from: try await api.getSessionV2(id: id))
        if !archived.isArchived {
            archived.archivedAtEpochMs = Int64(Date().timeIntervalSince1970 * 1000)
        }
        return archived
    }

    /// Callers gate on `supportsArchivedSessions`.
    func unarchiveSession(id: String, directory _: String?) async throws -> Session {
        try await api.setSessionArchivedV2(id: id, archived: false)
        var restored = adapter.session(from: try await api.getSessionV2(id: id))
        restored.archivedAtEpochMs = nil
        return restored
    }

    func deleteSession(id: String, directory _: String?) async throws -> Bool {
        try await api.deleteSessionV2(id: id)
    }

    func listChildSessions(id: String) async throws -> [Session] {
        try await api.listSessionsV2(parentID: id)
            .map { adapter.session(from: $0) }
    }

    func listSessionTodos(id _: String, directory _: String?) async throws -> [SessionTodo] {
        throw SessionError.http(statusCode: 404, message: "Todos REST is unavailable on v2")
    }

    func initializeSessionAgents(id _: String, messageID _: String, providerID _: String, modelID _: String) async throws -> Bool {
        throw SessionError.http(statusCode: 404, message: "session init is not available")
    }

    func forkSession(id: String, atMessageID: String?) async throws -> Session {
        adapter.session(from: try await api.forkSessionV2(id: id, messageID: atMessageID))
    }

    func abortSession(id: String, directory _: String?) async throws -> Bool {
        try await api.interruptSessionV2(id: id)
    }

    func shareSession(id _: String) async throws -> Session {
        throw SessionError.http(statusCode: 404, message: "session share is not available")
    }

    func unshareSession(id _: String) async throws -> Session {
        throw SessionError.http(statusCode: 404, message: "session share is not available")
    }

    func getSessionDiff(id: String, messageID: String?, directory _: String?) async throws -> [FileDiff] {
        try await api.getSessionDiffV2(id: id, from: messageID).map(adapter.fileDiff)
    }

    func getVcsInfo(directory: String?) async throws -> VcsInfo {
        adapter.vcsInfo(from: try await api.getVcsInfoV2(directory: directory))
    }

    func getVcsStatus(directory: String?) async throws -> [VcsFileStatus] {
        try await api.getVcsStatusV2(directory: directory).map(adapter.vcsFileStatus)
    }

    func getVcsDiff(mode: VcsDiffMode, directory: String?, context: Int) async throws -> [FileDiff] {
        try await api.getVcsDiffV2(mode: mode.v2WireValue, directory: directory, context: context).map(adapter.fileDiff)
    }

    func summarizeSession(id: String, providerID _: String, modelID _: String) async throws -> Bool {
        try await api.compactSessionV2(id: id)
    }

    func compactSession(id: String, providerID _: String, modelID _: String) async throws -> CompactionStart {
        _ = try await api.compactSessionV2(id: id)
        return .enqueued
    }

    func revertSession(id: String, messageID: String, partID: String?) async throws -> Bool {
        try await api.stageRevertV2(id: id, messageID: messageID, partID: partID)
    }

    func unrevertSession(id: String) async throws -> Bool {
        try await api.clearRevertV2(id: id)
    }

    func commitRevert(id: String) async throws -> Bool {
        try await api.commitRevertV2(id: id)
    }

    func respondToPermission(
        sessionID: String,
        permissionID: String,
        decision: PermissionDecision,
        directory _: String?,
        message: String?
    ) async throws -> Bool {
        try await api.respondToPermissionV2(
            sessionID: sessionID,
            permissionID: permissionID,
            body: V2PermissionReplyRequestDTO(
                decision: adapter.permissionResponse(decision),
                message: adapter.permissionReplyMessage(message, decision: decision)
            )
        )
    }

    func replyToQuestion(questionID: String, answers: [[String]], directory: String?) async throws -> Bool {
        try await replyToQuestion(questionID: questionID, answers: answers, directory: directory, sessionID: nil)
    }

    func replyToQuestion(
        questionID: String,
        answers: [[String]],
        directory: String?,
        sessionID: String?
    ) async throws -> Bool {
        try await replyToQuestion(questionID: questionID, answers: answers, directory: directory, sessionID: sessionID, questions: [])
    }

    func replyToQuestion(
        questionID: String,
        answers: [[String]],
        directory _: String?,
        sessionID: String?,
        questions: [QuestionInfo]
    ) async throws -> Bool {
        try await api.replyToFormV2(
            sessionID: sessionID ?? "",
            formID: questionID,
            body: V2FormReplyRequestDTO(answer: adapter.formAnswer(questions: questions, answers: answers))
        )
    }

    func rejectQuestion(questionID: String, directory: String?) async throws -> Bool {
        try await rejectQuestion(questionID: questionID, directory: directory, sessionID: nil)
    }

    func rejectQuestion(questionID: String, directory _: String?, sessionID: String?) async throws -> Bool {
        try await api.cancelFormV2(sessionID: sessionID ?? "", formID: questionID)
    }

    func cancelPendingPrompt(sessionID: String, inboxID: String) async throws -> Bool {
        try await api.cancelInboxV2(sessionID: sessionID, inboxID: inboxID)
    }

    func steerPendingPrompt(sessionID: String, inboxID: String) async throws -> Bool {
        try await api.steerInboxV2(sessionID: sessionID, inboxID: inboxID)
    }

    func queuePendingPrompt(sessionID: String, inboxID: String) async throws -> Bool {
        try await api.queueInboxV2(sessionID: sessionID, inboxID: inboxID)
    }

    func markSessionViewed(sessionId: String, idleAtEpochMs: Int64) async throws {
        _ = try await api.markSessionViewedV2(id: sessionId, idle: idleAtEpochMs)
    }

    func moveSession(id: String, directory: String) async throws {
        _ = try await api.moveSessionV2(id: id, directory: directory)
    }

    func askSideQuestion(sessionID: String, question: String) async throws -> String {
        let text = try await api.generateSessionTextV2(id: sessionID, prompt: SideQuestion.prompt(question))
        return text.trimmingCharacters(in: .whitespacesAndNewlines)
    }
}
