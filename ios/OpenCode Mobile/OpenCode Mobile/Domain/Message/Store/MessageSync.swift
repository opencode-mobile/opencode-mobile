import Foundation

typealias MessageListFetcher = @Sendable (String, String?) async throws -> [Message]

/// Explicitly nonisolated: app default actor isolation is MainActor, but
/// ingress/reduction must stay off the UI thread (Android parity; send freezes).
nonisolated final class MessageSync: @unchecked Sendable {
    private let listMessages: MessageListFetcher
    private let listMessagePage: MessagePageFetcher
    private let store: SessionMessageEngine
    private let eventStream: any ForegroundEventStream
    private var liveConnection: any LiveConnection { eventStream.asLiveConnection() }
    private let worldSignals: any WorldSignals
    private let eventStagingCapacity: Int
    private let eventStagingByteCapacity: Int
    private let subscriberStopTimeoutMs: Int
    private let connectionProfileIDProvider: @Sendable () -> String
    private let nowMs: @Sendable () -> Int64
    private let sessionCache: any SessionCache
    private let syncCoordinator: any SyncCoordinator
    private let lock = NSLock()

    private var observationCache: [MessageSessionKey: SharedLiveObservation<MessageListUpdate>] = [:]
    private var lastIdentity: [String: MessageFrameIdentity] = [:]
    private var lastPublishedFrame: [String: [Message]] = [:]
    private var lastPublishedRevision: [String: UInt64] = [:]
    private var healthByKey: [MessageSessionKey: MessageSyncHealth] = [:]
    private var catchUpSlots: Set<String> = []
    private var catchUpChromeSubscribers: [UUID: (slot: String?, continuation: AsyncStream<Bool>.Continuation)] = [:]
    private let catchUpChromeQueue = DispatchQueue(label: "dev.opencode.mobile.message-sync.catch-up-chrome")
    private var messageCacheHandles: [MessageSessionKey: any SessionMessageCacheHandle] = [:]
    /// Store slots that painted from cache and still need network confirmation.
    private var awaitingCacheSyncConfirm: Set<String> = []
    /// Live send/pull `refreshMessages` hops. Coordinator still goes stale→syncing;
    /// catch-up chrome stays off (OPE-253). Nested refreshes share a depth counter.
    private var quietRefreshDepth: [String: Int] = [:]
    private var observationGeneration = 0
    private var terminalSessionKeys: Set<MessageSessionKey> = []
    private var startedGenerationByKey: [MessageSessionKey: Int] = [:]
    private var lastMessageEventAtMs: [String: Int64] = [:]
    private var lastPublishedProfileID: String?
    private var restAttempts: [String] = []
    private var lastLoadErrorBySlot: [String: Error] = [:]
    private var olderCursorBySlot: [String: String] = [:]
    private var hasOlderBySlot: [String: Bool] = [:]
    private var olderLoadInFlight: Set<String> = []
    /// Live screens per observed session; see ``TranscriptRetentionPolicy``.
    private var observerCounts: [MessageSessionKey: Int] = [:]
    /// Order in which each closed (unobserved) session lost its last observer.
    private var closedOrder: [MessageSessionKey: UInt64] = [:]
    private var closedCounter: UInt64 = 0
    private var graceTasks: [MessageSessionKey: Task<Void, Never>] = [:]
    /// The message loop that currently owns each session; a released or replaced loop
    /// must not commit a late REST page.
    private var runTokenByKey: [MessageSessionKey: UUID] = [:]
    private var transcriptReleaseHandlers: [@Sendable (MessageSessionKey) -> Void] = []
    /// What each session's own events changed while its REST page is in flight, by store slot.
    /// Queued and concurrently applied events both land here (#1203). Loads for one slot can
    /// overlap (a load that outlived its observation, a coordinator load next to the loop's own),
    /// so each load has its own window, keyed by a token, and every open window notes each edit.
    private var windowEditsBySlot: [String: [UUID: MessageLiveEdits]] = [:]
    /// Test-only: each running loop's staging, so tests can wait on staged events instead of
    /// sleeping (`stagedEventCount`).
    private var stagingByKey: [MessageSessionKey: MessageEventStaging] = [:]
    /// Test-only hook (see `LiveCommitStage`); nil in production.
    private let liveCommitObserver: (@Sendable (LiveCommitStage) -> Void)?
    /// Slots whose next load is a follow-up a lossy or discarded commit requested. A follow-up
    /// never requests another right away, so they cannot chain (#1203).
    private var followUpPendingBySlot: Set<String> = []
    /// Slots whose cache seed is on screen and no committed page has confirmed it. Live frames
    /// clear `awaitingCacheSyncConfirm` but do not confirm the cache (#1203).
    private var seedUnconfirmedSlots: Set<String> = []
    /// Held while a frame is built against the published one and published: by the event loop
    /// for live frames, and by a loader publishing its page. A live frame then always builds on
    /// the newest published frame, and the loader always publishes the store as it is (#1203).
    private let publishLock = NSLock()
    private let retentionSleep: @Sendable (Int) async -> Void
    /// Paces repeated follow-up reloads (see `requestFollowUpReload`); injected so tests are
    /// deterministic.
    private let recoveryDelay: @Sendable (Int) async -> Void
    /// Pages set aside in a row per slot; a committed page resets it (#1203).
    private var discardStreakBySlot: [String: Int] = [:]
    /// A follow-up wake waiting out its backoff, per slot.
    private var followUpWakeBySlot: [String: Task<Void, Never>] = [:]
    /// Split-turn backfill running as P3 background work, per slot (#1263). Cancelled on
    /// release, by a new tail load, and by P0 preemption.
    private var backfillBySlot: [String: Task<Void, Never>] = [:]
    /// Two-step first paint: an open with nothing cached asks for ``MessageHistoryPaging/firstFrameLimit``
    /// first. Off in tests that count REST reads.
    private let twoStepFirstPaint: Bool
    /// The `updatedAt` of a session Home lists (the shared Session List registry), for the
    /// transcript freshness record.
    private let knownSessionUpdatedAt: @Sendable (String) -> Int64?
    /// Flushes every open transcript's cache write when the app leaves the screen.
    private var backgroundFlushTask: Task<Void, Never>?

    init(
        listMessages: @escaping MessageListFetcher,
        listMessagePage: MessagePageFetcher? = nil,
        store: SessionMessageEngine,
        eventStream: any ForegroundEventStream,
        worldSignals: any WorldSignals = SilentWorldSignals.shared,
        pollIntervalMs _: Int = LiveStoreRefreshPolicy.workingPollIntervalMs,
        eventStagingCapacity: Int = messageEventStagingCapacity,
        eventStagingByteCapacity: Int = messageEventStagingByteCapacity,
        subscriberStopTimeoutMs: Int = LiveStoreRefreshPolicy.subscriberStopTimeoutMs,
        connectionProfileIDProvider: @escaping @Sendable () -> String = { "local" },
        recoveryDelay: @escaping @Sendable (Int) async -> Void = { ms in
            try? await Task.sleep(for: .milliseconds(ms))
        },
        nowMs: @escaping @Sendable () -> Int64 = {
            Int64(Date().timeIntervalSince1970 * 1000)
        },
        sessionCache: any SessionCache = NoOpSessionCache.shared,
        syncCoordinator: (any SyncCoordinator)? = nil,
        retentionSleep: @escaping @Sendable (Int) async -> Void = { ms in
            try? await Task.sleep(for: .milliseconds(ms))
        },
        liveCommitObserver: (@Sendable (LiveCommitStage) -> Void)? = nil,
        twoStepFirstPaint: Bool = false,
        knownSessionUpdatedAt: @escaping @Sendable (String) -> Int64? = { _ in nil }
    ) {
        self.twoStepFirstPaint = twoStepFirstPaint
        self.knownSessionUpdatedAt = knownSessionUpdatedAt
        self.retentionSleep = retentionSleep
        self.recoveryDelay = recoveryDelay
        self.liveCommitObserver = liveCommitObserver
        self.listMessages = listMessages
        self.listMessagePage = listMessagePage ?? { sessionID, directory, query in
            switch query {
            case .newest:
                return .complete(try await listMessages(sessionID, directory))
            case .older:
                return MessageHistoryPage(messages: [], olderCursor: nil, hasOlder: false)
            }
        }
        self.store = store
        self.eventStream = eventStream
        self.worldSignals = worldSignals
        self.eventStagingCapacity = eventStagingCapacity
        self.eventStagingByteCapacity = eventStagingByteCapacity
        self.subscriberStopTimeoutMs = subscriberStopTimeoutMs
        self.connectionProfileIDProvider = connectionProfileIDProvider
        self.nowMs = nowMs
        self.sessionCache = sessionCache
        self.syncCoordinator = syncCoordinator ?? DefaultSyncCoordinator(
            connection: eventStream.asLiveConnection(),
            worldSignals: worldSignals,
            eventStream: eventStream
        )
        // A transcript write waits out the cache's debounce; the process may be killed soon
        // after the app leaves the screen, so write what is pending now (off the main thread,
        // inside the stop grace's background time).
        // Occupancy, not `signals()`: Grace is Background, Stopped is BackgroundStop, and a
        // signals subscriber here could take the backlog meant for the sync coordinator.
        let occupancy = worldSignals.occupancyUpdates()
        backgroundFlushTask = Task.detached { [weak self] in
            var previous: StreamOccupancy?
            for await next in occupancy {
                defer { previous = next }
                guard next != .active, previous != nil, next != previous else { continue }
                await self?.flushOpenTranscriptCaches()
            }
        }
    }

    deinit {
        backgroundFlushTask?.cancel()
    }

    /// Writes every open transcript's pending Session Cache write now.
    func flushOpenTranscriptCaches() async {
        lock.lock()
        let handles = Array(messageCacheHandles.values)
        lock.unlock()
        for handle in handles {
            await handle.flush()
        }
    }

    /// Convenience for call sites that still construct an in-memory store.
    convenience init(
        listMessages: @escaping MessageListFetcher,
        listMessagePage: MessagePageFetcher? = nil,
        store: InMemoryMessageStore,
        eventStream: any ForegroundEventStream,
        worldSignals: any WorldSignals = SilentWorldSignals.shared,
        pollIntervalMs: Int = LiveStoreRefreshPolicy.workingPollIntervalMs,
        eventStagingCapacity: Int = messageEventStagingCapacity,
        eventStagingByteCapacity: Int = messageEventStagingByteCapacity,
        subscriberStopTimeoutMs: Int = LiveStoreRefreshPolicy.subscriberStopTimeoutMs,
        connectionProfileIDProvider: @escaping @Sendable () -> String = { "local" },
        recoveryDelay: @escaping @Sendable (Int) async -> Void = { ms in
            try? await Task.sleep(for: .milliseconds(ms))
        },
        nowMs: @escaping @Sendable () -> Int64 = {
            Int64(Date().timeIntervalSince1970 * 1000)
        },
        sessionCache: any SessionCache = NoOpSessionCache.shared,
        syncCoordinator: (any SyncCoordinator)? = nil,
        retentionSleep: @escaping @Sendable (Int) async -> Void = { ms in
            try? await Task.sleep(for: .milliseconds(ms))
        },
        twoStepFirstPaint: Bool = false,
        knownSessionUpdatedAt: @escaping @Sendable (String) -> Int64? = { _ in nil }
    ) {
        self.init(
            listMessages: listMessages,
            listMessagePage: listMessagePage,
            store: SessionMessageEngine(store: store),
            eventStream: eventStream,
            worldSignals: worldSignals,
            pollIntervalMs: pollIntervalMs,
            eventStagingCapacity: eventStagingCapacity,
            eventStagingByteCapacity: eventStagingByteCapacity,
            subscriberStopTimeoutMs: subscriberStopTimeoutMs,
            connectionProfileIDProvider: connectionProfileIDProvider,
            recoveryDelay: recoveryDelay,
            nowMs: nowMs,
            sessionCache: sessionCache,
            syncCoordinator: syncCoordinator,
            retentionSleep: retentionSleep,
            twoStepFirstPaint: twoStepFirstPaint,
            knownSessionUpdatedAt: knownSessionUpdatedAt
        )
    }

    func observeMessages(sessionID: String, directory: String?) -> AsyncStream<MessageListUpdate> {
        let key = sessionKey(sessionID: sessionID, directory: directory)
        lock.lock()
        if observationCache[key] == nil {
            observationCache[key] = SharedLiveObservation(stopTimeoutMs: subscriberStopTimeoutMs) { yield in
                // Detach from caller isolation (often MainActor via DisplayMessagePipeline).
                // Ingress/reduction must not run on the main thread — matches Android
                // MessageSync.assertOffMainThread and avoids send-path MainActor deadlock.
                Task.detached {
                    await self.runMessageLoop(key: key, yield: yield)
                }
            }
        }
        let observation = observationCache[key]!
        // Counted with the cache entry under one lock, so a release cannot slip in between.
        observerCounts[key, default: 0] += 1
        closedOrder.removeValue(forKey: key)
        let grace = graceTasks.removeValue(forKey: key)
        let published = lastPublishedFrame[key.storeSlot]
        let fromCache = awaitingCacheSyncConfirm.contains(key.storeSlot)
        lock.unlock()
        grace?.cancel()
        let snapshot = published.map { MessageListUpdate.messages($0, isFromCache: fromCache) }
        return AsyncStream { continuation in
            // lastValue may be cacheSyncConfirmed or a Messages frame from before
            // loadOlderMessages. Emit the current transcript first and skip the
            // shared replay so it cannot regress the painted list.
            if let snapshot {
                continuation.yield(snapshot)
            }
            let inner = observation.stream(includeLastValue: snapshot == nil)
            let task = Task {
                for await value in inner {
                    continuation.yield(value)
                }
                continuation.finish()
            }
            continuation.onTermination = { [weak self] _ in
                task.cancel()
                self?.releaseObserver(key: key, observation: observation)
            }
        }
    }

    /// Releases every session nothing observes, ignoring the grace period and the warm cap.
    /// Called on a memory warning; open sessions are untouched.
    func releaseClosedSessions() {
        lock.lock()
        let closed = observationCache.keys.filter { (observerCounts[$0] ?? 0) == 0 }
        lock.unlock()
        closed.forEach { releaseTranscript(key: $0, onlyIfClosed: true) }
    }

    /// True while `sessionID` holds an in-memory transcript or its observation.
    func retainsTranscript(sessionID: String, directory: String?) -> Bool {
        let key = sessionKey(sessionID: sessionID, directory: directory)
        lock.lock()
        let held = observationCache[key] != nil || lastPublishedFrame[key.storeSlot] != nil ||
            hasOlderBySlot[key.storeSlot] != nil || olderCursorBySlot[key.storeSlot] != nil
        lock.unlock()
        return held || store.retains(sessionID: key.storeSlot)
    }

    /// Called after a session's transcript is released, so caches derived from it can drop
    /// their copy (the prepared history in ``DisplayMessagePipeline``).
    func onTranscriptReleased(_ handler: @escaping @Sendable (MessageSessionKey) -> Void) {
        lock.lock()
        transcriptReleaseHandlers.append(handler)
        lock.unlock()
    }

    private func releaseObserver(key: MessageSessionKey, observation: SharedLiveObservation<MessageListUpdate>) {
        lock.lock()
        guard observationCache[key] === observation, let count = observerCounts[key] else {
            lock.unlock()
            return
        }
        if count > 1 {
            observerCounts[key] = count - 1
            lock.unlock()
            return
        }
        observerCounts.removeValue(forKey: key)
        // The last screen left: write the transcript now rather than after the debounce and
        // the observation's stop timeout, which a killed process would never reach.
        if let handle = messageCacheHandles[key] {
            Task.detached { await handle.flush() }
        }
        closedCounter &+= 1
        closedOrder[key] = closedCounter
        let sleep = retentionSleep
        graceTasks[key]?.cancel()
        graceTasks[key] = Task.detached { [weak self] in
            await sleep(TranscriptRetentionPolicy.closedSessionGraceMs)
            guard !Task.isCancelled else { return }
            self?.releaseTranscript(key: key, onlyIfClosed: true)
        }
        let overCap = closedOrder
            .sorted { $0.value > $1.value }
            .dropFirst(TranscriptRetentionPolicy.maxWarmClosedSessions)
            .map(\.key)
        lock.unlock()
        overCap.forEach { releaseTranscript(key: $0, onlyIfClosed: true) }
    }

    /// Stops the session's shared observation and drops everything held for it, so the next
    /// open loads like a first open (session cache paint, then the server).
    private func releaseTranscript(key: MessageSessionKey, onlyIfClosed: Bool) {
        let slot = key.storeSlot
        lock.lock()
        if onlyIfClosed, (observerCounts[key] ?? 0) > 0 {
            lock.unlock()
            return
        }
        let observation = observationCache.removeValue(forKey: key)
        observerCounts.removeValue(forKey: key)
        closedOrder.removeValue(forKey: key)
        let grace = graceTasks.removeValue(forKey: key)
        runTokenByKey.removeValue(forKey: key)
        startedGenerationByKey.removeValue(forKey: key)
        terminalSessionKeys.remove(key)
        lastIdentity.removeValue(forKey: slot)
        lastPublishedFrame.removeValue(forKey: slot)
        lastPublishedRevision.removeValue(forKey: slot)
        followUpPendingBySlot.remove(slot)
        discardStreakBySlot.removeValue(forKey: slot)
        let pendingWake = followUpWakeBySlot.removeValue(forKey: slot)
        let backfill = backfillBySlot.removeValue(forKey: slot)
        seedUnconfirmedSlots.remove(slot)
        healthByKey.removeValue(forKey: key)
        catchUpSlots.remove(slot)
        awaitingCacheSyncConfirm.remove(slot)
        quietRefreshDepth.removeValue(forKey: slot)
        lastMessageEventAtMs.removeValue(forKey: slot)
        lastLoadErrorBySlot.removeValue(forKey: slot)
        olderCursorBySlot.removeValue(forKey: slot)
        hasOlderBySlot.removeValue(forKey: slot)
        let handlers = transcriptReleaseHandlers
        lock.unlock()
        grace?.cancel()
        pendingWake?.cancel()
        backfill?.cancel()
        observation?.finish()
        closeMessageCacheHandle(for: key)
        store.release(sessionID: slot)
        publishCatchUpChrome()
        handlers.forEach { $0(key) }
    }

    func refreshMessages(
        sessionID: String,
        directory: String?,
        reason: String = StoreRefreshReason.pullToRefresh
    ) async throws -> [Message] {
        let key = sessionKey(sessionID: sessionID, directory: directory)
        let projection = transcriptKey(key)
        lock.lock()
        let observing = observationCache[key] != nil
        lock.unlock()
        if observing {
            setQuietRefresh(true, for: key.storeSlot)
            // Manual: reads now at P0, even while SSE is down, and returns its failure.
            let result = await syncCoordinator.refresh(projection)
            lock.lock()
            let loadError = lastLoadErrorBySlot[key.storeSlot]
            lock.unlock()
            let error: (any Error)? = switch result {
            case .success: nil
            case let .failure(failure): failure is CancellationError ? loadError : failure
            }
            // Leave quiet up while a serial-mismatch retry is still syncing;
            // Fresh (or a failed hop) clears it. Do not wait here:
            // a second observe can let `.loadFailed` paint send-reload errors.
            if error != nil || !canAttemptRest(
                occupancy: worldSignals.occupancy,
                snapshot: liveConnection.snapshot
            ) {
                setQuietRefresh(false, for: key.storeSlot)
            }
            if let error { throw error }
        } else {
            switch await fullReloadResult(key: key, reason: reason) {
            case .accepted, .discarded:
                await backfillSplitTurnIfNeeded(key: key, publishMessages: { _ in })
            case .failure(let error):
                throw error
            }
        }
        if worldSignals.occupancy != .active, publishedFrame(for: key.storeSlot) != nil,
           !canAttemptRest(occupancy: worldSignals.occupancy, snapshot: liveConnection.snapshot) {
            setHealth(.stale(.transportUnavailable), for: key)
        }
        return store.messages(sessionID: key.storeSlot)
    }

    /// Production REST attempt reasons, recorded before the fetch succeeds or throws.
    func recordedRestAttempts() -> [String] {
        lock.lock()
        defer { lock.unlock() }
        return restAttempts
    }

    func invalidate(
        sessionID: String,
        directory: String?,
        reason: String = StoreRefreshReason.pullToRefresh
    ) {
        let key = sessionKey(sessionID: sessionID, directory: directory)
        _ = reason
        syncCoordinator.invalidate(transcriptKey(key))
    }

    func clearCache() {
        lock.lock()
        observationGeneration += 1
        startedGenerationByKey.removeAll()
        let stale = Array(observationCache.values)
        observationCache.removeAll()
        lastIdentity.removeAll()
        lastPublishedFrame.removeAll()
        lastPublishedRevision.removeAll()
        followUpPendingBySlot.removeAll()
        discardStreakBySlot.removeAll()
        let pendingWakes = Array(followUpWakeBySlot.values)
        followUpWakeBySlot.removeAll()
        let backfills = Array(backfillBySlot.values)
        backfillBySlot.removeAll()
        seedUnconfirmedSlots.removeAll()
        healthByKey.removeAll()
        catchUpSlots.removeAll()
        awaitingCacheSyncConfirm.removeAll()
        lastPublishedProfileID = nil
        olderCursorBySlot.removeAll()
        hasOlderBySlot.removeAll()
        olderLoadInFlight.removeAll()
        observerCounts.removeAll()
        closedOrder.removeAll()
        runTokenByKey.removeAll()
        let graces = Array(graceTasks.values)
        graceTasks.removeAll()
        lock.unlock()
        graces.forEach { $0.cancel() }
        pendingWakes.forEach { $0.cancel() }
        backfills.forEach { $0.cancel() }
        stale.forEach { $0.finish() }
        store.clear()
        syncCoordinator.invalidate(nil)
        publishCatchUpChrome()
    }

    /// Last observation that published a transcript frame.
    func publishedProfileID() -> String? {
        lock.lock()
        defer { lock.unlock() }
        return lastPublishedProfileID
    }

    func peekStoreMessages(sessionID: String, directory: String? = nil) -> [Message] {
        let key = sessionKey(sessionID: sessionID, directory: directory)
        return store.messages(sessionID: key.storeSlot)
    }

    func hasOlderMessages(sessionID: String, directory: String? = nil) -> Bool {
        let key = sessionKey(sessionID: sessionID, directory: directory)
        lock.lock()
        defer { lock.unlock() }
        return hasOlderBySlot[key.storeSlot] ?? false
    }

    /// The full picture of a timeline image; see ``MessageImageLoader``. `fetch` gets one message
    /// from the server through the protocol-selected remote.
    func fullImage(
        sessionID: String,
        directory: String?,
        messageID: String?,
        imageID: String,
        fetch: @escaping @Sendable (_ messageID: String) async throws -> Message
    ) async throws -> FilePart {
        let slot = sessionKey(sessionID: sessionID, directory: directory).storeSlot
        let store = self.store
        let loader = MessageImageLoader(
            cachedMessages: { messageID in
                if let messageID { return store.message(sessionID: slot, messageID: messageID).map { [$0] } ?? [] }
                return store.messages(sessionID: slot)
            },
            fetchMessage: fetch,
            hydrate: { message in _ = store.hydrateMedia(sessionID: slot, from: [message]) }
        )
        return try await loader.fullImage(messageID: messageID, imageID: imageID)
    }

    func loadOlderMessages(sessionID: String, directory: String?) async throws -> [Message] {
        let key = sessionKey(sessionID: sessionID, directory: directory)
        lock.lock()
        let cursor = olderCursorBySlot[key.storeSlot]
        let hasOlder = hasOlderBySlot[key.storeSlot] ?? false
        let alreadyLoading = olderLoadInFlight.contains(key.storeSlot)
        if hasOlder, let cursor, !alreadyLoading {
            olderLoadInFlight.insert(key.storeSlot)
        }
        lock.unlock()
        guard hasOlder, let cursor, !alreadyLoading else {
            return store.messages(sessionID: key.storeSlot)
        }
        defer {
            lock.lock()
            olderLoadInFlight.remove(key.storeSlot)
            lock.unlock()
        }
        let directory = key.directory.isEmpty ? nil : key.directory
        let page = try await fetchHistoryPage(
            sessionID: key.sessionID,
            directory: directory,
            query: .older(cursor: cursor, limit: MessageHistoryPaging.olderPageLimit),
            reason: "load-older"
        )
        var applied = false
        while !applied {
            applied = store.prependOlderIfRevision(
                sessionID: key.storeSlot,
                older: page.messages,
                expectedRevision: store.revision(sessionID: key.storeSlot)
            )
        }
        rememberWindow(page, for: key.storeSlot, update: .replace)
        let result = publishStoreFrame(for: key.storeSlot) { result, revision in
            setPublishedFrame(result, revision: revision, for: key.storeSlot)
            setIdentity(MessageFrameIdentity.of(messages: result, engineRevision: revision), for: key.storeSlot)
        }
        return result
    }

    /// Test/observability seam for the recovery/fault matrix.
    func syncHealth(sessionID: String, directory: String?) -> MessageSyncHealth {
        let key = sessionKey(sessionID: sessionID, directory: directory)
        lock.lock()
        defer { lock.unlock() }
        return healthByKey[key] ?? .healthy
    }

    func observeCatchUpChrome() -> AsyncStream<Bool> {
        catchUpChromeStream(slot: nil)
    }

    func observeCatchUpChrome(sessionID: String, directory: String?) -> AsyncStream<Bool> {
        catchUpChromeStream(slot: sessionKey(sessionID: sessionID, directory: directory).storeSlot)
    }

    private func catchUpChromeStream(slot: String?) -> AsyncStream<Bool> {
        AsyncStream { continuation in
            let id = UUID()
            lock.lock()
            catchUpChromeSubscribers[id] = (slot, continuation)
            lock.unlock()
            publishCatchUpChrome()
            continuation.onTermination = { [weak self] _ in
                guard let self else { return }
                self.lock.lock()
                self.catchUpChromeSubscribers.removeValue(forKey: id)
                self.lock.unlock()
            }
        }
    }

    private func publishCatchUpChrome() {
        catchUpChromeQueue.async { [weak self] in
            guard let self else { return }
            self.lock.lock()
            let subscribers = Array(self.catchUpChromeSubscribers.values)
            self.lock.unlock()
            for subscriber in subscribers {
                self.lock.lock()
                let value =
                    if let slot = subscriber.slot {
                        self.catchUpSlots.contains(slot)
                    } else {
                        !self.catchUpSlots.isEmpty
                    }
                self.lock.unlock()
                subscriber.continuation.yield(value)
            }
        }
    }

    private func setHealth(_ health: MessageSyncHealth, for key: MessageSessionKey) {
        lock.lock()
        healthByKey[key] = health
        if health.showsCatchUpChrome {
            catchUpSlots.insert(key.storeSlot)
        } else {
            catchUpSlots.remove(key.storeSlot)
        }
        lock.unlock()
        publishCatchUpChrome()
    }

    private func clearCatchUp(for key: MessageSessionKey, startedGeneration: Int) {
        lock.lock()
        let stillOwner = startedGenerationByKey[key] == startedGeneration
        if stillOwner {
            healthByKey.removeValue(forKey: key)
            catchUpSlots.remove(key.storeSlot)
        }
        lock.unlock()
        if stillOwner {
            publishCatchUpChrome()
        }
    }

    private func frameIdentity(for storeSlot: String) -> MessageFrameIdentity? {
        lock.lock()
        defer { lock.unlock() }
        return lastIdentity[storeSlot]
    }

    private func setIdentity(_ value: MessageFrameIdentity, for storeSlot: String) {
        lock.lock()
        lastIdentity[storeSlot] = value
        lock.unlock()
    }

    /// Reconnect and cache-confirm raise Syncing. A live send/pull
    /// `refreshMessages` also goes stale→syncing→fresh; keep that hop
    /// quiet so the pill does not flash (OPE-253).
    private func applyCoordinatorHealth(_ state: ProjectionState, for key: MessageSessionKey) {
        lock.lock()
        let quiet = (quietRefreshDepth[key.storeSlot] ?? 0) > 0
        let awaitingCache = awaitingCacheSyncConfirm.contains(key.storeSlot)
        lock.unlock()
        if quiet, state != .fresh, !awaitingCache {
            return
        }
        let catchingUp = canAttemptRest(
            occupancy: worldSignals.occupancy,
            snapshot: liveConnection.snapshot
        )
        switch state {
        case .fresh:
            clearQuietRefresh(for: key.storeSlot)
            let streamState = eventStream.connectionState
            if streamState == .disconnected || streamState == .reconnecting {
                // Fresh from a load that may have answered before the drop: the stream is still
                // down, so the transport chrome stays until a load lands with it back.
                showTransportChrome(for: key)
            } else if awaitingCache {
                setHealth(.recovering(.reconnect), for: key)
            } else {
                setHealth(.healthy, for: key)
            }
        case .syncing:
            setHealth(.recovering(.reconnect), for: key)
        case .stale:
            if catchingUp {
                setHealth(.recovering(.reconnect), for: key)
            } else if publishedFrame(for: key.storeSlot) != nil {
                clearQuietRefresh(for: key.storeSlot)
                setHealth(.stale(.transportUnavailable), for: key)
            } else {
                setHealth(.recovering(.reconnect), for: key)
            }
        }
    }

    /// The stream dropped or the path was lost while a frame is on screen.
    private func showTransportChrome(for key: MessageSessionKey) {
        guard publishedFrame(for: key.storeSlot) != nil else { return }
        setHealth(.stale(.transportUnavailable), for: key)
    }

    /// A tail load landed: the transport chrome a drop raised is settled, unless the stream is
    /// still down (the load may have answered before the drop, and live events stay missing).
    private func clearTransportChrome(for key: MessageSessionKey) {
        let state = eventStream.connectionState
        guard state != .disconnected, state != .reconnecting else { return }
        lock.lock()
        let showing = healthByKey[key] == .stale(.transportUnavailable)
        lock.unlock()
        if showing {
            setHealth(.healthy, for: key)
        }
    }

    private func setQuietRefresh(_ quiet: Bool, for storeSlot: String) {
        lock.lock()
        if quiet {
            quietRefreshDepth[storeSlot, default: 0] += 1
        } else {
            let next = (quietRefreshDepth[storeSlot] ?? 0) - 1
            if next <= 0 {
                quietRefreshDepth.removeValue(forKey: storeSlot)
            } else {
                quietRefreshDepth[storeSlot] = next
            }
        }
        lock.unlock()
    }

    private func clearQuietRefresh(for storeSlot: String) {
        lock.lock()
        quietRefreshDepth.removeValue(forKey: storeSlot)
        lock.unlock()
    }

    private func isAwaitingCacheSyncConfirm(for storeSlot: String) -> Bool {
        lock.lock()
        defer { lock.unlock() }
        return awaitingCacheSyncConfirm.contains(storeSlot)
    }

    private func setAwaitingCacheSyncConfirm(_ awaiting: Bool, for storeSlot: String) {
        lock.lock()
        if awaiting {
            awaitingCacheSyncConfirm.insert(storeSlot)
        } else {
            awaitingCacheSyncConfirm.remove(storeSlot)
        }
        lock.unlock()
    }

    private func publishedFrame(for storeSlot: String) -> [Message]? {
        lock.lock()
        defer { lock.unlock() }
        return lastPublishedFrame[storeSlot]
    }

    private func setPublishedFrame(_ messages: [Message], revision: UInt64, for storeSlot: String) {
        lock.lock()
        lastPublishedFrame[storeSlot] = messages
        lastPublishedRevision[storeSlot] = revision
        lock.unlock()
    }

    private func sessionKey(sessionID: String, directory: String?) -> MessageSessionKey {
        MessageSessionKey(
            connectionProfileID: connectionProfileIDProvider(),
            directory: directory,
            sessionID: sessionID
        )
    }

    private func transcriptKey(_ key: MessageSessionKey) -> ProjectionKey {
        .transcript(directory: key.directory, sessionID: key.sessionID)
    }

    private func nextObservationGeneration() -> Int {
        lock.lock()
        defer { lock.unlock() }
        return observationGeneration
    }

    private func observationStillCurrent(key: MessageSessionKey) -> Bool {
        lock.lock()
        defer { lock.unlock() }
        guard let startedGeneration = startedGenerationByKey[key] else { return false }
        return observationGeneration == startedGeneration && !terminalSessionKeys.contains(key)
    }

    private func observationStillCurrent(key: MessageSessionKey, startedGeneration: Int) -> Bool {
        lock.lock()
        defer { lock.unlock() }
        return startedGenerationByKey[key] == startedGeneration
    }

    private func markTerminal(key: MessageSessionKey) {
        lock.lock()
        terminalSessionKeys.insert(key)
        lock.unlock()
    }

    private func registerObservation(key: MessageSessionKey, generation: Int) {
        lock.lock()
        startedGenerationByKey[key] = generation
        lock.unlock()
    }

    private func setRunToken(_ run: UUID, for key: MessageSessionKey) {
        lock.lock()
        runTokenByKey[key] = run
        lock.unlock()
    }

    private func noteMessageActivity(for storeSlot: String) {
        let timestamp = nowMs()
        lock.lock()
        lastMessageEventAtMs[storeSlot] = timestamp
        lock.unlock()
    }

    private func runMessageLoop(
        key: MessageSessionKey,
        yield: @escaping @Sendable (MessageListUpdate) -> Void
    ) async {
        let startedGeneration = nextObservationGeneration()
        registerObservation(key: key, generation: startedGeneration)
        // A session-open window (when none is open) waits for this transcript's tail.
        syncCoordinator.openTimingWindow(.sessionOpen, waitingFor: transcriptKey(key))
        let run = UUID()
        setRunToken(run, for: key)
        @Sendable func runIsCurrent() -> Bool {
            lock.lock()
            defer { lock.unlock() }
            return runTokenByKey[key] == run && startedGenerationByKey[key] == startedGeneration &&
                observationGeneration == startedGeneration
        }
        noteMessageActivity(for: key.storeSlot)
        let staging = MessageEventStaging(
            capacity: eventStagingCapacity,
            byteCapacity: eventStagingByteCapacity
        )
        let cacheHandle = openMessageCacheHandle(for: key)
        let projection = transcriptKey(key)
        lock.lock()
        stagingByKey[key] = staging
        lock.unlock()
        defer {
            lock.lock()
            if stagingByKey[key] === staging { stagingByKey.removeValue(forKey: key) }
            lock.unlock()
        }
        defer { clearCatchUp(for: key, startedGeneration: startedGeneration) }

        func confirmCacheSyncIfAwaiting() {
            guard isAwaitingCacheSyncConfirm(for: key.storeSlot) else { return }
            setAwaitingCacheSyncConfirm(false, for: key.storeSlot)
            yield(.cacheSyncConfirmed)
        }

        let liveEvents = eventStream.events()
        let producer = Task {
            for await event in liveEvents {
                staging.enqueue(event, sessionID: key.sessionID)
            }
            staging.finish()
        }

        let publishMessages: @Sendable ([Message], Bool) -> Void = { [weak self] messages, isFromCache in
            guard let self else { return }
            guard runIsCurrent() else { return }
            self.setPublishedFrame(
                messages,
                revision: self.store.revision(sessionID: key.storeSlot),
                for: key.storeSlot
            )
            if isFromCache {
                self.setAwaitingCacheSyncConfirm(true, for: key.storeSlot)
                self.lock.lock()
                self.seedUnconfirmedSlots.insert(key.storeSlot)
                self.lock.unlock()
                self.setHealth(.recovering(.reconnect), for: key)
            } else {
                self.setAwaitingCacheSyncConfirm(false, for: key.storeSlot)
                cacheHandle.note(messages: messages)
            }
            self.lock.lock()
            self.lastPublishedProfileID = key.connectionProfileID
            self.lock.unlock()
            yield(.messages(messages, isFromCache: isFromCache))
            self.syncCoordinator.markPainted(projection)
            self.setIdentity(
                MessageFrameIdentity.of(
                    messages: messages,
                    engineRevision: self.store.revision(sessionID: key.storeSlot)
                ),
                for: key.storeSlot
            )
            MessagePipelineProbe.emit(.displayFramePublished)
        }

        @Sendable func loadTail() async throws {
            let generation = syncCoordinator.profileGeneration
            // A new tail load supersedes a backfill still running for the old one.
            cancelBackfill(for: key.storeSlot)
            staging.beginAuthorityWindow()
            let window = beginLiveEdits(for: key.storeSlot)
            defer { endLiveEdits(for: key.storeSlot, window: window) }
            let isFollowUp = takeFollowUp(for: key.storeSlot)
            do {
                if twoStepFirstPaint, publishedFrame(for: key.storeSlot) == nil,
                   store.messages(sessionID: key.storeSlot).isEmpty,
                   case let .complete(firstPage) = await paintFirstFrame(
                       key: key,
                       runIsCurrent: runIsCurrent,
                       publishMessages: { publishMessages($0, false) }
                   ),
                   !staging.needsAuthoritativeRecovery
                {
                    // The short page held fewer than its limit: it is the whole tail (an empty
                    // session too), so it is the authoritative load and no second read follows.
                    rememberWindow(firstPage, for: key.storeSlot, update: .replace)
                    await applyQueuedIncrementalEvents(
                        staging.takeQueuedIncrementalEvents(),
                        key: key,
                        publishMessages: { publishMessages($0, false) }
                    )
                    _ = staging.completeAuthorityWindow(.accepted)
                    setAwaitingCacheSyncConfirm(false, for: key.storeSlot)
                    setHealth(.healthy, for: key)
                    clearTransportChrome(for: key)
                    recordTranscriptFreshness(for: key)
                    lock.lock()
                    lastLoadErrorBySlot.removeValue(forKey: key.storeSlot)
                    lock.unlock()
                    return
                }
                let identityBeforeReload = frameIdentity(for: key.storeSlot)
                let expectedRevision = store.revision(sessionID: key.storeSlot)
                let started = Date()
                SessionPerformanceProbe.emit("history_request_started")
                let page = try await fetchTailPage(
                    sessionID: key.sessionID,
                    directory: key.directory.isEmpty ? nil : key.directory,
                    reason: StoreRefreshReason.initialSubscribe
                )
                // A released or replaced loop must not refill the store with a late page.
                guard syncCoordinator.profileGeneration == generation, runIsCurrent() else {
                    _ = staging.completeAuthorityWindow(.accepted)
                    return
                }
                rememberTailWindow(page, for: key.storeSlot)
                SessionPerformanceProbe.emit("history_request_finished")

                let awaitingCache = isAwaitingCacheSyncConfirm(for: key.storeSlot)
                if awaitingCache, !staging.needsAuthoritativeRecovery {
                    let cached = store.messages(sessionID: key.storeSlot)
                    let cachedTail = Array(cached.suffix(page.messages.count))
                    if MessageTailIdentity.matches(cached: cachedTail, fetched: page.messages) {
                        // The cache keeps tool images as metadata + thumbnail only; take the
                        // full pictures (and blanked file data URLs) from the fetched page.
                        if store.hydrateMedia(sessionID: key.storeSlot, from: page.messages) {
                            publishStoreFrame(for: key.storeSlot) { messages, _ in publishMessages(messages, false) }
                        }
                        await applyQueuedIncrementalEvents(
                            staging.takeQueuedIncrementalEvents(),
                            key: key,
                            publishMessages: { publishMessages($0, false) }
                        )
                        cacheHandle.note(messages: store.messages(sessionID: key.storeSlot))
                        setAwaitingCacheSyncConfirm(false, for: key.storeSlot)
                        _ = takeSeedUnconfirmed(for: key.storeSlot)
                        resetDiscardStreak(for: key.storeSlot)
                        yield(.cacheSyncConfirmed)
                        setHealth(.healthy, for: key)
                        DiagnosticLog.info(
                            .chat,
                            "fullReload session=\(key.sessionID) reason=\(StoreRefreshReason.initialSubscribe) count=\(cached.count) ms=\(elapsedMs(since: started)) confirm=tail-identity"
                        )
                        _ = staging.completeAuthorityWindow(.accepted)
                        scheduleBackfill(key: key, stillCurrent: runIsCurrent) { publishMessages($0, false) }
                        recordTranscriptFreshness(for: key)
                        lock.lock()
                        lastLoadErrorBySlot.removeValue(forKey: key.storeSlot)
                        lock.unlock()
                        return
                    }
                }

                await applyQueuedIncrementalEvents(
                    staging.takeQueuedIncrementalEvents(),
                    key: key,
                    publishMessages: { publishMessages($0, false) }
                )
                guard syncCoordinator.profileGeneration == generation else {
                    _ = staging.completeAuthorityWindow(.accepted)
                    return
                }
                var pageDiscarded = false
                var needsFollowUpReload = false
                let overflowed = staging.needsAuthoritativeRecovery
                if overflowed {
                    OpenCodeLog.messageContent.info(
                        "eventStagingRejectStaleAuthority session=\(key.sessionID) highWater=\(staging.highWater)"
                    )
                    for _ in 0..<8 {
                        if applyTailMessages(
                            sessionID: key.storeSlot,
                            tail: page.messages,
                            expectedRevision: store.revision(sessionID: key.storeSlot),
                            mergeExisting: false
                        ) {
                            break
                        }
                    }
                } else {
                    var committed = false
                    if liveEdits(for: key.storeSlot, window: window).isEmpty,
                       store.revision(sessionID: key.storeSlot) == expectedRevision {
                        committed = applyTailMessages(
                            sessionID: key.storeSlot,
                            tail: page.messages,
                            expectedRevision: expectedRevision,
                            mergeExisting: identityBeforeReload != nil
                        ) || store.revision(sessionID: key.storeSlot) == expectedRevision
                    }
                    // The session's own events changed the store while the page was in flight
                    // (queued, or applied by the event loop meanwhile). The page still commits;
                    // their edits are kept on top (#1203).
                    if !committed {
                        switch commitTail(page.messages, sessionID: key.storeSlot, window: window) {
                        case .committed:
                            break
                        case .committedNeedsReload:
                            needsFollowUpReload = true
                        case .discarded:
                            pageDiscarded = true
                        }
                    }
                    if pageDiscarded {
                        OpenCodeLog.messageContent.info(
                            "fullReload page discarded session=\(key.sessionID) reason=\(StoreRefreshReason.initialSubscribe)"
                        )
                    }
                }
                if pageDiscarded {
                    // Never report a discarded page as loaded: one more page is fetched, even for
                    // a follow-up (as Android's coordinator retries). The live edits are already
                    // on screen. From the second page set aside in a row, the follow-up waits one
                    // backoff step, Android's coordinator schedule, so a stream that keeps
                    // setting pages aside is not re-fetched once per round trip.
                    let streak = noteDiscard(for: key.storeSlot)
                    requestFollowUpReload(
                        staging,
                        for: key.storeSlot,
                        afterMs: streak >= 2 ? SyncRetryBackoff.baseDelayMs(attempt: streak - 1) : 0
                    )
                    return
                }
                // The store is the authority once the page is in it: publish it as it is now,
                // under the publish lock, so a live frame built on the pre-commit frame cannot
                // land in between and hide the page's rows (#1203).
                let merged = publishStoreFrame(for: key.storeSlot) { merged, mergedRevision in
                    setIdentity(
                        MessageFrameIdentity.of(messages: merged, engineRevision: mergedRevision),
                        for: key.storeSlot
                    )
                    let confirmsCache = takeSeedUnconfirmed(for: key.storeSlot)
                        || isAwaitingCacheSyncConfirm(for: key.storeSlot)
                    let previous = publishedFrame(for: key.storeSlot)
                    if let previous, previous == merged, !awaitingCache {
                        setPublishedFrame(merged, revision: mergedRevision, for: key.storeSlot)
                        cacheHandle.note(messages: merged)
                        setAwaitingCacheSyncConfirm(false, for: key.storeSlot)
                        yield(.cacheSyncConfirmed)
                        setHealth(.healthy, for: key)
                    } else {
                        publishMessages(merged, false)
                        if confirmsCache {
                            // A committed page confirms the cache whichever way it was published.
                            yield(.cacheSyncConfirmed)
                            setHealth(.healthy, for: key)
                        }
                    }
                }
                resetDiscardStreak(for: key.storeSlot)
                DiagnosticLog.info(
                    .chat,
                    "fullReload session=\(key.sessionID) reason=\(StoreRefreshReason.initialSubscribe) count=\(merged.count) ms=\(elapsedMs(since: started))"
                )
                if needsFollowUpReload, !isFollowUp {
                    // The page is on screen, but a live delta it may lack needs one more page.
                    // A follow-up that is lossy again keeps its page rather than chain.
                    requestFollowUpReload(staging, for: key.storeSlot)
                    return
                }
                _ = staging.completeAuthorityWindow(.accepted)
                scheduleBackfill(key: key, stillCurrent: runIsCurrent) { publishMessages($0, false) }
                clearTransportChrome(for: key)
                recordTranscriptFreshness(for: key)
                lock.lock()
                lastLoadErrorBySlot.removeValue(forKey: key.storeSlot)
                lock.unlock()
            } catch {
                _ = staging.completeAuthorityWindow(.failed)
                lock.lock()
                lastLoadErrorBySlot[key.storeSlot] = error
                lock.unlock()
                yield(.loadFailed(error))
                throw error
            }
        }

        // Registered, but not visible until the cache seed is painted, so a painted key gets its
        // lease head start and the first load never races the seed.
        let registration = syncCoordinator.register(key: projection, loader: loadTail)
        syncCoordinator.invalidate(projection)
        let chromeTask = Task { [weak self] in
            guard let self else { return }
            for await state in self.syncCoordinator.observe(projection) {
                guard self.observationStillCurrent(key: key, startedGeneration: startedGeneration) else { return }
                self.applyCoordinatorHealth(state, for: key)
            }
        }
        // A dropped stream or a lost path leaves the key Fresh (#1263) but the transcript may
        // fall behind: show the transport chrome until the next tail load lands. Subscribed here,
        // before the task starts, so a drop or path loss right after the open is not missed.
        let connectionStates = eventStream.connectionStateUpdates()
        let pathSignals = worldSignals.signals()
        let transportTask = Task { [weak self] in
            guard let self else { return }
            await withTaskGroup(of: Void.self) { group in
                group.addTask {
                    for await state in connectionStates {
                        guard self.observationStillCurrent(key: key, startedGeneration: startedGeneration) else { return }
                        if state == .disconnected || state == .reconnecting {
                            self.showTransportChrome(for: key)
                        }
                    }
                }
                group.addTask {
                    for await signal in pathSignals where signal == .pathLost {
                        guard self.observationStillCurrent(key: key, startedGeneration: startedGeneration) else { return }
                        self.showTransportChrome(for: key)
                    }
                }
            }
        }
        defer {
            producer.cancel()
            chromeTask.cancel()
            transportTask.cancel()
            if runIsCurrent() {
                cancelBackfill(for: key.storeSlot)
            }
            staging.finish()
            syncCoordinator.visible(projection, false)
            syncCoordinator.unregister(registration)
            if runIsCurrent() {
                closeMessageCacheHandle(for: key)
            }
        }

        if let seeded = await cacheHandle.seed() {
            let seedRevision = store.revision(sessionID: key.storeSlot)
            _ = store.replaceAllIfRevision(
                sessionID: key.storeSlot,
                messages: seeded,
                expectedRevision: seedRevision
            )
            ResumeTiming.shared.markCachePainted()
            publishStoreFrame(for: key.storeSlot) { seededMerged, _ in publishMessages(seededMerged, true) }
        }
        syncCoordinator.visible(projection, true)

        // Returns after the tail commit: the event loop below starts at once, and a split-turn
        // backfill runs beside it as background work.
        await syncCoordinator.ensureFresh(projection)
        lock.lock()
        let coordinatorFailed = lastLoadErrorBySlot[key.storeSlot] != nil
        lock.unlock()
        if frameIdentity(for: key.storeSlot) == nil, publishedFrame(for: key.storeSlot) == nil, !coordinatorFailed {
            // The coordinator could not attempt REST (stopped, path lost): one direct read so
            // the screen gets a frame or an error rather than nothing.
            try? await loadTail()
        }

        await runEventRefreshLoop(
            key: key,
            staging: staging,
            publishMessages: { publishMessages($0, false) },
            confirmCacheSync: confirmCacheSyncIfAwaiting,
            projection: projection
        )
    }

    private func openMessageCacheHandle(for key: MessageSessionKey) -> any SessionMessageCacheHandle {
        lock.lock()
        defer { lock.unlock() }
        if let existing = messageCacheHandles[key] {
            return existing
        }
        let handle = sessionCache.openMessages(sessionID: key.sessionID, worktree: key.directory)
        messageCacheHandles[key] = handle
        return handle
    }

    private func closeMessageCacheHandle(for key: MessageSessionKey) {
        lock.lock()
        let handle = messageCacheHandles.removeValue(forKey: key)
        lock.unlock()
        handle?.close()
    }

    private enum ReloadResult {
        case accepted([Message])
        case discarded([Message])
        case failure(Error)
    }

    private func fetchMessages(
        sessionID: String,
        directory: String?,
        reason: String
    ) async throws -> [Message] {
        try await fetchTailPage(sessionID: sessionID, directory: directory, reason: reason).messages
    }

    private func fetchHistoryPage(
        sessionID: String,
        directory: String?,
        query: MessageHistoryQuery,
        reason: String
    ) async throws -> MessageHistoryPage {
        lock.lock()
        restAttempts.append(reason)
        lock.unlock()
        return try await listMessagePage(sessionID, directory, query)
    }

    private func fetchTailPage(
        sessionID: String,
        directory: String?,
        reason: String
    ) async throws -> MessageHistoryPage {
        try await fetchHistoryPage(
            sessionID: sessionID,
            directory: directory,
            query: .newest(limit: MessageHistoryPaging.tailLimit),
            reason: reason
        )
    }

    /// Starts the split-turn backfill as P3 background work owned by the observation. Live
    /// events keep applying meanwhile (`prependOlderIfRevision` is revision-guarded).
    private func scheduleBackfill(
        key: MessageSessionKey,
        stillCurrent: @escaping @Sendable () -> Bool,
        publishMessages: @escaping @Sendable ([Message]) -> Void
    ) {
        guard MessageHistoryMerge.beginsMidTurn(store.messages(sessionID: key.storeSlot)) else {
            ResumeTiming.shared.markBackfillDone()
            return
        }
        let slot = key.storeSlot
        let coordinator = syncCoordinator
        let task = Task.detached { [weak self] in
            _ = await coordinator.runBackground {
                guard let self else { return }
                await self.backfillSplitTurnIfNeeded(key: key, stillCurrent: stillCurrent, publishMessages: publishMessages)
                try Task.checkCancellation()
            }
            ResumeTiming.shared.markBackfillDone()
        }
        lock.lock()
        let previous = backfillBySlot.updateValue(task, forKey: slot)
        lock.unlock()
        previous?.cancel()
    }

    private func cancelBackfill(for storeSlot: String) {
        lock.lock()
        let task = backfillBySlot.removeValue(forKey: storeSlot)
        lock.unlock()
        task?.cancel()
    }

    /// Prefetch (#1263): writes a short tail of a session nobody has open to the Session Cache,
    /// unless the cache is already at least as new. Run as P3 work by ``TranscriptPrefetcher``.
    ///
    /// Freshness is the session `updatedAt` the cached transcript was fetched against (recorded
    /// also for an empty transcript), not its last message's time: on v1 `time.updated` trails
    /// the last message, so a message-time check never matched and every start re-fetched.
    func prefetchTail(session: Session, directory: String) async throws {
        guard !retainsTranscript(sessionID: session.id, directory: directory) else { return }
        let fetchedAgainst = await sessionCache.seedTranscriptFreshness(sessionID: session.id, worktree: directory)
        if TranscriptPrefetchPolicy.isFresh(fetchedAgainst: fetchedAgainst, session: session) { return }
        let page = try await fetchHistoryPage(
            sessionID: session.id,
            directory: directory.isEmpty ? nil : directory,
            query: .newest(limit: MessageHistoryPaging.prefetchLimit),
            reason: "prefetch"
        )
        try Task.checkCancellation()
        guard !retainsTranscript(sessionID: session.id, directory: directory) else { return }
        if !page.messages.isEmpty {
            let handle = sessionCache.openMessages(sessionID: session.id, worktree: directory)
            handle.note(messages: page.messages)
            await handle.flush()
            handle.close()
        }
        if let updated = session.updatedAtEpochMs {
            await sessionCache.rememberTranscriptFreshness(sessionID: session.id, worktree: directory, updatedAtEpochMs: updated)
        }
    }

    /// An authoritative tail load wrote this transcript: record the session `updatedAt` it is
    /// current with, so prefetch does not read it again (#1263). Unknown sessions are skipped.
    private func recordTranscriptFreshness(for key: MessageSessionKey) {
        guard let updated = knownSessionUpdatedAt(key.sessionID) else { return }
        let cache = sessionCache
        Task.detached {
            await cache.rememberTranscriptFreshness(
                sessionID: key.sessionID,
                worktree: key.directory,
                updatedAtEpochMs: updated
            )
        }
    }

    /// Test seam: waits for the slot's background backfill, if one runs.
    func awaitBackfill(sessionID: String, directory: String?) async {
        let slot = sessionKey(sessionID: sessionID, directory: directory).storeSlot
        lock.lock()
        let task = backfillBySlot[slot]
        lock.unlock()
        await task?.value
    }

    /// Two-step first paint: with nothing cached, a short newest page paints first; the caller
    /// then reads the authoritative tail. The short page sets no history window, so load more
    /// starts from the full tail's cursor.
    private enum FirstFrame {
        case notPainted
        case painted
        /// Painted, and the page held fewer than its limit: the whole tail.
        case complete(MessageHistoryPage)
    }

    private func paintFirstFrame(
        key: MessageSessionKey,
        runIsCurrent: @Sendable () -> Bool,
        publishMessages: @escaping @Sendable ([Message]) -> Void
    ) async -> FirstFrame {
        let directory = key.directory.isEmpty ? nil : key.directory
        guard let page = try? await fetchHistoryPage(
            sessionID: key.sessionID,
            directory: directory,
            query: .newest(limit: MessageHistoryPaging.firstFrameLimit),
            reason: "first-frame"
        ), runIsCurrent() else { return .notPainted }
        let revision = store.revision(sessionID: key.storeSlot)
        guard store.messages(sessionID: key.storeSlot).isEmpty else { return .notPainted }
        if !page.messages.isEmpty {
            guard store.replaceAllIfRevision(sessionID: key.storeSlot, messages: page.messages, expectedRevision: revision)
            else { return .notPainted }
        }
        publishStoreFrame(for: key.storeSlot) { messages, _ in publishMessages(messages) }
        return page.messages.count < MessageHistoryPaging.firstFrameLimit ? .complete(page) : .painted
    }

    private func backfillSplitTurnIfNeeded(
        key: MessageSessionKey,
        stillCurrent: @Sendable () -> Bool = { true },
        publishMessages: @escaping @Sendable ([Message]) -> Void
    ) async {
        let directory = key.directory.isEmpty ? nil : key.directory
        var extra = 0
        while extra < MessageHistoryPaging.maxSplitTurnBackfillPages, !Task.isCancelled {
            let local = store.messages(sessionID: key.storeSlot)
            guard MessageHistoryMerge.beginsMidTurn(local) else { return }
            lock.lock()
            let hasOlder = hasOlderBySlot[key.storeSlot] ?? false
            let cursor = olderCursorBySlot[key.storeSlot]
            lock.unlock()
            guard hasOlder, let cursor else { return }
            do {
                let older = try await fetchHistoryPage(
                    sessionID: key.sessionID,
                    directory: directory,
                    query: .older(cursor: cursor, limit: MessageHistoryPaging.splitTurnPageLimit),
                    reason: "split-turn"
                )
                if older.messages.isEmpty || !stillCurrent() || Task.isCancelled { return }
                var applied = false
                while !applied {
                    applied = store.prependOlderIfRevision(
                        sessionID: key.storeSlot,
                        older: older.messages,
                        expectedRevision: store.revision(sessionID: key.storeSlot)
                    )
                }
                rememberWindow(older, for: key.storeSlot, update: .replace)
                let merged = publishStoreFrame(for: key.storeSlot) { merged, revision in
                    setPublishedFrame(merged, revision: revision, for: key.storeSlot)
                    setIdentity(MessageFrameIdentity.of(messages: merged, engineRevision: revision), for: key.storeSlot)
                    publishMessages(merged)
                }
                DiagnosticLog.info(
                    .chat,
                    "splitTurnBackfill session=\(key.sessionID) extra=\(extra + 1) count=\(merged.count)"
                )
                extra += 1
            } catch {
                DiagnosticLog.warning(.chat, "splitTurnBackfill failed session=\(key.sessionID)")
                return
            }
        }
    }

    private enum HistoryWindowUpdate {
        case replace
        case preserveExisting
    }

    private func rememberTailWindow(_ page: MessageHistoryPage, for storeSlot: String) {
        let local = store.messages(sessionID: storeSlot)
        let isReset = !page.messages.isEmpty && !MessageHistoryMerge.hasOverlap(local: local, tail: page.messages)
        rememberWindow(page, for: storeSlot, update: isReset ? .replace : .preserveExisting)
    }

    private func rememberWindow(
        _ page: MessageHistoryPage,
        for storeSlot: String,
        update: HistoryWindowUpdate
    ) {
        lock.lock()
        defer { lock.unlock() }
        if update == .preserveExisting, hasOlderBySlot[storeSlot] != nil {
            return
        }
        if let cursor = page.olderCursor {
            olderCursorBySlot[storeSlot] = cursor
        } else {
            olderCursorBySlot.removeValue(forKey: storeSlot)
        }
        hasOlderBySlot[storeSlot] = page.hasOlder
    }

    private func beginLiveEdits(for storeSlot: String) -> UUID {
        let token = UUID()
        lock.lock()
        windowEditsBySlot[storeSlot, default: [:]][token] = MessageLiveEdits()
        lock.unlock()
        return token
    }

    private func liveEdits(for storeSlot: String, window: UUID) -> MessageLiveEdits {
        lock.lock()
        defer { lock.unlock() }
        return windowEditsBySlot[storeSlot]?[window] ?? MessageLiveEdits()
    }

    private func endLiveEdits(for storeSlot: String, window: UUID) {
        lock.lock()
        windowEditsBySlot[storeSlot]?.removeValue(forKey: window)
        if windowEditsBySlot[storeSlot]?.isEmpty == true {
            windowEditsBySlot.removeValue(forKey: storeSlot)
        }
        lock.unlock()
    }

    /// Notes an edit from this session's stream in every window open for it. Called before the
    /// edit reaches the store (see `commitTail`).
    private func noteLiveEdit(for storeSlot: String, _ note: (inout MessageLiveEdits) -> Void) {
        lock.lock()
        if var windows = windowEditsBySlot[storeSlot] {
            for token in Array(windows.keys) {
                note(&windows[token]!)
            }
            windowEditsBySlot[storeSlot] = windows
        }
        lock.unlock()
    }

    /// Notes a part edit, with the part's shown text before each window's first edit to it.
    private func noteLivePart(for storeSlot: String, messageID: String, partID: String) {
        lock.lock()
        let isNew = windowEditsBySlot[storeSlot]?.values.contains {
            $0.isNewPart(messageID: messageID, partID: partID)
        } ?? false
        lock.unlock()
        let base: String? = isNew
            ? store.message(sessionID: storeSlot, messageID: messageID)?.parts.lazy.compactMap { part -> String? in
                switch part {
                case .text(let text) where text.id == partID: text.text
                case .reasoning(let reasoning) where reasoning.id == partID: reasoning.text
                default: nil
                }
            }.first
            : nil
        noteLiveEdit(for: storeSlot) { $0.notePart(messageID: messageID, partID: partID, baseText: base) }
    }

    /// Ends a page's window and wakes the event loop to reload, even when this load ran on the
    /// coordinator while the loop was parked (#1203). Queued events are kept: the reload applies
    /// them, so the live copy it reconciles has no gaps. With `afterMs`, the wake waits that long
    /// first; a load that starts meanwhile takes over as the follow-up and cancels it.
    private func requestFollowUpReload(_ staging: MessageEventStaging, for storeSlot: String, afterMs delay: Int = 0) {
        _ = staging.completeAuthorityWindow(.followUp)
        let recoveryDelay = self.recoveryDelay
        lock.lock()
        followUpPendingBySlot.insert(storeSlot)
        let replaced = followUpWakeBySlot.removeValue(forKey: storeSlot)
        if delay > 0 {
            followUpWakeBySlot[storeSlot] = Task {
                await recoveryDelay(delay)
                guard !Task.isCancelled else { return }
                staging.requestRecoveryKeepingQueue()
            }
        }
        lock.unlock()
        replaced?.cancel()
        if delay <= 0 {
            staging.requestRecoveryKeepingQueue()
        }
    }

    private func noteDiscard(for storeSlot: String) -> Int {
        lock.lock()
        defer { lock.unlock() }
        let streak = (discardStreakBySlot[storeSlot] ?? 0) + 1
        discardStreakBySlot[storeSlot] = streak
        return streak
    }

    private func resetDiscardStreak(for storeSlot: String) {
        lock.lock()
        discardStreakBySlot.removeValue(forKey: storeSlot)
        lock.unlock()
    }

    private func takeSeedUnconfirmed(for storeSlot: String) -> Bool {
        lock.lock()
        defer { lock.unlock() }
        return seedUnconfirmedSlots.remove(storeSlot) != nil
    }

    /// Takes the slot's follow-up: the load starting now is it, so a wake still waiting out its
    /// backoff is no longer needed.
    private func takeFollowUp(for storeSlot: String) -> Bool {
        lock.lock()
        let wake = followUpWakeBySlot.removeValue(forKey: storeSlot)
        let isFollowUp = followUpPendingBySlot.remove(storeSlot) != nil
        lock.unlock()
        wake?.cancel()
        return isFollowUp
    }

    private enum LiveCommitOutcome {
        case committed
        /// Committed, but a follow-up reload must settle a live delta the page may have lost.
        case committedNeedsReload
        /// Not committed: a follow-up reload must settle the transcript.
        case discarded
    }

    /// Commits a REST page underneath the edits the session's own stream made while the page
    /// was in flight (#1203). The merge is recomputed from the current store on every attempt,
    /// so a write that lands in between only costs a retry.
    private func commitTail(_ page: [Message], sessionID: String, window: UUID) -> LiveCommitOutcome {
        for attempt in 0..<8 {
            // Read in this order. Edits are noted before they reach the store, so every edit
            // already in `revision` is in `edits`; a later one fails the commit and is picked
            // up on the retry.
            let revision = store.revision(sessionID: sessionID)
            let edits = liveEdits(for: sessionID, window: window)
            guard !edits.requiresReload else { return .discarded }
            let local = store.messages(sessionID: sessionID)
            // Rows the stream edited are reconciled part by part; only the rest may make the
            // page look behind the store (then the store is ahead and stays).
            let untouchedLocal = local.filter { !edits.messageIDs.contains($0.id) }
            let untouchedPage = page.filter { !edits.messageIDs.contains($0.id) }
            guard MessageHistoryMerge.shouldAcceptTail(remote: untouchedPage, local: untouchedLocal) else {
                return .committed
            }
            let merged = MessageHistoryMerge.reconcileTail(local: local, tail: page, edits: edits)
            liveCommitObserver?(.attempt(attempt))
            switch store.mergeAuthoritativeIfRevision(
                sessionID: sessionID,
                messages: merged,
                expectedRevision: revision,
                preserving: edits
            ) {
            case .revisionChanged:
                continue
            case .merged:
                liveCommitObserver?(.merged)
                return .committed
            case .mergedLosingLiveText:
                liveCommitObserver?(.merged)
                return .committedNeedsReload
            }
        }
        return .discarded
    }

    /// Reads the store's transcript and hands it to `publish` under the publish lock, the lock the
    /// event loop holds while it builds a live frame on the published one (#1203). Every place
    /// that records or emits the published frame goes through here or holds that lock, so a
    /// live frame either goes out first and is replaced, or builds on this one. `publish` must
    /// not take the publish lock again.
    @discardableResult
    private func publishStoreFrame(
        for storeSlot: String,
        _ publish: ([Message], UInt64) -> Void
    ) -> [Message] {
        liveCommitObserver?(.publishing)
        publishLock.lock()
        let (messages, revision) = consistentFrame(for: storeSlot)
        publish(messages, revision)
        publishLock.unlock()
        liveCommitObserver?(.published)
        return messages
    }

    /// The store's transcript and the revision it belongs to, read without a write in between.
    private func consistentFrame(for storeSlot: String) -> (messages: [Message], revision: UInt64) {
        while true {
            let revision = store.revision(sessionID: storeSlot)
            let messages = store.messages(sessionID: storeSlot)
            if store.revision(sessionID: storeSlot) == revision { return (messages, revision) }
        }
    }

    /// Test-only: how many of this session's events its running loop has staged so far.
    func stagedEventCount(sessionID: String, directory: String?) -> Int {
        let key = sessionKey(sessionID: sessionID, directory: directory)
        lock.lock()
        defer { lock.unlock() }
        return stagingByKey[key]?.acceptedCount ?? 0
    }

    private func applyTailMessages(
        sessionID: String,
        tail: [Message],
        expectedRevision: UInt64,
        mergeExisting: Bool
    ) -> Bool {
        let local = store.messages(sessionID: sessionID)
        guard MessageHistoryMerge.shouldAcceptTail(remote: tail, local: local) else {
            return false
        }
        let merged = MessageHistoryMerge.applyTail(local: local, tail: tail)
        if mergeExisting {
            return store.mergeAuthoritativeIfRevision(
                sessionID: sessionID,
                messages: merged,
                expectedRevision: expectedRevision
            )
        }
        return store.replaceAllIfRevision(
            sessionID: sessionID,
            messages: merged,
            expectedRevision: expectedRevision
        )
    }

    private func fullReloadResult(
        key: MessageSessionKey,
        reason: String,
        mergeExisting: Bool = false,
        beforeCommit: @escaping @Sendable () async -> Void = {}
    ) async -> ReloadResult {
        SessionPerformanceProbe.emit("history_request_started")
        let expectedRevision = store.revision(sessionID: key.storeSlot)
        let directory = key.directory.isEmpty ? nil : key.directory
        let started = Date()
        do {
            let page = try await fetchTailPage(
                sessionID: key.sessionID,
                directory: directory,
                reason: reason
            )
            rememberTailWindow(page, for: key.storeSlot)
            await beforeCommit()
            let applied =
                store.revision(sessionID: key.storeSlot) == expectedRevision &&
                applyTailMessages(
                    sessionID: key.storeSlot,
                    tail: page.messages,
                    expectedRevision: expectedRevision,
                    mergeExisting: mergeExisting
                )
            let merged = publishStoreFrame(for: key.storeSlot) { merged, revision in
                setPublishedFrame(merged, revision: revision, for: key.storeSlot)
                setIdentity(MessageFrameIdentity.of(messages: merged, engineRevision: revision), for: key.storeSlot)
            }
            SessionPerformanceProbe.emit("history_request_finished")
            MessagePipelineProbe.emit(.reducerCommitted)
            DiagnosticLog.info(
                .chat,
                "fullReload session=\(key.sessionID) reason=\(reason) count=\(merged.count) ms=\(elapsedMs(since: started))"
            )
            return applied ? .accepted(merged) : .discarded(merged)
        } catch {
            SessionPerformanceProbe.emit("history_request_finished")
            DiagnosticLog.warning(
                .chat,
                "fullReload failed session=\(key.sessionID) reason=\(reason) ms=\(elapsedMs(since: started))"
            )
            return .failure(error)
        }
    }

    private func resyncTranscript(_ key: MessageSessionKey) async {
        let projection = transcriptKey(key)
        syncCoordinator.invalidate(projection)
        await syncCoordinator.ensureFresh(projection)
    }

    private func fullReloadSilent(
        key: MessageSessionKey,
        reason: String,
        staging: MessageEventStaging?,
        publishMessages: @escaping @Sendable ([Message]) -> Void
    ) async {
        if let staging {
            staging.beginAuthorityWindow()
        }
        switch await fullReloadResult(key: key, reason: reason) {
        case .accepted:
            if let staging {
                _ = staging.completeAuthorityWindow(.accepted)
            }
            publishStoreFrame(for: key.storeSlot) { messages, _ in publishMessages(messages) }
            scheduleBackfill(key: key, stillCurrent: { true }, publishMessages: publishMessages)
        case .discarded:
            if let staging {
                _ = staging.completeAuthorityWindow(.discarded)
            }
            publishStoreFrame(for: key.storeSlot) { messages, _ in publishMessages(messages) }
        case .failure:
            if let staging {
                _ = staging.completeAuthorityWindow(.failed)
            }
        }
    }

    private func runEventRefreshLoop(
        key: MessageSessionKey,
        staging: MessageEventStaging,
        publishMessages: @escaping @Sendable ([Message]) -> Void,
        confirmCacheSync: @escaping @Sendable () -> Void,
        projection: ProjectionKey
    ) async {
        while let item = await staging.dequeue() {
            guard observationStillCurrent(key: key), !Task.isCancelled else { return }
            switch item {
            case .overflow, .recoveryRequired:
                await resyncTranscript(key)
                continue
            case .evaluate:
                continue
            case .event(let event, _):
                if staging.needsAuthoritativeRecovery {
                    await resyncTranscript(key)
                    continue
                }
                MessagePipelineProbe.emit(.eventAccepted)
                await handleStagedEvent(
                    event: event,
                    key: key,
                    staging: staging,
                    publishMessages: publishMessages,
                    confirmCacheSync: confirmCacheSync
                )
            }
        }
        _ = projection
        _ = confirmCacheSync
    }

    private func handleStagedEvent(
        event: OpencodeEvent,
        key: MessageSessionKey,
        staging: MessageEventStaging,
        publishMessages: @escaping @Sendable ([Message]) -> Void,
        confirmCacheSync: @escaping @Sendable () -> Void
    ) async {
        switch event.type {
        case "sse.parse.failed", "stream.reconnected", "server.connected":
            return
        default:
            break
        }

        guard event.sessionID == key.sessionID else { return }

        switch event.type {
        case "message.updated", "message.part.updated", "message.part.delta",
             "message.removed", "message.part.removed", "session.revert.committed", "session.idle":
            noteMessageActivity(for: key.storeSlot)
        default:
            break
        }

        switch event.type {
        case "message.updated":
            handleMessageUpdated(event: event, key: key, publishMessages: publishMessages)
        case "message.part.updated":
            if requiresFullReloadForRestSeededPartUpdate(event: event, key: key) {
                await fullReloadSilent(
                    key: key,
                    reason: "message.part.updated-rest-seeded",
                    staging: staging,
                    publishMessages: publishMessages
                )
                return
            }
            handleMessagePartUpdated(event: event, key: key, publishMessages: publishMessages)
        case "message.part.delta":
            handleMessagePartDelta(event: event, key: key, publishMessages: publishMessages)
        case "message.removed":
            handleMessageRemoved(event: event, key: key, publishMessages: publishMessages)
        case "session.revert.committed":
            if !handleRevertCommitted(event: event, key: key, publishMessages: publishMessages) {
                // The revert point is outside the loaded window: let REST settle it.
                await fullReloadSilent(
                    key: key,
                    reason: "session.revert.committed",
                    staging: staging,
                    publishMessages: publishMessages
                )
            }
        case EventDomainAdapter.messageContextEvent:
            applyMessageContext(event: event, key: key)
        case "message.part.removed":
            if requiresFullReloadForRestSeededPartRemoval(event: event, key: key) {
                await fullReloadSilent(
                    key: key,
                    reason: "message.part.removed-rest-seeded",
                    staging: staging,
                    publishMessages: publishMessages
                )
                return
            }
            handleMessagePartRemoved(event: event, key: key, publishMessages: publishMessages)
        case "session.idle":
            store.finishStreamingText(sessionID: key.storeSlot)
            let recovered = publishStoreFrame(for: key.storeSlot) { recovered, _ in
                if markChanged(key: key, messages: recovered) {
                    publishMessages(recovered)
                }
            }
            guard SessionTranscriptAuthority.lastAssistantNeedsAuthority(recovered) else {
                setHealth(.healthy, for: key)
                return
            }
            await resyncTranscript(key)
            confirmCacheSync()
        default:
            return
        }
    }

    private func applyQueuedIncrementalEvents(
        _ events: [OpencodeEvent],
        key: MessageSessionKey,
        publishMessages: @escaping @Sendable ([Message]) -> Void
    ) async {
        // Same rule as `handleStagedEvent`: only this session's events touch its store.
        // A foreign write here also bumped the revision and dropped the REST tail (#1199).
        for event in events where event.sessionID == key.sessionID {
            switch event.type {
            case "message.updated":
                handleMessageUpdated(event: event, key: key, publishMessages: publishMessages)
            case "message.part.updated":
                handleMessagePartUpdated(event: event, key: key, publishMessages: publishMessages)
            case "message.part.delta":
                handleMessagePartDelta(event: event, key: key, publishMessages: publishMessages)
            case "message.removed":
                handleMessageRemoved(event: event, key: key, publishMessages: publishMessages)
            case "session.revert.committed":
                _ = handleRevertCommitted(event: event, key: key, publishMessages: publishMessages)
            case "message.part.removed":
                handleMessagePartRemoved(event: event, key: key, publishMessages: publishMessages)
            case EventDomainAdapter.messageContextEvent:
                applyMessageContext(event: event, key: key)
            default:
                break
            }
        }
    }

    /// A v2 agent/model switch only changes what later delivered prompts are stamped with.
    private func applyMessageContext(event: OpencodeEvent, key: MessageSessionKey) {
        guard let props = event.rawProperties, let patch = MessageContextPatch.from(props) else { return }
        _ = store.apply(sessionID: key.storeSlot, patch: patch)
    }

    private func handleMessageUpdated(
        event: OpencodeEvent,
        key: MessageSessionKey,
        publishMessages: @escaping @Sendable ([Message]) -> Void
    ) {
        guard let props = event.rawProperties,
              let infoDict = props["info"]?.dictionaryValue
        else { return }
        if let messageID = infoDict["id"]?.stringValue {
            noteLiveEdit(for: key.storeSlot) { $0.noteInfo(messageID: messageID, info: infoDict) }
        }

        guard case .changed(let changeSet) = store.apply(sessionID: key.storeSlot, patch: .infoUpdated(infoDict)) else { return }
        MessagePipelineProbe.emit(.reducerCommitted)
        emitLiveMessages(key: key, changeSet: changeSet, publishMessages: publishMessages)
    }

    private func handleMessagePartUpdated(
        event: OpencodeEvent,
        key: MessageSessionKey,
        publishMessages: @escaping @Sendable ([Message]) -> Void
    ) {
        guard let props = event.rawProperties,
              let partDict = props["part"]?.dictionaryValue
        else { return }
        if let messageID = partDict["messageID"]?.stringValue, let partID = partDict["id"]?.stringValue {
            noteLivePart(for: key.storeSlot, messageID: messageID, partID: partID)
        }

        guard case .changed(let changeSet) = store.apply(
            sessionID: key.storeSlot,
            patch: .partUpdated(part: partDict, delta: props["delta"]?.stringValue)
        ) else { return }
        MessagePipelineProbe.emit(.reducerCommitted)
        emitLiveMessages(key: key, changeSet: changeSet, publishMessages: publishMessages)
    }

    private func handleMessagePartDelta(
        event: OpencodeEvent,
        key: MessageSessionKey,
        publishMessages: @escaping @Sendable ([Message]) -> Void
    ) {
        guard let props = event.rawProperties else { return }
        let field = props["field"]?.stringValue
        guard field == "text" || field == "reasoning" || field == "input" else { return }
        guard let messageID = props["messageID"]?.stringValue,
              let partID = props["partID"]?.stringValue,
              let delta = props["delta"]?.stringValue
        else { return }
        noteLivePart(for: key.storeSlot, messageID: messageID, partID: partID)

        guard case .changed(let changeSet) = store.apply(
            sessionID: key.storeSlot,
            patch: .partDelta(messageID: messageID, partID: partID, delta: delta)
        ) else { return }
        MessagePipelineProbe.emit(.reducerCommitted)
        emitLiveMessages(key: key, changeSet: changeSet, publishMessages: publishMessages)
    }

    private func handleMessageRemoved(
        event: OpencodeEvent,
        key: MessageSessionKey,
        publishMessages: @escaping @Sendable ([Message]) -> Void
    ) {
        guard let messageID = event.rawProperties?["messageID"]?.stringValue else { return }
        // A removal counts even when the store never held the row: an in-flight page may.
        noteLiveEdit(for: key.storeSlot) { $0.noteRemovedMessage(messageID) }
        guard case .changed(let changeSet) = store.apply(sessionID: key.storeSlot, patch: .removed(messageID: messageID)) else { return }
        MessagePipelineProbe.emit(.reducerCommitted)
        emitLiveMessages(key: key, changeSet: changeSet, publishMessages: publishMessages)
    }

    /// Drops the reverted message and everything after it; false when the revert
    /// point is not in the store.
    @discardableResult
    private func handleRevertCommitted(
        event: OpencodeEvent,
        key: MessageSessionKey,
        publishMessages: @escaping @Sendable ([Message]) -> Void
    ) -> Bool {
        guard let messageID = event.rawProperties?["messageID"]?.stringValue else { return true }
        noteLiveEdit(for: key.storeSlot) { $0.noteRevert() }
        guard case .changed(let changeSet) = store.apply(
            sessionID: key.storeSlot,
            patch: .removedFrom(messageID: messageID)
        ) else { return false }
        MessagePipelineProbe.emit(.reducerCommitted)
        emitLiveMessages(key: key, changeSet: changeSet, publishMessages: publishMessages)
        return true
    }

    private func handleMessagePartRemoved(
        event: OpencodeEvent,
        key: MessageSessionKey,
        publishMessages: @escaping @Sendable ([Message]) -> Void
    ) {
        guard let props = event.rawProperties,
              let messageID = props["messageID"]?.stringValue,
              let partID = props["partID"]?.stringValue
        else { return }
        noteLiveEdit(for: key.storeSlot) { $0.noteRemovedPart(messageID: messageID, partID: partID) }

        guard case .changed(let changeSet) = store.apply(
            sessionID: key.storeSlot,
            patch: .partRemoved(messageID: messageID, partID: partID)
        ) else { return }
        MessagePipelineProbe.emit(.reducerCommitted)
        emitLiveMessages(key: key, changeSet: changeSet, publishMessages: publishMessages)
    }

    private func requiresFullReloadForRestSeededPartUpdate(event: OpencodeEvent, key: MessageSessionKey) -> Bool {
        guard let partDict = event.rawProperties?["part"]?.dictionaryValue,
              let messageID = partDict["messageID"]?.stringValue
        else { return false }
        return store.isRestSeededMessage(sessionID: key.storeSlot, messageID: messageID)
    }

    private func requiresFullReloadForRestSeededPartRemoval(event: OpencodeEvent, key: MessageSessionKey) -> Bool {
        guard let messageID = event.rawProperties?["messageID"]?.stringValue else { return false }
        return store.isRestSeededMessage(sessionID: key.storeSlot, messageID: messageID)
    }

    private func emitLiveMessages(
        key: MessageSessionKey,
        changeSet: SessionChangeSet,
        publishMessages: @escaping @Sendable ([Message]) -> Void
    ) {
        // Info-only / empty-slot inserts carry no part, removal, or streaming signal.
        guard store.shouldPublishLive(changeSet) else { return }
        liveCommitObserver?(.liveFraming)
        publishLock.lock()
        let previous = publishedFrame(for: key.storeSlot)
        let frame = store.frameAfterChange(
            sessionID: key.storeSlot,
            changeSet: changeSet,
            previous: previous
        )
        // No whole-history identity gate on the live SSE path.
        publishMessages(frame)
        publishLock.unlock()
        liveCommitObserver?(.livePublished)
    }

    private func markChanged(key: MessageSessionKey, messages: [Message]) -> Bool {
        let identity = MessageFrameIdentity.of(
            messages: messages,
            engineRevision: store.revision(sessionID: key.storeSlot)
        )
        if identity == frameIdentity(for: key.storeSlot) { return false }
        setIdentity(identity, for: key.storeSlot)
        return true
    }

    private func isMissingSessionError(_ error: Error) -> Bool {
        let text = String(describing: error) + " " + error.localizedDescription
        return text.localizedCaseInsensitiveContains("NotFoundError")
            || text.localizedCaseInsensitiveContains("Session not found")
    }

    private func elapsedMs(since start: Date) -> Int {
        Int((Date().timeIntervalSince(start) * 1000).rounded())
    }
}
