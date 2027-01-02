import Foundation
import Testing
@testable import OpenCode_Mobile

struct SessionListRefreshThrottleTests {
    @Test func firstEventWaitsTheSettleTime() {
        var throttle = SessionListRefreshThrottle()
        #expect(throttle.onEvent(nowMs: 1_000) == 1_150)
        // More events before the timer fires add no timer.
        #expect(throttle.onEvent(nowMs: 1_050) == nil)
    }

    @Test func aSteadyEventStreamStillFetchesWithinTheBound() {
        var throttle = SessionListRefreshThrottle()
        var fetchStarts: [Int64] = []
        var nextAt = throttle.onEvent(nowMs: 0)
        var now: Int64 = 0
        let roundTrip: Int64 = 200
        // One event every 50 ms for 5 s: a trailing debounce would never fire.
        while now < 5_000 {
            if let at = nextAt, now >= at {
                fetchStarts.append(now)
                _ = throttle.fetchStarted(nowMs: now)
                nextAt = nil
            }
            if let started = fetchStarts.last, throttle.inFlight, now >= started + roundTrip {
                nextAt = throttle.fetchFinished(nowMs: now)
            }
            if let at = throttle.onEvent(nowMs: now) { nextAt = at }
            now += 50
        }
        #expect(fetchStarts.first == 150)
        #expect(fetchStarts.count >= 4)
        for (previous, next) in zip(fetchStarts, fetchStarts.dropFirst()) {
            #expect(next - previous >= SessionListRefreshPolicy.minIntervalMs)
            #expect(next - previous <= SessionListRefreshPolicy.minIntervalMs + 50)
        }
    }

    @Test func anEventDuringAFetchNeverCancelsItAndFetchesAgainAfterTheMinimumInterval() {
        var throttle = SessionListRefreshThrottle()
        _ = throttle.onEvent(nowMs: 0)
        let wait = throttle.fetchStarted(nowMs: 150)
        #expect(wait == 150)
        #expect(throttle.onEvent(nowMs: 300) == nil)
        #expect(throttle.inFlight)
        #expect(throttle.fetchFinished(nowMs: 400) == 1_150)
    }

    @Test func noEventsDuringAFetchMeansNoSecondFetch() {
        var throttle = SessionListRefreshThrottle()
        _ = throttle.onEvent(nowMs: 0)
        _ = throttle.fetchStarted(nowMs: 150)
        #expect(throttle.fetchFinished(nowMs: 400) == nil)
        // The next event after quiet waits the settle time, but not before the minimum interval.
        #expect(throttle.onEvent(nowMs: 500) == 1_150)
        #expect(throttle.onEvent(nowMs: 600) == nil)
    }
}

struct SessionListEventFilterTests {
    private let rows = [
        Session(id: "ses-1", title: "One", slug: nil, projectID: "prj-a", directory: "/a", parentID: nil, updatedAtEpochMs: 10),
    ]

    @Test func anEventForAnotherDirectoryDoesNotRefetch() {
        let event = OpencodeEvent(type: "session.created", sessionID: "ses-9", directory: "/b")
        let change = event.sessionListChange(fullSessionPayloads: true)!
        #expect(!SessionListEventFilter.isRelevant(event, change: change, directory: "/a", sessions: rows))
    }

    @Test func anEventForThisDirectoryOrAKnownSessionOrProjectIsRelevant() {
        let created = OpencodeEvent(type: "session.created", sessionID: "ses-9", directory: "/a")
        #expect(SessionListEventFilter.isRelevant(created, change: created.sessionListChange(fullSessionPayloads: true)!, directory: "/a", sessions: rows))
        let known = OpencodeEvent(type: "session.updated", sessionID: "ses-1", rawProperties: ["location": .dictionary([:])], directory: "/elsewhere")
        #expect(SessionListEventFilter.isRelevant(known, change: known.sessionListChange(fullSessionPayloads: true)!, directory: "/a", sessions: rows))
        let project = OpencodeEvent(type: "session.created", sessionID: "ses-8", rawProperties: ["projectID": .string("prj-a")])
        #expect(SessionListEventFilter.isRelevant(project, change: project.sessionListChange(fullSessionPayloads: true)!, directory: "/a", sessions: rows))
    }

    @Test func anUnattributedEventForAnUnknownSessionRefetchesAsTheSafeDefault() {
        let event = OpencodeEvent(type: "session.created", sessionID: "ses-9")
        #expect(SessionListEventFilter.isRelevant(event, change: event.sessionListChange(fullSessionPayloads: true)!, directory: "/a", sessions: rows))
    }

    /// #1263 E2E: a v2 run end (`session.idle`, session id only) for a session this list does
    /// not hold must not refetch it; only events that can add a row default to "relevant".
    @Test func aRunEndForASessionNotInTheListIsIgnored() {
        let idle = OpencodeEvent(type: "session.idle", sessionID: "ses-9")
        #expect(!SessionListEventFilter.isRelevant(idle, change: .refetch, directory: "/a", sessions: rows, canAddRow: false))
        let own = OpencodeEvent(type: "session.idle", sessionID: "ses-1")
        #expect(SessionListEventFilter.isRelevant(own, change: .refetch, directory: "/a", sessions: rows, canAddRow: false))
    }

    @Test func aDeleteOfASessionNotInTheListIsIgnored() {
        let event = OpencodeEvent(type: "session.deleted", sessionID: "ses-9")
        #expect(!SessionListEventFilter.isRelevant(event, change: event.sessionListChange(fullSessionPayloads: true)!, directory: "/a", sessions: rows))
    }
}

struct SessionListChangeTests {
    @Test func v1PayloadsUpsertAndDeletesRemove() {
        let info: [String: AnySendable] = [
            "id": .string("ses-1"), "title": .string("T"), "time": .dictionary(["updated": .int(5)]),
        ]
        let updated = OpencodeEvent(type: "session.updated", sessionID: "ses-1", rawProperties: ["info": .dictionary(info)])
        #expect(updated.sessionListChange(fullSessionPayloads: true) == .upsert(sessionID: "ses-1", info: info))
        let deleted = OpencodeEvent(type: "session.deleted", sessionID: nil, rawProperties: ["info": .dictionary(["id": .string("ses-1")])])
        #expect(deleted.sessionListChange(fullSessionPayloads: true) == .remove(sessionID: "ses-1"))
    }

    /// #1263 review: whether an event upserts the row is the server's capability
    /// (`sessionEventsCarrySession`), not a guess from the payload shape.
    @Test func onlyServersWhoseEventsCarryTheSessionUpsert() {
        let info: [String: AnySendable] = [
            "id": .string("ses-1"), "title": .string("T"), "time": .dictionary(["updated": .int(5)]),
        ]
        let updated = OpencodeEvent(type: "session.updated", sessionID: "ses-1", rawProperties: ["info": .dictionary(info)])
        #expect(ServerCapabilities.forProtocol(.v1).sessionEventsCarrySession)
        #expect(!ServerCapabilities.forProtocol(.v2).sessionEventsCarrySession)
        #expect(updated.sessionListChange(fullSessionPayloads: true) == .upsert(sessionID: "ses-1", info: info))
        #expect(updated.sessionListChange(fullSessionPayloads: false) == .refetch)
    }

    @Test func v2RenamePatchesArchiveRemovesAndTheRestRefetch() {
        let renamed = OpencodeEvent(
            type: "session.updated",
            sessionID: "ses-1",
            rawProperties: ["info": .dictionary(["id": .string("ses-1"), "sessionID": .string("ses-1"), "title": .string("New")])]
        )
        #expect(renamed.sessionListChange(fullSessionPayloads: false) == .patchTitle(sessionID: "ses-1", title: "New"))
        #expect(OpencodeEvent(type: "session.archived", sessionID: "ses-1").sessionListChange(fullSessionPayloads: false) == .remove(sessionID: "ses-1"))
        #expect(OpencodeEvent(type: "session.unarchived", sessionID: "ses-1").sessionListChange(fullSessionPayloads: false) == .refetch)
        let forked = OpencodeEvent(type: "session.created", sessionID: "ses-2", rawProperties: ["forkedFromSessionID": .string("ses-1")])
        #expect(forked.sessionListChange(fullSessionPayloads: false) == .refetch)
        let moved = OpencodeEvent(type: "session.updated", sessionID: "ses-1", rawProperties: ["location": .dictionary(["directory": .string("/b")])])
        #expect(moved.sessionListChange(fullSessionPayloads: false) == .refetch)
    }

    @Test func v2AgentAndModelSwitchesTouchNoRow() {
        let agent = OpencodeEvent(type: "session.updated", sessionID: "ses-1", rawProperties: ["agent": .string("build")])
        #expect(agent.sessionListChange(fullSessionPayloads: false) == nil)
        let model = OpencodeEvent(type: "session.updated", sessionID: "ses-1", rawProperties: ["model": .dictionary([:])])
        #expect(model.sessionListChange(fullSessionPayloads: false) == nil)
        #expect(OpencodeEvent(type: "message.updated", sessionID: "ses-1").sessionListChange(fullSessionPayloads: false) == nil)
    }

    @Test func eventDirectoryComesFromTheStreamOrThePayload() {
        #expect(OpencodeEvent(type: "x", sessionID: nil, directory: "/a").eventDirectory == "/a")
        let v2 = OpencodeEvent(type: "x", sessionID: nil, rawProperties: ["location": .dictionary(["directory": .string("/b")])])
        #expect(v2.eventDirectory == "/b")
        #expect(OpencodeEvent(type: "x", sessionID: nil).eventDirectory == nil)
    }

    @Test func v1GlobalEnvelopeDirectoryIsStamped() {
        let line = #"{"directory":"/repo","payload":{"type":"session.deleted","properties":{"info":{"id":"ses-1"}}}}"#
        let event = EventDomainAdapter().parseEvent(dataLine: line)
        #expect(event?.directory == "/repo")
    }
}

struct SessionListPatchTests {
    private func session(_ id: String, updated: Int64, title: String = "T", parent: String? = nil, directory: String = "/a") -> Session {
        Session(id: id, title: title, slug: nil, projectID: nil, directory: directory, parentID: parent, updatedAtEpochMs: updated)
    }

    @Test func upsertInsertsSortedAndTrimsToTheWindow() {
        let rows = [session("b", updated: 20), session("a", updated: 10)]
        let new = session("c", updated: 30)
        let patched = SessionListPatch.apply(.upsert(sessionID: "c", info: [:]), to: rows, limit: 2) { _ in new }
        #expect(patched?.map(\.id) == ["c", "b"])
    }

    @Test func upsertOfAChildOrArchivedSessionRemovesIt() {
        let rows = [session("b", updated: 20)]
        let child = session("b", updated: 30, parent: "p")
        #expect(SessionListPatch.apply(.upsert(sessionID: "b", info: [:]), to: rows, limit: 20) { _ in child } == [])
    }

    @Test func undecodablePayloadAndUnknownRenameFallBackToRefetch() {
        let rows = [session("a", updated: 10)]
        #expect(SessionListPatch.apply(.upsert(sessionID: "x", info: [:]), to: rows, limit: 20) { _ in nil } == nil)
        #expect(SessionListPatch.apply(.patchTitle(sessionID: "x", title: "N"), to: rows, limit: 20) { _ in nil } == nil)
        #expect(SessionListPatch.apply(.refetch, to: rows, limit: 20) { _ in nil } == nil)
        #expect(SessionListPatch.apply(.patchTitle(sessionID: "a", title: "N"), to: rows, limit: 20) { _ in nil }?.first?.title == "N")
        #expect(SessionListPatch.apply(.remove(sessionID: "a"), to: rows, limit: 20) { _ in nil } == [])
    }

    @Test func mergeKeepsNewerRowsAndDeletionsSinceTheLoadStarted() {
        let rest = [session("a", updated: 10, title: "old"), session("b", updated: 9), session("gone", updated: 8)]
        let merged = SessionListPatch.merge(
            rest: rest,
            patched: ["a": session("a", updated: 12, title: "new"), "c": session("c", updated: 15)],
            deleted: ["gone"]
        )
        #expect(merged.map(\.id) == ["c", "a", "b"])
        #expect(merged.first { $0.id == "a" }?.title == "new")
        // A patch older than the REST row loses.
        let stale = SessionListPatch.merge(rest: [session("a", updated: 20, title: "rest")], patched: ["a": session("a", updated: 5, title: "patch")], deleted: [])
        #expect(stale.first?.title == "rest")
    }

    @Test func v1InfoDecodesWithTheRestDecoder() {
        let info: [String: AnySendable] = [
            "id": .string("ses-1"),
            "title": .string("Hello"),
            "projectID": .string("prj"),
            "directory": .string("/a"),
            "version": .string("1"),
            "time": .dictionary(["created": .int(1), "updated": .int(2)]),
        ]
        let decoded = SessionEventDecoder.session(fromInfo: info)
        #expect(decoded?.id == "ses-1")
        #expect(decoded?.title == "Hello")
        #expect(decoded?.updatedAtEpochMs == 2)
    }
}

struct V2LocationCacheTests {
    @Test func oneFetchPerDirectoryUntilInvalidatedOrExpired() async throws {
        let now = Locked<Int64>(0)
        let cache = V2LocationCache { now.value }
        let fetches = Locked(0)
        let fetch: V2LocationCache.Fetch = {
            fetches.mutate { $0 += 1 }
            return location(project: "prj")
        }
        #expect(try await cache.scope(connection: "c", directory: "/a", fetch: fetch) == .project("prj"))
        _ = try await cache.scope(connection: "c", directory: "/a", fetch: fetch)
        #expect(fetches.value == 1)
        _ = try await cache.scope(connection: "c", directory: "/b", fetch: fetch)
        #expect(fetches.value == 2)
        // Another connection never reuses this one's answer.
        _ = try await cache.scope(connection: "other", directory: "/a", fetch: fetch)
        #expect(fetches.value == 3)
        cache.invalidate(directory: "/a")
        _ = try await cache.scope(connection: "c", directory: "/a", fetch: fetch)
        #expect(fetches.value == 4)
        now.mutate { $0 = V2LocationCache.ttlMs }
        _ = try await cache.scope(connection: "c", directory: "/b", fetch: fetch)
        #expect(fetches.value == 5)
    }

    @Test func projectResolutionAndListScopeShareOneRead() async throws {
        let cache = V2LocationCache { 0 }
        let fetches = Locked(0)
        let fetch: V2LocationCache.Fetch = {
            fetches.mutate { $0 += 1 }
            return location(project: "proj")
        }
        #expect(try await cache.scope(connection: "c", directory: "/a", fetch: fetch) == .project("proj"))
        #expect(try await cache.location(connection: "c", directory: "/a", fetch: fetch).project?.id == "proj")
        #expect(fetches.value == 1)
        _ = try await cache.location(connection: "c", directory: "/b", fetch: fetch)
        #expect(try await cache.scope(connection: "c", directory: "/b", fetch: fetch) == .project("proj"))
        #expect(fetches.value == 2)
    }

    @Test func reportsAMissingFolderButNotAServerWithoutTheRoute() async throws {
        let reports = Locked<[String]>([])
        let cache = V2LocationCache(
            nowMs: { 0 },
            reportMissing: { connection, directory, isMissing in
                reports.mutate { $0.append("\(connection) \(directory) \(isMissing)") }
            }
        )

        _ = try await cache.location(connection: "c", directory: "/a") { location(project: "proj") }
        _ = try? await cache.location(connection: "c", directory: "/gone") {
            throw ProjectsAPIError.httpStatus(404, #"{"_tag":"LocationNotFoundError"}"#)
        }
        _ = try? await cache.location(connection: "c", directory: "/old") {
            throw ProjectsAPIError.httpStatus(404, "Not Found")
        }

        // The session list's client has its own error type.
        _ = try? await cache.scope(connection: "c", directory: "/gone-too") {
            throw SessionsAPIError.httpStatus(404, #"{"_tag":"LocationNotFoundError"}"#)
        }

        #expect(reports.value == ["c /a false", "c /gone true", "c /gone-too true"])
    }

    /// #1263 E2E (cause 1): with a persisted scope, project resolution does not read ahead of
    /// the list: its location read waits for the directory's first list, and doubles as the
    /// revalidation.
    @Test func withAPersistedScopeProjectResolutionWaitsForTheFirstList() async throws {
        let background = Locked<[@Sendable () async -> Void]>([])
        let cache = V2LocationCache(
            nowMs: { 0 },
            seed: { _ in .project("proj") },
            revalidateInBackground: { work in background.mutate { $0.append(work) } }
        )
        let fetches = Locked(0)
        let fetch: V2LocationCache.Fetch = {
            fetches.mutate { $0 += 1 }
            return location(project: "proj")
        }
        let resolution = Task { try await cache.location(connection: "c", directory: "/a", fetch: fetch) }
        #expect(!(await coordinatorWaitUntil(timeoutMs: 200) { fetches.value > 0 }))
        // The list read: the persisted scope at once, no location call.
        #expect(try await cache.scope(connection: "c", directory: "/a", fetch: fetch) == .project("proj"))
        #expect(fetches.value == 0)
        cache.noteListed(directory: "/a")
        #expect(try await resolution.value.project?.id == "proj")
        #expect(fetches.value == 1)
        // The background revalidation finds the answer fresh: no second read.
        for work in background.value { await work() }
        #expect(fetches.value == 1)
    }

    /// #1263 E2E (cause 2): project resolution seeded the entry first; the list's own lookup
    /// still answers from the persisted scope instead of reading the location.
    @Test func aListAfterProjectResolutionSeededTheEntryUsesThePersistedScope() async throws {
        let cache = V2LocationCache(nowMs: { 0 }, seed: { _ in .project("proj") })
        let fetches = Locked(0)
        let fetch: V2LocationCache.Fetch = {
            fetches.mutate { $0 += 1 }
            return location(project: "proj")
        }
        let resolution = Task { try await cache.location(connection: "c", directory: "/a", fetch: fetch) }
        _ = await coordinatorWaitUntil(timeoutMs: 200) { false }
        #expect(try await cache.scope(connection: "c", directory: "/a", fetch: fetch) == .project("proj"))
        #expect(fetches.value == 0)
        cache.noteListed(directory: "/a")
        _ = try await resolution.value
        #expect(fetches.value == 1)
    }

    @Test func aLocationReadWaitsForTheFirstListAtMostItsCap() async throws {
        let cache = V2LocationCache(nowMs: { 0 }, seed: { _ in .directory }, sleep: { _ in })
        let fetches = Locked(0)
        _ = try await cache.location(connection: "c", directory: "/a") {
            fetches.mutate { $0 += 1 }
            return location(project: nil)
        }
        #expect(fetches.value == 1)
    }

    @Test func concurrentCallersShareOneFetch() async throws {
        let cache = V2LocationCache { 0 }
        let fetches = Locked(0)
        let gate = LoaderGate()
        let fetch: V2LocationCache.Fetch = {
            fetches.mutate { $0 += 1 }
            await gate.wait()
            return location(project: nil)
        }
        async let first = cache.scope(connection: "c", directory: "/a", fetch: fetch)
        async let second = cache.scope(connection: "c", directory: "/a", fetch: fetch)
        _ = await coordinatorWaitUntil { fetches.value == 1 }
        gate.release()
        let results = try await [first, second]
        #expect(results == [.directory, .directory])
        #expect(fetches.value == 1)
    }

    /// A caller suspended while seeding, while another caller's read lands, reuses that answer
    /// instead of reading again (the race behind a `concurrentCallersShareOneFetch` flake).
    @Test func aCallerThatWasSeedingReusesTheAnswerThatLandedMeanwhile() async throws {
        let seeds = Locked(0)
        let seedGate = LoaderGate()
        let cache = V2LocationCache(nowMs: { 0 }, seed: { _ in
            seeds.mutate { $0 += 1 }
            if seeds.value == 1 { await seedGate.wait() }
            return nil
        })
        let fetches = Locked(0)
        let fetch: V2LocationCache.Fetch = {
            fetches.mutate { $0 += 1 }
            return location(project: nil)
        }
        // The first caller is held in its seed; the second reads and stores the answer.
        async let held = cache.scope(connection: "c", directory: "/a", fetch: fetch)
        _ = await coordinatorWaitUntil { seeds.value == 1 }
        #expect(try await cache.scope(connection: "c", directory: "/a", fetch: fetch) == .directory)
        seedGate.release()
        #expect(try await held == .directory)
        #expect(fetches.value == 1)
    }

    @Test func transportFailureUsesTheAnswerStillKnownOrSurfaces() async throws {
        let now = Locked<Int64>(0)
        let cache = V2LocationCache { now.value }
        await #expect(throws: URLError.self) {
            _ = try await cache.scope(connection: "c", directory: "/a") { throw URLError(.timedOut) }
        }
        _ = try await cache.scope(connection: "c", directory: "/a") { location(project: "prj") }
        now.mutate { $0 = V2LocationCache.ttlMs }
        let fallback = try await cache.scope(connection: "c", directory: "/a") { throw URLError(.timedOut) }
        #expect(fallback == .project("prj"))
    }

    @Test func aPersistedScopeServesAColdStartAndIsRevalidatedInTheBackground() async throws {
        let persisted = Locked<[String: V2LocationCache.Scope]>(["/a": .project("prj-old")])
        let background = Locked<[@Sendable () async -> Void]>([])
        let cache = V2LocationCache(
            nowMs: { 0 },
            seed: { persisted.value[$0] },
            persist: { directory, scope in persisted.mutate { $0[directory] = scope } },
            revalidateInBackground: { work in background.mutate { $0.append(work) } }
        )
        let fetches = Locked(0)
        let fetch: V2LocationCache.Fetch = {
            fetches.mutate { $0 += 1 }
            return location(project: "prj-new")
        }
        // Cold start: the persisted answer at once, no location call on the read path.
        #expect(try await cache.scope(connection: "c", directory: "/a", fetch: fetch) == .project("prj-old"))
        #expect(fetches.value == 0)
        #expect(background.value.count == 1)
        // The P3 revalidation waits for the directory's first list, then reads, caches and
        // persists the new answer.
        cache.noteListed(directory: "/a")
        await background.value[0]()
        #expect(fetches.value == 1)
        #expect(persisted.value["/a"] == .project("prj-new"))
        #expect(try await cache.scope(connection: "c", directory: "/a", fetch: fetch) == .project("prj-new"))
        #expect(fetches.value == 1)
    }

    @Test func aTransportFailurePersistsNothing() async {
        let persisted = Locked<[String: V2LocationCache.Scope]>([:])
        let cache = V2LocationCache(
            nowMs: { 0 },
            persist: { directory, scope in persisted.mutate { $0[directory] = scope } }
        )
        _ = try? await cache.scope(connection: "c", directory: "/a") { throw URLError(.notConnectedToInternet) }
        #expect(persisted.value.isEmpty)
    }

    @Test func entriesAreBounded() async throws {
        let fetches = Locked(0)
        let cache = V2LocationCache(nowMs: { 0 }, maxEntries: 2)
        let fetch: V2LocationCache.Fetch = {
            fetches.mutate { $0 += 1 }
            return location(project: nil)
        }
        for directory in ["/a", "/b", "/c", "/a"] {
            _ = try await cache.scope(connection: "c", directory: directory, fetch: fetch)
        }
        // "/a" was dropped as the oldest when "/c" came in.
        #expect(fetches.value == 4)
    }
}

struct SessionCacheListScopeTests {
    @Test func listScopeRoundTripsUnderTheBoundConnection() async {
        let cache = DefaultSessionCache(store: InMemorySessionCacheStore(), connectionIdProvider: { "test-connection" })
        cache.rememberListScope(worktree: "/repo", scope: .project("prj"))
        cache.rememberListScope(worktree: "/notes", scope: .directory)
        // Home records are written by a queued task: wait for them to land.
        var stored = false
        let deadline = ContinuousClock.now + TestWait.backstop
        while ContinuousClock.now < deadline {
            let repo = await cache.seedListScope(worktree: "/repo")
            let notes = await cache.seedListScope(worktree: "/notes")
            if repo == .project("prj"), notes == .directory {
                stored = true
                break
            }
            try? await Task.sleep(for: .milliseconds(10))
        }
        #expect(stored)
        let other = DefaultSessionCache(store: InMemorySessionCacheStore(), connectionIdProvider: { "other" })
        #expect(await other.seedListScope(worktree: "/repo") == nil)
    }

    @Test func codecKeepsTheDirectoryScopeAsNil() throws {
        let payload = try SessionCacheCodec.encodeListScope(.directory)
        #expect(payload.contains("schemaVersion"))
        #expect(!payload.contains("prj"))
        #expect(SessionCacheCodec.decodeListScope(payload) == .directory)
        #expect(SessionCacheCodec.decodeListScope(try SessionCacheCodec.encodeListScope(.project("prj"))) == .project("prj"))
        #expect(SessionCacheCodec.decodeListScope("{}") == nil)
    }
}

struct CoalescedReadTests {
    /// #1263 (Android parity): callers during a read share ONE follow-up read, started when it
    /// ends; each still gets an answer from a read that started after its call.
    @Test func callersDuringAReadShareOneFollowUpNewerThanTheirCalls() async throws {
        let read = CoalescedRead<Int>(collectMs: 0) { _ in }
        let first = LoaderGate()
        let requests = Locked(0)
        let fetch: @Sendable () async throws -> Int = {
            let number = requests.value + 1
            requests.mutate { $0 = number }
            if number == 1 { await first.wait() }
            return number
        }
        let a = Task { try await read.read(fetch) }
        _ = await coordinatorWaitUntil { requests.value == 1 }
        let b = Task { try await read.read(fetch) }
        _ = await coordinatorWaitUntil { read.callCount == 2 }
        let c = Task { try await read.read(fetch) }
        _ = await coordinatorWaitUntil { read.callCount == 3 }
        first.release()
        let answers = try await [a.value, b.value, c.value]
        #expect(answers == [1, 2, 2])
        #expect(requests.value == 2)
    }

    @Test func callersBeforeTheRequestStartsShareItAndLaterOnesWaitForTheNext() async throws {
        let gate = LoaderGate()
        let collected = Locked(0)
        let read = CoalescedRead<Int>(collectMs: 10) { _ in
            collected.mutate { $0 += 1 }
            await gate.wait()
        }
        let requests = Locked(0)
        let fetch: @Sendable () async throws -> Int = {
            requests.mutate { $0 += 1 }
            return requests.value
        }
        async let a = read.read(fetch)
        async let b = read.read(fetch)
        async let c = read.read(fetch)
        _ = await coordinatorWaitUntil { collected.value == 1 && read.callCount == 3 }
        gate.release()
        let first = try await [a, b, c]
        #expect(first == [1, 1, 1])
        #expect(requests.value == 1)
        let next = try await read.read(fetch)
        #expect(next == 2)
    }
}

struct TranscriptPrefetchPolicyTests {
    private func session(_ id: String, updated: Int64, unread: Bool = false) -> Session {
        var session = Session(id: id, title: id, slug: nil, projectID: nil, directory: "/a", parentID: nil, updatedAtEpochMs: updated)
        if unread { session.idleAtEpochMs = updated }
        return session
    }

    @Test func picksUnreadFirstThenNewestInHotDirectoriesWithinTheBudget() {
        let candidates = [
            TranscriptPrefetchPolicy.Candidate(session: session("old", updated: 1), directory: "/a"),
            TranscriptPrefetchPolicy.Candidate(session: session("new", updated: 9), directory: "/a"),
            TranscriptPrefetchPolicy.Candidate(session: session("unread", updated: 2, unread: true), directory: "/a"),
            TranscriptPrefetchPolicy.Candidate(session: session("cold", updated: 99), directory: "/cold"),
            TranscriptPrefetchPolicy.Candidate(session: session("mid", updated: 5), directory: "/a"),
        ]
        let picked = TranscriptPrefetchPolicy.pick(candidates, hotDirectories: ["/a"], alreadyPrefetched: ["mid"], budget: 3)
        #expect(picked.map(\.session.id) == ["unread", "new", "old"])
        #expect(TranscriptPrefetchPolicy.pick(candidates, hotDirectories: ["/a"], alreadyPrefetched: [], budget: 0).isEmpty)
    }

    /// #1263 E2E: freshness is the `updatedAt` the cache was fetched against (v1's
    /// `time.updated` trails the last message, so a message-time check never matched).
    @Test func freshnessComparesTheUpdatedAtTheCacheWasFetchedAgainst() {
        #expect(TranscriptPrefetchPolicy.isFresh(fetchedAgainst: 9, session: session("s", updated: 9)))
        #expect(!TranscriptPrefetchPolicy.isFresh(fetchedAgainst: 8, session: session("s", updated: 9)))
        #expect(!TranscriptPrefetchPolicy.isFresh(fetchedAgainst: nil, session: session("s", updated: 9)))
    }

    @Test func aPrefetchedTranscriptIsNotFetchedAgainUntilTheSessionChangesEvenWhenEmpty() async throws {
        let cache = DefaultSessionCache(store: InMemorySessionCacheStore(), connectionIdProvider: { "test-connection" })
        let fetches = Locked<[String]>([])
        let sync = MessageSync(
            listMessages: { _, _ in [] },
            listMessagePage: { sessionID, _, _ in
                fetches.mutate { $0.append(sessionID) }
                return .complete([])
            },
            store: InMemoryMessageStore(),
            eventStream: FakeForegroundEventStream(),
            sessionCache: cache
        )
        let empty = session("empty", updated: 5)
        try await sync.prefetchTail(session: empty, directory: "/a")
        try await sync.prefetchTail(session: empty, directory: "/a")
        #expect(fetches.value == ["empty"])
        try await sync.prefetchTail(session: session("empty", updated: 6), directory: "/a")
        #expect(fetches.value == ["empty", "empty"])
    }

    /// #1263 (Android parity): a running session is prefetched once while it runs (its
    /// `updatedAt` moves with every event) and once more after it stops.
    @Test func aRunningSessionIsPrefetchedOnceWhileRunningAndOnceAfter() async {
        let prefetched = Locked<[String]>([])
        let prefetcher = TranscriptPrefetcher(
            coordinator: ImmediateSyncCoordinator(),
            worldSignals: ScriptedWorldSignals(),
            isHot: { _ in true },
            isConstrained: { false },
            prefetch: { session, _ in prefetched.mutate { $0.append("\(session.id)@\(session.updatedAtEpochMs ?? 0)") } }
        )
        _ = await coordinatorWaitUntil { prefetcher.isIdle }
        prefetcher.activity(directory: "/a", busy: ["run"])
        _ = await coordinatorWaitUntil { prefetcher.isIdle }
        prefetcher.listFresh(directory: "/a", sessions: [session("run", updated: 1)])
        #expect(await coordinatorWaitUntil { prefetched.value == ["run@1"] })
        for updated in 2 ... 3 {
            _ = await coordinatorWaitUntil { prefetcher.isIdle }
            prefetcher.beginVisit()
            _ = await coordinatorWaitUntil { prefetcher.isIdle }
            prefetcher.listFresh(directory: "/a", sessions: [session("run", updated: Int64(updated))])
        }
        #expect(!(await coordinatorWaitUntil(timeoutMs: 300) { prefetched.value.count > 1 }))
        // The run ends: its final rows (updatedAt 4) arrive, then the idle status.
        _ = await coordinatorWaitUntil { prefetcher.isIdle }
        prefetcher.listFresh(directory: "/a", sessions: [session("run", updated: 4)])
        #expect(!(await coordinatorWaitUntil(timeoutMs: 200) { prefetched.value.count > 1 }))
        _ = await coordinatorWaitUntil { prefetcher.isIdle }
        prefetcher.activity(directory: "/a", busy: [])
        #expect(await coordinatorWaitUntil { prefetched.value == ["run@1", "run@4"] })
        _ = await coordinatorWaitUntil { prefetcher.isIdle }
        prefetcher.beginVisit()
        _ = await coordinatorWaitUntil { prefetcher.isIdle }
        prefetcher.listFresh(directory: "/a", sessions: [session("run", updated: 4)])
        #expect(!(await coordinatorWaitUntil(timeoutMs: 300) { prefetched.value.count > 2 }))
    }

    /// #1263 E2E: a busy/idle change re-offers the prefetcher without a new list load: the run
    /// end is read once more for the final state.
    @Test func aRunEndingReOffersWithoutANewListLoad() async {
        let prefetched = Locked<[String]>([])
        let prefetcher = TranscriptPrefetcher(
            coordinator: ImmediateSyncCoordinator(),
            worldSignals: ScriptedWorldSignals(),
            isHot: { _ in true },
            isConstrained: { false },
            prefetch: { session, _ in prefetched.mutate { $0.append(session.id) } }
        )
        _ = await coordinatorWaitUntil { prefetcher.isIdle }
        prefetcher.listFresh(directory: "/a", sessions: [session("idle-old", updated: 1)])
        #expect(await coordinatorWaitUntil { prefetched.value == ["idle-old"] })
        // A new session starts running: the patched list and the status both offer it.
        _ = await coordinatorWaitUntil { prefetcher.isIdle }
        prefetcher.activity(directory: "/a", busy: ["new"])
        _ = await coordinatorWaitUntil { prefetcher.isIdle }
        prefetcher.listFresh(directory: "/a", sessions: [session("new", updated: 5), session("idle-old", updated: 1)])
        #expect(await coordinatorWaitUntil { prefetched.value == ["idle-old", "new"] })
        // Its rows move while it runs: not read again.
        _ = await coordinatorWaitUntil { prefetcher.isIdle }
        prefetcher.listFresh(directory: "/a", sessions: [session("new", updated: 6), session("idle-old", updated: 1)])
        #expect(!(await coordinatorWaitUntil(timeoutMs: 300) { prefetched.value.count > 2 }))
        // The run ends (a status change, no new list load): read once more for its final state.
        _ = await coordinatorWaitUntil { prefetcher.isIdle }
        prefetcher.activity(directory: "/a", busy: [])
        #expect(await coordinatorWaitUntil { prefetched.value == ["idle-old", "new", "new"] })
    }

    /// #1263 (Android parity): offers only once every observed list is live and none failed.
    @Test func thePrefetcherWaitsForEveryObservedListToBeLive() async {
        let prefetched = Locked<[String]>([])
        let prefetcher = TranscriptPrefetcher(
            coordinator: ImmediateSyncCoordinator(),
            worldSignals: ScriptedWorldSignals(),
            isHot: { _ in true },
            isConstrained: { false },
            prefetch: { session, _ in prefetched.mutate { $0.append(session.id) } }
        )
        prefetcher.listRows(directory: "/a", sessions: [session("a1", updated: 1)], observed: ["/a", "/b"])
        #expect(!(await coordinatorWaitUntil(timeoutMs: 200) { !prefetched.value.isEmpty }))
        prefetcher.listRows(directory: "/b", sessions: nil, observed: ["/a", "/b"])
        #expect(!(await coordinatorWaitUntil(timeoutMs: 200) { !prefetched.value.isEmpty }))
        prefetcher.listRows(directory: "/b", sessions: [session("b1", updated: 2)], observed: ["/a", "/b"])
        #expect(await coordinatorWaitUntil { prefetched.value == ["b1", "a1"] })
    }

    /// #1263 review: a failed prefetch is logged as a warning with identifiers only, and the pass
    /// goes on; a cancelled one is not a failure.
    @Test func aFailedPrefetchIsLoggedAndThePassGoesOn() async {
        struct ReadFailed: Error {}
        let prefetched = Locked<[String]>([])
        let prefetcher = TranscriptPrefetcher(
            coordinator: ImmediateSyncCoordinator(),
            worldSignals: ScriptedWorldSignals(),
            isHot: { _ in true },
            isConstrained: { false },
            prefetch: { session, _ in
                if session.id == "fail-1263" { throw ReadFailed() }
                prefetched.mutate { $0.append(session.id) }
            }
        )
        prefetcher.listFresh(directory: "/a", sessions: [session("fail-1263", updated: 5), session("ok", updated: 1)])
        #expect(await coordinatorWaitUntil { prefetched.value == ["ok"] })
        let warning = DiagnosticLogBuffer.shared.snapshot().entries.last { $0.message.contains("prefetch failed session=fail-1263") }
        #expect(warning?.level == .warning)
        #expect(warning?.message.contains("error=ReadFailed") == true)
        #expect(warning?.message.contains("/a") == false)
    }

    @Test func aCancelledBackgroundWorkIsAPreemptionNotAFailure() {
        #expect(BackgroundOutcome(error: CancellationError()) == .preempted)
        #expect(BackgroundOutcome(error: URLError(.cancelled)) == .preempted)
        #expect(BackgroundOutcome(error: URLError(.timedOut)) == .failed(errorType: "URLError(-1001)"))
    }

    @Test func aConstrainedNetworkPrefetchesNothing() async {
        let prefetched = Locked<[String]>([])
        let prefetcher = TranscriptPrefetcher(
            coordinator: ImmediateSyncCoordinator(),
            worldSignals: ScriptedWorldSignals(),
            isHot: { _ in true },
            isConstrained: { true },
            prefetch: { session, _ in prefetched.mutate { $0.append(session.id) } }
        )
        prefetcher.listFresh(directory: "/a", sessions: [session("a1", updated: 1)])
        #expect(!(await coordinatorWaitUntil(timeoutMs: 200) { !prefetched.value.isEmpty }))
    }

    /// Visible sync work pending: the offer is skipped (no pass waits); it is offered again
    /// once that work has drained.
    @Test func anOfferDuringVisibleWorkIsSkippedAndOfferedAgainWhenItDrains() async {
        let prefetched = Locked<[String]>([])
        let coordinator = BusySyncCoordinator()
        let prefetcher = TranscriptPrefetcher(
            coordinator: coordinator,
            worldSignals: ScriptedWorldSignals(),
            isHot: { _ in true },
            isConstrained: { false },
            prefetch: { session, _ in prefetched.mutate { $0.append(session.id) } }
        )
        prefetcher.listFresh(directory: "/a", sessions: [session("a1", updated: 1)])
        #expect(!(await coordinatorWaitUntil(timeoutMs: 200) { !prefetched.value.isEmpty }))
        #expect(prefetcher.isIdle)
        coordinator.drain()
        #expect(await coordinatorWaitUntil { prefetched.value == ["a1"] })
    }

    @Test func runningSessionsRankWithUnreadAheadOfNewer() {
        let candidates = [
            TranscriptPrefetchPolicy.Candidate(session: session("new", updated: 9), directory: "/a"),
            TranscriptPrefetchPolicy.Candidate(session: session("running", updated: 1), directory: "/a", isRunning: true),
            TranscriptPrefetchPolicy.Candidate(session: session("unread", updated: 2, unread: true), directory: "/a"),
        ]
        let picked = TranscriptPrefetchPolicy.pick(candidates, hotDirectories: ["/a"], alreadyPrefetched: [], budget: 3)
        #expect(picked.map(\.session.id) == ["unread", "running", "new"])
    }

    @Test func thePrefetcherRanksSessionsTheStatusStoreReportsBusyFirst() async {
        let prefetched = Locked<[String]>([])
        let prefetcher = TranscriptPrefetcher(
            coordinator: ImmediateSyncCoordinator(),
            worldSignals: ScriptedWorldSignals(),
            isHot: { _ in true },
            isConstrained: { false },
            prefetch: { session, _ in prefetched.mutate { $0.append(session.id) } }
        )
        _ = await coordinatorWaitUntil { prefetcher.isIdle }
        prefetcher.activity(directory: "/a", busy: ["busy"])
        _ = await coordinatorWaitUntil { prefetcher.isIdle }
        prefetcher.listFresh(directory: "/a", sessions: [session("newest", updated: 9), session("busy", updated: 1)])
        let done = await coordinatorWaitUntil { prefetched.value.count == 2 }
        #expect(done)
        #expect(prefetched.value == ["busy", "newest"])
    }

    @Test func v1IsHotOnlyWithItsOwnLeaseLive() {
        let snapshot = LiveConnectionSnapshot.v1(directories: ["/a", "/b"], live: ["/a"])
        #expect(TranscriptPrefetchPolicy.isHot(directory: "/a", snapshot: snapshot))
        #expect(!TranscriptPrefetchPolicy.isHot(directory: "/b", snapshot: snapshot))
        // A directory without its own lease is not hot through the global stream.
        #expect(!TranscriptPrefetchPolicy.isHot(directory: "/c", snapshot: snapshot))
        #expect(TranscriptPrefetchPolicy.isHot(directory: "/c", snapshot: .v2(live: true)))
    }

    @Test func aCacheAtLeastAsNewAsTheSessionIsCurrent() {
        let cached = [Message(id: "m", role: .assistant, text: "t", model: nil, mode: nil, sentAtEpochMs: 5, completedAtEpochMs: 9)]
        #expect(TranscriptPrefetchPolicy.isCacheCurrent(cached, session: session("s", updated: 9)))
        #expect(!TranscriptPrefetchPolicy.isCacheCurrent(cached, session: session("s", updated: 10)))
        #expect(!TranscriptPrefetchPolicy.isCacheCurrent(nil, session: session("s", updated: 1)))
    }
}

/// Runs background work at once and reports no pending sync work.
private final class ImmediateSyncCoordinator: SyncCoordinator, @unchecked Sendable {
    func register(key: ProjectionKey, spec _: LoadSpec, loader _: @escaping @Sendable () async throws -> Void) -> SyncRegistration {
        SyncRegistration(id: UUID(), key: key)
    }
    func unregister(_: SyncRegistration) {}
    func observe(_: ProjectionKey) -> AsyncStream<ProjectionState> { AsyncStream { $0.finish() } }
    func ensureFresh(_: ProjectionKey) async {}
    func invalidate(_: ProjectionKey?) {}
    func markFocused(_: ProjectionKey?) {}
    func visible(_: ProjectionKey, _: Bool) {}
}

private func location(project: String?, root: String = "/repo") -> V2LocationInfoDTO {
    V2LocationInfoDTO(
        directory: root,
        workspaceID: nil,
        project: project.map { V2LocationProjectDTO(id: $0, directory: root, canonical: root) }
    )
}

/// Reports visible work pending until `drain()`.
private final class BusySyncCoordinator: SyncCoordinator, @unchecked Sendable {
    private let lock = NSLock()
    private var busy = true
    private var waiters: [CheckedContinuation<Void, Never>] = []

    func drain() {
        let pending = lock.withLock { () -> [CheckedContinuation<Void, Never>] in
            busy = false
            defer { waiters.removeAll() }
            return waiters
        }
        pending.forEach { $0.resume() }
    }

    func hasPendingWork(atOrAbove _: SyncPriority) -> Bool { lock.withLock { busy } }

    func waitForIdle(atOrAbove _: SyncPriority) async {
        await withCheckedContinuation { (continuation: CheckedContinuation<Void, Never>) in
            let now = lock.withLock { () -> Bool in
                if !busy { return true }
                waiters.append(continuation)
                return false
            }
            if now { continuation.resume() }
        }
    }

    func register(key: ProjectionKey, spec _: LoadSpec, loader _: @escaping @Sendable () async throws -> Void) -> SyncRegistration {
        SyncRegistration(id: UUID(), key: key)
    }
    func unregister(_: SyncRegistration) {}
    func observe(_: ProjectionKey) -> AsyncStream<ProjectionState> { AsyncStream { $0.finish() } }
    func ensureFresh(_: ProjectionKey) async {}
    func invalidate(_: ProjectionKey?) {}
    func markFocused(_: ProjectionKey?) {}
    func visible(_: ProjectionKey, _: Bool) {}
}
