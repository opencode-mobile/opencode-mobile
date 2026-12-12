import Foundation
import Testing
@testable import OpenCode_Mobile

/// #1263: the transcript loader returns after the tail commit; a split-turn backfill runs as
/// background work beside the event loop.
@Suite(.serialized)
struct MessageSyncBackfillTests {
    @Test func loaderCompletesBeforeTheBackfillAndLiveEventsApplyDuringIt() async {
        let harness = BackfillHarness()
        let task = Task { await harness.collector.collect(harness.sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        defer { task.cancel() }
        let backfillWaiting = await coordinatorWaitUntil { harness.pages.olderStarted }
        #expect(backfillWaiting)
        // The tail committed and the key is Fresh while the older page is still in flight.
        let fresh = await coordinatorWaitUntil {
            harness.coordinator.state(of: .transcript(directory: "/repo", sessionID: "ses-1")) == .fresh
        }
        #expect(fresh)
        #expect(harness.collector.latest()?.map(\.id) == ["a20"])

        // Streaming text keeps landing during the backfill.
        let listening = await coordinatorWaitUntil { harness.events.hasEventSubscriber }
        #expect(listening)
        harness.events.emit(backfillEvent("message.updated", #""info":{"id":"a21","role":"assistant","sessionID":"ses-1"}"#))
        harness.events.emit(backfillEvent(
            "message.part.updated",
            #""part":{"id":"p21","messageID":"a21","sessionID":"ses-1","type":"text","text":"live"}"#
        ))
        let live = await coordinatorWaitUntil { harness.collector.latest()?.map(\.id) == ["a20", "a21"] }
        #expect(live)

        harness.pages.releaseOlder()
        let merged = await coordinatorWaitUntil { harness.collector.latest()?.map(\.id) == ["u1", "a20", "a21"] }
        #expect(merged)
    }

    @Test func releasingTheTranscriptCancelsTheBackfill() async {
        let harness = BackfillHarness()
        let task = Task { await harness.collector.collect(harness.sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        let backfillWaiting = await coordinatorWaitUntil { harness.pages.olderStarted }
        #expect(backfillWaiting)
        task.cancel()
        let closed = await coordinatorWaitUntil {
            harness.sync.releaseClosedSessions()
            return !harness.sync.retainsTranscript(sessionID: "ses-1", directory: "/repo")
        }
        #expect(closed)
        let cancelled = await coordinatorWaitUntil { harness.pages.olderCancelled }
        #expect(cancelled)
    }
}

private final class BackfillHarness: @unchecked Sendable {
    let events = FakeForegroundEventStream()
    let pages = BackfillPages()
    let collector = BackfillCollector()
    let coordinator: DefaultSyncCoordinator
    let sync: MessageSync

    init() {
        events.setConnectionState(.connected)
        coordinator = DefaultSyncCoordinator(
            connection: events,
            worldSignals: FakeWorldSignals(),
            eventStream: events,
            timing: ResumeTiming(log: { _ in })
        )
        let pages = pages
        sync = MessageSync(
            listMessages: { _, _ in [] },
            listMessagePage: { _, _, query in try await pages.page(query) },
            store: InMemoryMessageStore(),
            eventStream: events,
            recoveryDelay: { _ in },
            syncCoordinator: coordinator,
            retentionSleep: { _ in }
        )
    }
}

/// Newest page: one assistant message that begins mid-turn. The split-turn page waits for
/// `releaseOlder()` and notes a cancellation.
private final class BackfillPages: @unchecked Sendable {
    private let lock = NSLock()
    private var started = false
    private var cancelled = false
    private var release: CheckedContinuation<Void, Never>?
    private var released = false

    var olderStarted: Bool { lock.withLock { started } }
    var olderCancelled: Bool { lock.withLock { cancelled } }

    func page(_ query: MessageHistoryQuery) async throws -> MessageHistoryPage {
        switch query {
        case .newest:
            return MessageHistoryPage(messages: [backfillMessage("a20", role: .assistant)], olderCursor: "c1", hasOlder: true)
        case .older:
            lock.withLock { started = true }
            await withTaskCancellationHandler {
                await withCheckedContinuation { (continuation: CheckedContinuation<Void, Never>) in
                    lock.lock()
                    if released {
                        lock.unlock()
                        continuation.resume()
                    } else {
                        release = continuation
                        lock.unlock()
                    }
                }
            } onCancel: {
                lock.lock()
                cancelled = true
                let pending = release
                release = nil
                lock.unlock()
                pending?.resume()
            }
            try Task.checkCancellation()
            return MessageHistoryPage(
                messages: [backfillMessage("u1", role: .user), backfillMessage("a20", role: .assistant)],
                olderCursor: nil,
                hasOlder: false
            )
        }
    }

    func releaseOlder() {
        lock.lock()
        released = true
        let pending = release
        release = nil
        lock.unlock()
        pending?.resume()
    }
}

private final class BackfillCollector: @unchecked Sendable {
    private let lock = NSLock()
    private var frames: [[Message]] = []

    func collect(_ stream: AsyncStream<MessageListUpdate>) async {
        for await update in stream {
            if case let .messages(messages, _) = update {
                lock.withLock { frames.append(messages) }
            }
        }
    }

    func latest() -> [Message]? {
        lock.withLock { frames.last }
    }
}

private func backfillMessage(_ id: String, role: MessageRole) -> Message {
    Message(id: id, role: role, text: "text", model: nil, mode: nil, sentAtEpochMs: nil, completedAtEpochMs: nil)
}

private func backfillEvent(_ type: String, _ properties: String) -> OpencodeEvent {
    EventDomainAdapter().parseEvent(dataLine: #"{"payload":{"type":"\#(type)","properties":{\#(properties)}}}"#)!
}

/// #1263 (Android parity): an uncached two-step open whose first page holds fewer than
/// `FIRST_FRAME_LIMIT` messages has the whole tail: no second read, unless the event queue
/// overflowed meanwhile.
@Suite(.serialized)
struct MessageSyncShortFirstPageTests {
    @Test func aShortFirstPageIsTheAuthoritativeLoad() async {
        let queries = Locked<[MessageHistoryQuery]>([])
        let events = FakeForegroundEventStream()
        events.setConnectionState(.connected)
        let sync = MessageSync(
            listMessages: { _, _ in [] },
            listMessagePage: { _, _, query in
                queries.mutate { $0.append(query) }
                return MessageHistoryPage(messages: [backfillMessage("m1", role: .user)], olderCursor: nil, hasOlder: false)
            },
            store: InMemoryMessageStore(),
            eventStream: events,
            recoveryDelay: { _ in },
            twoStepFirstPaint: true
        )
        let collector = BackfillCollector()
        let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        defer { task.cancel() }
        #expect(await coordinatorWaitUntil { collector.latest()?.map(\.id) == ["m1"] })
        #expect(!(await coordinatorWaitUntil(timeoutMs: 300) { queries.value.count > 1 }))
        #expect(queries.value == [.newest(limit: MessageHistoryPaging.firstFrameLimit)])
    }

    @Test func anEmptySessionPaintsEmptyWithOneRead() async {
        let queries = Locked<[MessageHistoryQuery]>([])
        let events = FakeForegroundEventStream()
        events.setConnectionState(.connected)
        let sync = MessageSync(
            listMessages: { _, _ in [] },
            listMessagePage: { _, _, query in
                queries.mutate { $0.append(query) }
                return MessageHistoryPage(messages: [], olderCursor: nil, hasOlder: false)
            },
            store: InMemoryMessageStore(),
            eventStream: events,
            recoveryDelay: { _ in },
            twoStepFirstPaint: true
        )
        let collector = BackfillCollector()
        let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        defer { task.cancel() }
        #expect(await coordinatorWaitUntil { collector.latest()?.isEmpty == true })
        #expect(!(await coordinatorWaitUntil(timeoutMs: 300) { queries.value.count > 1 }))
        #expect(queries.value.count == 1)
    }

    @Test func anOverflowDuringTheFirstPageStillReadsTheFullTail() async {
        let queries = Locked<[MessageHistoryQuery]>([])
        let firstPageGate = LoaderGate()
        let events = FakeForegroundEventStream()
        events.setConnectionState(.connected)
        let sync = MessageSync(
            listMessages: { _, _ in [] },
            listMessagePage: { _, _, query in
                queries.mutate { $0.append(query) }
                if queries.value.count == 1 { await firstPageGate.wait() }
                return MessageHistoryPage(messages: [backfillMessage("m1", role: .user)], olderCursor: nil, hasOlder: false)
            },
            store: InMemoryMessageStore(),
            eventStream: events,
            eventStagingCapacity: 1,
            recoveryDelay: { _ in },
            twoStepFirstPaint: true
        )
        let collector = BackfillCollector()
        let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        defer { task.cancel() }
        _ = await coordinatorWaitUntil { queries.value.count == 1 }
        for index in 0 ..< 3 {
            events.emit(backfillEvent(
                "message.part.delta",
                #""sessionID":"ses-1","messageID":"m1","partID":"p\#(index)","field":"text","delta":"x""#
            ))
        }
        _ = await coordinatorWaitUntil { sync.stagedEventCount(sessionID: "ses-1", directory: "/repo") >= 2 }
        firstPageGate.release()
        #expect(await coordinatorWaitUntil { queries.value.count >= 2 })
        #expect(queries.value.dropFirst().contains(.newest(limit: MessageHistoryPaging.tailLimit)))
    }
}
