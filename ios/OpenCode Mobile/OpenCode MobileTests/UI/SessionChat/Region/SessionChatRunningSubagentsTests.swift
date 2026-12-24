import Foundation
import Testing
@testable import OpenCode_Mobile

@MainActor
struct SessionChatRunningSubagentsTests {
    private let jobs = ScriptedJobRepository()
    private let sessions = ScriptedSessionTree()

    @Test func aChildWithAJobGetsItsSessionsTitleAndAgent() async throws {
        let region = makeRegion()

        jobs.yield([RunningJob(id: "job_1", sessionID: "ses_a")])

        let row = SessionChatRunningSubagent(sessionID: "ses_a", parentID: "ses_root", title: "Title ses_a", agentName: "explore", startedAtMs: 5)
        try #require(await waitUntil { region.state == [row] })
        region.stop()
    }

    @Test func withoutJobDataNothingIsReadAndABusyChildAddsNoRow() async throws {
        let region = makeRegion()
        jobs.yield([RunningJob(id: "job_1", sessionID: "ses_a")])
        try #require(await waitUntil { region.state.count == 1 })

        jobs.yield(nil)
        try #require(await waitUntil { region.state.isEmpty })
        let reads = sessions.reads
        region.setBusy(["ses_a", "ses_new"])

        #expect(region.state.isEmpty)
        #expect(sessions.reads == reads)
        region.stop()
    }

    @Test func aDeeperJobReadsTheParentsItNeeds() async throws {
        sessions.add("ses_deep", parent: "ses_a")
        let region = makeRegion()

        jobs.yield([RunningJob(id: "job_1", sessionID: "ses_deep")])

        try #require(await waitUntil { region.state.map(\.sessionID) == ["ses_a", "ses_deep"] })
        #expect(sessions.reads == ["ses_root", "ses_deep"])
        region.stop()
    }

    @Test func aSessionThatCannotBeReadIsTriedAgainOnlyAfterTheNextList() async throws {
        let region = makeRegion()
        jobs.yield([RunningJob(id: "job_1", sessionID: "ses_deep")])
        try #require(await waitUntil { sessions.reads == ["ses_root", "ses_deep"] })
        region.setBusy(["ses_a"])
        #expect(region.state.map(\.sessionID) == ["ses_a"])

        sessions.add("ses_deep", parent: "ses_a")
        jobs.yield([RunningJob(id: "job_1", sessionID: "ses_deep")], revision: 2)

        try #require(await waitUntil { region.state.map(\.sessionID) == ["ses_a", "ses_deep"] })
        #expect(sessions.reads == ["ses_root", "ses_deep", "ses_root", "ses_deep"])
        region.stop()
    }

    @Test func aSubagentJobNamesItsRowUntilTheSessionIsRead() async throws {
        let region = makeRegion()

        jobs.yield([RunningJob(id: "job_1", sessionID: "ses_root", childSessionID: "ses_new", agentName: "general", description: "Run the build")])

        let row = SessionChatRunningSubagent(sessionID: "ses_new", parentID: "ses_root", title: "Run the build", agentName: "general", startedAtMs: nil)
        try #require(await waitUntil { region.state == [row] })
        region.stop()
    }

    private func makeRegion() -> SessionChatRunningSubagents {
        let sessions = sessions
        let region = SessionChatRunningSubagents(
            sessionID: "ses_root",
            jobRepository: jobs,
            listChildSessions: { sessions.children(of: $0) },
            getSession: { try sessions.session($0) }
        )
        region.start()
        return region
    }

    private func waitUntil(_ predicate: @MainActor () -> Bool) async -> Bool {
        let deadline = Date().addingTimeInterval(TimeInterval(TestWait.backstopMs) / 1_000)
        while Date() < deadline {
            if predicate() { return true }
            try? await Task.sleep(for: .milliseconds(10))
        }
        return predicate()
    }
}

private final class ScriptedJobRepository: SessionJobRepository, @unchecked Sendable {
    private let updates = AsyncStream.makeStream(of: SessionRunningJobs?.self)

    func yield(_ jobs: [RunningJob]?, revision: Int = 1) {
        updates.continuation.yield(jobs.map { SessionRunningJobs(jobs: $0, revision: revision) })
    }

    func runningJobs(sessionID _: String) -> AsyncStream<SessionRunningJobs?> { updates.stream }
}

/// `ses_a` is the open session's only child; other sessions are read one by one.
private final class ScriptedSessionTree: @unchecked Sendable {
    private struct NotFound: Error {}

    private let lock = NSLock()
    private var others: [String: Session] = [:]
    private var _reads: [String] = []

    var reads: [String] { lock.withLock { _reads } }

    func add(_ id: String, parent: String) {
        lock.withLock { others[id] = Self.make(id, parent: parent) }
    }

    func children(of id: String) -> [Session] {
        lock.withLock { _reads.append(id) }
        return [Self.make("ses_a", parent: id)]
    }

    func session(_ id: String) throws -> Session {
        try lock.withLock {
            _reads.append(id)
            guard let session = others[id] else { throw NotFound() }
            return session
        }
    }

    private static func make(_ id: String, parent: String) -> Session {
        var session = Session(id: id, title: "Title \(id)", slug: nil, projectID: nil, directory: nil, parentID: parent, updatedAtEpochMs: nil)
        session.agentName = "explore"
        session.createdAtEpochMs = 5
        return session
    }
}
