import Foundation
import Testing
@testable import OpenCode_Mobile

struct LeaseCoverageTests {
    private let list = ProjectionKey.sessionList(directory: "/a")
    private let other = ProjectionKey.sessionList(directory: "/b")
    private let worktree = ProjectionKey.sessionList(directory: "/a-worktree")

    @Test func v2CoversEveryKeyWithItsOneStream() {
        var coverage = LeaseCoverage()
        _ = coverage.update(required: ["api/event"], live: ["api/event"])
        #expect(coverage.coveringTarget(for: list) == "api/event")
        #expect(coverage.isCovered(other))
    }

    @Test func v1CoversByProjectStreamAndFallsBackToGlobal() {
        var coverage = LeaseCoverage()
        _ = coverage.update(required: ["global/event", "event:/a", "event:/b"], live: ["global/event", "event:/b"])
        #expect(coverage.coveringTarget(for: list) == "event:/a")
        #expect(!coverage.isCovered(list))
        #expect(coverage.isCovered(other))
        // A worktree that is not an added project falls back to the global stream.
        #expect(coverage.coveringTarget(for: worktree) == "global/event")
        #expect(coverage.isCovered(worktree))
    }

    @Test func aLoadStartedBeforeLiveNeedsOneConfirmPerTransition() {
        var coverage = LeaseCoverage()
        _ = coverage.update(required: ["api/event"], live: [])
        let start = coverage.beginLoad()
        coverage.loadSucceeded(list, startSeq: start)
        #expect(!coverage.needsConfirm(list))
        #expect(coverage.update(required: ["api/event"], live: ["api/event"]).wentLive == ["api/event"])
        #expect(coverage.needsConfirm(list))
        #expect(!coverage.isConfirmed(list))
        coverage.noteConfirmAsked(list)
        #expect(!coverage.needsConfirm(list))
        // The confirm read starts after live: confirmed.
        let confirm = coverage.beginLoad()
        coverage.loadSucceeded(list, startSeq: confirm)
        #expect(coverage.isConfirmed(list))
        // Drop and come back: one more confirm.
        #expect(coverage.update(required: ["api/event"], live: []).dropped == ["api/event"])
        #expect(!coverage.isConfirmed(list))
        _ = coverage.update(required: ["api/event"], live: ["api/event"])
        #expect(coverage.needsConfirm(list))
    }

    @Test func aLoadStartedAfterLiveIsConfirmed() {
        var coverage = LeaseCoverage()
        _ = coverage.update(required: ["api/event"], live: ["api/event"])
        let start = coverage.beginLoad()
        coverage.loadSucceeded(list, startSeq: start)
        #expect(coverage.isConfirmed(list))
        #expect(!coverage.needsConfirm(list))
    }

    @Test func aLoadInFlightAcrossTheLiveTransitionIsReReadOnce() {
        var coverage = LeaseCoverage()
        _ = coverage.update(required: ["api/event"], live: [])
        let start = coverage.beginLoad()
        _ = coverage.update(required: ["api/event"], live: ["api/event"])
        coverage.loadSucceeded(list, startSeq: start)
        #expect(coverage.needsConfirm(list))
    }

    @Test func requireRereadAffectsOnlyTheLeaseKeys() {
        var coverage = LeaseCoverage()
        _ = coverage.update(required: ["global/event", "event:/a", "event:/b"], live: ["global/event", "event:/a", "event:/b"])
        for key in [list, other] {
            let start = coverage.beginLoad()
            coverage.loadSucceeded(key, startSeq: start)
        }
        coverage.requireReread(coveredBy: "event:/a")
        #expect(coverage.needsConfirm(list))
        #expect(!coverage.needsConfirm(other))
    }
}

struct SyncDispatcherTests {
    @Test func neverRunsMoreThanFourAndKeepsASlotForInteractive() {
        var dispatcher = SyncDispatcher<String>()
        for index in 0 ..< 6 {
            dispatcher.enqueue("list\(index)", priority: .visible)
        }
        let first = dispatcher.takeStartable()
        #expect(first.count == SyncPolicy.maxNonInteractiveLoads)
        dispatcher.enqueue("focused", priority: .interactive)
        let second = dispatcher.takeStartable()
        #expect(second.map(\.members) == [["focused"]])
        #expect(dispatcher.runningCount == SyncPolicy.maxConcurrentLoads)
        dispatcher.enqueue("focused2", priority: .interactive)
        #expect(dispatcher.takeStartable().isEmpty)
    }

    @Test func secondaryAndBackgroundShareTwoSlotsAndBackgroundOne() {
        var dispatcher = SyncDispatcher<String>()
        dispatcher.enqueue("bg1", priority: .background)
        dispatcher.enqueue("bg2", priority: .background)
        dispatcher.enqueue("todo1", priority: .secondary)
        dispatcher.enqueue("todo2", priority: .secondary)
        let started = dispatcher.takeStartable().flatMap(\.members)
        #expect(started == ["todo1", "todo2"])
        #expect(dispatcher.takeStartable().isEmpty)
        var other = SyncDispatcher<String>()
        other.enqueue("bg1", priority: .background)
        other.enqueue("bg2", priority: .background)
        #expect(other.takeStartable().flatMap(\.members) == ["bg1"])
    }

    @Test func priorityOrderWithFifoWithinAPriority() {
        var dispatcher = SyncDispatcher<String>(limits: .init(maxConcurrent: 1, maxNonInteractive: 1, maxSecondary: 1, maxBackground: 1))
        dispatcher.enqueue("todo", priority: .secondary)
        dispatcher.enqueue("listA", priority: .visible)
        dispatcher.enqueue("listB", priority: .visible)
        var order: [String] = []
        for _ in 0 ..< 3 {
            let start = dispatcher.takeStartable()
            order += start.flatMap(\.members)
            start.forEach { slot in slot.members.forEach { dispatcher.finish(slot: slot.slot, member: $0) } }
        }
        #expect(order == ["listA", "listB", "todo"])
    }

    @Test func aGroupStartsTogetherInOneSlot() {
        var dispatcher = SyncDispatcher<String>()
        for index in 0 ..< 5 {
            dispatcher.enqueue("status\(index)", priority: .visible, group: "statuses")
        }
        dispatcher.enqueue("list", priority: .visible)
        let started = dispatcher.takeStartable()
        #expect(started.count == 2)
        #expect(started[0].members.count == 5)
        #expect(dispatcher.runningCount == 2)
        // The slot frees only when every member finished.
        for member in started[0].members.dropLast() {
            dispatcher.finish(slot: started[0].slot, member: member)
        }
        #expect(dispatcher.runningCount == 2)
        dispatcher.finish(slot: started[0].slot, member: started[0].members.last!)
        #expect(dispatcher.runningCount == 1)
    }

    @Test func interactiveWorkPreemptsBackgroundWhenFull() {
        var dispatcher = SyncDispatcher<String>()
        dispatcher.enqueue("transcript", priority: .interactive)
        for index in 0 ..< 2 {
            dispatcher.enqueue("list\(index)", priority: .visible)
        }
        dispatcher.enqueue("prefetch", priority: .background)
        _ = dispatcher.takeStartable()
        #expect(dispatcher.runningCount == 4)
        #expect(dispatcher.preemptionVictims().isEmpty)
        dispatcher.enqueue("focused", priority: .interactive)
        #expect(dispatcher.preemptionVictims() == ["prefetch"])
    }

    @Test func deferredSecondaryWaitsWhileVisibleWorkRuns() {
        var dispatcher = SyncDispatcher<String>()
        dispatcher.enqueue("todo", priority: .secondary)
        dispatcher.enqueue("list", priority: .visible)
        #expect(dispatcher.takeStartable(deferSecondary: true).flatMap(\.members) == ["list"])
        #expect(dispatcher.takeStartable(deferSecondary: false).flatMap(\.members) == ["todo"])
    }

    @Test func reprioritizeMovesAQueuedItem() {
        var dispatcher = SyncDispatcher<String>(limits: .init(maxConcurrent: 1, maxNonInteractive: 1, maxSecondary: 1, maxBackground: 1))
        dispatcher.enqueue("list", priority: .visible)
        dispatcher.enqueue("transcript", priority: .secondary)
        dispatcher.reprioritize("transcript", to: .interactive)
        #expect(dispatcher.takeStartable().flatMap(\.members) == ["transcript"])
    }
}

struct SyncRetryBackoffTests {
    @Test func baseDelaysDoubleToAnEightSecondCap() {
        #expect((1 ... 7).map { SyncRetryBackoff.baseDelayMs(attempt: $0) } == [500, 1_000, 2_000, 4_000, 8_000, 8_000, 8_000])
    }

    @Test func jitterSpreadsTwentyPercentEitherWay() {
        #expect(SyncRetryBackoff.delayMs(attempt: 1, random: FixedSyncRandom(0.5)) == 500)
        #expect(SyncRetryBackoff.delayMs(attempt: 1, random: FixedSyncRandom(0)) == 400)
        #expect(SyncRetryBackoff.delayMs(attempt: 5, random: FixedSyncRandom(0.999_999)) == 9_600)
        #expect(SyncRetryBackoff.delayMs(attempt: 9, random: FixedSyncRandom(0)) == 6_400)
    }

    @Test func authAndMissingAreTerminalTransportIsNot() {
        #expect(SyncFailureClassifier.isTerminal(SessionError.http(statusCode: 401, message: nil)))
        #expect(SyncFailureClassifier.isTerminal(MessageError.http(statusCode: 404, message: nil)))
        #expect(!SyncFailureClassifier.isTerminal(SessionError.http(statusCode: 503, message: nil)))
        #expect(!SyncFailureClassifier.isTerminal(URLError(.timedOut)))
    }
}
