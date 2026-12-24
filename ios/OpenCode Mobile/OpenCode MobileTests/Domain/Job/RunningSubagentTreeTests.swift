import Foundation
import Testing
@testable import OpenCode_Mobile

struct RunningSubagentTreeTests {
    private let root = "ses_root"

    @Test func aChildThatOwnsARunningJobIsRunning() {
        let tree = tree(jobs: [shell("job_1", "ses_a")], parents: ["ses_a": root, "ses_b": root])

        #expect(tree.running == ["ses_a"])
        #expect(tree.unknown.isEmpty)
    }

    @Test func aJobBelowAChildMakesEverySessionOnTheWayUpRunning() {
        let tree = tree(jobs: [shell("job_1", "ses_deep")], parents: ["ses_deep": "ses_a", "ses_a": root])

        #expect(tree.running == ["ses_deep", "ses_a"])
    }

    @Test func aSubagentJobBelongsToTheChildItRuns() {
        // The job names the link, so no session has to be read.
        let tree = tree(jobs: [RunningJob(id: "job_1", sessionID: root, childSessionID: "ses_a")])

        #expect(tree.running == ["ses_a"])
        #expect(tree.unknown.isEmpty)
    }

    @Test func aJobOfTheOpenSessionItselfIsNoSubagent() {
        #expect(tree(jobs: [shell("job_1", root)], busy: [root]).running.isEmpty)
    }

    @Test func aBusyDescendantIsRunningWithoutItsParent() {
        #expect(tree(busy: ["ses_deep"], parents: ["ses_deep": "ses_a", "ses_a": root]).running == ["ses_deep"])
    }

    @Test func unrelatedSessionsAreNotRunning() {
        let tree = tree(
            jobs: [shell("job_1", "ses_other")],
            busy: ["ses_other_child"],
            parents: ["ses_other": nil, "ses_other_child": "ses_other"]
        )

        #expect(tree.running.isEmpty)
        #expect(tree.unknown.isEmpty)
    }

    @Test func unknownNamesTheSessionWhoseParentIsMissing() {
        let tree = tree(jobs: [shell("job_1", "ses_deep")], parents: ["ses_deep": "ses_a"])

        #expect(tree.running.isEmpty)
        #expect(tree.unknown == ["ses_a"])
    }

    @Test func aParentCycleEnds() {
        #expect(tree(jobs: [shell("job_1", "ses_a")], parents: ["ses_a": "ses_b", "ses_b": "ses_a"]).running.isEmpty)
    }

    @Test func runningAddsOrReplacesAndAnythingElseRemoves() {
        let jobs = [shell("job_1", "ses_a")]

        let added = jobs.applying(RunningJobAdapter.update(from: dto("job_2", "running")))
        #expect(added.map(\.id) == ["job_1", "job_2"])
        #expect(added.applying(RunningJobAdapter.update(from: dto("job_2", "running"))) == added)
        for status in ["completed", "error", "cancelled", "paused"] {
            #expect(added.applying(RunningJobAdapter.update(from: dto("job_2", status))) == jobs)
        }
    }

    @Test func onlyASubagentJobHasAChild() {
        func info(kind: String, status: String = "running") -> JobInfoDTO {
            JobInfoDTO(id: "job_1", kind: kind, sessionID: root, status: status, childSessionID: "ses_a", agent: "explore", description: "Look")
        }

        #expect(RunningJobAdapter.job(from: info(kind: "subagent"))
            == RunningJob(id: "job_1", sessionID: root, childSessionID: "ses_a", agentName: "explore", description: "Look"))
        #expect(RunningJobAdapter.job(from: info(kind: "shell")) == RunningJob(id: "job_1", sessionID: root))
        #expect(RunningJobAdapter.job(from: info(kind: "subagent", status: "completed")) == nil)
    }

    private func tree(
        jobs: [RunningJob] = [],
        busy: Set<String> = [],
        parents: [String: String?] = [:]
    ) -> RunningSubagentTree {
        RunningSubagentTree(openSessionID: root, jobs: jobs, busySessionIDs: busy, parents: parents)
    }

    private func shell(_ id: String, _ session: String) -> RunningJob { RunningJob(id: id, sessionID: session) }

    private func dto(_ id: String, _ status: String) -> JobInfoDTO {
        JobInfoDTO(id: id, kind: "shell", sessionID: "ses_b", status: status)
    }
}
