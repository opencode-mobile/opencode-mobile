import Foundation
import Testing
@testable import OpenCode_Mobile

/// #1263 request counts on v2: location once per directory (again after invalidation), one
/// `/api/session/active` for N directories, transcript tail and inbox issued together.
@Suite(.serialized)
struct V2SyncRequestTests {
    @Test func warmListsSendNoLocationCallsAndInvalidationAsksAgain() async throws {
        CountingV2URLProtocol.reset()
        let remote = V2SessionRemote(api: makeClient(), adapter: SessionDomainAdapter())
        for _ in 0 ..< 3 {
            _ = try await remote.listRootSessionsWindow(directory: "/repo", limit: 20)
            _ = try await remote.listRootSessionsWindow(directory: "/other", limit: 20)
        }
        #expect(CountingV2URLProtocol.count(suffix: "/api/location") == 2)
        #expect(CountingV2URLProtocol.count(suffix: "/api/session") == 6)

        remote.invalidateListScopes(directory: "/repo")
        _ = try await remote.listRootSessionsWindow(directory: "/repo", limit: 20)
        _ = try await remote.listRootSessionsWindow(directory: "/other", limit: 20)
        #expect(CountingV2URLProtocol.count(suffix: "/api/location") == 3)
    }

    @Test func locationTransportFailureWithNothingKnownFailsTheList() async {
        CountingV2URLProtocol.reset(failLocation: true)
        let remote = V2SessionRemote(api: makeClient(), adapter: SessionDomainAdapter())
        await #expect(throws: (any Error).self) {
            _ = try await remote.listRootSessionsWindow(directory: "/repo", limit: 20)
        }
        #expect(CountingV2URLProtocol.count(suffix: "/api/session") == 0)
    }

    @Test func statusesOfManyDirectoriesShareOneActiveRequest() async throws {
        CountingV2URLProtocol.reset()
        let remote = V2SessionRemote(
            api: makeClient(),
            adapter: SessionDomainAdapter(),
            activeSessions: CoalescedRead(collectMs: 50)
        )
        try await withThrowingTaskGroup(of: [SessionStatus].self) { group in
            for index in 0 ..< 5 {
                group.addTask { try await remote.getAllSessionStatuses(directory: "/p\(index)") }
            }
            for try await _ in group {}
        }
        #expect(CountingV2URLProtocol.count(suffix: "/api/session/active") == 1)
    }

    @Test func tailAndInboxAreIssuedTogether() async throws {
        let api = OverlapMessagesAPI()
        let remote = V2MessageRemote(api: api, adapter: MessageDomainAdapter())
        _ = try await remote.listMessagePage(sessionID: "ses-1", directory: "/repo", query: .newest(limit: 20))
        #expect(api.overlapped)
    }

    private func makeClient() -> SessionsAPIClient {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [CountingV2URLProtocol.self]
        let connection = ServerConnection(baseURL: URL(string: "https://example.test")!, username: "opencode", password: "test-password")
        return SessionsAPIClient(connectionProvider: { connection }, urlSession: URLSession(configuration: configuration))
    }
}

/// Answers v2 Home routes and counts requests by path.
private final class CountingV2URLProtocol: URLProtocol {
    nonisolated(unsafe) private static var paths: [String] = []
    nonisolated(unsafe) private static var failLocation = false
    private static let lock = NSLock()

    static func reset(failLocation: Bool = false) {
        lock.withLock {
            paths = []
            self.failLocation = failLocation
        }
    }

    static func count(suffix: String) -> Int {
        lock.withLock { paths.filter { $0.hasSuffix(suffix) }.count }
    }

    override class func canInit(with _: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

    override func startLoading() {
        let path = request.url?.path ?? ""
        let fail = Self.lock.withLock { () -> Bool in
            Self.paths.append(path)
            return Self.failLocation
        }
        if path.hasSuffix("/api/location"), fail {
            client?.urlProtocol(self, didFailWithError: URLError(.timedOut))
            return
        }
        let body: String = if path.hasSuffix("/api/location") {
            #"{"directory":"/repo","project":{"id":"proj","directory":"/repo","canonical":"/repo"}}"#
        } else if path.hasSuffix("/api/session/active") {
            #"{"data":{},"watermarks":{}}"#
        } else {
            #"{"data":[],"cursor":{"previous":null,"next":null}}"#
        }
        let response = HTTPURLResponse(url: request.url!, statusCode: 200, httpVersion: "HTTP/1.1", headerFields: ["Content-Type": "application/json"])!
        client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
        client?.urlProtocol(self, didLoad: Data(body.utf8))
        client?.urlProtocolDidFinishLoading(self)
    }

    override func stopLoading() {}
}

/// Each read waits until the other started: the call only returns when both were in flight.
private final class OverlapMessagesAPI: MessagesAPI, @unchecked Sendable {
    private let lock = NSLock()
    private var pageStarted = false
    private var inboxStarted = false
    private(set) var overlapped = false

    func listMessages(sessionID _: String, directory _: String?) async throws -> [MessageDTO] { [] }

    func listMessagesV2Page(
        sessionID _: String,
        directory _: String?,
        limit _: Int,
        order _: String?,
        cursor _: String?
    ) async throws -> (messages: [V2SessionMessageDTO], nextCursor: String?) {
        lock.withLock { pageStarted = true }
        try await waitFor { self.inboxStarted }
        return ([], nil)
    }

    func listInboxV2(sessionID _: String) async throws -> [V2InboxItemDTO] {
        lock.withLock { inboxStarted = true }
        try await waitFor { self.pageStarted }
        lock.withLock { overlapped = true }
        return []
    }

    private func waitFor(_ condition: @escaping @Sendable () -> Bool) async throws {
        let deadline = ContinuousClock.now + TestWait.backstop
        while ContinuousClock.now < deadline {
            if lock.withLock(condition) { return }
            try await Task.sleep(for: .milliseconds(2))
        }
    }

    func sendPromptAsync(sessionID _: String, body _: SendMessageRequestDTO, directory _: String?) async throws {}
}

/// #1263: only the answer derived from `GET /api/location` is persisted, never a session's
/// project: a non-git directory (global "/" project) is stored as "list this directory alone".
/// Serialized, and the only suite on `ScopeURLProtocol`: its recorded paths are process-global.
@Suite(.serialized)
struct V2ListScopePersistenceTests {
    @Test(arguments: [
        (#"{"directory":"/repo","project":{"id":"proj","directory":"/repo","canonical":"/repo"}}"#, "proj" as String?),
        (#"{"directory":"/notes","project":{"id":"global","directory":"/","canonical":"/"}}"#, nil),
        (#"{"directory":"/notes"}"#, nil),
    ])
    func persistsTheListableProjectOfTheLocation(body: String, expected: String?) async throws {
        ScopeURLProtocol.reset(location: (200, body))
        let persisted = Locked<[String: V2LocationCache.Scope]>([:])
        let remote = V2SessionRemote(
            api: makeScopeClient(),
            adapter: SessionDomainAdapter(),
            locations: V2LocationCache(persist: { directory, scope in persisted.mutate { $0[directory] = scope } })
        )
        _ = try await remote.listRootSessionsWindow(directory: "/repo", limit: 20)
        #expect(persisted.value["/repo"] == V2LocationCache.Scope(projectID: expected))
    }

    @Test func anOlderServerWithoutTheRouteIsStoredDirectoryScoped() async throws {
        ScopeURLProtocol.reset(location: (404, #"{}"#))
        let persisted = Locked<[String: V2LocationCache.Scope]>([:])
        let remote = V2SessionRemote(
            api: makeScopeClient(),
            adapter: SessionDomainAdapter(),
            locations: V2LocationCache(persist: { directory, scope in persisted.mutate { $0[directory] = scope } })
        )
        _ = try await remote.listRootSessionsWindow(directory: "/repo", limit: 20)
        #expect(persisted.value["/repo"] == .directory)
    }

    @Test func aColdStartWithAPersistedScopeSendsNoLocationCall() async throws {
        ScopeURLProtocol.reset(location: (200, #"{"directory":"/repo"}"#))
        let remote = V2SessionRemote(
            api: makeScopeClient(),
            adapter: SessionDomainAdapter(),
            locations: V2LocationCache(seed: { _ in .project("proj") })
        )
        _ = try await remote.listRootSessionsWindow(directory: "/repo", limit: 20)
        #expect(ScopeURLProtocol.count(suffix: "/api/location") == 0)
        #expect(ScopeURLProtocol.lastListQuery?.contains("project=proj") == true)
    }

    /// #1263 E2E: project resolution (Home, worktrees, Session Chat header) reads the same v2
    /// location entries as the session list, so a warm refresh sends no `GET /api/location`.
    @MainActor
    @Test func listAndProjectResolutionShareOneLocationRead() async throws {
        ScopeURLProtocol.reset(location: (200, #"{"directory":"/repo","project":{"id":"proj","directory":"/repo","canonical":"/repo"}}"#))
        let connection = ServerConnection(
            baseURL: URL(string: "https://example.test")!, username: "opencode", password: "test-password", serverProtocol: .v2
        )
        let manager = ActiveConnectionManager(connectionProbing: nil)
        manager.applyConnection(connection)
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [ScopeURLProtocol.self]
        let urlSession = URLSession(configuration: configuration)
        let locations = V2LocationCache()
        let sessions = SessionsAPIClient(connectionProvider: { connection }, urlSession: urlSession)
        let remote = V2SessionRemote(api: sessions, adapter: SessionDomainAdapter(), locations: locations)
        let projects = DefaultProjectRepository(
            api: ProjectsAPIClient(fixedConnection: connection, urlSession: urlSession),
            adapter: ProjectDomainAdapter(),
            activeConnectionManager: manager,
            locations: locations,
            connectionIdentity: { sessions.connectionIdentity }
        )
        _ = try await remote.listRootSessionsWindow(directory: "/repo", limit: 20)
        let project = try await projects.getCurrentProject(directory: "/repo")
        _ = try await remote.listRootSessionsWindow(directory: "/repo", limit: 20)
        _ = try await projects.getCurrentProject(directory: "/repo")
        #expect(project.id == "proj")
        #expect(ScopeURLProtocol.count(suffix: "/api/location") == 1)
    }

    private func makeScopeClient() -> SessionsAPIClient {
        let configuration = URLSessionConfiguration.ephemeral
        configuration.protocolClasses = [ScopeURLProtocol.self]
        let connection = ServerConnection(baseURL: URL(string: "https://example.test")!, username: "opencode", password: "test-password")
        return SessionsAPIClient(connectionProvider: { connection }, urlSession: URLSession(configuration: configuration))
    }
}

private final class ScopeURLProtocol: URLProtocol {
    nonisolated(unsafe) private static var paths: [String] = []
    nonisolated(unsafe) private static var location: (Int, String) = (200, "{}")
    nonisolated(unsafe) private static var listQuery: String?
    private static let lock = NSLock()

    static func reset(location: (Int, String)) {
        lock.withLock {
            paths = []
            listQuery = nil
            self.location = location
        }
    }

    static func count(suffix: String) -> Int {
        lock.withLock { paths.filter { $0.hasSuffix(suffix) }.count }
    }

    static var lastListQuery: String? { lock.withLock { listQuery } }

    override class func canInit(with _: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }

    override func startLoading() {
        let path = request.url?.path ?? ""
        let (status, body) = Self.lock.withLock { () -> (Int, String) in
            Self.paths.append(path)
            if path.hasSuffix("/api/session") { Self.listQuery = request.url?.query?.removingPercentEncoding }
            return path.hasSuffix("/api/location")
                ? Self.location
                : (200, #"{"data":[],"cursor":{"previous":null,"next":null}}"#)
        }
        let response = HTTPURLResponse(url: request.url!, statusCode: status, httpVersion: "HTTP/1.1", headerFields: ["Content-Type": "application/json"])!
        client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
        client?.urlProtocol(self, didLoad: Data(body.utf8))
        client?.urlProtocolDidFinishLoading(self)
    }

    override func stopLoading() {}
}

/// #1263 E2E: an uncached v2 open (first frame, then the full tail) reads the inbox once.
struct FirstFrameInboxTests {
    @Test func theTwoStepOpenReadsTheInboxOnce() async throws {
        let api = InboxCountingMessagesAPI()
        let remote = V2MessageRemote(api: api, adapter: MessageDomainAdapter())
        _ = try await remote.listMessagePage(sessionID: "ses-1", directory: nil, query: .newest(limit: MessageHistoryPaging.firstFrameLimit))
        _ = try await remote.listMessagePage(sessionID: "ses-1", directory: nil, query: .newest(limit: MessageHistoryPaging.tailLimit))
        #expect(api.inboxReads == 1)
        // A later tail read (a refresh) reads it again.
        _ = try await remote.listMessagePage(sessionID: "ses-1", directory: nil, query: .newest(limit: MessageHistoryPaging.tailLimit))
        #expect(api.inboxReads == 2)
    }

    @Test func aStaleOrInvalidatedHandOffIsNotReused() {
        let now = Locked<Int64>(0)
        let inbox = FirstFrameInbox { now.value }
        inbox.store([], sessionID: "a")
        now.mutate { $0 = FirstFrameInbox.maxAgeMs }
        #expect(inbox.take(sessionID: "a") == nil)
        inbox.store([], sessionID: "b")
        inbox.invalidate(sessionID: "b")
        #expect(inbox.take(sessionID: "b") == nil)
        inbox.store([], sessionID: "c")
        #expect(inbox.take(sessionID: "c") != nil)
        #expect(inbox.take(sessionID: "c") == nil)
    }
}

private final class InboxCountingMessagesAPI: MessagesAPI, @unchecked Sendable {
    private let lock = NSLock()
    private var reads = 0
    var inboxReads: Int { lock.withLock { reads } }

    func listMessages(sessionID _: String, directory _: String?) async throws -> [MessageDTO] { [] }
    func listInboxV2(sessionID _: String) async throws -> [V2InboxItemDTO] {
        lock.withLock { reads += 1 }
        return []
    }
    func sendPromptAsync(sessionID _: String, body _: SendMessageRequestDTO, directory _: String?) async throws {}
}

/// #1263 E2E: a protocol probe cancelled after another endpoint answered is not an error.
struct APITraceCancellationTests {
    @Test func cancellationIsReportedAsCancelled() {
        #expect(OpenCodeAPITrace.isCancellation(URLError(.cancelled)))
        #expect(OpenCodeAPITrace.isCancellation(CancellationError()))
        #expect(OpenCodeAPITrace.isCancellation(NSError(domain: NSURLErrorDomain, code: NSURLErrorCancelled)))
        #expect(!OpenCodeAPITrace.isCancellation(URLError(.timedOut)))
        let request = URLRequest(url: URL(string: "https://example.test/api/info-cancel-probe")!)
        OpenCodeAPITrace.failure(request, error: URLError(.cancelled), startedAt: Date())
        let entry = DiagnosticLogBuffer.shared.snapshot().entries.last { $0.message.contains("/api/info-cancel-probe") }
        #expect(entry?.message.hasPrefix("API cancelled") == true)
        #expect(entry?.level == .info)
    }
}
