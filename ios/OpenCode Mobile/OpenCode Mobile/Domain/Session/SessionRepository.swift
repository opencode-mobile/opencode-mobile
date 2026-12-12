import Foundation

protocol SessionRepository: Sendable {
    /// Forgets cached list scopes (v2 locations): `worktree.updated`, manual refresh. v1 keeps none.
    func invalidateListScopes(directory: String?)
    func listPendingPermissions(directory: String?) async throws -> [PermissionRequest]
    func listPendingQuestions(directory: String?) async throws -> [QuestionRequest]
    func listSessions(directory: String?) async throws -> [Session]
    /// Home's list: the newest `limit` root, unarchived sessions of `directory` (its project on v2)
    /// in one request. Other screens keep `listSessions`.
    func listRootSessionsWindow(directory: String, limit: Int) async throws -> SessionWindow
    /// Root, unarchived sessions of `directory` whose title contains `query` (case-insensitive).
    func searchSessions(query: String, directory: String?) async throws -> [Session]
    func createSession(parentID: String?, title: String?, directory: String?) async throws -> Session
    func getAllSessionStatuses(directory: String?) async throws -> [SessionStatus]
    func getSession(id: String, directory: String?) async throws -> Session
    func updateSession(id: String, title: String?, directory: String?) async throws -> Session
    func archiveSession(id: String, directory: String?) async throws -> Session
    /// Archived sessions listed for `directory` (its project on v2), in server order. Callers gate
    /// on `supportsArchivedSessions`; other servers throw.
    func listArchivedSessions(directory: String?) async throws -> [Session]
    /// Restores an archived session. Callers gate on `supportsArchivedSessions`; other servers throw.
    func unarchiveSession(id: String, directory: String?) async throws -> Session
    func deleteSession(id: String, directory: String?) async throws -> Bool
    func listChildSessions(id: String) async throws -> [Session]
    func listSessionTodos(id: String, directory: String?) async throws -> [SessionTodo]
    func initializeSessionAgents(id: String, messageID: String, providerID: String, modelID: String) async throws -> Bool
    func forkSession(id: String, atMessageID: String?) async throws -> Session
    func abortSession(id: String, directory: String?) async throws -> Bool
    func shareSession(id: String) async throws -> Session
    func unshareSession(id: String) async throws -> Session
    func getSessionDiff(id: String, messageID: String?, directory: String?) async throws -> [FileDiff]
    func getVcsInfo(directory: String?) async throws -> VcsInfo
    /// Uncommitted working-copy changes for the project. Throws 404 when the server has no VCS routes.
    func getVcsStatus(directory: String?) async throws -> [VcsFileStatus]
    func getVcsDiff(mode: VcsDiffMode, directory: String?, context: Int) async throws -> [FileDiff]
    func summarizeSession(id: String, providerID: String, modelID: String) async throws -> Bool
    /// Requests compaction and says whether the summary already exists when this returns.
    /// v1 `summarize` returns after compacting; v2 `compact` only enqueues it, and completion
    /// arrives live as the compaction item reaching completed.
    func compactSession(id: String, providerID: String, modelID: String) async throws -> CompactionStart
    func revertSession(id: String, messageID: String, partID: String?) async throws -> Bool
    func unrevertSession(id: String) async throws -> Bool
    /// Settles a pending revert before the next prompt. v2 only stages a revert and needs an
    /// explicit commit; v1 applies the revert itself when the next prompt arrives, so it has
    /// nothing to commit.
    func commitRevert(id: String) async throws -> Bool
    /// Answers a permission request. `message` is the note sent with a `.deny` (the agent gets it
    /// as the tool error and keeps going); it is trimmed, and blank or non-deny notes are dropped.
    func respondToPermission(
        sessionID: String,
        permissionID: String,
        decision: PermissionDecision,
        directory: String?,
        message: String?
    ) async throws -> Bool
    func replyToQuestion(questionID: String, answers: [[String]], directory: String?) async throws -> Bool
    func replyToQuestion(questionID: String, answers: [[String]], directory: String?, sessionID: String?) async throws -> Bool
    func replyToQuestion(questionID: String, answers: [[String]], directory: String?, sessionID: String?, questions: [QuestionInfo]) async throws -> Bool
    func rejectQuestion(questionID: String, directory: String?) async throws -> Bool
    func rejectQuestion(questionID: String, directory: String?, sessionID: String?) async throws -> Bool
    func cancelPendingPrompt(sessionID: String, inboxID: String) async throws -> Bool
    func steerPendingPrompt(sessionID: String, inboxID: String) async throws -> Bool
    func queuePendingPrompt(sessionID: String, inboxID: String) async throws -> Bool
    /// Acknowledges a finished run as viewed on the server (v2). No-op on v1.
    func markSessionViewed(sessionId: String, idleAtEpochMs: Int64) async throws
    /// Moves a session to another worktree of its project (v2). The server applies it at the
    /// next turn boundary and announces it with `session.moved`. v1 has no move endpoint and throws.
    func moveSession(id: String, directory: String) async throws
    /// Answers a `/btw` side question from the session's context and model without adding to the
    /// conversation (v2). Returns the trimmed markdown answer. v1 has no equivalent and throws.
    func askSideQuestion(sessionID: String, question: String) async throws -> String
}

/// How the server handled a compact request.
nonisolated enum CompactionStart: Sendable, Equatable {
    /// The server returned after the summary was written.
    case finished
    /// The server only enqueued compaction; it completes later, live.
    case enqueued
}

extension SessionRepository {
    func invalidateListScopes(directory _: String?) {}

    /// Lists everything and keeps the newest roots. The protocol remotes ask the server for one page.
    func listRootSessionsWindow(directory: String, limit: Int) async throws -> SessionWindow {
        SessionWindow.prefix(of: try await listSessions(directory: directory), limit: limit)
    }

    /// Lists and filters locally. The protocol remotes ask the server to search first.
    func searchSessions(query: String, directory: String?) async throws -> [Session] {
        SessionTitleSearch.searchResults(try await listSessions(directory: directory), query: query)
    }

    func compactSession(id: String, providerID: String, modelID: String) async throws -> CompactionStart {
        _ = try await summarizeSession(id: id, providerID: providerID, modelID: modelID)
        return .finished
    }
    func listPendingPermissions(directory: String?) async throws -> [PermissionRequest] { [] }
    func listPendingQuestions(directory: String?) async throws -> [QuestionRequest] { [] }
    func replyToQuestion(questionID: String, answers: [[String]], directory: String?) async throws -> Bool { false }
    func replyToQuestion(questionID: String, answers: [[String]], directory: String?, sessionID: String?) async throws -> Bool {
        try await replyToQuestion(questionID: questionID, answers: answers, directory: directory)
    }
    func replyToQuestion(questionID: String, answers: [[String]], directory: String?, sessionID: String?, questions: [QuestionInfo]) async throws -> Bool {
        try await replyToQuestion(questionID: questionID, answers: answers, directory: directory, sessionID: sessionID)
    }
    func rejectQuestion(questionID: String, directory: String?) async throws -> Bool { false }
    func rejectQuestion(questionID: String, directory: String?, sessionID: String?) async throws -> Bool {
        try await rejectQuestion(questionID: questionID, directory: directory)
    }

    func cancelPendingPrompt(sessionID _: String, inboxID _: String) async throws -> Bool { false }
    func steerPendingPrompt(sessionID _: String, inboxID _: String) async throws -> Bool { false }
    func queuePendingPrompt(sessionID _: String, inboxID _: String) async throws -> Bool { false }
    func markSessionViewed(sessionId _: String, idleAtEpochMs _: Int64) async throws {}
    func moveSession(id _: String, directory _: String) async throws {
        throw SessionError.http(statusCode: 404, message: "Needs an opencode v2 server")
    }
    /// v1 sets `time.archived` but cannot clear it, so it neither lists nor restores archived sessions.
    func listArchivedSessions(directory _: String?) async throws -> [Session] {
        throw SessionError.http(statusCode: 404, message: Self.archivedSessionsUnavailable)
    }
    func unarchiveSession(id _: String, directory _: String?) async throws -> Session {
        throw SessionError.http(statusCode: 404, message: Self.archivedSessionsUnavailable)
    }
    static var archivedSessionsUnavailable: String { "archived sessions need an opencode v2 server with archive" }
    func askSideQuestion(sessionID _: String, question _: String) async throws -> String {
        throw SessionError.http(statusCode: 404, message: "Needs an opencode v2 server")
    }
    func commitRevert(id _: String) async throws -> Bool { true }

    func getSession(id: String) async throws -> Session {
        try await getSession(id: id, directory: nil)
    }

    func updateSession(id: String, title: String?) async throws -> Session {
        try await updateSession(id: id, title: title, directory: nil)
    }

    func respondToPermission(sessionID: String, permissionID: String, decision: PermissionDecision) async throws -> Bool {
        try await respondToPermission(sessionID: sessionID, permissionID: permissionID, decision: decision, directory: nil)
    }

    func respondToPermission(
        sessionID: String,
        permissionID: String,
        decision: PermissionDecision,
        directory: String?
    ) async throws -> Bool {
        try await respondToPermission(
            sessionID: sessionID,
            permissionID: permissionID,
            decision: decision,
            directory: directory,
            message: nil
        )
    }

    func replyToQuestion(questionID: String, answers: [[String]]) async throws -> Bool {
        try await replyToQuestion(questionID: questionID, answers: answers, directory: nil)
    }

    func rejectQuestion(questionID: String) async throws -> Bool {
        try await rejectQuestion(questionID: questionID, directory: nil)
    }

    func getSessionDiff(id: String, messageID: String?) async throws -> [FileDiff] {
        try await getSessionDiff(id: id, messageID: messageID, directory: nil)
    }

    func getVcsInfo(directory: String?) async throws -> VcsInfo {
        throw SessionError.http(statusCode: 404, message: "VCS endpoints are unavailable")
    }

    func getVcsDiff(mode: VcsDiffMode, directory: String?, context: Int = 12) async throws -> [FileDiff] {
        throw SessionError.http(statusCode: 404, message: "VCS endpoints are unavailable")
    }

    func getVcsStatus(directory: String?) async throws -> [VcsFileStatus] {
        throw SessionError.http(statusCode: 404, message: "VCS endpoints are unavailable")
    }
}

struct DefaultSessionRepository: SessionRepository, Sendable {
    private let remote: any SessionRemote
    private let adapter: SessionDomainAdapter
    private let sessionModelSelectionStore: (any SessionModelSelectionStore)?
    private let composerDraftStore: (any ComposerDraftStore)?
    private let activeConnectionManager: ActiveConnectionManager?

    init(
        api: SessionsAPIClient,
        adapter: SessionDomainAdapter,
        sessionModelSelectionStore: (any SessionModelSelectionStore)? = nil,
        composerDraftStore: (any ComposerDraftStore)? = nil,
        activeConnectionManager: ActiveConnectionManager? = nil,
        listScopes: V2LocationCache = V2LocationCache()
    ) {
        self.remote = ProtocolSelectedSessionRemote(
            v1: V1SessionRemote(api: api, adapter: adapter),
            v2: V2SessionRemote(api: api, adapter: adapter, locations: listScopes),
            activeConnectionManager: activeConnectionManager
        )
        self.adapter = adapter
        self.sessionModelSelectionStore = sessionModelSelectionStore
        self.composerDraftStore = composerDraftStore
        self.activeConnectionManager = activeConnectionManager
    }

    func invalidateListScopes(directory: String?) {
        remote.invalidateListScopes(directory: directory)
    }

    func listPendingPermissions(directory: String?) async throws -> [PermissionRequest] {
        try await run { try await remote.listPendingPermissions(directory: directory) }
    }

    func listPendingQuestions(directory: String?) async throws -> [QuestionRequest] {
        try await run { try await remote.listPendingQuestions(directory: directory) }
    }

    func listSessions(directory: String?) async throws -> [Session] {
        try await run { try await remote.listSessions(directory: directory) }
    }

    func listRootSessionsWindow(directory: String, limit: Int) async throws -> SessionWindow {
        try await run { try await remote.listRootSessionsWindow(directory: directory, limit: limit) }
    }

    func searchSessions(query: String, directory: String?) async throws -> [Session] {
        try await run { try await remote.searchSessions(query: query, directory: directory) }
    }

    func createSession(parentID: String?, title: String?, directory: String?) async throws -> Session {
        try await run { try await remote.createSession(parentID: parentID, title: title, directory: directory) }
    }

    func getAllSessionStatuses(directory: String?) async throws -> [SessionStatus] {
        try await run { try await remote.getAllSessionStatuses(directory: directory) }
    }

    func getSession(id: String, directory: String?) async throws -> Session {
        try await run { try await remote.getSession(id: id, directory: directory) }
    }

    func updateSession(id: String, title: String?, directory: String?) async throws -> Session {
        try await run { try await remote.updateSession(id: id, title: title, directory: directory) }
    }

    func archiveSession(id: String, directory: String?) async throws -> Session {
        try await run { try await remote.archiveSession(id: id, directory: directory) }
    }

    func listArchivedSessions(directory: String?) async throws -> [Session] {
        try await run { try await remote.listArchivedSessions(directory: directory) }
    }

    func unarchiveSession(id: String, directory: String?) async throws -> Session {
        try await run { try await remote.unarchiveSession(id: id, directory: directory) }
    }

    func deleteSession(id: String, directory: String?) async throws -> Bool {
        let deleted = try await run { try await remote.deleteSession(id: id, directory: directory) }
        if deleted,
           let profile = activeConnectionManager?.currentProfile() {
            let identity = ModelSelectionConnectionIdentity(profile: profile)
            if let sessionModelSelectionStore {
                await sessionModelSelectionStore.deleteSessionEntries(
                    connectionIdentity: identity,
                    sessionID: id
                )
            }
            if let composerDraftStore {
                composerDraftStore.deleteSessionEntries(
                    connectionIdentity: identity,
                    sessionID: id
                )
            }
        }
        return deleted
    }

    func listChildSessions(id: String) async throws -> [Session] {
        try await run { try await remote.listChildSessions(id: id) }
    }

    func listSessionTodos(id: String, directory: String?) async throws -> [SessionTodo] {
        try await run { try await remote.listSessionTodos(id: id, directory: directory) }
    }

    func initializeSessionAgents(id: String, messageID: String, providerID: String, modelID: String) async throws -> Bool {
        try await run {
            try await remote.initializeSessionAgents(id: id, messageID: messageID, providerID: providerID, modelID: modelID)
        }
    }

    func forkSession(id: String, atMessageID: String?) async throws -> Session {
        try await run { try await remote.forkSession(id: id, atMessageID: atMessageID) }
    }

    func abortSession(id: String, directory: String?) async throws -> Bool {
        try await run { try await remote.abortSession(id: id, directory: directory) }
    }

    func shareSession(id: String) async throws -> Session {
        try await run { try await remote.shareSession(id: id) }
    }

    func unshareSession(id: String) async throws -> Session {
        try await run { try await remote.unshareSession(id: id) }
    }

    func getSessionDiff(id: String, messageID: String?, directory: String?) async throws -> [FileDiff] {
        try await run { try await remote.getSessionDiff(id: id, messageID: messageID, directory: directory) }
    }

    func getVcsInfo(directory: String?) async throws -> VcsInfo {
        try await run { try await remote.getVcsInfo(directory: directory) }
    }

    func getVcsStatus(directory: String?) async throws -> [VcsFileStatus] {
        try await run { try await remote.getVcsStatus(directory: directory) }
    }

    func getVcsDiff(mode: VcsDiffMode, directory: String?, context: Int) async throws -> [FileDiff] {
        try await run { try await remote.getVcsDiff(mode: mode, directory: directory, context: context) }
    }

    func summarizeSession(id: String, providerID: String, modelID: String) async throws -> Bool {
        try await run { try await remote.summarizeSession(id: id, providerID: providerID, modelID: modelID) }
    }

    func compactSession(id: String, providerID: String, modelID: String) async throws -> CompactionStart {
        try await run { try await remote.compactSession(id: id, providerID: providerID, modelID: modelID) }
    }

    func revertSession(id: String, messageID: String, partID: String?) async throws -> Bool {
        try await run { try await remote.revertSession(id: id, messageID: messageID, partID: partID) }
    }

    func unrevertSession(id: String) async throws -> Bool {
        try await run { try await remote.unrevertSession(id: id) }
    }

    func commitRevert(id: String) async throws -> Bool {
        try await run { try await remote.commitRevert(id: id) }
    }

    func respondToPermission(
        sessionID: String,
        permissionID: String,
        decision: PermissionDecision,
        directory: String?,
        message: String?
    ) async throws -> Bool {
        try await run {
            try await remote.respondToPermission(
                sessionID: sessionID,
                permissionID: permissionID,
                decision: decision,
                directory: directory,
                message: message
            )
        }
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
        directory: String?,
        sessionID: String?,
        questions: [QuestionInfo]
    ) async throws -> Bool {
        try await run {
            try await remote.replyToQuestion(
                questionID: questionID,
                answers: answers,
                directory: directory,
                sessionID: sessionID,
                questions: questions
            )
        }
    }

    func rejectQuestion(questionID: String, directory: String?) async throws -> Bool {
        try await rejectQuestion(questionID: questionID, directory: directory, sessionID: nil)
    }

    func rejectQuestion(questionID: String, directory: String?, sessionID: String?) async throws -> Bool {
        try await run {
            try await remote.rejectQuestion(questionID: questionID, directory: directory, sessionID: sessionID)
        }
    }

    func cancelPendingPrompt(sessionID: String, inboxID: String) async throws -> Bool {
        try await run { try await remote.cancelPendingPrompt(sessionID: sessionID, inboxID: inboxID) }
    }

    func steerPendingPrompt(sessionID: String, inboxID: String) async throws -> Bool {
        try await run { try await remote.steerPendingPrompt(sessionID: sessionID, inboxID: inboxID) }
    }

    func queuePendingPrompt(sessionID: String, inboxID: String) async throws -> Bool {
        try await run { try await remote.queuePendingPrompt(sessionID: sessionID, inboxID: inboxID) }
    }

    func markSessionViewed(sessionId: String, idleAtEpochMs: Int64) async throws {
        try await run { try await remote.markSessionViewed(sessionId: sessionId, idleAtEpochMs: idleAtEpochMs) }
    }

    func moveSession(id: String, directory: String) async throws {
        try await run { try await remote.moveSession(id: id, directory: directory) }
    }

    func askSideQuestion(sessionID: String, question: String) async throws -> String {
        try await run { try await remote.askSideQuestion(sessionID: sessionID, question: question) }
    }

    private func run<T>(_ work: () async throws -> T) async throws -> T {
        do {
            return try await work()
        } catch {
            throw adapter.mapError(error)
        }
    }
}
