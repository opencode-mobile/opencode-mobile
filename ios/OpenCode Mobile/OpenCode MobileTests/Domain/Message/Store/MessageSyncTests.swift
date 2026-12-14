import Foundation
import Testing
@testable import OpenCode_Mobile

@Suite(.serialized)
@MainActor
struct MessageSyncTests {
    private let decoder = JSONDecoder()

    @Test func warmReopen_unchangedIdentity_confirmsCacheSyncWithoutSeed() async {
        // Warm reopen: the in-memory store still holds the previous session's
        // rows, but no disk seed runs this loop (NoOpSessionCache) and REST
        // returns an identical frame identity. The Syncing indicator must clear
        // via cacheSyncConfirmed even though the second loop did not seed.
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let store = InMemoryMessageStore()
        store.replaceAll(sessionID: "ses-1", messages: [
            Message(
                id: "msg-1",
                role: .user,
                text: "Hello",
                parts: [.text(TextPart(text: "Hello", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: nil
            ),
        ])
        let sync = MessageSync(
            listMessages: { sessionID, directory in
                try await repo.listMessages(sessionID: sessionID, directory: directory)
            },
            store: SessionMessageEngine(store: store),
            eventStream: eventStream,
            // Short stand-in for the 5 s upstream stop delay.
            subscriberStopTimeoutMs: 50,
            connectionProfileIDProvider: { "local" },
            recoveryDelay: { _ in try? await Task.sleep(for: .milliseconds(1)) }
        )

        // First observation publishes and records the frame identity.
        let first = MessageCollector()
        let firstTask = Task { await first.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        _ = await waitUntil { first.latest()?.first?.text == "Hello" }
        firstTask.cancel()
        try? await Task.sleep(for: .milliseconds(150))

        // Warm reopen: same store rows, REST unchanged, no disk seed. The
        // unchanged identity must still yield cacheSyncConfirmed.
        let second = CacheConfirmAwareCollector()
        let secondTask = Task { await second.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        let confirmed = await waitUntil { second.sawCacheSyncConfirmed }
        secondTask.cancel()
        #expect(confirmed)
        #expect(second.latest()?.first?.text == "Hello")
    }

    @Test func initialLoad_emitsMessagesFromRepository() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)
        let collector = MessageCollector()
        let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }

        let loaded = await waitUntil {
            collector.latest()?.first?.text == "Hello"
        }
        task.cancel()
        #expect(loaded)
        #expect(collector.emissions.count >= 1)
    }

    @Test func initialLoad_messageLoopDoesNotRunOnMainThread() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let callerOnMain = MainThreadFlag()
        // Build MessageSync with an explicit listMessages probe so we record the
        // caller thread before any MainActor hop into the fake repository.
        let sync = MessageSync(
            listMessages: { sessionID, directory in
                callerOnMain.note(Thread.isMainThread)
                return try await repo.listMessages(sessionID: sessionID, directory: directory)
            },
            store: SessionMessageEngine(store: InMemoryMessageStore()),
            eventStream: eventStream,
            pollIntervalMs: LiveStoreRefreshPolicy.workingPollIntervalMs,
            connectionProfileIDProvider: { "local" },
            recoveryDelay: { _ in try? await Task.sleep(for: .milliseconds(1)) }
        )
        let collector = MessageCollector()
        // Start observation from MainActor (production DisplayMessagePipeline path).
        let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        let loaded = await waitUntil {
            collector.latest()?.first?.text == "Hello"
        }
        task.cancel()
        #expect(loaded)
        #expect(callerOnMain.sawMain == false)
        #expect(callerOnMain.calls > 0)
    }

    @Test func initialLoad_buffersEventsThatArriveDuringRestRequest() async {
        for iteration in 0..<20 {
            let sessionID = "ses-buffer-\(iteration)"
            let repo = FakeLiveMessageRepository()
            repo.holdNextListMessages()
            let eventStream = FakeForegroundEventStream()
            let sync = makeMessageSync(repo: repo, eventStream: eventStream)
            let collector = MessageCollector()
            let task = Task {
                await collector.collect(sync.observeMessages(sessionID: sessionID, directory: "/repo"))
            }
            let ready = await waitUntil {
                repo.isListBlocked && eventStream.hasEventSubscriber
            }
            #expect(ready, "iteration \(iteration) never reached held REST + event subscriber")

            eventStream.emit(eventWithInfo(id: "msg-2", role: "assistant", sessionID: sessionID))
            eventStream.emit(eventWithTextPart(partID: "prt-1", messageID: "msg-2", text: "", sessionID: sessionID))
            eventStream.emit(eventWithPartDelta(partID: "prt-1", messageID: "msg-2", delta: "Hello", sessionID: sessionID))
            #expect(repo.isListBlocked, "iteration \(iteration) emitted after REST already resumed")
            repo.resumeListMessages()

            let streamed = await waitUntil {
                collector.latest()?.first(where: { $0.id == "msg-2" })?.text == "Hello"
            }
            task.cancel()
            #expect(streamed, "iteration \(iteration) missed event that arrived during held REST")
        }
    }

    @Test func initialLoad_overflowDuringRestTriggersAuthoritativeRecovery() async {
        let repo = FakeLiveMessageRepository()
        repo.messages = [
            Message(
                id: "msg-rest",
                role: .assistant,
                text: "from-rest",
                parts: [.text(TextPart(text: "from-rest", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: nil
            ),
        ]
        repo.holdNextListMessages()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream, eventStagingCapacity: 2)
        let collector = MessageCollector()
        let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        let blocked = await waitUntil { repo.isListBlocked && eventStream.hasEventSubscriber }
        #expect(blocked)

        for index in 0..<4 {
            eventStream.emit(eventWithInfo(id: "msg-burst-\(index)", role: "assistant", sessionID: "ses-1"))
        }
        repo.messages = [
            Message(
                id: "msg-recovered",
                role: .assistant,
                text: "recovered",
                parts: [.text(TextPart(text: "recovered", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: nil
            ),
        ]
        repo.resumeListMessages()

        let recovered = await waitUntil {
            collector.latest()?.count == 1 && collector.latest()?.first?.id == "msg-recovered"
        }
        task.cancel()
        #expect(recovered)
        #expect(collector.emissions.contains { frame in frame.contains { $0.id == "msg-rest" } } == false)
    }

    @Test func overflowRecoveryFailure_keepsRecoveringAndLastFrame() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream, pollIntervalMs: 60_000)
        let collector = MessageCollector()
        let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        let loaded = await waitUntil { collector.latest()?.first?.text == "Hello" }
        #expect(loaded)
        let listening = await waitUntil { eventStream.hasCoordinatorSubscribers }
        #expect(listening)

        repo.shouldFailList = true
        eventStream.setConnectionState(.connected)
        eventStream.openGap()
        eventStream.emit(OpencodeEvent(type: "stream.reconnected", sessionID: "ses-1", rawProperties: nil))
        // #1263: the reconnect keeps the key Fresh and confirms it quietly; while that read
        // fails the frame stays and the catch-up chrome shows.
        let kept = await waitUntil {
            let health = sync.syncHealth(sessionID: "ses-1", directory: "/repo")
            return !health.isHealthy && health.showsCatchUpChrome
        }
        #expect(kept)
        #expect(collector.latest()?.first?.text == "Hello")

        // Let recovery converge so the observation task can exit cleanly.
        repo.shouldFailList = false
        _ = await waitUntil {
            sync.syncHealth(sessionID: "ses-1", directory: "/repo") == .healthy
        }
        task.cancel()
        _ = await waitUntil { collector.isFinished }
    }

    @Test func sessionKeys_isolateProfiles() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let syncA = makeMessageSync(repo: repo, eventStream: eventStream, connectionProfileID: "profile-a")
        let syncB = makeMessageSync(repo: repo, eventStream: eventStream, connectionProfileID: "profile-b")

        let collectorA = MessageCollector()
        let taskA = Task { await collectorA.collect(syncA.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        let loadedA = await waitUntil { collectorA.latest()?.first?.text == "Hello" }
        #expect(loadedA)

        repo.messages = [
            Message(
                id: "msg-b",
                role: .assistant,
                text: "B",
                parts: [.text(TextPart(text: "B", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: nil
            ),
        ]
        let collectorB = MessageCollector()
        let taskB = Task { await collectorB.collect(syncB.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        let loadedB = await waitUntil { collectorB.latest()?.first?.text == "B" }
        taskA.cancel()
        taskB.cancel()
        #expect(loadedB)
        #expect(collectorA.latest()?.first?.text == "Hello")
    }

    @Test func router_ignoresNonMessageEvents() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream, pollIntervalMs: 60_000)
        let collector = MessageCollector()
        let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        let loaded = await waitUntil { collector.latest()?.first?.text == "Hello" }
        #expect(loaded)
        let before = collector.emissions.count

        eventStream.emit(OpencodeEvent(type: "permission.asked", sessionID: "ses-1", rawProperties: nil))
        eventStream.emit(OpencodeEvent(type: "session.created", sessionID: "ses-1", rawProperties: nil))
        await emitSentinel(eventStream, collector)
        task.cancel()
        // Nothing was published for the ignored events: every frame since carries the sentinel.
        #expect(collector.emissions.dropFirst(before).allSatisfy { $0.contains { $0.id == "msg-sentinel" } })
    }

    @Test func transportDrop_entersStaleWhileRetainingFrame() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream, pollIntervalMs: 60_000)
        let collector = MessageCollector()
        let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        let loaded = await waitUntil { collector.latest()?.first?.text == "Hello" }
        #expect(loaded)

        eventStream.start()
        eventStream.setConnectionState(.disconnected)
        let stale = await waitUntil {
            if case .stale(.transportUnavailable) = sync.syncHealth(sessionID: "ses-1", directory: "/repo") {
                return true
            }
            return false
        }
        var chrome = false
        let chromeTask = Task {
            for await value in sync.observeCatchUpChrome(sessionID: "ses-1", directory: "/repo") {
                chrome = value
            }
        }
        let catchingUp = await waitUntil { chrome }
        chromeTask.cancel()
        task.cancel()
        #expect(stale)
        #expect(catchingUp)
        #expect(collector.latest()?.first?.text == "Hello")
    }

    @Test func refreshMessages_whileHealthy_doesNotShowCatchUpChrome() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let coordinator = ObservedSyncCoordinator(eventStream: eventStream, worldSignals: SilentWorldSignals.shared)
        let sync = makeMessageSync(repo: repo, eventStream: eventStream, pollIntervalMs: 60_000, syncCoordinator: coordinator)
        let collector = MessageCollector()
        let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        let loaded = await waitUntil { collector.latest()?.first?.text == "Hello" }
        #expect(loaded)
        // The frame is out before the sync handles the load's Fresh: until then it can still
        // raise the chrome for the Syncing state.
        #expect(await waitUntilHandledFresh(coordinator))
        #expect(sync.syncHealth(sessionID: "ses-1", directory: "/repo") == .healthy)

        var chrome: [Bool] = []
        let chromeTask = Task {
            for await value in sync.observeCatchUpChrome(sessionID: "ses-1", directory: "/repo") {
                chrome.append(value)
            }
        }
        let quiet = await waitUntil { chrome.last == false }
        #expect(quiet)

        repo.holdNextListMessages()
        let refresh = Task { try await sync.refreshMessages(sessionID: "ses-1", directory: "/repo") }
        let blocked = await waitUntil { repo.isListBlocked }
        #expect(blocked)
        #expect(chrome.contains(true) == false)
        #expect(sync.syncHealth(sessionID: "ses-1", directory: "/repo") == .healthy)

        repo.resumeListMessages()
        _ = try? await refresh.value
        _ = await waitUntil {
            sync.syncHealth(sessionID: "ses-1", directory: "/repo") == .healthy && !repo.isListBlocked
        }
        try? await Task.sleep(for: .milliseconds(150))
        chromeTask.cancel()
        task.cancel()
        #expect(chrome.contains(true) == false)
        #expect(sync.syncHealth(sessionID: "ses-1", directory: "/repo") == .healthy)
    }

    @Test func refreshMessages_overlappingRefreshes_doNotShowCatchUpChrome() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let coordinator = ObservedSyncCoordinator(eventStream: eventStream, worldSignals: SilentWorldSignals.shared)
        let sync = makeMessageSync(repo: repo, eventStream: eventStream, pollIntervalMs: 60_000, syncCoordinator: coordinator)
        let collector = MessageCollector()
        let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        let loaded = await waitUntil { collector.latest()?.first?.text == "Hello" }
        #expect(loaded)
        // The frame is out before the sync handles the load's Fresh: until then it can still
        // raise the chrome for the Syncing state.
        #expect(await waitUntilHandledFresh(coordinator))
        #expect(sync.syncHealth(sessionID: "ses-1", directory: "/repo") == .healthy)

        var chrome: [Bool] = []
        let chromeTask = Task {
            for await value in sync.observeCatchUpChrome(sessionID: "ses-1", directory: "/repo") {
                chrome.append(value)
            }
        }
        let quiet = await waitUntil { chrome.last == false }
        #expect(quiet)

        repo.holdNextListMessages()
        let first = Task { try await sync.refreshMessages(sessionID: "ses-1", directory: "/repo") }
        let second = Task { try await sync.refreshMessages(sessionID: "ses-1", directory: "/repo") }
        let blocked = await waitUntil { repo.isListBlocked }
        #expect(blocked)
        #expect(chrome.contains(true) == false)
        #expect(sync.syncHealth(sessionID: "ses-1", directory: "/repo") == .healthy)

        repo.resumeListMessages()
        _ = try? await first.value
        _ = try? await second.value
        _ = await waitUntil {
            sync.syncHealth(sessionID: "ses-1", directory: "/repo") == .healthy && !repo.isListBlocked
        }
        try? await Task.sleep(for: .milliseconds(150))
        chromeTask.cancel()
        task.cancel()
        #expect(chrome.contains(true) == false)
        #expect(sync.syncHealth(sessionID: "ses-1", directory: "/repo") == .healthy)
    }

    @Test func hungInitialRest_cacheSeed_confirmsSyncWhileSseConnected() async {
        let repo = FakeLiveMessageRepository()
        repo.holdNextListMessages()
        let eventStream = FakeForegroundEventStream()
        eventStream.setConnectionState(.connected)
        let cached = repo.messages
        let sync = MessageSync(
            listMessages: { sessionID, directory in
                try await repo.listMessages(sessionID: sessionID, directory: directory)
            },
            store: SessionMessageEngine(store: InMemoryMessageStore()),
            eventStream: eventStream,
            pollIntervalMs: 20,
            connectionProfileIDProvider: { "local" },
            recoveryDelay: { _ in try? await Task.sleep(for: .milliseconds(1)) },
            sessionCache: SeedingSessionCache(messages: cached)
        )
        let collector = CacheConfirmAwareCollector()
        let task = Task {
            await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo"))
        }
        let painted = await waitUntil { collector.latest()?.first?.text == "Hello" }
        #expect(painted)
        // The cache can paint before the REST call starts; resuming before it is
        // held would leave that call held and the confirm never comes.
        let held = await waitUntil { repo.isListBlocked }
        #expect(held)
        repo.resumeListMessages()
        let confirmed = await waitUntil { collector.sawCacheSyncConfirmed }
        task.cancel()
        #expect(confirmed)
    }

    @Test func hungInitialRest_cacheSeed_doesNotConfirmWhenOccupancyStopped() async {
        let repo = FakeLiveMessageRepository()
        repo.holdNextListMessages()
        let eventStream = FakeForegroundEventStream()
        eventStream.setConnectionState(.disconnected)
        let world = FakeWorldSignals()
        world.setOccupancy(.stopped)
        let cached = repo.messages
        let sync = MessageSync(
            listMessages: { sessionID, directory in
                try await repo.listMessages(sessionID: sessionID, directory: directory)
            },
            store: SessionMessageEngine(store: InMemoryMessageStore()),
            eventStream: eventStream,
            worldSignals: world,
            pollIntervalMs: 20,
            connectionProfileIDProvider: { "local" },
            recoveryDelay: { _ in try? await Task.sleep(for: .milliseconds(1)) },
            sessionCache: SeedingSessionCache(messages: cached)
        )
        let collector = CacheConfirmAwareCollector()
        let task = Task {
            await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo"))
        }
        let painted = await waitUntil { collector.latest()?.first?.text == "Hello" }
        try? await Task.sleep(for: .milliseconds(80))
        task.cancel()
        #expect(painted)
        #expect(!collector.sawCacheSyncConfirmed)
        #expect(!repo.isListBlocked)
        repo.resumeListMessages()
    }

    @Test func identicalTailConfirmsCacheWithoutRepublish() async {
        let repo = FakeLiveMessageRepository()
        repo.holdNextListMessages()
        let eventStream = FakeForegroundEventStream()
        eventStream.setConnectionState(.connected)
        let cached = repo.messages
        let sync = MessageSync(
            listMessages: { sessionID, directory in
                try await repo.listMessages(sessionID: sessionID, directory: directory)
            },
            store: SessionMessageEngine(store: InMemoryMessageStore()),
            eventStream: eventStream,
            connectionProfileIDProvider: { "local" },
            recoveryDelay: { _ in try? await Task.sleep(for: .milliseconds(1)) },
            sessionCache: SeedingSessionCache(messages: cached)
        )
        let collector = CacheConfirmAwareCollector()
        let task = Task {
            await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo"))
        }
        let painted = await waitUntil { collector.latest()?.first?.text == "Hello" }
        #expect(painted)
        #expect(collector.emissions.count == 1)
        repo.resumeListMessages()
        let confirmed = await waitUntil { collector.sawCacheSyncConfirmed }
        try? await Task.sleep(for: .milliseconds(40))
        task.cancel()
        #expect(confirmed)
        #expect(collector.emissions.count == 1)
    }

    @Test func identicalTail_resubscribeWithinTimeout_replaysMessagesNotOnlyCacheSyncConfirmed() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        eventStream.setConnectionState(.connected)
        let cached = repo.messages
        let sync = MessageSync(
            listMessages: { sessionID, directory in
                try await repo.listMessages(sessionID: sessionID, directory: directory)
            },
            store: SessionMessageEngine(store: InMemoryMessageStore()),
            eventStream: eventStream,
            connectionProfileIDProvider: { "local" },
            recoveryDelay: { _ in try? await Task.sleep(for: .milliseconds(1)) },
            sessionCache: SeedingSessionCache(messages: cached)
        )
        let first = CacheConfirmAwareCollector()
        let firstTask = Task {
            await first.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo"))
        }
        _ = await waitUntil { first.sawCacheSyncConfirmed }
        firstTask.cancel()
        // Resubscribe after the first subscriber is gone, well within the 5 s stop delay.
        #expect(await waitUntil { first.isFinished })

        let second = CacheConfirmAwareCollector()
        let secondTask = Task {
            await second.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo"))
        }
        let painted = await waitUntil { second.latest()?.first?.text == "Hello" }
        secondTask.cancel()
        #expect(painted)
    }

    @Test func loadOlder_thenResubscribeWithinTimeout_keepsExpandedSnapshotNotStaleReplay() async {
        let eventStream = FakeForegroundEventStream()
        eventStream.setConnectionState(.connected)
        let tail = [
            Message(
                id: "c",
                role: .user,
                text: "c",
                parts: [.text(TextPart(text: "c", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 3
            ),
            Message(
                id: "d",
                role: .user,
                text: "d",
                parts: [.text(TextPart(text: "d", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 4
            ),
        ]
        let older = [
            Message(
                id: "a",
                role: .user,
                text: "a",
                parts: [.text(TextPart(text: "a", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 1
            ),
            Message(
                id: "b",
                role: .user,
                text: "b",
                parts: [.text(TextPart(text: "b", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 2
            ),
        ]
        let sync = MessageSync(
            listMessages: { _, _ in tail },
            listMessagePage: { _, _, query in
                switch query {
                case .newest:
                    return MessageHistoryPage(messages: tail, olderCursor: "page-older", hasOlder: true)
                case .older:
                    return MessageHistoryPage(messages: older, olderCursor: nil, hasOlder: false)
                }
            },
            store: SessionMessageEngine(store: InMemoryMessageStore()),
            eventStream: eventStream,
            connectionProfileIDProvider: { "local" },
            recoveryDelay: { _ in try? await Task.sleep(for: .milliseconds(1)) }
        )
        let first = CacheConfirmAwareCollector()
        let firstTask = Task {
            await first.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo"))
        }
        _ = await waitUntil { first.latest()?.map(\.id) == ["c", "d"] }
        _ = try? await sync.loadOlderMessages(sessionID: "ses-1", directory: "/repo")
        firstTask.cancel()
        // Resubscribe after the first subscriber is gone, well within the 5 s stop delay.
        #expect(await waitUntil { first.isFinished })

        let second = CacheConfirmAwareCollector()
        let secondTask = Task {
            await second.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo"))
        }
        let painted = await waitUntil { second.latest()?.map(\.id) == ["a", "b", "c", "d"] }
        secondTask.cancel()
        #expect(painted)
        #expect(!sync.hasOlderMessages(sessionID: "ses-1", directory: "/repo"))
        // Shared lastValue must not regress to the pre-loadOlder tail.
        #expect(second.emissions.map { $0.map(\.id) }.allSatisfy { $0 != ["c", "d"] })
    }

    @Test func differingTailMergesAndPublishesOnce() async {
        let repo = FakeLiveMessageRepository()
        repo.holdNextListMessages()
        let eventStream = FakeForegroundEventStream()
        eventStream.setConnectionState(.connected)
        let cached = [
            Message(
                id: "msg-1",
                role: .user,
                text: "Hello",
                parts: [.text(TextPart(text: "Hello", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 1
            ),
        ]
        repo.messages = cached + [
            Message(
                id: "msg-2",
                role: .assistant,
                text: "Later",
                parts: [.text(TextPart(text: "Later", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 2
            ),
        ]
        let sync = MessageSync(
            listMessages: { sessionID, directory in
                try await repo.listMessages(sessionID: sessionID, directory: directory)
            },
            store: SessionMessageEngine(store: InMemoryMessageStore()),
            eventStream: eventStream,
            connectionProfileIDProvider: { "local" },
            recoveryDelay: { _ in try? await Task.sleep(for: .milliseconds(1)) },
            sessionCache: SeedingSessionCache(messages: cached)
        )
        let collector = CacheConfirmAwareCollector()
        let task = Task {
            await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo"))
        }
        let painted = await waitUntil { collector.latest()?.first?.text == "Hello" }
        #expect(painted)
        #expect(collector.emissions.count == 1)
        repo.resumeListMessages()
        let merged = await waitUntil {
            collector.latest()?.contains(where: { $0.id == "msg-2" }) == true
        }
        try? await Task.sleep(for: .milliseconds(40))
        task.cancel()
        #expect(merged)
        #expect(collector.emissions.count == 2)
    }

    /// #1199: opening a finished session while another session streams. The other session's
    /// events queued during the open-time REST load must neither land in this transcript nor
    /// make it drop the REST tail and keep the stale cache.
    @Test func otherSessionEventsDuringCachedOpenLoad_doNotLeakOrDropTheRestTail() async {
        let repo = FakeLiveMessageRepository()
        repo.holdNextListMessages()
        let eventStream = FakeForegroundEventStream()
        eventStream.setConnectionState(.connected)
        let cached = [
            Message(
                id: "msg-1",
                role: .user,
                text: "Hello",
                parts: [.text(TextPart(text: "Hello", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 1
            ),
        ]
        repo.messages = cached + [
            Message(
                id: "msg-2",
                role: .assistant,
                text: "Finished while away",
                parts: [.text(TextPart(text: "Finished while away", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 2,
                completedAtEpochMs: 3
            ),
        ]
        let sync = MessageSync(
            listMessages: { sessionID, directory in
                try await repo.listMessages(sessionID: sessionID, directory: directory)
            },
            store: SessionMessageEngine(store: InMemoryMessageStore()),
            eventStream: eventStream,
            connectionProfileIDProvider: { "local" },
            recoveryDelay: { _ in try? await Task.sleep(for: .milliseconds(1)) },
            sessionCache: SeedingSessionCache(messages: cached)
        )
        let collector = CacheConfirmAwareCollector()
        let task = Task {
            await collector.collect(sync.observeMessages(sessionID: "ses-done", directory: "/repo"))
        }
        let ready = await waitUntil {
            collector.latest()?.first?.text == "Hello" && repo.isListBlocked && eventStream.hasEventSubscriber
        }
        #expect(ready)

        eventStream.emit(eventWithInfo(id: "msg-busy", role: "assistant", sessionID: "ses-busy"))
        eventStream.emit(eventWithReasoningPart(partID: "prt-busy", messageID: "msg-busy", text: "", sessionID: "ses-busy"))
        try? await Task.sleep(for: .milliseconds(40))
        repo.resumeListMessages()

        let current = await waitUntil {
            collector.latest()?.contains(where: { $0.id == "msg-2" }) == true
        }
        try? await Task.sleep(for: .milliseconds(40))
        task.cancel()
        #expect(current, "the REST tail with the finished reply was dropped")
        #expect(collector.latest()?.contains(where: { $0.id == "msg-busy" }) == false)
    }

    // MARK: - #1203: own live events during the open-time load

    private func staleCache() -> [Message] {
        [
            Message(
                id: "msg-1",
                role: .user,
                text: "Hello",
                parts: [.text(TextPart(id: "prt-1", text: "Hello", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 1
            ),
        ]
    }

    /// What the server holds when the page is read: two turns the cache never saw, and the
    /// running reply part-way through its text.
    private func serverPageMidStream() -> [Message] {
        staleCache() + [
            Message(
                id: "msg-2",
                role: .assistant,
                text: "Earlier reply",
                parts: [.text(TextPart(id: "prt-2", text: "Earlier reply", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 2,
                completedAtEpochMs: 3
            ),
            Message(
                id: "msg-3",
                role: .user,
                text: "Next",
                parts: [.text(TextPart(id: "prt-3", text: "Next", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 4
            ),
            Message(
                id: "msg-4",
                role: .assistant,
                text: "Work",
                parts: [.text(TextPart(id: "prt-4", text: "Work", isStreaming: true))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 5
            ),
        ]
    }

    private func openFromStaleCache(
        sessionID: String,
        page: [Message],
        cache: [Message]? = nil,
        duringLoad: (StagingEmitter) -> Void
    ) async -> (CacheConfirmAwareCollector, Task<Void, Never>, FakeLiveMessageRepository) {
        let repo = FakeLiveMessageRepository()
        repo.holdNextListMessages()
        repo.messages = page
        let eventStream = FakeForegroundEventStream()
        eventStream.setConnectionState(.connected)
        let sync = MessageSync(
            listMessages: { sessionID, directory in
                try await repo.listMessages(sessionID: sessionID, directory: directory)
            },
            store: SessionMessageEngine(store: InMemoryMessageStore()),
            eventStream: eventStream,
            connectionProfileIDProvider: { "local" },
            recoveryDelay: { _ in try? await Task.sleep(for: .milliseconds(1)) },
            sessionCache: SeedingSessionCache(messages: cache ?? staleCache())
        )
        let collector = CacheConfirmAwareCollector()
        let task = Task {
            await collector.collect(sync.observeMessages(sessionID: sessionID, directory: "/repo"))
        }
        let ready = await waitUntil {
            collector.latest()?.first?.text == "Hello" && repo.isListBlocked && eventStream.hasEventSubscriber
        }
        #expect(ready)
        let emitter = StagingEmitter(stream: eventStream, sessionID: sessionID)
        let before = sync.stagedEventCount(sessionID: sessionID, directory: "/repo")
        duringLoad(emitter)
        // The page is released only once the loop has staged every event emitted during it.
        #expect(await waitUntil {
            sync.stagedEventCount(sessionID: sessionID, directory: "/repo") >= before + emitter.stagedCount
        })
        repo.resumeListMessages()
        return (collector, task, repo)
    }

    /// The reply streams while the page is in flight. The page is read after "Work"; the
    /// queued events carry the part from its start. The history the cache lacked must land,
    /// and the running text must be neither cut back nor doubled.
    @Test func ownStreamingDeltasDuringStaleCacheOpen_keepRestHistoryAndLiveText() async {
        let (collector, task, _) = await openFromStaleCache(
            sessionID: "ses-1",
            page: serverPageMidStream()
        ) { events in
            events.emit(eventWithInfo(id: "msg-4", role: "assistant", sessionID: "ses-1"))
            events.emit(eventWithTextPart(partID: "prt-4", messageID: "msg-4", text: "", sessionID: "ses-1"))
            events.emit(eventWithPartDelta(partID: "prt-4", messageID: "msg-4", delta: "Work", sessionID: "ses-1"))
            events.emit(eventWithPartDelta(partID: "prt-4", messageID: "msg-4", delta: "ing", sessionID: "ses-1"))
        }
        let complete = await waitUntil {
            collector.latest()?.map(\.id) == ["msg-1", "msg-2", "msg-3", "msg-4"]
                && collector.latest()?.last?.text == "Working"
        }
        task.cancel()
        #expect(complete, "frame=\(collector.latest()?.map { "\($0.id):\($0.text)" } ?? [])")
        // The live info is a partial projection (no times); the page's stay.
        #expect(collector.latest()?.last?.sentAtEpochMs == 5)
    }

    /// A prompt the live stream delivers after the page was read is kept after the page, and
    /// a message the live stream removed does not come back from the older page.
    @Test func ownLiveInsertAndRemovalDuringStaleCacheOpen_reconcileOnTopOfRestPage() async {
        let (collector, task, _) = await openFromStaleCache(
            sessionID: "ses-1",
            page: serverPageMidStream()
        ) { events in
            events.emit(eventWithInfo(id: "msg-5", role: "user", sessionID: "ses-1"))
            events.emit(eventWithTextPart(partID: "prt-5", messageID: "msg-5", text: "More", sessionID: "ses-1"))
            events.emit(eventWithMessageRemoved(messageID: "msg-2", sessionID: "ses-1"))
        }
        let reconciled = await waitUntil {
            collector.latest()?.map(\.id) == ["msg-1", "msg-3", "msg-4", "msg-5"]
        }
        task.cancel()
        #expect(reconciled, "ids=\(collector.latest()?.map(\.id) ?? [])")
    }

    /// A live tool update can be a partial projection (v2 `tool.success` carries the state, not
    /// the call). The page's fuller copy merges into it instead of being dropped.
    @Test func ownPartialToolUpdateDuringStaleCacheOpen_mergesThePagesToolFields() async {
        let page = staleCache() + [
            Message(
                id: "msg-2",
                role: .assistant,
                text: "",
                // Read while the call still waited on its permission.
                parts: [.tool(ToolPart(
                    id: "prt-t",
                    toolName: "bash",
                    status: .running,
                    title: "npm test",
                    input: ["command": .string("npm test")]
                ))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 2
            ),
        ]
        let (collector, task, _) = await openFromStaleCache(sessionID: "ses-1", page: page) { events in
            events.emit(eventWithInfo(id: "msg-2", role: "assistant", sessionID: "ses-1"))
            // v2 `tool.success` names neither the tool nor its input.
            events.emit(eventWithToolPart(partID: "prt-t", messageID: "msg-2", tool: "", status: "completed", sessionID: "ses-1"))
        }
        let merged = await waitUntil {
            guard let message = collector.latest()?.first(where: { $0.id == "msg-2" }),
                  case .tool(let tool)? = message.parts.first
            else { return false }
            return tool.toolName == "bash" && tool.title == "npm test" && tool.status == .completed
                && tool.input?["command"]?.stringValue == "npm test"
        }
        task.cancel()
        #expect(merged, "parts=\(String(describing: collector.latest()?.first(where: { $0.id == "msg-2" })?.parts))")
    }

    /// The v2 sequence seen in the scenario harness: the page is read while a shell call waits
    /// on its permission, then the answer runs it and the next step starts during the load.
    @Test func v2ShellCompletingDuringStaleCacheOpen_keepsTheShellStepAndTheNextStep() async {
        let page = staleCache() + [
            Message(
                id: "msg-shell",
                role: .assistant,
                text: "",
                parts: [.tool(ToolPart(
                    id: "call_6",
                    toolName: "shell",
                    status: .running,
                    callID: "call_6",
                    input: ["command": .string("npm test")]
                ))],
                model: nil,
                mode: "build",
                sentAtEpochMs: 2
            ),
        ]
        func v2(_ type: String, _ fields: String) -> String {
            #"{"id":"evt_\#(type)","created":10,"type":"\#(type)","data":{"sessionID":"ses-1",\#(fields)}}"#
        }
        let lines = [
            v2("session.tool.progress", #""assistantMessageID":"msg-shell","id":"call_6","metadata":{"shellID":"sh_1"}"#),
            v2(
                "session.tool.success",
                #""assistantMessageID":"msg-shell","id":"call_6","content":[{"type":"text","text":"pass 4"}],"metadata":{"status":"completed","exit":0},"executed":false"#
            ),
            v2("session.step.ended", #""assistantMessageID":"msg-shell","finish":"tool-calls","cost":0"#),
            v2("session.step.started", #""assistantMessageID":"msg-next","agent":"build","started":11"#),
            v2("session.text.started", #""assistantMessageID":"msg-next","ordinal":0"#),
        ]
        let events = lines.flatMap { EventDomainAdapter().parseEvents(dataLine: $0) }
        let (collector, task, _) = await openFromStaleCache(sessionID: "ses-1", page: page) { stream in
            events.forEach { stream.emit($0) }
        }
        let settled = await waitUntil {
            guard let frame = collector.latest(),
                  let shell = frame.first(where: { $0.id == "msg-shell" }),
                  case .tool(let tool)? = shell.parts.first
            else { return false }
            return tool.toolName == "shell" && tool.status == .completed && frame.last?.id == "msg-next"
        }
        task.cancel()
        #expect(
            settled,
            "frame=\(collector.latest()?.map { "\($0.id):\($0.text):\($0.parts.map { part -> String in if case .tool(let t) = part { return "tool(\(t.toolName),\(t.status))" }; return "part" })" } ?? [])"
        )
    }

    /// A coordinator-driven reload (foreground catch-up, pull-to-refresh) runs while the event
    /// loop keeps applying the session's live events, so nothing is queued. Those concurrent edits must survive the page
    /// just like queued ones, and the history the store missed must still land.
    @Test func ownLiveEditsAppliedConcurrentlyDuringCoordinatorReload_surviveThePage() async {
        let repo = FakeLiveMessageRepository()
        repo.messages = staleCache()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)
        let collector = MessageCollector()
        let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        #expect(await waitUntil { collector.latest()?.first?.text == "Hello" })
        #expect(await waitUntil { eventStream.hasCoordinatorSubscribers })
        eventStream.emit(eventWithInfo(id: "msg-4", role: "assistant", sessionID: "ses-1"))
        eventStream.emit(eventWithTextPart(partID: "prt-4", messageID: "msg-4", text: "", sessionID: "ses-1"))
        eventStream.emit(eventWithPartDelta(partID: "prt-4", messageID: "msg-4", delta: "Wo", sessionID: "ses-1"))
        #expect(await waitUntil { collector.latest()?.last?.text == "Wo" })

        repo.messages = serverPageMidStream()
        repo.holdNextListMessages()
        // A coordinator-driven reload (here pull-to-refresh) leaves the event loop running.
        let refresh = Task { _ = try? await sync.refreshMessages(sessionID: "ses-1", directory: "/repo") }
        #expect(await waitUntil { repo.isListBlocked })
        eventStream.emit(eventWithPartDelta(partID: "prt-4", messageID: "msg-4", delta: "rk", sessionID: "ses-1"))
        eventStream.emit(eventWithPartDelta(partID: "prt-4", messageID: "msg-4", delta: "ing", sessionID: "ses-1"))
        #expect(await waitUntil { collector.latest()?.last?.text == "Working" })
        repo.resumeListMessages()

        let complete = await waitUntil {
            collector.latest()?.map(\.id) == ["msg-1", "msg-2", "msg-3", "msg-4"]
                && collector.latest()?.last?.text == "Working"
        }
        _ = await refresh.value
        try? await Task.sleep(for: .milliseconds(60))
        task.cancel()
        #expect(complete, "frame=\(collector.latest()?.map { "\($0.id):\($0.text)" } ?? [])")
        #expect(collector.latest()?.last?.text == "Working")
    }

    /// The order seen on return from the background in the scenario harness: the steps up to a
    /// permission ask arrive live, the stream reconnects, and the answer runs the shell while
    /// the reconnect reload is in flight.
    @Test func v2ShellCompletingDuringReconnectReload_keepsTheShellStep() async {
        func v2(_ type: String, _ fields: String) -> OpencodeEvent {
            let line = #"{"id":"evt_\#(type)","created":10,"type":"\#(type)","data":{"sessionID":"ses-1",\#(fields)}}"#
            return EventDomainAdapter().parseEvents(dataLine: line)[0]
        }
        let repo = FakeLiveMessageRepository()
        repo.messages = staleCache()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)
        let collector = MessageCollector()
        let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        #expect(await waitUntil { collector.latest()?.first?.text == "Hello" })
        #expect(await waitUntil { eventStream.hasCoordinatorSubscribers })

        let input = #"{"command":"npm test"}"#
        for event in [
            v2("session.step.started", #""assistantMessageID":"msg-shell","agent":"build","started":2"#),
            v2("session.tool.input.started", #""assistantMessageID":"msg-shell","id":"call_6","name":"shell""#),
            v2("session.tool.input.ended", #""assistantMessageID":"msg-shell","id":"call_6","text":"{\"command\":\"npm test\"}""#),
            v2("session.tool.called", #""assistantMessageID":"msg-shell","id":"call_6","input":\#(input),"executed":false"#),
            v2("session.step.streamed", #""assistantMessageID":"msg-shell""#),
        ] {
            eventStream.emit(event)
        }
        #expect(await waitUntil { collector.latest()?.contains { $0.id == "msg-shell" } == true })

        repo.messages = staleCache() + [
            Message(
                id: "msg-shell",
                role: .assistant,
                text: "",
                parts: [.tool(ToolPart(
                    id: "call_6",
                    toolName: "shell",
                    status: .pending,
                    callID: "call_6",
                    input: ["command": .string("npm test")]
                ))],
                model: nil,
                mode: "build",
                sentAtEpochMs: 2
            ),
        ]
        repo.holdNextListMessages()
        eventStream.setConnectionState(.connected)
        eventStream.openGap()
        eventStream.emit(OpencodeEvent(type: "stream.reconnected", sessionID: "ses-1", rawProperties: nil))
        #expect(await waitUntil { repo.isListBlocked })
        let stagedBefore = sync.stagedEventCount(sessionID: "ses-1", directory: "/repo")
        let windowEvents = [
            v2("session.tool.progress", #""assistantMessageID":"msg-shell","id":"call_6","metadata":{"shellID":"sh_1"}"#),
            v2(
                "session.tool.success",
                #""assistantMessageID":"msg-shell","id":"call_6","content":[{"type":"text","text":"pass"}],"metadata":{"status":"completed","exit":0},"executed":false"#
            ),
            v2("session.step.ended", #""assistantMessageID":"msg-shell","finish":"tool-calls","cost":0"#),
            v2("session.step.started", #""assistantMessageID":"msg-next","agent":"build","started":11"#),
            v2("session.text.started", #""assistantMessageID":"msg-next","ordinal":0"#),
        ]
        windowEvents.forEach { eventStream.emit($0) }
        #expect(await waitUntil {
            sync.stagedEventCount(sessionID: "ses-1", directory: "/repo") >= stagedBefore + windowEvents.count
        })
        repo.resumeListMessages()

        let settled = await waitUntil {
            guard let shell = collector.latest()?.first(where: { $0.id == "msg-shell" }),
                  case .tool(let tool)? = shell.parts.first
            else { return false }
            return ToolPartIdentity.isVisibleOnTimeline(tool) && tool.status == .completed && shell.parts.count == 1
        }
        task.cancel()
        #expect(
            settled,
            "shell=\(String(describing: collector.latest()?.first(where: { $0.id == "msg-shell" })?.parts))"
        )
    }

    /// The cached copy of the running part missed deltas (the app was away), so the delta that
    /// arrives during the load extends a stale prefix. The page's text wins over that copy.
    @Test func ownDeltaOnStaleCachedPartDuringOpen_takesThePagesText() async {
        let cachedRunning = Message(
            id: "msg-4",
            role: .assistant,
            text: "Wo",
            parts: [.text(TextPart(id: "prt-4", text: "Wo", isStreaming: true))],
            model: nil,
            mode: nil,
            sentAtEpochMs: 5
        )
        var page = serverPageMidStream()
        page[page.count - 1] = Message(
            id: "msg-4",
            role: .assistant,
            text: "Working",
            parts: [.text(TextPart(id: "prt-4", text: "Working", isStreaming: true))],
            model: nil,
            mode: nil,
            sentAtEpochMs: 5
        )
        let (collector, task, _) = await openFromStaleCache(
            sessionID: "ses-1",
            page: page,
            cache: staleCache() + [cachedRunning]
        ) { events in
            events.emit(eventWithPartDelta(partID: "prt-4", messageID: "msg-4", delta: "ing", sessionID: "ses-1"))
        }
        let current = await waitUntil {
            collector.latest()?.map(\.id) == ["msg-1", "msg-2", "msg-3", "msg-4"]
                && collector.latest()?.last?.text == "Working"
        }
        task.cancel()
        #expect(current, "frame=\(collector.latest()?.map { "\($0.id):\($0.text)" } ?? [])")
    }

    /// A revert cannot be placed against a page read at an unknown moment. The load must not
    /// end as loaded with that page set aside: it reloads at once and settles on the server.
    @Test func ownRevertDuringStaleCacheOpen_reloadsInsteadOfKeepingStaleCache() async {
        let page = Array(serverPageMidStream().prefix(3))
        let (collector, task, repo) = await openFromStaleCache(sessionID: "ses-1", page: page) { events in
            events.emit(eventWithRevertCommitted(messageID: "msg-1", sessionID: "ses-1"))
        }
        let settled = await waitUntil {
            repo.listMessagesCallCount >= 2 && collector.latest()?.map(\.id) == ["msg-1", "msg-2", "msg-3"]
        }
        task.cancel()
        #expect(settled, "loads=\(repo.listMessagesCallCount) ids=\(collector.latest()?.map(\.id) ?? [])")
    }

    @Test func cachedRevertedTurn_restTailWithoutIt_dropsTheRevertedRows() async {
        // Cold start: the cache still holds a turn the server reverted and removed.
        func row(_ id: String, _ role: MessageRole, _ text: String, at: Int64) -> Message {
            Message(
                id: id,
                role: role,
                text: text,
                parts: [.text(TextPart(id: "\(id):text:0", text: text, isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: at
            )
        }
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        eventStream.setConnectionState(.connected)
        let kept = [row("u1", .user, "First prompt", at: 1), row("a1", .assistant, "Answer one.", at: 2)]
        let replacement = [row("u3", .user, "Queued prompt v2", at: 5), row("a3", .assistant, "Answer v2.", at: 6)]
        let reverted = [
            row("u2", .user, "Queued prompt", at: 3),
            row("a2", .assistant, "A long reply to the reverted prompt that the server dropped.", at: 4),
        ]
        repo.messages = kept + replacement
        let sync = MessageSync(
            listMessages: { sessionID, directory in
                try await repo.listMessages(sessionID: sessionID, directory: directory)
            },
            store: SessionMessageEngine(store: InMemoryMessageStore()),
            eventStream: eventStream,
            connectionProfileIDProvider: { "local" },
            recoveryDelay: { _ in try? await Task.sleep(for: .milliseconds(1)) },
            sessionCache: SeedingSessionCache(messages: kept + reverted + replacement)
        )
        let collector = CacheConfirmAwareCollector()
        let task = Task {
            await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo"))
        }
        let dropped = await waitUntil {
            collector.latest()?.map(\.id) == ["u1", "a1", "u3", "a3"]
        }
        task.cancel()
        #expect(dropped)
    }

    @Test func streamingCachedTail_completedRestTail_publishesRestContent() async {
        let user = Message(
            id: "m1",
            role: .user,
            text: "m1",
            parts: [.text(TextPart(text: "m1", isStreaming: false))],
            model: nil,
            mode: nil,
            sentAtEpochMs: 1
        )
        let cached = [
            user,
            Message(
                id: "a1",
                role: .assistant,
                text: "partial",
                parts: [.text(TextPart(text: "partial", isStreaming: true))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 1000,
                completedAtEpochMs: nil
            ),
        ]
        let repo = FakeLiveMessageRepository()
        repo.holdNextListMessages()
        repo.messages = [
            user,
            Message(
                id: "a1",
                role: .assistant,
                text: "partial and done",
                parts: [.text(TextPart(text: "partial and done", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 1000,
                completedAtEpochMs: 2000
            ),
        ]
        let eventStream = FakeForegroundEventStream()
        eventStream.setConnectionState(.connected)
        let sync = MessageSync(
            listMessages: { sessionID, directory in
                try await repo.listMessages(sessionID: sessionID, directory: directory)
            },
            store: SessionMessageEngine(store: InMemoryMessageStore()),
            eventStream: eventStream,
            connectionProfileIDProvider: { "local" },
            recoveryDelay: { _ in try? await Task.sleep(for: .milliseconds(1)) },
            sessionCache: SeedingSessionCache(messages: cached)
        )
        let collector = CacheConfirmAwareCollector()
        let task = Task {
            await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo"))
        }
        let painted = await waitUntil { collector.latest()?.last?.text == "partial" }
        #expect(painted)
        repo.resumeListMessages()
        let published = await waitUntil { collector.latest()?.last?.text == "partial and done" }
        task.cancel()
        #expect(published)
        #expect(collector.latest()?.last?.text == "partial and done")
    }

    @Test func completedIdenticalAssistantTail_confirmsCacheSync() async {
        let messages = [
            Message(
                id: "m1",
                role: .user,
                text: "m1",
                parts: [.text(TextPart(text: "m1", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 1
            ),
            Message(
                id: "a1",
                role: .assistant,
                text: "done",
                parts: [.text(TextPart(text: "done", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 1000,
                completedAtEpochMs: 2000
            ),
        ]
        let repo = FakeLiveMessageRepository()
        repo.holdNextListMessages()
        repo.messages = messages
        let eventStream = FakeForegroundEventStream()
        eventStream.setConnectionState(.connected)
        let sync = MessageSync(
            listMessages: { sessionID, directory in
                try await repo.listMessages(sessionID: sessionID, directory: directory)
            },
            store: SessionMessageEngine(store: InMemoryMessageStore()),
            eventStream: eventStream,
            connectionProfileIDProvider: { "local" },
            recoveryDelay: { _ in try? await Task.sleep(for: .milliseconds(1)) },
            sessionCache: SeedingSessionCache(messages: messages)
        )
        let collector = CacheConfirmAwareCollector()
        let task = Task {
            await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo"))
        }
        let painted = await waitUntil { collector.latest()?.last?.text == "done" }
        #expect(painted)
        repo.resumeListMessages()
        let confirmed = await waitUntil { collector.sawCacheSyncConfirmed }
        task.cancel()
        #expect(confirmed)
        #expect(collector.latest()?.last?.text == "done")
    }

    @Test func restTailStillStreaming_doesNotConfirm() async {
        let user = Message(
            id: "m1",
            role: .user,
            text: "m1",
            parts: [.text(TextPart(text: "m1", isStreaming: false))],
            model: nil,
            mode: nil,
            sentAtEpochMs: 1
        )
        let cached = [
            user,
            Message(
                id: "a1",
                role: .assistant,
                text: "partial",
                parts: [.text(TextPart(text: "partial", isStreaming: true))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 1000,
                completedAtEpochMs: nil
            ),
        ]
        let repo = FakeLiveMessageRepository()
        repo.holdNextListMessages()
        repo.messages = [
            user,
            Message(
                id: "a1",
                role: .assistant,
                text: "partial more",
                parts: [.text(TextPart(text: "partial more", isStreaming: true))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 1000,
                completedAtEpochMs: nil
            ),
        ]
        let eventStream = FakeForegroundEventStream()
        eventStream.setConnectionState(.connected)
        let sync = MessageSync(
            listMessages: { sessionID, directory in
                try await repo.listMessages(sessionID: sessionID, directory: directory)
            },
            store: SessionMessageEngine(store: InMemoryMessageStore()),
            eventStream: eventStream,
            connectionProfileIDProvider: { "local" },
            recoveryDelay: { _ in try? await Task.sleep(for: .milliseconds(1)) },
            sessionCache: SeedingSessionCache(messages: cached)
        )
        let collector = CacheConfirmAwareCollector()
        let task = Task {
            await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo"))
        }
        let painted = await waitUntil { collector.latest()?.last?.text == "partial" }
        #expect(painted)
        repo.resumeListMessages()
        let published = await waitUntil { collector.latest()?.last?.text == "partial more" }
        task.cancel()
        #expect(published)
        #expect(collector.latest()?.last?.text == "partial more")
    }

    @Test func hiddenReasoningSnapshotUpdates_doNotRestOrShowCatchUp() async {
            let repo = FakeLiveMessageRepository()
            repo.messages = hiddenReasoningTranscript()
            let eventStream = FakeForegroundEventStream()
            eventStream.setConnectionState(.connected)
            repo.holdNextListMessages()
            let coordinator = ObservedSyncCoordinator(eventStream: eventStream, worldSignals: SilentWorldSignals.shared)
            let sync = makeMessageSync(repo: repo, eventStream: eventStream, pollIntervalMs: 60_000, syncCoordinator: coordinator)
            let collector = MessageCollector()
            let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
            var chrome: [Bool] = []
            let chromeTask = Task {
                for await flag in sync.observeCatchUpChrome(sessionID: "ses-1", directory: "/repo") {
                    chrome.append(flag)
                }
            }
            let held = await waitUntil { repo.isListBlocked && repo.listHoldsEntered == 1 }
            #expect(held)
            repo.resumeListMessages()
            let loaded = await waitUntil { collector.latest()?.contains(where: { $0.id == "msg-2" }) == true }
            #expect(loaded)
            // The frame is out before the sync handles the load's Fresh, and the chrome is
            // published after that on a queue of its own.
            #expect(await waitUntilHandledFresh(coordinator))
            let afterInitial = repo.listMessagesCallCount
            #expect(afterInitial == 1)
            #expect(sync.syncHealth(sessionID: "ses-1", directory: "/repo") == .healthy)
            #expect(await waitUntil { chrome.last == false })

            for _ in 1...3 {
                eventStream.republishSameGeneration()
            }
            eventStream.emit(eventWithReasoningPart(partID: "prt-r", messageID: "msg-2", text: "", sessionID: "ses-1"))
            eventStream.emit(
                eventWithPartDelta(
                    partID: "prt-r",
                    messageID: "msg-2",
                    delta: "Thinking",
                    field: "reasoning",
                    sessionID: "ses-1"
                )
            )
            eventStream.emit(eventWithTextPart(partID: "prt-t", messageID: "msg-2", text: "", sessionID: "ses-1"))
            eventStream.emit(
                eventWithPartDelta(partID: "prt-t", messageID: "msg-2", delta: "Answer", sessionID: "ses-1")
            )
            let streamed = await waitUntil {
                guard let assistant = collector.latest()?.first(where: { $0.id == "msg-2" }) else { return false }
                guard case .reasoning(let reasoning) = assistant.parts.first else { return false }
                guard assistant.parts.count > 1, case .text(let text) = assistant.parts[1] else { return false }
                return reasoning.text == "Thinking" && text.text == "Answer"
            }
            task.cancel()
            chromeTask.cancel()
            #expect(streamed)
            #expect(repo.listMessagesCallCount == afterInitial)
            #expect(chrome.last == false)
            #expect(sync.syncHealth(sessionID: "ses-1", directory: "/repo") == .healthy)
    }

    @Test func hiddenReasoningTransportGap_reconcilesOnce() async {
            let repo = FakeLiveMessageRepository()
            repo.messages = hiddenReasoningTranscript()
            let eventStream = FakeForegroundEventStream()
            eventStream.setConnectionState(.connected)
            repo.holdNextListMessages()
            let sync = makeMessageSync(repo: repo, eventStream: eventStream, pollIntervalMs: 60_000)
            var chrome: [Bool] = []
            let task = Task { for await _ in sync.observeMessages(sessionID: "ses-1", directory: "/repo") {} }
            let chromeTask = Task {
                for await flag in sync.observeCatchUpChrome(sessionID: "ses-1", directory: "/repo") {
                    chrome.append(flag)
                }
            }
            let held = await waitUntil { repo.isListBlocked && repo.listHoldsEntered == 1 }
            #expect(held)
            repo.resumeListMessages()
            let loaded = await waitUntil { repo.listMessagesCallCount >= 1 && !repo.isListBlocked }
            #expect(loaded)
            let afterInitial = repo.listMessagesCallCount
            #expect(afterInitial == 1)

            repo.messages = [
                Message(id: "msg-1", role: .user, text: "Hello", model: nil, mode: nil, sentAtEpochMs: 1),
                Message(
                    id: "msg-2",
                    role: .assistant,
                    text: "Done",
                    parts: [.text(TextPart(text: "Done", isStreaming: false))],
                    model: nil,
                    mode: nil,
                    sentAtEpochMs: 2
                ),
            ]
            let listening = await waitUntil { eventStream.hasCoordinatorSubscribers }
            #expect(listening)
            repo.holdNextListMessages()
            eventStream.openGap()
            let recovering = await waitUntil { repo.isListBlocked && repo.listHoldsEntered == 2 }
            #expect(recovering)
            repo.resumeListMessages()
            let healthy = await waitUntil {
                if case .healthy = sync.syncHealth(sessionID: "ses-1", directory: "/repo") {
                    return repo.listMessagesCallCount == afterInitial + 1
                }
                return false
            }
            task.cancel()
            chromeTask.cancel()
            #expect(healthy)
            #expect(repo.listMessagesCallCount == afterInitial + 1)
            #expect(chrome.last == false)
    }

    @Test func idleDuringInitialSubscribe_paysThenOneIdleRest() async {
            let repo = FakeLiveMessageRepository()
            repo.messages = hiddenReasoningTranscript()
            let eventStream = FakeForegroundEventStream()
            eventStream.setConnectionState(.connected)
            repo.holdNextListMessages()
            let sync = makeMessageSync(repo: repo, eventStream: eventStream, pollIntervalMs: 60_000)
            let collector = MessageCollector()
            var chrome: [Bool] = []
            let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
            let chromeTask = Task {
                for await flag in sync.observeCatchUpChrome(sessionID: "ses-1", directory: "/repo") {
                    chrome.append(flag)
                }
            }
            let subscribed = await waitUntil {
                repo.isListBlocked && eventStream.hasEventSubscriber && repo.listHoldsEntered == 1
            }
            #expect(subscribed)

            for _ in 1...5 {
                eventStream.emit(OpencodeEvent(type: "session.idle", sessionID: "ses-1"))
            }
            repo.holdNextListMessages()
            repo.resumeListMessages()
            let idleHeld = await waitUntil { repo.isListBlocked && repo.listHoldsEntered == 2 }
            #expect(idleHeld)

            repo.messages = completedAssistantTranscript()
            repo.resumeListMessages()
            let healthy = await waitUntil {
                if case .healthy = sync.syncHealth(sessionID: "ses-1", directory: "/repo") {
                    return !repo.isListBlocked
                }
                return false
            }
            task.cancel()
            chromeTask.cancel()
            #expect(healthy)
            #expect(sync.syncHealth(sessionID: "ses-1", directory: "/repo") == .healthy)
            #expect(chrome.last == false)
    }

    @Test func idleDuringInitialSubscribe_visibleThoughtStillRefetchesCompletedTail() async {
        let repo = FakeLiveMessageRepository()
        repo.messages = visibleThoughtTranscript()
        let eventStream = FakeForegroundEventStream()
        eventStream.setConnectionState(.connected)
        repo.holdNextListMessages()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream, pollIntervalMs: 60_000)
        let collector = MessageCollector()
        let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        let subscribed = await waitUntil {
            repo.isListBlocked && eventStream.hasEventSubscriber && repo.listHoldsEntered == 1
        }
        #expect(subscribed)

        eventStream.emit(OpencodeEvent(type: "session.idle", sessionID: "ses-1"))
        repo.holdNextListMessages()
        repo.resumeListMessages()
        let idleHeld = await waitUntil { repo.isListBlocked && repo.listHoldsEntered == 2 }
        #expect(idleHeld)

        repo.messages = completedTurnWithExtraAssistant()
        repo.resumeListMessages()
        let painted = await waitUntil {
            collector.latest()?.contains(where: { $0.id == "msg-3" }) == true
        }
        task.cancel()
        #expect(painted)
        #expect(repo.listMessagesCallCount >= 2)
    }

    @Test func repeatedIncompleteIdle_reconcilesOnce() async {
        let repo = FakeLiveMessageRepository()
        repo.messages = hiddenReasoningTranscript()
        let eventStream = FakeForegroundEventStream()
        eventStream.setConnectionState(.connected)
        repo.holdNextListMessages()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream, pollIntervalMs: 60_000)
        let collector = MessageCollector()
        let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        let held = await waitUntil { repo.isListBlocked && repo.listHoldsEntered == 1 }
        #expect(held)
        repo.resumeListMessages()
        let loaded = await waitUntil {
            collector.latest()?.contains(where: { $0.id == "msg-2" }) == true
                && sync.syncHealth(sessionID: "ses-1", directory: "/repo") == .healthy
        }
        #expect(loaded)
        let afterInitial = repo.listMessagesCallCount
        #expect(afterInitial == 1)

        repo.messages = [
            Message(id: "msg-1", role: .user, text: "Hello", model: nil, mode: nil, sentAtEpochMs: 1),
            Message(
                id: "msg-2",
                role: .assistant,
                text: "Done",
                parts: [.text(TextPart(text: "Done", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 2
            ),
        ]
        repo.holdNextListMessages()
        for _ in 1...5 {
            eventStream.emit(OpencodeEvent(type: "session.idle", sessionID: "ses-1"))
        }
        let idleHeld = await waitUntil { repo.isListBlocked && repo.listHoldsEntered == 2 }
        #expect(idleHeld)
        repo.resumeListMessages()
        let healthy = await waitUntil {
            if case .healthy = sync.syncHealth(sessionID: "ses-1", directory: "/repo") {
                return !repo.isListBlocked
            }
            return false
        }
        task.cancel()
        #expect(healthy)
    }

    @Test func unscopedCatchUpChrome_clearsRecoveredSessionAndStaysBounded() async {
        let repo = FakeLiveMessageRepository()
        repo.messages = hiddenReasoningTranscript()
        let eventStream = FakeForegroundEventStream()
        eventStream.setConnectionState(.connected)
        repo.holdNextListMessages()
        let coordinator = ObservedSyncCoordinator(eventStream: eventStream, worldSignals: SilentWorldSignals.shared)
        let sync = makeMessageSync(repo: repo, eventStream: eventStream, pollIntervalMs: 60_000, syncCoordinator: coordinator)
        var globalChrome: [Bool] = []
        let chromeTask = Task {
            for await flag in sync.observeCatchUpChrome() {
                globalChrome.append(flag)
            }
        }
        let task = Task { for await _ in sync.observeMessages(sessionID: "ses-1", directory: "/repo") {} }
        let held = await waitUntil { repo.isListBlocked && repo.listHoldsEntered == 1 }
        #expect(held)
        repo.resumeListMessages()
        let loaded = await waitUntil { repo.listMessagesCallCount >= 1 && !repo.isListBlocked }
        #expect(loaded)
        // The chrome starts out false; only once the load's Fresh is handled is a false the
        // cleared chrome rather than the one from before the load.
        #expect(await waitUntilHandledFresh(coordinator))
        let chromeCleared = await waitUntil { globalChrome.last == false }
        #expect(chromeCleared)

        let listening = await waitUntil { eventStream.hasCoordinatorSubscribers }
        #expect(listening)
        repo.holdNextListMessages()
        eventStream.openGap()
        let recovering = await waitUntil { repo.isListBlocked && repo.listHoldsEntered == 2 }
        #expect(recovering)
        #expect(globalChrome.contains(true))
        repo.resumeListMessages()
        let cleared = await waitUntil { globalChrome.last == false && !repo.isListBlocked }
        #expect(cleared)

        for _ in 1...3 {
            eventStream.republishSameGeneration()
        }
        let stillClear = await waitUntil {
            globalChrome.last == false && repo.listMessagesCallCount == 2
        }
        #expect(stillClear)
        #expect(repo.listMessagesCallCount == 2)

        task.cancel()
        let bounded = await waitUntil { globalChrome.last == false }
        chromeTask.cancel()
        #expect(bounded)
    }

    @Test func messageUpdated_suppressesEmptyNewSlot() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)

        let collector = MessageCollector()
        let task = await open(sync, into: collector)

        let event = eventWithInfo(id: "msg-2", role: "assistant", sessionID: "ses-1")
        eventStream.emit(event)
        await emitSentinel(eventStream, collector)
        task.cancel()

        let last = collector.latest()
        #expect(last?.map(\.id) == ["msg-1", "msg-sentinel"])
        #expect(collector.emissions.allSatisfy { $0.contains(where: { $0.id == "msg-2" }) == false })
    }

    @Test func v2PromptedPublishesUserText() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)

        let collector = MessageCollector()
        let task = await open(sync, into: collector)

        let events = EventDomainAdapter().parseEvents(
            dataLine: #"{"type":"session.next.prompted","data":{"sessionID":"ses-1","messageID":"msg-2","prompt":{"text":"Hello from CLI"},"delivery":"steer"}}"#
        )
        for event in events {
            eventStream.emit(event)
        }
        let published = await waitUntil {
            collector.latest()?.contains(where: { $0.id == "msg-2" && $0.text.contains("Hello from CLI") }) == true
        }
        task.cancel()
        #expect(published)
    }

    @Test func v2InboxEnqueuedPublishesUserText() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)

        let collector = MessageCollector()
        let task = await open(sync, into: collector)

        let events = EventDomainAdapter().parseEvents(
            dataLine: #"{"type":"session.inbox.enqueued","data":{"inboxID":"msg-2","sessionID":"ses-1","item":{"type":"user","payload":{"text":"Hello from inbox","files":[]},"delivery":"steer"}}}"#
        )
        for event in events {
            eventStream.emit(event)
        }
        let published = await waitUntil {
            collector.latest()?.contains(where: { $0.id == "msg-2" && $0.text.contains("Hello from inbox") }) == true
        }
        task.cancel()
        #expect(published)
    }

    @Test func disconnectWithoutReconnectDoesNotFetch() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)
        let collector = MessageCollector()
        let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        let loaded = await waitUntil { collector.latest()?.first?.text == "Hello" }
        #expect(loaded)
        let afterInitial = repo.listMessagesCallCount

        eventStream.setConnectionState(.disconnected)
        try? await Task.sleep(for: .milliseconds(90))

        repo.messages = [
            Message(
                id: "msg-1",
                role: .user,
                text: "From poll after reconnect",
                parts: [.text(TextPart(text: "From poll after reconnect", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: nil
            ),
        ]
        try? await Task.sleep(for: .milliseconds(80))
        task.cancel()
        #expect(collector.latest()?.first?.text == "Hello")
        #expect(repo.listMessagesCallCount == afterInitial)
    }

    @Test func v2PromptedGlobalBusPublishesUserText() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)

        let collector = MessageCollector()
        let task = await open(sync, into: collector)

        let events = EventDomainAdapter().parseEvents(
            dataLine: #"{"directory":"/repo","payload":{"type":"session.next.prompted","properties":{"sessionID":"ses-1","messageID":"msg-2","prompt":{"text":"Hello from CLI"},"delivery":"steer"}}}"#
        )
        for event in events {
            eventStream.emit(event)
        }
        let published = await waitUntil {
            collector.latest()?.contains(where: { $0.id == "msg-2" && $0.text.contains("Hello from CLI") }) == true
        }
        task.cancel()
        #expect(published)
    }

    @Test func messagePartUpdated_textPartAppendsToSlot() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)

        let collector = MessageCollector()
        let task = await open(sync, into: collector)

        // Create a user message slot first.
        eventStream.emit(eventWithInfo(id: "msg-2", role: "user", sessionID: "ses-1"))

        // Add a text part to it.
        let partEvent = eventWithTextPart(partID: "prt-1", messageID: "msg-2", text: "Hello from part", sessionID: "ses-1")
        eventStream.emit(partEvent)
        let updated = await waitUntil {
            collector.latest()?.first(where: { $0.id == "msg-2" })?.text.contains("Hello from part") == true
        }
        task.cancel()

        let msg2 = collector.latest()?.first(where: { $0.id == "msg-2" })
        #expect(updated)
        #expect(msg2?.text.contains("Hello from part") == true)
        #expect(msg2?.parts.count == 1)
    }

    @Test func messagePartUpdated_textDelta_marksStreaming() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)

        let collector = MessageCollector()
        let task = await open(sync, into: collector)

        // Each step waits until the store holds it (a frame may hide a pending tool).
        func toolStatus() -> ToolStatus? {
            let stored = sync.peekStoreMessages(sessionID: "ses-1", directory: "/repo")
            guard case .tool(let tool)? = stored.first(where: { $0.id == "msg-2" })?.parts.first else {
                return nil
            }
            return tool.status
        }
        eventStream.emit(eventWithInfo(id: "msg-2", role: "assistant", sessionID: "ses-1"))

        // Tool pending.
        eventStream.emit(eventWithToolPart(partID: "prt-t1", messageID: "msg-2", tool: "webfetch", status: "pending", sessionID: "ses-1"))
        #expect(await waitUntil { toolStatus() == .pending })

        // Tool running.
        eventStream.emit(eventWithToolPart(partID: "prt-t1", messageID: "msg-2", tool: "webfetch", status: "running", title: "Searching", sessionID: "ses-1"))
        #expect(await waitUntil { toolStatus() == .running })

        // Tool completed.
        eventStream.emit(eventWithToolPart(partID: "prt-t1", messageID: "msg-2", tool: "webfetch", status: "completed", sessionID: "ses-1"))
        #expect(await waitUntil { toolStatus() == .completed })

        // Add a text part to it.
        let partEvent = eventWithTextPart(partID: "prt-1", messageID: "msg-2", text: "Hello from part", sessionID: "ses-1")
        eventStream.emit(partEvent)
        #expect(await waitUntil { collector.latest()?.first(where: { $0.id == "msg-2" })?.text == "Hello from part" })
        task.cancel()

        let last = collector.latest()
        let msg2 = last?.first(where: { $0.id == "msg-2" })
        let toolParts = msg2?.parts.compactMap { part -> ToolPart? in if case .tool(let t) = part { t } else { nil } }
        #expect(toolParts?.count == 1)
        #expect(toolParts?.first?.toolName == "webfetch")
        #expect(toolParts?.first?.status == .completed)
        // Tool labels stay on structured parts; flattened text is TextPart-only (OPE-49).
        #expect(msg2?.text.contains("webfetch") != true)
        #expect(msg2?.text == "Hello from part")
    }

    @Test func messagePartDelta_appendsStreamingText() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)

        let collector = MessageCollector()
        let task = await open(sync, into: collector)

        eventStream.emit(eventWithInfo(id: "msg-2", role: "assistant", sessionID: "ses-1"))
        eventStream.emit(eventWithTextPart(partID: "prt-1", messageID: "msg-2", text: "", sessionID: "ses-1"))
        eventStream.emit(eventWithPartDelta(partID: "prt-1", messageID: "msg-2", delta: "Hel", sessionID: "ses-1"))
        eventStream.emit(eventWithPartDelta(partID: "prt-1", messageID: "msg-2", delta: "lo", sessionID: "ses-1"))
        let updated = await waitUntil {
            collector.latest()?.first(where: { $0.id == "msg-2" })?.text == "Hello"
        }
        task.cancel()

        let msg2 = collector.latest()?.first(where: { $0.id == "msg-2" })
        #expect(updated)
        #expect(msg2?.text == "Hello")
        guard case .text(let textPart) = msg2?.parts.first else {
            Issue.record("Expected text part")
            return
        }
        #expect(textPart.isStreaming == true)
    }

    @Test func displayPipelinePublishesStreamingAndFinalStatesFromRealDeltaEvents() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)
        let pipeline = DisplayMessagePipeline(
            messageSync: sync,
            contentPreparer: MessageContentPreparer()
        )
        let collector = DisplayMessageCollector()
        let task = Task {
            await collector.collect(pipeline.observeDisplayMessages(sessionID: "ses-1", directory: "/repo"))
        }
        let loaded = await waitUntil { collector.latest() != nil }
        #expect(loaded)

        eventStream.emit(eventWithInfo(id: "msg-2", role: "assistant", sessionID: "ses-1"))
        eventStream.emit(eventWithTextPart(partID: "prt-1", messageID: "msg-2", text: "", sessionID: "ses-1"))
        eventStream.emit(eventWithPartDelta(partID: "prt-1", messageID: "msg-2", delta: "Hello", sessionID: "ses-1"))
        let streaming = await waitUntil {
            collector.latest()?.first(where: { $0.id == "msg-2" })?.isStreaming == true
        }
        #expect(streaming)

        eventStream.emit(eventWithTextPart(partID: "prt-1", messageID: "msg-2", text: "Hello", sessionID: "ses-1"))
        let finalized = await waitUntil {
            collector.latest()?.first(where: { $0.id == "msg-2" })?.isStreaming == false
                && collector.latest()?.first(where: { $0.id == "msg-2" })?.text == "Hello"
        }
        task.cancel()
        #expect(finalized)
    }

    @Test func messagePartDelta_keepsReasoningSeparateFromText() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)

        let collector = MessageCollector()
        let task = await open(sync, into: collector)

        eventStream.emit(eventWithInfo(id: "msg-2", role: "assistant", sessionID: "ses-1"))
        eventStream.emit(eventWithReasoningPart(partID: "prt-reason", messageID: "msg-2", text: "", sessionID: "ses-1"))
        eventStream.emit(eventWithPartDelta(partID: "prt-reason", messageID: "msg-2", delta: "hmm", field: "reasoning", sessionID: "ses-1"))
        eventStream.emit(eventWithTextPart(partID: "prt-1", messageID: "msg-2", text: "Hi", sessionID: "ses-1"))
        // The text part is the last event: once it shows, the reasoning before it was applied.
        #expect(await waitUntil { collector.latest()?.first(where: { $0.id == "msg-2" })?.text == "Hi" })
        task.cancel()

        let msg2 = collector.latest()?.first(where: { $0.id == "msg-2" })
        #expect(msg2?.text == "Hi")
        #expect(msg2?.parts.count == 2)
        guard case .reasoning(let reasoning) = msg2?.parts.first else {
            Issue.record("Expected reasoning part")
            return
        }
        #expect(reasoning.text == "hmm")
        guard case .text(let textPart) = msg2?.parts.last else {
            Issue.record("Expected text part")
            return
        }
        #expect(textPart.isStreaming == false)
    }

    @Test func messagePartDelta_ignoresMissingField() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)

        let collector = MessageCollector()
        let task = await open(sync, into: collector)

        eventStream.emit(eventWithInfo(id: "msg-2", role: "assistant", sessionID: "ses-1"))
        eventStream.emit(eventWithTextPart(partID: "prt-1", messageID: "msg-2", text: "Hi", sessionID: "ses-1"))
        eventStream.emit(
            eventWithPartDelta(
                partID: "prt-1",
                messageID: "msg-2",
                delta: "!",
                field: nil,
                sessionID: "ses-1"
            )
        )
        await emitSentinel(eventStream, collector)
        task.cancel()

        let msg2 = collector.latest()?.first(where: { $0.id == "msg-2" })
        #expect(msg2?.text == "Hi")
        guard case .text(let textPart) = msg2?.parts.first else {
            Issue.record("Expected text part")
            return
        }
        #expect(textPart.isStreaming == false)
    }

    @Test func messagePartDelta_keepsReasoningPartSeparateFromText() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)

        let collector = MessageCollector()
        let task = await open(sync, into: collector)

        eventStream.emit(eventWithInfo(id: "msg-2", role: "assistant", sessionID: "ses-1"))
        eventStream.emit(eventWithReasoningPart(partID: "prt-reason", messageID: "msg-2", text: "", sessionID: "ses-1"))
        eventStream.emit(
            eventWithPartDelta(
                partID: "prt-reason",
                messageID: "msg-2",
                delta: "The user said hello.",
                field: "reasoning",
                sessionID: "ses-1"
            )
        )
        eventStream.emit(eventWithTextPart(partID: "prt-1", messageID: "msg-2", text: "", sessionID: "ses-1"))
        eventStream.emit(eventWithPartDelta(partID: "prt-1", messageID: "msg-2", delta: "Hello!", sessionID: "ses-1"))
        let updated = await waitUntil {
            collector.latest()?.first(where: { $0.id == "msg-2" })?.text == "Hello!"
        }
        task.cancel()

        #expect(updated)
        let msg2 = collector.latest()?.first(where: { $0.id == "msg-2" })
        #expect(msg2?.text == "Hello!")
        #expect(msg2?.parts.count == 2)
        guard case .reasoning(let reasoning) = msg2?.parts.first else {
            Issue.record("Expected reasoning part")
            return
        }
        #expect(reasoning.text == "The user said hello.")
    }

    @Test func sessionIdle_reloadClearsStreaming() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)

        let collector = MessageCollector()
        let task = await open(sync, into: collector)
        eventStream.emit(eventWithInfo(id: "msg-2", role: "assistant", sessionID: "ses-1"))
        eventStream.emit(eventWithTextPart(partID: "prt-1", messageID: "msg-2", text: "", sessionID: "ses-1"))
        eventStream.emit(eventWithPartDelta(partID: "prt-1", messageID: "msg-2", delta: "Hello", sessionID: "ses-1"))
        let streaming = await waitUntil {
            guard case .text(let part) = collector.latest()?.first(where: { $0.id == "msg-2" })?.parts.first else {
                return false
            }
            return part.isStreaming
        }
        #expect(streaming)

        repo.messages = [
            Message(
                id: "msg-2",
                role: .assistant,
                text: "Hello",
                parts: [.text(TextPart(text: "Hello", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: nil
            ),
        ]
        eventStream.emit(OpencodeEvent(type: "session.idle", sessionID: "ses-1"))
        let finalized = await waitUntil {
            guard case .text(let part) = collector.latest()?.first(where: { $0.id == "msg-2" })?.parts.first else {
                return false
            }
            return part.text == "Hello" && !part.isStreaming
        }
        task.cancel()

        #expect(finalized)
        #expect(repo.listMessagesCallCount == 1)
    }

    @Test func sessionIdleReloadsWhenLastAssistantHasNoVisibleContent() async {
        let repo = FakeLiveMessageRepository()
        repo.messages = [
            Message(id: "msg-1", role: .user, text: "Hello", model: nil, mode: nil, sentAtEpochMs: 1),
            Message(
                id: "msg-2",
                role: .assistant,
                text: "",
                parts: [.reasoning(ReasoningPart(text: "", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 2
            ),
        ]
        let eventStream = FakeForegroundEventStream()
        eventStream.setConnectionState(.connected)
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)
        let collector = MessageCollector()
        let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        let loaded = await waitUntil { collector.latest()?.contains(where: { $0.id == "msg-2" }) == true }
        #expect(loaded)
        let afterInitial = repo.listMessagesCallCount
        repo.messages = [
            Message(id: "msg-1", role: .user, text: "Hello", model: nil, mode: nil, sentAtEpochMs: 1),
            Message(
                id: "msg-2",
                role: .assistant,
                text: "Done",
                parts: [.text(TextPart(text: "Done", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 2
            ),
        ]
        eventStream.emit(OpencodeEvent(type: "session.idle", sessionID: "ses-1"))
        let reloaded = await waitUntil {
            collector.latest()?.first(where: { $0.id == "msg-2" })?.text == "Done"
        }
        task.cancel()
        #expect(reloaded)
        #expect(repo.listMessagesCallCount > afterInitial)
    }

    @Test func reconnectUnchangedIdentityDoesNotRepaint() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)
        let collector = MessageCollector()
        let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        let loaded = await waitUntil { collector.latest()?.first?.text == "Hello" }
        #expect(loaded)
        #expect(collector.emissions.count == 1)
        let listening = await waitUntil { eventStream.hasCoordinatorSubscribers }
        #expect(listening)

        eventStream.setConnectionState(.connected)
        eventStream.openGap()
        eventStream.emit(OpencodeEvent(type: "stream.reconnected", sessionID: "ses-1", rawProperties: nil))
        let reloaded = await waitUntil { repo.listMessagesCallCount >= 2 }
        try? await Task.sleep(for: .milliseconds(50))
        task.cancel()

        #expect(reloaded)
        #expect(collector.emissions.count == 1)
        #expect(collector.latest()?.first?.text == "Hello")
    }

    @Test func doesNotPollWhileEventStreamConnected() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        eventStream.setConnectionState(.connected)
        let sync = makeMessageSync(repo: repo, eventStream: eventStream, pollIntervalMs: 25)
        let collector = MessageCollector()
        let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        let loaded = await waitUntil { collector.latest()?.first?.text == "Hello" }
        #expect(loaded)

        repo.messages = [
            Message(
                id: "msg-2",
                role: .assistant,
                text: "Polled",
                parts: [.text(TextPart(text: "Polled", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: nil
            ),
        ]
        try? await Task.sleep(for: .milliseconds(90))
        task.cancel()

        #expect(collector.emissions.count == 1)
        #expect(collector.latest()?.first?.text == "Hello")
        #expect(repo.listMessagesCallCount == 1)
    }

    @Test func silentStreamingStall_keepsLocalWhenRestIsBehind() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream, pollIntervalMs: 25)
        let collector = MessageCollector()
        let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        let loaded = await waitUntil { collector.latest() != nil }
        #expect(loaded)

        eventStream.emit(eventWithInfo(id: "msg-2", role: "assistant", sessionID: "ses-1"))
        eventStream.emit(eventWithTextPart(partID: "prt-1", messageID: "msg-2", text: "", sessionID: "ses-1"))
        eventStream.emit(eventWithPartDelta(partID: "prt-1", messageID: "msg-2", delta: "Longer local stream", sessionID: "ses-1"))
        let streaming = await waitUntil {
            collector.latest()?.first(where: { $0.id == "msg-2" })?.text == "Longer local stream"
        }
        #expect(streaming)

        repo.messages = [
            Message(
                id: "msg-2",
                role: .assistant,
                text: "Short",
                parts: [.text(TextPart(text: "Short", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: nil
            ),
        ]
        try? await Task.sleep(for: .milliseconds(80))
        task.cancel()
        #expect(collector.latest()?.first(where: { $0.id == "msg-2" })?.text == "Longer local stream")
    }

    @Test func partUpdatedSnapshot_thenDuplicateDeltas_shouldNotDoubleText() {
        // Repro shape from Session Chat flash (sim 2026-08-03): streamed
        // chars hit 28 while final REST text was 14 ("Test received." × 2).
        // Server emits part.updated with the full snapshot so far, then delayed
        // deltas that were already covered by that snapshot can still arrive.
        let store = InMemoryMessageStore()
        _ = store.apply(
            sessionID: "ses-1",
            patch: .infoUpdated([
                "id": .string("msg-2"),
                "role": .string("assistant"),
                "sessionID": .string("ses-1"),
            ])
        )
        _ = store.apply(
            sessionID: "ses-1",
            patch: .partUpdated(part: [
                "id": .string("prt-1"),
                "messageID": .string("msg-2"),
                "sessionID": .string("ses-1"),
                "type": .string("text"),
                "text": .string(""),
            ], delta: nil)
        )
        _ = store.apply(
            sessionID: "ses-1",
            patch: .partDelta(messageID: "msg-2", partID: "prt-1", delta: "Test")
        )
        _ = store.apply(
            sessionID: "ses-1",
            patch: .partDelta(messageID: "msg-2", partID: "prt-1", delta: " received.")
        )
        #expect(store.messages(sessionID: "ses-1").first(where: { $0.id == "msg-2" })?.text == "Test received.")

        // Authoritative snapshot of the same content (clears chunks).
        _ = store.apply(
            sessionID: "ses-1",
            patch: .partUpdated(part: [
                "id": .string("prt-1"),
                "messageID": .string("msg-2"),
                "sessionID": .string("ses-1"),
                "type": .string("text"),
                "text": .string("Test received."),
            ], delta: nil)
        )
        #expect(store.messages(sessionID: "ses-1").first(where: { $0.id == "msg-2" })?.text == "Test received.")

        // Late duplicate deltas already covered by the snapshot.
        _ = store.apply(
            sessionID: "ses-1",
            patch: .partDelta(messageID: "msg-2", partID: "prt-1", delta: "Test")
        )
        _ = store.apply(
            sessionID: "ses-1",
            patch: .partDelta(messageID: "msg-2", partID: "prt-1", delta: " received.")
        )

        let text = store.messages(sessionID: "ses-1").first(where: { $0.id == "msg-2" })?.text
        #expect(text == "Test received.")
    }

    @Test func replaceAll_clearsStreamingAndMakesRestAuthoritative() async {
        let store = InMemoryMessageStore()
        _ = store.apply(
            sessionID: "ses-1",
            patch: .infoUpdated([
                "id": .string("msg-2"),
                "role": .string("assistant"),
                "sessionID": .string("ses-1"),
            ])
        )
        _ = store.apply(
            sessionID: "ses-1",
            patch: .partUpdated(part: [
                "id": .string("prt-1"),
                "messageID": .string("msg-2"),
                "sessionID": .string("ses-1"),
                "type": .string("text"),
                "text": .string(""),
            ], delta: nil)
        )
        _ = store.apply(
            sessionID: "ses-1",
            patch: .partDelta(messageID: "msg-2", partID: "prt-1", delta: "Hel")
        )
        store.replaceAll(
            sessionID: "ses-1",
            messages: [
                Message(
                    id: "msg-2",
                    role: .assistant,
                    text: "Final",
                    parts: [.text(TextPart(text: "Final", isStreaming: false))],
                    model: nil,
                    mode: nil,
                    sentAtEpochMs: nil
                ),
            ]
        )
        _ = store.apply(
            sessionID: "ses-1",
            patch: .partDelta(messageID: "msg-2", partID: "prt-1", delta: "lo")
        )

        let msg2 = store.messages(sessionID: "ses-1").first(where: { $0.id == "msg-2" })
        #expect(msg2?.text == "Final")
        guard case .text(let textPart) = msg2?.parts.first else {
            Issue.record("Expected authoritative REST text part after replaceAll")
            return
        }
        #expect(textPart.isStreaming == false)
    }

    @Test func messagePartDelta_finalPartUpdatedClearsStreaming() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)

        let collector = MessageCollector()
        let task = await open(sync, into: collector)

        eventStream.emit(eventWithInfo(id: "msg-2", role: "assistant", sessionID: "ses-1"))
        eventStream.emit(eventWithTextPart(partID: "prt-1", messageID: "msg-2", text: "", sessionID: "ses-1"))
        eventStream.emit(eventWithPartDelta(partID: "prt-1", messageID: "msg-2", delta: "Hello", sessionID: "ses-1"))
        #expect(await waitUntil {
            guard case .text(let part) = collector.latest()?.first(where: { $0.id == "msg-2" })?.parts.first else {
                return false
            }
            return part.text == "Hello" && part.isStreaming
        })
        eventStream.emit(eventWithTextPart(partID: "prt-1", messageID: "msg-2", text: "Hello", sessionID: "ses-1"))
        let cleared = await waitUntil {
            guard case .text(let part) = collector.latest()?.first(where: { $0.id == "msg-2" })?.parts.first else {
                return false
            }
            return part.text == "Hello" && part.isStreaming == false
        }
        task.cancel()

        #expect(cleared)
    }

    @Test func messagePartUpdated_preservesPartOrderAcrossReplacement() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)

        let collector = MessageCollector()
        let task = await open(sync, into: collector)

        eventStream.emit(eventWithInfo(id: "msg-2", role: "assistant", sessionID: "ses-1"))

        eventStream.emit(eventWithTextPart(partID: "prt-1", messageID: "msg-2", text: "First", sessionID: "ses-1"))
        eventStream.emit(eventWithToolPart(partID: "prt-t1", messageID: "msg-2", tool: "bash", status: "pending", sessionID: "ses-1"))
        eventStream.emit(eventWithTextPart(partID: "prt-2", messageID: "msg-2", text: "Second", sessionID: "ses-1"))
        eventStream.emit(eventWithToolPart(partID: "prt-t1", messageID: "msg-2", tool: "bash", status: "completed", sessionID: "ses-1"))
        // Tool labels stay on structured parts; flattened text is TextPart-only (OPE-49).
        let expectedText = "First\nSecond"
        let updated = await waitUntil {
            collector.latest()?.first(where: { $0.id == "msg-2" })?.text == expectedText
        }
        task.cancel()

        let msg2 = collector.latest()?.first(where: { $0.id == "msg-2" })
        #expect(updated)
        #expect(msg2?.text == expectedText)
        #expect(msg2?.parts.count == 3)
        guard case .text(let first) = msg2?.parts[0] else {
            Issue.record("Expected first text part")
            return
        }
        guard case .tool(let tool) = msg2?.parts[1] else {
            Issue.record("Expected middle tool part")
            return
        }
        guard case .text(let second) = msg2?.parts[2] else {
            Issue.record("Expected last text part")
            return
        }
        #expect(first.text == "First")
        #expect(tool.toolName == "bash")
        #expect(tool.status == .completed)
        #expect(second.text == "Second")
    }

    @Test func messagePartUpdated_placeholderToolNameDoesNotOverwriteQuestion() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)

        let collector = MessageCollector()
        let task = await open(sync, into: collector)

        eventStream.emit(eventWithInfo(id: "msg-2", role: "assistant", sessionID: "ses-1"))
        eventStream.emit(eventWithToolPart(partID: "prt-q", messageID: "msg-2", tool: "question", status: "pending", sessionID: "ses-1"))
        eventStream.emit(eventWithToolPart(partID: "prt-q", messageID: "msg-2", tool: "tool", status: "completed", sessionID: "ses-1"))
        let updated = await waitUntil {
            guard case .tool(let tool) = collector.latest()?.first(where: { $0.id == "msg-2" })?.parts.first else {
                return false
            }
            return tool.toolName == "question" && tool.status == .completed
        }
        task.cancel()
        #expect(updated)
    }

    @Test func messagePartUpdated_namelessToolInfersWebsearchFromMergedQuery() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)

        let collector = MessageCollector()
        let task = await open(sync, into: collector)

        eventStream.emit(eventWithInfo(id: "msg-2", role: "assistant", sessionID: "ses-1"))
        eventStream.emit(eventWithToolPart(partID: "prt-s", messageID: "msg-2", tool: "", status: "pending", sessionID: "ses-1"))
        eventStream.emit(
            eventWithToolPart(
                partID: "prt-s",
                messageID: "msg-2",
                tool: "",
                status: "completed",
                sessionID: "ses-1",
                inputJSON: "{\"query\":\"opencode mobile\"}"
            )
        )
        let updated = await waitUntil {
            guard case .tool(let tool) = collector.latest()?.first(where: { $0.id == "msg-2" })?.parts.first else {
                return false
            }
            return tool.toolName == "websearch" && tool.status == .completed
        }
        task.cancel()
        #expect(updated)
    }

    @Test func messagePartUpdated_forRestSeededMessageReloadsTimeline() async {
        let repo = FakeLiveMessageRepository()
        repo.messages = [
            Message(
                id: "msg-1",
                role: .assistant,
                text: "Old\nSibling",
                parts: [
                    .text(TextPart(text: "Old", isStreaming: false)),
                    .text(TextPart(text: "Sibling", isStreaming: false)),
                ],
                model: nil,
                mode: nil,
                sentAtEpochMs: nil
            ),
        ]
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)

        let collector = MessageCollector()
        let task = await open(sync, into: collector)
        let callsAfterInitial = repo.listMessagesCallCount

        repo.messages = [
            Message(
                id: "msg-1",
                role: .assistant,
                text: "New\nSibling",
                parts: [
                    .text(TextPart(text: "New", isStreaming: false)),
                    .text(TextPart(text: "Sibling", isStreaming: false)),
                ],
                model: nil,
                mode: nil,
                sentAtEpochMs: nil
            ),
        ]
        eventStream.emit(eventWithInfo(id: "msg-1", role: "assistant", sessionID: "ses-1"))
        eventStream.emit(eventWithTextPart(partID: "prt-1", messageID: "msg-1", text: "New", sessionID: "ses-1"))
        let updated = await waitUntil {
            collector.latest()?.first?.text == "New\nSibling"
        }
        task.cancel()

        #expect(updated)
        #expect(collector.latest()?.first?.text == "New\nSibling")
        #expect(collector.latest()?.first?.parts.count == 2)
        #expect(repo.listMessagesCallCount == callsAfterInitial + 1)
    }

    @Test func restSeededPartIdentity_preservesSiblingsAndStreamsFollowingDelta() async {
        let repo = FakeLiveMessageRepository()
        repo.messages = [
            Message(
                id: "msg-1",
                role: .assistant,
                text: "Old\nSibling",
                parts: [
                    .text(TextPart(id: "prt-1", text: "Old", isStreaming: false)),
                    .text(TextPart(id: "prt-2", text: "Sibling", isStreaming: false)),
                ],
                model: nil,
                mode: nil,
                sentAtEpochMs: nil
            ),
        ]
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)
        let collector = MessageCollector()
        let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        let loaded = await waitUntil { collector.latest()?.first?.text == "Old\nSibling" }
        #expect(loaded)
        let callsAfterInitial = repo.listMessagesCallCount

        eventStream.emit(eventWithInfo(id: "msg-1", role: "assistant", sessionID: "ses-1"))
        eventStream.emit(eventWithTextPart(partID: "prt-1", messageID: "msg-1", text: "New", sessionID: "ses-1"))
        eventStream.emit(eventWithPartDelta(partID: "prt-1", messageID: "msg-1", delta: " live", sessionID: "ses-1"))

        let streamed = await waitUntil { collector.latest()?.first?.text == "New live\nSibling" }
        task.cancel()
        #expect(streamed)
        #expect(collector.latest()?.first?.parts.count == 2)
        #expect(repo.listMessagesCallCount == callsAfterInitial)
    }

    @Test func messagePartUpdated_fileChangeEmitsWhenFlattenedTextIsUnchanged() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)
        let collector = MessageCollector()
        let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        let loaded = await waitUntil { collector.latest()?.first?.text == "Hello" }
        #expect(loaded)

        let file = FilePart(
            id: "prt-file",
            filename: "notes.txt",
            mime: "text/plain",
            kind: .text,
            dataURL: "data:text/plain;base64,SGVsbG8="
        )
        repo.messages = [
            Message(
                id: "msg-1",
                role: .user,
                text: "Hello",
                parts: [.text(TextPart(text: "Hello", isStreaming: false)), .file(file)],
                model: nil,
                mode: nil,
                sentAtEpochMs: nil
            ),
        ]
        eventStream.emit(eventWithFilePart(file, messageID: "msg-1", sessionID: "ses-1"))

        let updated = await waitUntil {
            collector.latest()?.first?.parts.contains(.file(file)) == true
        }
        task.cancel()
        #expect(updated)
    }

    @Test func messageRemoved_deletesSlotAndEmits() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)

        let collector = MessageCollector()
        let task = await open(sync, into: collector)

        // Remove msg-1.
        let json = #"{"payload":{"type":"message.removed","properties":{"sessionID":"ses-1","messageID":"msg-1"}}}"#
        let adapter = EventDomainAdapter()
        let event = adapter.parseEvent(dataLine: json)!
        eventStream.emit(event)
        let removed = await waitUntil {
            collector.latest()?.isEmpty == true
        }
        task.cancel()

        #expect(removed)
        #expect(collector.latest()?.isEmpty == true)
    }

    @Test func messagePartRemoved_updatesText() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)

        let collector = MessageCollector()
        let task = await open(sync, into: collector)

        // Add msg-2 via SSE (incremental cache).
        eventStream.emit(eventWithInfo(id: "msg-2", role: "assistant", sessionID: "ses-1"))

        // Add a text part to msg-2.
        eventStream.emit(eventWithTextPart(partID: "prt-2", messageID: "msg-2", text: "Part content", sessionID: "ses-1"))
        #expect(await waitUntil { collector.latest()?.first(where: { $0.id == "msg-2" })?.text == "Part content" })

        // Now remove that part.
        let json = #"{"payload":{"type":"message.part.removed","properties":{"sessionID":"ses-1","messageID":"msg-2","partID":"prt-2"}}}"#
        let adapter = EventDomainAdapter()
        let event = adapter.parseEvent(dataLine: json)!
        eventStream.emit(event)
        #expect(await waitUntil { collector.latest()?.contains(where: { $0.id == "msg-2" }) == false })
        task.cancel()

        let last = collector.latest()
        let msg2 = last?.first(where: { $0.id == "msg-2" })
        // Brand-new SSE slots without renderable content stay hidden.
        #expect(msg2 == nil)
    }

    @Test func eventsForOtherSessionsAreIgnored() async {
        let repo = FakeLiveMessageRepository()
        let eventStream = FakeForegroundEventStream()
        let sync = makeMessageSync(repo: repo, eventStream: eventStream)

        let collector = MessageCollector()
        let task = await open(sync, into: collector)

        let countBefore = collector.latest()?.count ?? 0

        // Emit an event for ses-2.
        let event = eventWithInfo(id: "msg-99", role: "user", sessionID: "ses-2")
        eventStream.emit(event)
        await emitSentinel(eventStream, collector)

        // Only the sentinel was added.
        let countAfter = collector.latest()?.count
        #expect(countAfter == countBefore + 1)
        #expect(collector.emissions.allSatisfy { $0.contains(where: { $0.id == "msg-99" }) == false })
        task.cancel()
    }

    // MARK: - Helpers

    private func hiddenReasoningTranscript() -> [Message] {
        [
            Message(id: "msg-1", role: .user, text: "Hello", model: nil, mode: nil, sentAtEpochMs: 1),
            Message(
                id: "msg-2",
                role: .assistant,
                text: "",
                parts: [.reasoning(ReasoningPart(id: "prt-r", text: "", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 2
            ),
        ]
    }

    private func completedAssistantTranscript() -> [Message] {
        [
            Message(id: "msg-1", role: .user, text: "Hello", model: nil, mode: nil, sentAtEpochMs: 1),
            Message(
                id: "msg-2",
                role: .assistant,
                text: "Done",
                parts: [.text(TextPart(text: "Done", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 2
            ),
        ]
    }

    private func visibleThoughtTranscript() -> [Message] {
        [
            Message(id: "msg-1", role: .user, text: "Hello", model: nil, mode: nil, sentAtEpochMs: 1),
            Message(
                id: "msg-2",
                role: .assistant,
                text: "",
                parts: [.reasoning(ReasoningPart(id: "prt-r", text: "Considering the request.", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 2
            ),
        ]
    }

    private func completedTurnWithExtraAssistant() -> [Message] {
        visibleThoughtTranscript() + [
            Message(
                id: "msg-3",
                role: .assistant,
                text: "Done",
                parts: [.text(TextPart(text: "Done", isStreaming: false))],
                model: nil,
                mode: nil,
                sentAtEpochMs: 3
            ),
        ]
    }

    /// Waits for state the sync's own tasks reach. The timeout is only a backstop for a broken
    /// test: a passing run returns as soon as the state holds, however loaded the machine is.
    private func waitUntil(
        timeoutMs: Int = 30_000,
        predicate: @MainActor () -> Bool
    ) async -> Bool {
        let deadline = Date().addingTimeInterval(TimeInterval(timeoutMs) / 1_000)
        while Date() < deadline {
            if predicate() { return true }
            try? await Task.sleep(for: .milliseconds(5))
        }
        return predicate()
    }

    /// Starts observing `ses-1` and returns once the first frame is out. The message loop
    /// subscribes to events before its first load, so every event emitted after this reaches it.
    /// Emitting earlier is a race: with no loop subscribed yet, the fake stream hands its
    /// buffered events to the sync coordinator's subscription, which drops them.
    private func open(_ sync: MessageSync, into collector: MessageCollector) async -> Task<Void, Never> {
        let task = Task { await collector.collect(sync.observeMessages(sessionID: "ses-1", directory: "/repo")) }
        #expect(await waitUntil { collector.latest() != nil })
        return task
    }

    /// Waits until MessageSync has handled the coordinator's Fresh for `ses-1`: from then on its
    /// sync health and catch-up chrome reflect the finished load, not a Syncing still queued.
    private func waitUntilHandledFresh(_ coordinator: ObservedSyncCoordinator) async -> Bool {
        await waitUntil {
            coordinator.handledState(of: .transcript(directory: "/repo", sessionID: "ses-1")) == .fresh
        }
    }

    /// Emits a user message in `ses-1` that the frame shows, and waits for it. Events are
    /// applied in order, so once it is on screen every event emitted before it was handled:
    /// a test can then check what those events did not do without sleeping.
    private func emitSentinel(_ eventStream: FakeForegroundEventStream, _ collector: MessageCollector) async {
        eventStream.emit(eventWithInfo(id: "msg-sentinel", role: "user", sessionID: "ses-1"))
        eventStream.emit(eventWithTextPart(partID: "prt-sentinel", messageID: "msg-sentinel", text: "Sentinel", sessionID: "ses-1"))
        #expect(await waitUntil { collector.latest()?.contains(where: { $0.id == "msg-sentinel" }) == true })
    }

    private func eventWithRevertCommitted(messageID: String, sessionID: String) -> OpencodeEvent {
        let json = """
        {"payload":{"type":"session.revert.committed","properties":{"sessionID":"\(sessionID)","messageID":"\(messageID)"}}}
        """
        return EventDomainAdapter().parseEvent(dataLine: json)!
    }

    private func eventWithMessageRemoved(messageID: String, sessionID: String) -> OpencodeEvent {
        let json = """
        {"payload":{"type":"message.removed","properties":{"sessionID":"\(sessionID)","messageID":"\(messageID)"}}}
        """
        return EventDomainAdapter().parseEvent(dataLine: json)!
    }

    private func eventWithInfo(id: String, role: String, sessionID: String) -> OpencodeEvent {
        let json = """
        {"payload":{"type":"message.updated","properties":{"info":{"id":"\(id)","role":"\(role)","sessionID":"\(sessionID)"}}}}
        """
        return EventDomainAdapter().parseEvent(dataLine: json)!
    }

    private func eventWithTextPart(partID: String, messageID: String, text: String, sessionID: String) -> OpencodeEvent {
        let json = """
        {"payload":{"type":"message.part.updated","properties":{"part":{"id":"\(partID)","messageID":"\(messageID)","sessionID":"\(sessionID)","type":"text","text":"\(text)"}}}}
        """
        return EventDomainAdapter().parseEvent(dataLine: json)!
    }

    private func eventWithReasoningPart(partID: String, messageID: String, text: String, sessionID: String) -> OpencodeEvent {
        let json = """
        {"payload":{"type":"message.part.updated","properties":{"part":{"id":"\(partID)","messageID":"\(messageID)","sessionID":"\(sessionID)","type":"reasoning","text":"\(text)"}}}}
        """
        return EventDomainAdapter().parseEvent(dataLine: json)!
    }

    private func eventWithFilePart(_ file: FilePart, messageID: String, sessionID: String) -> OpencodeEvent {
        let json = """
        {"payload":{"type":"message.part.updated","properties":{"part":{"id":"\(file.id)","messageID":"\(messageID)","sessionID":"\(sessionID)","type":"file","mime":"\(file.mime)","filename":"\(file.filename)","url":"\(file.dataURL)"}}}}
        """
        return EventDomainAdapter().parseEvent(dataLine: json)!
    }

    private func eventWithPartDelta(
        partID: String,
        messageID: String,
        delta: String,
        field: String? = "text",
        sessionID: String
    ) -> OpencodeEvent {
        let fieldJSON = field.map { ",\"field\":\"\($0)\"" } ?? ""
        let json = """
        {"payload":{"type":"message.part.delta","properties":{"sessionID":"\(sessionID)","messageID":"\(messageID)","partID":"\(partID)"\(fieldJSON),"delta":"\(delta)"}}}
        """
        return EventDomainAdapter().parseEvent(dataLine: json)!
    }

    private func eventWithToolPart(
        partID: String,
        messageID: String,
        tool: String,
        status: String,
        title: String? = nil,
        sessionID: String,
        inputJSON: String? = nil
    ) -> OpencodeEvent {
        let titleJson = title.map { ", \"title\": \"\($0)\"" } ?? ""
        let inputState = inputJSON.map { ", \"input\": \($0)" } ?? ""
        let json = """
        {"payload":{"type":"message.part.updated","properties":{"part":{"id":"\(partID)","messageID":"\(messageID)","sessionID":"\(sessionID)","type":"tool","tool":"\(tool)","state":{"status":"\(status)"\(titleJson)\(inputState)}}}}}
        """
        return EventDomainAdapter().parseEvent(dataLine: json)!
    }
}

// MARK: - Helpers

private final class MainThreadFlag: @unchecked Sendable {
    private let lock = NSLock()
    private(set) var sawMain = false
    private(set) var calls = 0

    func note(_ isMain: Bool) {
        lock.lock()
        defer { lock.unlock() }
        calls += 1
        if isMain { sawMain = true }
    }
}

private final class CacheConfirmAwareCollector: @unchecked Sendable {
    private(set) var emissions: [[Message]] = []
    private(set) var sawCacheSyncConfirmed = false
    private(set) var isFinished = false

    func collect(_ stream: AsyncStream<MessageListUpdate>) async {
        for await update in stream {
            switch update {
            case .messages(let messages, _):
                emissions.append(messages)
            case .cacheSyncConfirmed:
                sawCacheSyncConfirmed = true
            case .loadFailed:
                break
            }
        }
        isFinished = true
    }

    func latest() -> [Message]? {
        emissions.last
    }
}

private final class MessageCollector: @unchecked Sendable {
    private(set) var emissions: [[Message]] = []
    private(set) var isFinished = false

    func collect(_ stream: AsyncStream<MessageListUpdate>) async {
        for await update in stream {
            if case .messages(let messages, _) = update {
                emissions.append(messages)
            }
        }
        isFinished = true
    }

    func latest() -> [Message]? {
        emissions.last
    }
}

private final class DisplayMessageCollector: @unchecked Sendable {
    private(set) var emissions: [[DisplayMessage]] = []

    func collect(_ stream: AsyncStream<DisplayMessageListUpdate>) async {
        for await update in stream {
            if case .messages(let messages, _, _) = update {
                emissions.append(messages)
            }
        }
    }

    func latest() -> [DisplayMessage]? {
        emissions.last
    }
}

/// A real coordinator that also tells which state each key's observer has handled.
///
/// MessageSync turns the coordinator's states into sync health and catch-up chrome on a task of
/// its own, which can run behind the load: the first frame can be out while the Syncing state
/// is still to be handled. A test that checks health or chrome waits for `handledState` first.
/// The observer asks for its next state only once it has handled the last, which is the signal.
private final class ObservedSyncCoordinator: SyncCoordinator, @unchecked Sendable {
    private let base: DefaultSyncCoordinator
    private let lock = NSLock()
    private var handled: [ProjectionKey: ProjectionState] = [:]

    init(eventStream: FakeForegroundEventStream, worldSignals: any WorldSignals) {
        base = DefaultSyncCoordinator(
            connection: eventStream.asLiveConnection(),
            worldSignals: worldSignals,
            eventStream: eventStream
        )
    }

    func handledState(of key: ProjectionKey) -> ProjectionState? {
        lock.withLock { handled[key] }
    }

    func observe(_ key: ProjectionKey) -> AsyncStream<ProjectionState> {
        let source = StateIteratorBox(base.observe(key).makeAsyncIterator())
        return AsyncStream(unfolding: { [weak self] in
            if let last = source.last {
                self?.lock.withLock { self?.handled[key] = last }
            }
            source.last = await source.next()
            return source.last
        })
    }

    var profileGeneration: UInt64 { base.profileGeneration }
    func beginProfileSwitch(generation: UInt64) { base.beginProfileSwitch(generation: generation) }
    func register(
        key: ProjectionKey,
        spec: LoadSpec,
        loader: @escaping @Sendable () async throws -> Void
    ) -> SyncRegistration {
        base.register(key: key, spec: spec, loader: loader)
    }
    func unregister(_ registration: SyncRegistration) { base.unregister(registration) }
    func ensureFresh(_ key: ProjectionKey) async { await base.ensureFresh(key) }
    func refresh(_ key: ProjectionKey) async -> Result<Void, any Error> { await base.refresh(key) }
    func invalidate(_ key: ProjectionKey?) { base.invalidate(key) }
    func markFocused(_ sessionKey: ProjectionKey?) { base.markFocused(sessionKey) }
    func markPainted(_ key: ProjectionKey) { base.markPainted(key) }
    func visible(_ key: ProjectionKey, _ isVisible: Bool) { base.visible(key, isVisible) }
    func runBackground(_ work: @escaping @Sendable () async throws -> Void) async -> BackgroundOutcome {
        await base.runBackground(work)
    }
    func openTimingWindow(_ kind: ResumeTiming.Window, waitingFor key: ProjectionKey) {
        base.openTimingWindow(kind, waitingFor: key)
    }
    func hasPendingWork(atOrAbove priority: SyncPriority) -> Bool { base.hasPendingWork(atOrAbove: priority) }
    func waitForIdle(atOrAbove priority: SyncPriority) async { await base.waitForIdle(atOrAbove: priority) }
}

/// One observer's iterator; only that observer's task touches it.
private final class StateIteratorBox: @unchecked Sendable {
    private var iterator: AsyncStream<ProjectionState>.Iterator
    var last: ProjectionState?

    init(_ iterator: AsyncStream<ProjectionState>.Iterator) {
        self.iterator = iterator
    }

    func next() async -> ProjectionState? {
        await iterator.next()
    }
}

@MainActor
private func makeMessageSync(
    repo: FakeLiveMessageRepository,
    eventStream: FakeForegroundEventStream,
    pollIntervalMs: Int = LiveStoreRefreshPolicy.workingPollIntervalMs,
    eventStagingCapacity: Int = messageEventStagingCapacity,
    connectionProfileID: String = "local",
    worldSignals: any WorldSignals = SilentWorldSignals.shared,
    syncCoordinator: ObservedSyncCoordinator? = nil
) -> MessageSync {
    eventStream.setConnectionState(.connected)
    return MessageSync(
        listMessages: { sessionID, directory in
            try await repo.listMessages(sessionID: sessionID, directory: directory)
        },
        store: SessionMessageEngine(store: InMemoryMessageStore()),
        eventStream: eventStream,
        worldSignals: worldSignals,
        pollIntervalMs: pollIntervalMs,
        eventStagingCapacity: eventStagingCapacity,
        connectionProfileIDProvider: { connectionProfileID },
        recoveryDelay: { _ in try? await Task.sleep(for: .milliseconds(1)) },
        syncCoordinator: syncCoordinator
    )
}

/// Read by the message loop off the main actor while the test writes it: every field is locked.
private final class FakeLiveMessageRepository: MessageRepository, @unchecked Sendable {
    private let lock = NSLock()
    private var _messages: [Message] = [
        Message(id: "msg-1", role: .user, text: "Hello", parts: [
            .text(TextPart(text: "Hello", isStreaming: false)),
        ], model: nil, mode: nil, sentAtEpochMs: nil),
    ]
    private var _listMessagesCallCount = 0
    private var _shouldFailList = false
    private var holdNextList = false
    /// A held list call that has not parked its continuation yet.
    private var holdInFlight = false
    /// A resume that came before the held call parked: it lets that call through.
    private var resumedBeforeHold = false
    private var blockedListContinuation: CheckedContinuation<Void, Never>?

    var messages: [Message] {
        get { lock.withLock { _messages } }
        set { lock.withLock { _messages = newValue } }
    }

    var listMessagesCallCount: Int { lock.withLock { _listMessagesCallCount } }

    var shouldFailList: Bool {
        get { lock.withLock { _shouldFailList } }
        set { lock.withLock { _shouldFailList = newValue } }
    }

    private var _listHoldsEntered = 0

    var listHoldsEntered: Int {
        lock.lock()
        defer { lock.unlock() }
        return _listHoldsEntered
    }

    var isListBlocked: Bool {
        lock.lock()
        defer { lock.unlock() }
        return blockedListContinuation != nil
    }

    func holdNextListMessages() {
        lock.withLock { holdNextList = true }
    }

    /// Releases the held list call, also when it has not reached its hold yet: tests resume
    /// as soon as their own state shows (a seeded frame, say), which can be before the sync's
    /// list call starts.
    func resumeListMessages() {
        lock.lock()
        let continuation = blockedListContinuation
        blockedListContinuation = nil
        if continuation == nil, holdNextList || holdInFlight {
            resumedBeforeHold = true
        }
        lock.unlock()
        continuation?.resume()
    }

    func observeMessages(sessionID: String, directory: String?) -> AsyncStream<MessageListUpdate> {
        AsyncStream { _ in }
    }

    func observeDisplayMessages(sessionID: String, directory: String?) -> AsyncStream<DisplayMessageListUpdate> {
        AsyncStream { _ in }
    }

    func refreshMessages(sessionID: String, directory: String?) async throws -> [Message] {
        try await listMessages(sessionID: sessionID, directory: directory)
    }

    func refreshDisplayMessages(sessionID: String, directory: String?) async throws -> [DisplayMessage] {
        let messages = try await refreshMessages(sessionID: sessionID, directory: directory)
        return messages.map { DisplayMessage(message: $0) }
    }

    func prepareOptimisticUserMessage(id: String, text: String) async -> DisplayMessage {
        DisplayMessage(
            message: Message(id: id, role: .user, text: text, model: nil, mode: nil, sentAtEpochMs: nil)
        )
    }

    func clearMessageCache() {}

    func listMessages(sessionID: String, directory: String?) async throws -> [Message] {
        let hold = lock.withLock { () -> Bool in
            _listMessagesCallCount += 1
            defer { holdNextList = false }
            holdInFlight = holdNextList
            return holdNextList
        }
        if hold {
            await withCheckedContinuation { continuation in
                lock.lock()
                _listHoldsEntered += 1
                holdInFlight = false
                if resumedBeforeHold {
                    resumedBeforeHold = false
                    lock.unlock()
                    continuation.resume()
                    return
                }
                blockedListContinuation = continuation
                lock.unlock()
            }
        }
        if shouldFailList {
            throw URLError(.cannotConnectToHost)
        }
        return messages
    }
    func sendPromptAsync(sessionID: String, options: PromptSendOptions, directory: String?) async throws {}

    func runShellCommand(sessionID: String, options: ShellCommandOptions, directory: String?) async throws {}
}

private final class SeedingSessionCache: SessionCache, @unchecked Sendable {
    private let messages: [Message]

    init(messages: [Message]) {
        self.messages = messages
    }

    func seedSessions(worktree: String) async -> [Session]? { nil }
    func rememberSessions(worktree: String, sessions: [Session]) async {}
    func openMessages(sessionID: String, worktree: String) -> any SessionMessageCacheHandle {
        SeedingSessionMessageCacheHandle(messages: messages)
    }
    func purgeWorktree(serverBaseURL: String, worktree: String) async {}
    func clearAll() async {}
    func estimatedSizeBytes() async -> Int64 { 0 }
}

private final class SeedingSessionMessageCacheHandle: SessionMessageCacheHandle, @unchecked Sendable {
    private let messages: [Message]

    init(messages: [Message]) {
        self.messages = messages
    }

    func seed() async -> [Message]? { messages }
    func note(messages: [Message]) {}
    func flush() async {}
    func close() {}
}

/// Forwards events to the fake stream and counts the ones this session's loop will stage, so a
/// test can wait until they are staged instead of sleeping.
final class StagingEmitter: @unchecked Sendable {
    let stream: FakeForegroundEventStream
    let sessionID: String
    private(set) var stagedCount = 0

    init(stream: FakeForegroundEventStream, sessionID: String) {
        self.stream = stream
        self.sessionID = sessionID
    }

    func emit(_ event: OpencodeEvent) {
        if MessageEventRouter.shouldStageForMessageSync(event), event.sessionID == nil || event.sessionID == sessionID {
            stagedCount += 1
        }
        stream.emit(event)
    }
}
