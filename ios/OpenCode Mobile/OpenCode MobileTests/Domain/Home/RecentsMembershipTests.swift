import Foundation
import Testing
@testable import OpenCode_Mobile

struct RecentsMembershipTests {
    private let now: Int64 = 1_785_967_200_000
    private let hour: Int64 = 3_600_000

    private func candidate(
        _ id: String,
        hoursAgo: Int64,
        busy: Bool = false,
        unseen: Bool = false,
        needsInput: Bool = false,
        finishedHoursAgo: Int64? = nil
    ) -> RecentsCandidate {
        RecentsCandidate(
            id: id,
            updatedAtEpochMs: now - hoursAgo * hour,
            isBusy: busy,
            isUnseen: unseen,
            needsInput: needsInput,
            finishedAtEpochMs: finishedHoursAgo.map { now - $0 * hour }
        )
    }

    private func members(
        _ candidates: [RecentsCandidate],
        removals: [RecentsRemoval] = [],
        windowHours: Int = 24
    ) -> [String] {
        RecentsMembership.members(
            candidates,
            candidate: { $0 },
            removals: Dictionary(uniqueKeysWithValues: removals.map { ($0.sessionId, $0) }),
            windowHours: windowHours,
            nowEpochMs: now
        ).map(\.id)
    }

    private func earlier(_ candidates: [RecentsCandidate], limit: Int = 3) -> [String] {
        RecentsMembership.earlier(
            candidates,
            candidate: { $0 },
            windowHours: 24,
            nowEpochMs: now,
            limit: limit
        ).map(\.id)
    }

    private func clearedCount(_ candidates: [RecentsCandidate], removals: [RecentsRemoval]) -> Int {
        RecentsMembership.clearedCount(
            candidates,
            candidate: { $0 },
            removals: Dictionary(uniqueKeysWithValues: removals.map { ($0.sessionId, $0) }),
            windowHours: 24,
            nowEpochMs: now
        )
    }

    private func removal(_ candidate: RecentsCandidate) -> RecentsRemoval {
        RecentsRemoval(sessionId: candidate.id, updatedAtMs: candidate.updatedAtEpochMs, removedAtMs: now)
    }

    @Test func clearedCountCountsSessionsRemovedInsideTheWindow() {
        let rows = [candidate("a", hoursAgo: 1), candidate("b", hoursAgo: 5), candidate("old", hoursAgo: 40)]
        #expect(clearedCount(rows, removals: rows.map(removal)) == 2)
    }

    @Test func clearedCountIgnoresRemovalsOutsideTheWindowAndReturnedSessions() {
        let old = candidate("old", hoursAgo: 40)
        let returned = candidate("back", hoursAgo: 1)
        let staleRemoval = RecentsRemoval(sessionId: "back", updatedAtMs: now - 3 * hour, removedAtMs: now - 2 * hour)
        #expect(clearedCount([old, returned], removals: [removal(old), staleRemoval]) == 0)
    }

    @Test func clearedCountIsZeroForAQuietScopeWithNoRemovals() {
        #expect(clearedCount([candidate("old", hoursAgo: 40)], removals: []) == 0)
    }

    @Test func listsSessionsUpdatedWithinTheWindowNewestFirst() {
        let rows = (0 ..< 8).map { candidate("in-\($0)", hoursAgo: Int64($0) * 2) }
            + [candidate("old", hoursAgo: 30)]
        #expect(members(rows) == (0 ..< 8).map { "in-\($0)" })
    }

    @Test func attentionKeepsOldSessionsIn() {
        let rows = [
            candidate("a", hoursAgo: 1), candidate("b", hoursAgo: 2), candidate("c", hoursAgo: 3),
            candidate("d", hoursAgo: 4), candidate("e", hoursAgo: 5),
            candidate("running", hoursAgo: 100, busy: true),
            candidate("unseen", hoursAgo: 90, unseen: true),
            candidate("asks", hoursAgo: 80, needsInput: true),
            candidate("idle-old", hoursAgo: 70),
        ]
        #expect(members(rows) == ["a", "b", "c", "d", "e", "asks", "unseen", "running"])
    }

    @Test func earlierListsTheNewestOlderSessions() {
        let rows = [
            candidate("old-3", hoursAgo: 90),
            candidate("fresh", hoursAgo: 1),
            candidate("old-1", hoursAgo: 30),
            candidate("old-4", hoursAgo: 120),
            candidate("old-2", hoursAgo: 50),
        ]
        #expect(earlier(rows) == ["old-1", "old-2", "old-3"])
        #expect(earlier(rows, limit: 1) == ["old-1"])
    }

    @Test func earlierLeavesOutAttentionAndUndatedSessions() {
        let rows = [
            candidate("old-running", hoursAgo: 100, busy: true),
            candidate("old-asks", hoursAgo: 100, needsInput: true),
            RecentsCandidate(id: "undated", updatedAtEpochMs: nil),
            candidate("old", hoursAgo: 40),
        ]
        #expect(earlier(rows) == ["old"])
    }

    @Test func earlierLeavesOutRemovedSessionsInsideTheWindow() {
        // Removed from Recents an hour ago: still inside the window, so not "earlier".
        let rows = [candidate("removed", hoursAgo: 1), candidate("old", hoursAgo: 40)]
        #expect(earlier(rows) == ["old"])
    }

    @Test func neverPadsWithOlderSessions() {
        let rows = [
            candidate("fresh", hoursAgo: 1),
            candidate("old-1", hoursAgo: 40),
            candidate("old-2", hoursAgo: 50),
        ]
        #expect(members(rows) == ["fresh"])
    }

    @Test func isEmptyWhenNothingIsRecent() {
        let rows = [candidate("x", hoursAgo: 100), candidate("y", hoursAgo: 200)]
        #expect(members(rows).isEmpty)
    }

    @Test func windowOptionsChangeMembership() {
        let rows = (0 ..< 6).map { candidate("s\($0)", hoursAgo: Int64($0 * 10 + 1)) }
        // 1, 11, 21, 31, 41, 51 hours ago.
        #expect(members(rows, windowHours: 72) == ["s0", "s1", "s2", "s3", "s4", "s5"])
        #expect(members(rows, windowHours: 4) == ["s0"])
        #expect(members(rows, windowHours: 24) == ["s0", "s1", "s2"])
    }

    @Test func removedSessionsAreHidden() {
        let rows = [candidate("a", hoursAgo: 1), candidate("b", hoursAgo: 2)]
        let removal = RecentsRemoval(sessionId: "a", updatedAtMs: now - hour, removedAtMs: now)
        #expect(members(rows, removals: [removal]) == ["b"])
    }

    @Test func removedSessionReturnsWhenUpdatedPastTheStoredValue() {
        let removal = RecentsRemoval(sessionId: "a", updatedAtMs: now - 2 * hour, removedAtMs: now - hour)
        #expect(RecentsMembership.isHidden(candidate("a", hoursAgo: 2), removal: removal))
        #expect(!RecentsMembership.isHidden(candidate("a", hoursAgo: 0), removal: removal))
    }

    @Test func needsInputAloneDoesNotUnhideARemovedSession() {
        // A new need for input is a change over time; RecentsRemovalStore brings it back.
        let removal = RecentsRemoval(sessionId: "a", updatedAtMs: now - 2 * hour, removedAtMs: now - hour)
        #expect(RecentsMembership.isHidden(candidate("a", hoursAgo: 2, needsInput: true), removal: removal))
    }

    @Test func removedSessionReturnsWhenItFinishesUnseenAfterTheRemoval() {
        let removal = RecentsRemoval(sessionId: "a", updatedAtMs: now - 3 * hour, removedAtMs: now - 2 * hour)
        // Finished before the removal: the user removed it already unseen.
        #expect(RecentsMembership.isHidden(candidate("a", hoursAgo: 3, unseen: true, finishedHoursAgo: 3), removal: removal))
        #expect(!RecentsMembership.isHidden(candidate("a", hoursAgo: 3, unseen: true, finishedHoursAgo: 1), removal: removal))
    }

    @Test func activeReasonIsRunningOrNeedsInputAndNeedsInputWins() {
        #expect(candidate("a", hoursAgo: 1).activeReason == nil)
        #expect(candidate("a", hoursAgo: 1, unseen: true).activeReason == nil)
        #expect(candidate("a", hoursAgo: 1, busy: true).activeReason == .running)
        #expect(candidate("a", hoursAgo: 1, needsInput: true).activeReason == .needsInput)
        #expect(candidate("a", hoursAgo: 1, busy: true, needsInput: true).activeReason == .needsInput)
    }

    @Test func notRemovedIsNeverHidden() {
        #expect(!RecentsMembership.isHidden(candidate("a", hoursAgo: 1), removal: nil))
    }

    @Test func removedLabelShowsOnlyInsideTheWindow() {
        let cutoff = RecentWindow.cutoffEpochMs(windowHours: 24, nowEpochMs: now)
        let inWindow = candidate("a", hoursAgo: 2)
        let removedInWindow = RecentsRemoval(sessionId: "a", updatedAtMs: now - 2 * hour, removedAtMs: now)
        #expect(RecentsMembership.showsRemovedLabel(inWindow, removal: removedInWindow, cutoffEpochMs: cutoff))
        #expect(!RecentsMembership.showsRemovedLabel(inWindow, removal: nil, cutoffEpochMs: cutoff))

        // Old and only attention: no label.
        let oldBusy = candidate("b", hoursAgo: 30, busy: true)
        let removedOld = RecentsRemoval(sessionId: "b", updatedAtMs: now - 30 * hour, removedAtMs: now)
        #expect(!RecentsMembership.showsRemovedLabel(oldBusy, removal: removedOld, cutoffEpochMs: cutoff))
        let oldUnseen = candidate("b", hoursAgo: 30, unseen: true, finishedHoursAgo: 30)
        #expect(!RecentsMembership.showsRemovedLabel(oldUnseen, removal: removedOld, cutoffEpochMs: cutoff))
    }
}

struct RecentsWindowPagingTests {
    private let cutoff: Int64 = 1_000_000

    private func needsMore(
        hasMore: Bool = true,
        loadFailed: Bool = false,
        oldest: Int64? = 1_000_000,
        count: Int = HomeSessionPaging.pageSize,
        previous: Int? = nil
    ) -> Bool {
        HomeSessionPaging.recentsWindowNeedsMore(
            hasMore: hasMore,
            loadFailed: loadFailed,
            oldestUpdatedAtEpochMs: oldest,
            loadedCount: count,
            previousFillCount: previous,
            cutoffEpochMs: cutoff
        )
    }

    @Test func loadsAnotherPageWhileTheOldestLoadedSessionIsInsideTheWindow() {
        #expect(needsMore())
        #expect(needsMore(oldest: cutoff + 1))
    }

    @Test func stopsOnceTheWindowReachesPastTheCutoff() {
        #expect(!needsMore(oldest: cutoff - 1))
        #expect(!needsMore(oldest: nil))
    }

    @Test func stopsWithoutMoreOrAfterAFailedLoad() {
        #expect(!needsMore(hasMore: false))
        #expect(!needsMore(loadFailed: true))
    }

    @Test func stopsAtTheMaxPagesAndWhenAFillDidNotGrowTheWindow() {
        let max = HomeSessionPaging.pageSize * HomeSessionPaging.maxSeededPages
        #expect(needsMore(count: max - 1))
        #expect(!needsMore(count: max))
        #expect(!needsMore(count: 100, previous: 100))
        #expect(needsMore(count: 100, previous: 50))
    }
}
