import Foundation
import Testing
@testable import OpenCode_Mobile

@MainActor
struct SessionLiveStoreWindowTests {
    @Test func firstLoadAsksForOnePageOfRoots() async {
        let repository = WindowFakeSessionRepository(rootCount: 120)
        let store = makeStore(repository)
        let latest = observe(store)
        defer { latest.stop() }

        #expect(await windowWaitUntil { latest.value?.isFromCache == false })
        #expect(repository.limits == [HomeSessionPaging.pageSize])
        #expect(latest.value?.sessions.count == HomeSessionPaging.pageSize)
        #expect(latest.value?.hasMore == true)
    }

    @Test func loadMoreAsksForOneMorePageInOneRequest() async {
        let repository = WindowFakeSessionRepository(rootCount: 120)
        let store = makeStore(repository)
        let latest = observe(store)
        defer { latest.stop() }
        #expect(await windowWaitUntil { latest.value?.isFromCache == false })

        await store.loadMore(directory: "/repo")

        #expect(repository.limits == [50, 100])
        #expect(await windowWaitUntil { latest.value?.sessions.count == 100 })
        #expect(latest.value?.hasMore == true)
    }

    @Test func sessionEventsRefetchTheCurrentWindowSize() async {
        let repository = WindowFakeSessionRepository(rootCount: 120)
        let eventStream = FakeForegroundEventStream()
        let store = makeStore(repository, eventStream: eventStream)
        let latest = observe(store)
        defer { latest.stop() }
        #expect(await windowWaitUntil { latest.value?.isFromCache == false })
        await store.loadMore(directory: "/repo")

        eventStream.emit(OpencodeEvent(type: "session.updated", sessionID: "root-1"))

        #expect(await windowWaitUntil(timeoutMs: 3_000) { repository.limits.count == 3 })
        #expect(repository.limits == [50, 100, 100])
    }

    /// #1263: the list subscribes before its first load, so an event during that load is not
    /// lost: it causes one follow-up read after the load.
    @Test func anEventDuringTheFirstLoadCausesAFollowUpRead() async {
        let repository = WindowFakeSessionRepository(rootCount: 3)
        repository.holdNext()
        let eventStream = FakeForegroundEventStream()
        let store = makeStore(repository, eventStream: eventStream)
        let latest = observe(store)
        defer { latest.stop() }
        #expect(await windowWaitUntil { repository.isHeld && eventStream.hasEventSubscriber })
        eventStream.emit(OpencodeEvent(type: "session.created", sessionID: "ses-new", directory: "/repo"))
        repository.release()
        #expect(await windowWaitUntil(timeoutMs: 3_000) { repository.limits.count == 2 })
    }

    /// #1263: events for another directory never refetch this one.
    @Test func eventsForAnotherDirectoryDoNotRefetch() async {
        let repository = WindowFakeSessionRepository(rootCount: 3)
        let eventStream = FakeForegroundEventStream()
        let store = makeStore(repository, eventStream: eventStream)
        let latest = observe(store)
        defer { latest.stop() }
        #expect(await windowWaitUntil { latest.value?.isFromCache == false && eventStream.hasEventSubscriber })
        eventStream.emit(OpencodeEvent(type: "session.created", sessionID: "ses-other", directory: "/other"))
        #expect(!(await windowWaitUntil(timeoutMs: 1_500) { repository.limits.count > 1 }))
    }

    /// #1263 E2E: a v2 run end for a session another project owns reads no list here; one for
    /// a row this list holds still refreshes it (its unread state moved).
    @Test func aV2RunEndRefetchesOnlyTheListHoldingTheSession() async {
        let repository = WindowFakeSessionRepository(rootCount: 3)
        let eventStream = FakeForegroundEventStream()
        let store = DefaultSessionLiveStore(
            sessionRepository: repository,
            eventStream: eventStream,
            sessionCache: NoOpSessionCache.shared,
            capabilities: { .forProtocol(.v2) }
        )
        let latest = observe(store)
        defer { latest.stop() }
        #expect(await windowWaitUntil { latest.value?.isFromCache == false && eventStream.hasEventSubscriber })
        eventStream.emit(OpencodeEvent(type: "session.idle", sessionID: "ses-elsewhere"))
        #expect(!(await windowWaitUntil(timeoutMs: 1_500) { repository.limits.count > 1 }))
        eventStream.emit(OpencodeEvent(type: "session.idle", sessionID: "root-1"))
        #expect(await windowWaitUntil(timeoutMs: 3_000) { repository.limits.count == 2 })
    }

    /// #1263 E2E: an in-place patch offers the prefetcher its live rows, like a full load.
    @Test func everyLiveListPublishOffersThePrefetcher() async {
        let repository = WindowFakeSessionRepository(rootCount: 3)
        let eventStream = FakeForegroundEventStream()
        let offers = Locked<[[String]]>([])
        let store = DefaultSessionLiveStore(
            sessionRepository: repository,
            eventStream: eventStream,
            sessionCache: NoOpSessionCache.shared,
            onListFresh: { _, sessions, _ in
                if let sessions { offers.mutate { $0.append(sessions.map(\.id)) } }
            }
        )
        let latest = observe(store)
        defer { latest.stop() }
        #expect(await windowWaitUntil { offers.value.count == 1 && eventStream.hasEventSubscriber })
        eventStream.emit(OpencodeEvent(
            type: "session.deleted",
            sessionID: nil,
            rawProperties: ["info": .dictionary(["id": .string("root-1")])],
            directory: "/repo"
        ))
        #expect(await windowWaitUntil { offers.value.last == ["root-0", "root-2"] })
        #expect(repository.limits.count == 1)
    }

    /// #1263: a v1 `session.deleted` removes the row in place, with no request.
    @Test func aDeleteEventPatchesTheListInPlace() async {
        let repository = WindowFakeSessionRepository(rootCount: 3)
        let eventStream = FakeForegroundEventStream()
        let store = makeStore(repository, eventStream: eventStream)
        let latest = observe(store)
        defer { latest.stop() }
        #expect(await windowWaitUntil { latest.value?.isFromCache == false && eventStream.hasEventSubscriber })
        eventStream.emit(OpencodeEvent(
            type: "session.deleted",
            sessionID: nil,
            rawProperties: ["info": .dictionary(["id": .string("root-1")])],
            directory: "/repo"
        ))
        #expect(await windowWaitUntil { latest.value?.sessions.map(\.id) == ["root-0", "root-2"] })
        #expect(repository.limits.count == 1)
    }

    /// #1263 review: a delete or rename during an uncached first load is not dropped: the ledger
    /// keeps the deleted id out and applies the rename when the load commits, with no extra read.
    @Test func aDeleteAndRenameDuringTheUncachedFirstLoadSurviveItsCommit() async {
        let repository = WindowFakeSessionRepository(rootCount: 3)
        repository.holdNext()
        let eventStream = FakeForegroundEventStream()
        let store = DefaultSessionLiveStore(
            sessionRepository: repository,
            eventStream: eventStream,
            sessionCache: NoOpSessionCache.shared,
            capabilities: { .forProtocol(.v2) }
        )
        let latest = observe(store)
        defer { latest.stop() }
        #expect(await windowWaitUntil { repository.isHeld && eventStream.hasEventSubscriber })
        #expect(latest.value == nil)
        eventStream.emit(OpencodeEvent(type: "session.deleted", sessionID: "root-1", directory: "/repo"))
        eventStream.emit(OpencodeEvent(
            type: "session.updated",
            sessionID: "root-0",
            rawProperties: ["info": .dictionary(["id": .string("root-0"), "title": .string("Renamed")])],
            directory: "/repo"
        ))
        try? await Task.sleep(for: .milliseconds(100))
        repository.release()
        #expect(await windowWaitUntil { latest.value?.isFromCache == false })
        #expect(latest.value?.sessions.map(\.id) == ["root-0", "root-2"])
        #expect(latest.value?.sessions.first?.title == "Renamed")
        #expect(!(await windowWaitUntil(timeoutMs: 1_500) { repository.limits.count > 1 }))
    }

    @Test func loadMoreIsANoOpWhenTheWindowHoldsEverything() async {
        let repository = WindowFakeSessionRepository(rootCount: 30)
        let store = makeStore(repository)
        let latest = observe(store)
        defer { latest.stop() }
        #expect(await windowWaitUntil { latest.value?.isFromCache == false })
        #expect(latest.value?.hasMore == false)

        await store.loadMore(directory: "/repo")

        #expect(repository.limits == [50])
    }

    @Test func loadMoreIsANoOpWhileOneRuns() async {
        let repository = WindowFakeSessionRepository(rootCount: 300)
        let store = makeStore(repository)
        let latest = observe(store)
        defer { latest.stop() }
        #expect(await windowWaitUntil { latest.value?.isFromCache == false })

        repository.holdNext()
        let first = Task { await store.loadMore(directory: "/repo") }
        #expect(await windowWaitUntil { repository.isHeld })
        await store.loadMore(directory: "/repo")
        repository.release()
        await first.value

        #expect(repository.limits == [50, 100])
        #expect(await windowWaitUntil { latest.value?.sessions.count == 100 })
    }

    @Test func loadedWindowsSeedTheAncestryUntilTheCacheClears() async {
        let repository = WindowFakeSessionRepository(rootCount: 3)
        let store = makeStore(repository)
        let latest = observe(store)
        defer { latest.stop() }
        #expect(await windowWaitUntil { latest.value?.isFromCache == false })

        #expect(store.ancestry.rootOf("root-1") == "root-1")
        store.clearCache()
        #expect(store.ancestry.rootOf("root-1") == nil)
    }

    @Test func coldStartAsksForTheWindowTheCachePainted() async {
        let repository = WindowFakeSessionRepository(rootCount: 300)
        let cache = await cachedWindow(count: 100)
        let store = makeStore(repository, sessionCache: cache)
        let latest = observe(store)
        defer { latest.stop() }

        #expect(await windowWaitUntil { latest.value?.isFromCache == false })
        #expect(repository.limits == [100])
        #expect(latest.value?.sessions.count == 100)
    }

    @Test func coldStartRoundsACachedWindowUpToWholePages() async {
        let repository = WindowFakeSessionRepository(rootCount: 300)
        let store = makeStore(repository, sessionCache: await cachedWindow(count: 73))
        let latest = observe(store)
        defer { latest.stop() }

        #expect(await windowWaitUntil { latest.value?.isFromCache == false })
        #expect(repository.limits == [100])
    }

    @Test func coldStartCapsTheSeededWindow() async {
        let repository = WindowFakeSessionRepository(rootCount: 600)
        let store = makeStore(repository, sessionCache: await cachedWindow(count: 450))
        let latest = observe(store)
        defer { latest.stop() }

        #expect(await windowWaitUntil { latest.value?.isFromCache == false })
        #expect(repository.limits == [HomeSessionPaging.pageSize * HomeSessionPaging.maxSeededPages])
    }

    @Test func aSmallCachedWindowStillAsksForOnePage() async {
        let repository = WindowFakeSessionRepository(rootCount: 300)
        let store = makeStore(repository, sessionCache: await cachedWindow(count: 12))
        let latest = observe(store)
        defer { latest.stop() }

        #expect(await windowWaitUntil { latest.value?.isFromCache == false })
        #expect(repository.limits == [HomeSessionPaging.pageSize])
    }

    @Test func registrySeedIsIgnoredOnceAServerLoadCommitted() {
        let windows = SessionWindowRegistry()
        windows.committed(directory: "/repo", limit: 50, hasMore: true)
        windows.seededFromCache(directory: "/repo", count: 150)
        #expect(windows.limit(directory: "/repo") == 50)

        let fresh = SessionWindowRegistry()
        fresh.seededFromCache(directory: "/repo", count: 0)
        #expect(fresh.limit(directory: "/repo") == HomeSessionPaging.pageSize)
    }

    private func cachedWindow(count: Int) async -> DefaultSessionCache {
        let cache = DefaultSessionCache(store: InMemorySessionCacheStore(), connectionIdProvider: { "test-connection" })
        let sessions = (0 ..< count).map { index in
            Session(
                id: "root-\(index)", title: "Root \(index)", slug: nil, projectID: nil,
                directory: "/repo", parentID: nil, updatedAtEpochMs: Int64(count - index)
            )
        }
        await cache.rememberSessions(worktree: "/repo", sessions: sessions)
        return cache
    }

    private func makeStore(
        _ repository: WindowFakeSessionRepository,
        eventStream: FakeForegroundEventStream = FakeForegroundEventStream(),
        sessionCache: any SessionCache = NoOpSessionCache.shared
    ) -> DefaultSessionLiveStore {
        DefaultSessionLiveStore(
            sessionRepository: repository,
            eventStream: eventStream,
            sessionCache: sessionCache
        )
    }

    private func observe(_ store: DefaultSessionLiveStore) -> LatestWindow {
        let latest = LatestWindow()
        latest.task = Task { @MainActor in
            for await snapshot in store.observeSessions(directory: "/repo") {
                latest.value = snapshot
            }
        }
        return latest
    }
}

@MainActor
private final class LatestWindow {
    var value: SessionListSnapshot?
    var task: Task<Void, Never>?

    func stop() { task?.cancel() }
}

@MainActor
private func windowWaitUntil(timeoutMs: Int = 2_000, _ predicate: @MainActor () -> Bool) async -> Bool {
    let deadline = Date().addingTimeInterval(TimeInterval(timeoutMs) / 1_000)
    while Date() < deadline {
        if predicate() { return true }
        try? await Task.sleep(for: .milliseconds(10))
    }
    return predicate()
}

/// `rootCount` roots, newest first; records the limit of every window request.
private final class WindowFakeSessionRepository: SessionRepository, @unchecked Sendable {
    private let lock = NSLock()
    private let roots: [Session]
    private var _limits: [Int] = []
    private var holdNextWindow = false
    private var held: CheckedContinuation<Void, Never>?

    init(rootCount: Int) {
        roots = (0 ..< rootCount).map { index in
            Session(
                id: "root-\(index)", title: "Root \(index)", slug: nil, projectID: nil,
                directory: "/repo", parentID: nil, updatedAtEpochMs: Int64(rootCount - index)
            )
        }
    }

    var limits: [Int] { lock.withLock { _limits } }
    var isHeld: Bool { lock.withLock { held != nil } }

    func holdNext() {
        lock.withLock { holdNextWindow = true }
    }

    func release() {
        let continuation = lock.withLock {
            let continuation = held
            held = nil
            return continuation
        }
        continuation?.resume()
    }

    func listRootSessionsWindow(directory _: String, limit: Int) async throws -> SessionWindow {
        let hold = lock.withLock {
            _limits.append(limit)
            let hold = holdNextWindow
            holdNextWindow = false
            return hold
        }
        if hold {
            await withCheckedContinuation { continuation in
                lock.withLock { held = continuation }
            }
        }
        return SessionWindow(sessions: Array(roots.prefix(limit)), hasMore: roots.count > limit)
    }

    func listSessions(directory _: String?) async throws -> [Session] { roots }
    func createSession(parentID _: String?, title _: String?, directory _: String?) async throws -> Session { fatalError() }
    func getAllSessionStatuses(directory _: String?) async throws -> [SessionStatus] { [] }
    func getSession(id _: String, directory _: String?) async throws -> Session {
        throw SessionError.http(statusCode: 404, message: nil)
    }
    func updateSession(id _: String, title _: String?, directory _: String?) async throws -> Session { fatalError() }
    func archiveSession(id _: String, directory _: String?) async throws -> Session { fatalError() }
    func deleteSession(id _: String, directory _: String?) async throws -> Bool { fatalError() }
    func listChildSessions(id _: String) async throws -> [Session] { [] }
    func listSessionTodos(id _: String, directory _: String?) async throws -> [SessionTodo] { [] }
    func initializeSessionAgents(id _: String, messageID _: String, providerID _: String, modelID _: String) async throws -> Bool { fatalError() }
    func forkSession(id _: String, atMessageID _: String?) async throws -> Session { fatalError() }
    func abortSession(id _: String, directory _: String?) async throws -> Bool { fatalError() }
    func shareSession(id _: String) async throws -> Session { fatalError() }
    func unshareSession(id _: String) async throws -> Session { fatalError() }
    func getSessionDiff(id _: String, messageID _: String?, directory _: String?) async throws -> [FileDiff] { [] }
    func summarizeSession(id _: String, providerID _: String, modelID _: String) async throws -> Bool { fatalError() }
    func revertSession(id _: String, messageID _: String, partID _: String?) async throws -> Bool { fatalError() }
    func unrevertSession(id _: String) async throws -> Bool { fatalError() }
    func respondToPermission(
        sessionID _: String,
        permissionID _: String,
        decision _: PermissionDecision,
        directory _: String?,
        message _: String?
    ) async throws -> Bool { fatalError() }
}

/// #1263 review: the ledger a list load keeps while it has no rows yet.
struct SessionListPatchJournalTests {
    private func row(_ id: String, _ title: String, updated: Int64) -> Session {
        Session(id: id, title: title, slug: nil, projectID: nil, directory: "/repo", parentID: nil, updatedAtEpochMs: updated)
    }

    @Test func deletesStayDeletedAndRenamesApplyOnCommit() {
        let journal = SessionListPatchJournal()
        journal.beginLoad()
        journal.note(deleted: "b")
        journal.note(title: "Renamed", sessionID: "a")
        journal.note(title: "Ignored", sessionID: "b")
        let seen = journal.endLoad()
        let rows = SessionListPatch.merge(
            rest: [row("a", "Old", updated: 3), row("b", "B", updated: 2), row("c", "C", updated: 1)],
            patched: seen.patched,
            deleted: seen.deleted,
            titles: seen.titles
        )
        #expect(rows.map(\.id) == ["a", "c"])
        #expect(rows.map(\.title) == ["Renamed", "C"])
    }

    @Test func nothingIsRecordedOutsideALoad() {
        let journal = SessionListPatchJournal()
        journal.note(deleted: "b")
        journal.note(title: "Renamed", sessionID: "a")
        journal.beginLoad()
        let seen = journal.endLoad()
        #expect(seen.deleted.isEmpty && seen.titles.isEmpty && seen.patched.isEmpty)
    }

    @Test func aLaterUpsertWinsOverAnEarlierRename() {
        let journal = SessionListPatchJournal()
        journal.beginLoad()
        journal.note(title: "Renamed", sessionID: "a")
        journal.note(upserted: row("a", "Upserted", updated: 9))
        let seen = journal.endLoad()
        #expect(seen.titles.isEmpty)
        #expect(seen.patched["a"]?.title == "Upserted")
    }
}
