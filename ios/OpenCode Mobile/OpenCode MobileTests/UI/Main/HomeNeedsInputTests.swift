import Foundation
import Testing
@testable import OpenCode_Mobile

/// Needs input on Home rows (#1217): derivation, priority, and how the lists react.
struct HomeNeedsInputTests {
    private let worktree = "/Users/example/project"

    private func session(_ id: String, parent: String? = nil, updatedAt: Int64) -> Session {
        Session(id: id, title: id, slug: nil, projectID: nil, directory: worktree, parentID: parent, updatedAtEpochMs: updatedAt)
    }

    @Test func pendingRequestMarksItsSessionAndAChildMarksItsRoot() {
        let child = session("child", parent: "root-b", updatedAt: 0)
        var ancestry = SessionAncestryMap()
        ancestry.record(child)
        let result = HomeSessionRows.build(HomeSessionRowsInput(
            worktree: worktree,
            sessions: [session("root-a", updatedAt: 3), session("root-b", updatedAt: 2), session("root-c", updatedAt: 1)],
            activity: SessionActivitySnapshot(entries: [:], seeded: true),
            readyIDs: [],
            ancestry: ancestry,
            readsServerUnread: false,
            pendingInputSessionIDs: ["root-a", "child", "unknown"]
        ))

        let needsInput = Set(result.items.filter(\.needsInput).map(\.id))
        #expect(needsInput == ["root-a", "root-b"])
        #expect(result.items.first { $0.id == "root-a" }?.sessionListStatus(hasPendingPermission: true) == .needsInput)
    }

    @Test func needsInputRanksAboveRunningAndReady() {
        let running = SessionListItem(id: "s", title: "s", worktree: worktree, busyStatus: .running, isReady: true, needsInput: true)
        #expect(running.sessionListStatus(hasPendingPermission: running.needsInput) == .needsInput)
        #expect(running.sessionListStatus() == .running)
        let ready = SessionListItem(id: "s", title: "s", worktree: worktree, isReady: true)
        #expect(ready.sessionListStatus() == .ready)
        #expect(ready.sessionListStatus(hasPendingPermission: true) == .needsInput)
        #expect(SessionListItem(id: "s", title: "s", worktree: worktree).sessionListStatus() == .idle)
    }

    @Test func homeRowsCarryNeedsInputIntoTheirStatus() {
        let section = ProjectSectionItem(
            id: worktree,
            worktree: worktree,
            displayName: "project",
            pathSubtitle: worktree,
            letter: "P",
            letterAccent: .blue,
            allSessions: [
                SessionListItem(id: "a", title: "a", worktree: worktree, busyStatus: .running, updatedAtEpochMs: 2, needsInput: true),
                SessionListItem(id: "b", title: "b", worktree: worktree, busyStatus: .running, updatedAtEpochMs: 1),
            ],
            loadError: nil
        )
        let rows = [section].crossProjectSessionListSessions()
        #expect(rows.map(\.status) == [.needsInput, .running])
        #expect(rows[0].status.isAttention)
        #expect(!rows[0].status.isReady)
        #expect(rows[0].recentsCandidate.needsInput)
    }

    @Test func needsInputStatusReadsNeedsInput() {
        #expect(SessionListStatus.needsInput.listItemStatus().text.resolved == "Needs input")
    }

    @Test func stabilizerReordersAtOnceWhenARunningSessionStartsNeedingInput() {
        let t0: Int64 = 1_700_000_000_000
        let first = [
            listSession("a", updated: t0, status: .running),
            listSession("b", updated: t0 - 1_000, status: .running),
        ]
        let seeded = SessionListStabilizedOrder.apply(
            visible: first,
            recentWindowHours: 24,
            previousSections: [],
            previousLastAppliedAtEpochMs: nil,
            previousSeenIds: [],
            nowEpochMs: t0
        )
        // "b" needs input and has the newest update: it moves up without waiting for the tick.
        let next = [
            listSession("a", updated: t0, status: .running),
            listSession("b", updated: t0 + 500, status: .needsInput),
        ]
        let applied = SessionListStabilizedOrder.apply(
            visible: next,
            recentWindowHours: 24,
            previousSections: seeded.sections,
            previousLastAppliedAtEpochMs: seeded.lastAppliedAtEpochMs,
            previousSeenIds: seeded.seenIds,
            nowEpochMs: t0 + 1_000
        )
        #expect(applied.sections.flatMap(\.items).map(\.id) == ["b", "a"])
    }

    private func listSession(_ id: String, updated: Int64, status: SessionListStatus) -> SessionListSession {
        SessionListSession(
            id: id,
            title: id,
            worktree: worktree,
            letter: "P",
            letterAccent: .blue,
            subtitle: worktree,
            status: status,
            caption: "",
            updatedAtEpochMs: updated
        )
    }
}

/// What each Home list mode draws (#1217).
struct SessionListModeTests {
    private let now: Int64 = 1_785_967_200_000
    private let hour: Int64 = 3_600_000

    private func row(_ id: String, hoursAgo: Int64, status: SessionListStatus = .idle) -> SessionListSession {
        SessionListSession(
            id: id,
            title: id,
            worktree: "/Users/example/project",
            letter: "P",
            letterAccent: .blue,
            subtitle: "/Users/example/project",
            status: status,
            caption: "",
            updatedAtEpochMs: now - hoursAgo * hour
        )
    }

    @Test func recentsModeIsOneRecentSectionWithoutRemovedSessions() {
        let rows = [row("a", hoursAgo: 1), row("b", hoursAgo: 2), row("old", hoursAgo: 100, status: .needsInput)]
        let removal = RecentsRemoval(sessionId: "b", updatedAtMs: now - 2 * hour, removedAtMs: now)
        let sections = SessionListStabilizedOrder.sections(
            visible: rows,
            mode: .recents(removals: ["b": removal]),
            recentWindowHours: 24,
            nowEpochMs: now
        )
        #expect(sections.map(\.kind) == [.recent])
        #expect(sections[0].title == "Recent")
        #expect(sections[0].items.map(\.id) == ["a", "old"])
    }

    @Test func allSessionsModeHasNoRecentSection() {
        let rows = [row("a", hoursAgo: 1, status: .running), row("b", hoursAgo: 2)]
        let sections = SessionListStabilizedOrder.sections(
            visible: rows,
            mode: .allSessions(removals: [:]),
            recentWindowHours: 24,
            nowEpochMs: now
        )
        #expect(!sections.contains { $0.kind == .recent })
        #expect(sections.flatMap(\.items).map(\.id) == ["a", "b"])
    }

    @Test func timeLadderModeKeepsItsRecentSection() {
        let sections = SessionListStabilizedOrder.sections(
            visible: [row("a", hoursAgo: 1)],
            mode: .timeLadder,
            recentWindowHours: 24,
            nowEpochMs: now
        )
        #expect(sections.map(\.kind) == [.recent])
    }
}
