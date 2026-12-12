import Foundation
import Testing
@testable import OpenCode_Mobile

/// A transcript's Session Cache write waits out the cache debounce, and the handle only closes
/// when the message loop ends (the observation's stop timeout after the last screen leaves).
/// A process killed in that window loses the write, so it is flushed when the last observer
/// leaves and when the app leaves the screen (Grace) or stops.
@Suite(.serialized)
struct MessageSyncCacheFlushTests {
    @Test func theLastObserverLeavingFlushesTheTranscriptAtOnce() async {
        let env = FlushHarness()
        let task = env.open()
        #expect(await coordinatorWaitUntil { env.cache.handle.notes > 0 })
        #expect(env.cache.handle.flushes == 0)
        task.cancel()
        // Long before the 60 s stop timeout and the never-ending retention grace.
        #expect(await coordinatorWaitUntil(timeoutMs: 2_000) { env.cache.handle.flushes >= 1 })
        #expect(env.cache.handle.closes == 0)
    }

    @Test func leavingTheScreenAndStoppingFlushOpenTranscripts() async {
        let env = FlushHarness()
        let task = env.open()
        defer { task.cancel() }
        #expect(await coordinatorWaitUntil { env.cache.handle.notes > 0 })
        #expect(env.cache.handle.flushes == 0)
        env.world.setOccupancy(.grace)
        #expect(await coordinatorWaitUntil(timeoutMs: 2_000) { env.cache.handle.flushes == 1 })
        env.world.setOccupancy(.stopped)
        #expect(await coordinatorWaitUntil(timeoutMs: 2_000) { env.cache.handle.flushes == 2 })
        // Coming back writes nothing.
        env.world.setOccupancy(.active)
        #expect(!(await coordinatorWaitUntil(timeoutMs: 300) { env.cache.handle.flushes > 2 }))
    }
}

/// #1263 smoke: an authoritative open writes the transcript freshness record (the session
/// `updatedAt` Home lists), so prefetch does not read the session again.
@Suite(.serialized)
struct MessageSyncOpenFreshnessTests {
    @Test func anOpenRecordsTheSessionUpdatedAtAsFreshness() async {
        let cache = RecordingTranscriptCache()
        let events = FakeForegroundEventStream()
        events.setConnectionState(.connected)
        let sync = MessageSync(
            listMessages: { _, _ in [] },
            listMessagePage: { _, _, _ in
                .complete([Message(id: "m1", role: .user, text: "Hi", model: nil, mode: nil, sentAtEpochMs: 1)])
            },
            store: InMemoryMessageStore(),
            eventStream: events,
            recoveryDelay: { _ in },
            sessionCache: cache,
            knownSessionUpdatedAt: { $0 == "ses-1" ? 42 : nil }
        )
        let stream = sync.observeMessages(sessionID: "ses-1", directory: "/repo")
        let task = Task { for await _ in stream {} }
        defer { task.cancel() }
        #expect(await coordinatorWaitUntil { cache.freshness == ["ses-1@/repo": 42] })
    }
}

private final class FlushHarness: @unchecked Sendable {
    let world = FakeWorldSignals()
    let events = FakeForegroundEventStream()
    let cache = RecordingTranscriptCache()
    let sync: MessageSync

    init() {
        events.setConnectionState(.connected)
        sync = MessageSync(
            listMessages: { _, _ in [] },
            listMessagePage: { _, _, _ in
                .complete([Message(id: "m1", role: .user, text: "Hi", model: nil, mode: nil, sentAtEpochMs: 1)])
            },
            store: InMemoryMessageStore(),
            eventStream: events,
            worldSignals: world,
            subscriberStopTimeoutMs: 60_000,
            recoveryDelay: { _ in },
            sessionCache: cache,
            retentionSleep: { _ in await withCheckedContinuation { (_: CheckedContinuation<Void, Never>) in } }
        )
    }

    func open() -> Task<Void, Never> {
        let stream = sync.observeMessages(sessionID: "ses-1", directory: "/repo")
        return Task { for await _ in stream {} }
    }
}

private final class RecordingTranscriptCache: SessionCache, @unchecked Sendable {
    let handle = RecordingMessageCacheHandle()
    private let lock = NSLock()
    private var _freshness: [String: Int64] = [:]
    var freshness: [String: Int64] { lock.withLock { _freshness } }

    func rememberTranscriptFreshness(sessionID: String, worktree: String, updatedAtEpochMs: Int64) async {
        lock.withLock { _freshness["\(sessionID)@\(worktree)"] = updatedAtEpochMs }
    }

    func seedSessions(worktree _: String) async -> [Session]? { nil }
    func rememberSessions(worktree _: String, sessions _: [Session]) async {}
    func openMessages(sessionID _: String, worktree _: String) -> SessionMessageCacheHandle { handle }
    func purgeWorktree(serverBaseURL _: String, worktree _: String) async {}
    func clearAll() async {}
    func estimatedSizeBytes() async -> Int64 { 0 }
}

private final class RecordingMessageCacheHandle: SessionMessageCacheHandle, @unchecked Sendable {
    private let lock = NSLock()
    private var counts = (notes: 0, flushes: 0, closes: 0)

    var notes: Int { lock.withLock { counts.notes } }
    var flushes: Int { lock.withLock { counts.flushes } }
    var closes: Int { lock.withLock { counts.closes } }

    func seed() async -> [Message]? { nil }
    func note(messages _: [Message]) { lock.withLock { counts.notes += 1 } }
    func flush() async { lock.withLock { counts.flushes += 1 } }
    func close() { lock.withLock { counts.closes += 1 } }
}
