import Foundation

/// One foreground sync authority (#1263).
///
/// - REST runs whenever ``canAttemptRest(occupancy:snapshot:pathReady:)`` holds; it never waits
///   for SSE leases. A key with a painted frame waits at most ``SyncPolicy/leaseHeadStartMs`` for
///   the lease that covers it, so the common case needs one read.
/// - A key loaded before its covering lease went live gets one quiet confirm read when it does
///   (``LeaseCoverage``). A lease dropping only unconfirms the keys it covers.
/// - Loads go through ``SyncDispatcher``: priorities, no waves, at most
///   ``SyncPolicy/maxConcurrentLoads`` at once, load groups.
/// - Failures retry on ``SyncRetryBackoff`` while the key is visible; retries pause while the
///   server is unreachable, credentials are rejected, the path is lost or the app is stopped,
///   and wake on lease live, path ready, foreground and manual refresh.
///
/// Lock-protected so SSE and sync work stay off the main actor. The pure rules live in
/// ``LeaseCoverage`` and ``SyncDispatcher``.
nonisolated final class DefaultSyncCoordinator: SyncCoordinator, @unchecked Sendable {
    private let lock = NSLock()
    private let connection: any LiveConnection
    private let worldSignals: any WorldSignals
    private let eventStream: any ForegroundEventStream
    private let clock: any SyncClock
    private let random: any SyncRandom
    private let timing: ResumeTiming
    private let headStartMs: Int

    private var records: [ProjectionKey: KeyRecord] = [:]
    private var registrationOrder: UInt64 = 0
    private var coverage = LeaseCoverage()
    private var dispatcher = SyncDispatcher<SyncWorkID>()
    private var jobs: [UUID: JobRecord] = [:]
    private var cancelledJobs: Set<UUID> = []
    private var focused: ProjectionKey?
    private var focusedAtMs: Int64 = 0
    private var secondaryDeferTask: Task<Void, Never>?
    private var occupancy: StreamOccupancy
    private var connectionState: EventStreamConnectionState
    private var pathLost = false
    /// The timing window the coordinator tracks keys for, and the keys it waits on: visible at
    /// its start, visible since, or named by `openTimingWindow`. Empty means "not settled".
    private var timingWindowID: UInt64?
    private var timingKeys: Set<ProjectionKey> = []
    /// Per load group: when its collect window ends (the first member of an idle group waits
    /// ``SyncPolicy/groupCollectMs`` for siblings registering with it).
    private var groupCollectUntil: [String: Int64] = [:]
    /// The transcript a session-open window settles on, alone.
    private var timingFocusKey: ProjectionKey?
    /// The session-open window whose tail is Fresh and is waiting for its first painted frame.
    private var framePaintWaitWindowID: UInt64?
    private var everLiveTargets: Set<String> = []
    private var lastParseResyncMs: [String: Int64] = [:]
    /// The parse-failure throttle key for a failure with no source lease (Android `ALL_TARGETS`).
    private static let allTargets = "*"
    private var collectors: [Task<Void, Never>] = []
    private var idleWaiters: [(priority: SyncPriority, continuation: CheckedContinuation<Void, Never>)] = []
    private var _profileGeneration: UInt64 = 0

    var profileGeneration: UInt64 {
        lock.withLock { _profileGeneration }
    }

    init(
        connection: any LiveConnection,
        worldSignals: any WorldSignals,
        eventStream: any ForegroundEventStream,
        clock: any SyncClock = SystemSyncClock(),
        random: any SyncRandom = SystemSyncRandom(),
        timing: ResumeTiming = .shared,
        headStartMs: Int = SyncPolicy.leaseHeadStartMs
    ) {
        self.connection = connection
        self.worldSignals = worldSignals
        self.eventStream = eventStream
        self.clock = clock
        self.random = random
        self.timing = timing
        self.headStartMs = headStartMs
        occupancy = worldSignals.occupancy
        let snapshot = connection.snapshot
        connectionState = snapshot.connectionState
        _ = coverage.update(required: snapshot.requiredTargets, live: snapshot.liveTargets)
        everLiveTargets = coverage.liveTargets
        startCollectors()
    }

    deinit {
        let (tasks, records, jobs, deferTask) = lock.withLock {
            (collectors, Array(self.records.values), Array(self.jobs.values), secondaryDeferTask)
        }
        tasks.forEach { $0.cancel() }
        deferTask?.cancel()
        for record in records {
            record.retryTask?.cancel()
            record.loadTask?.cancel()
            record.headStartTask?.cancel()
        }
        jobs.forEach { $0.task?.cancel() }
    }

    // MARK: Registration

    func beginProfileSwitch(generation: UInt64) {
        var effects = Effects()
        lock.lock()
        _profileGeneration = generation
        focused = nil
        dispatcher.reset()
        coverage.forgetAllLoads()
        // Another server: its leases were never live here, and its parse failures are its own.
        everLiveTargets.removeAll()
        lastParseResyncMs.removeAll()
        for key in Array(records.keys) {
            guard var record = records[key] else { continue }
            record.staleSerial &+= 1
            record.cancelTimers()
            record.loadTask?.cancel()
            record.loadTask = nil
            record.loadToken = nil
            record.phase = .idle
            record.retryAttempt = 0
            record.clearRequests()
            record.manualPending = false
            record.pendingQuiet = false
            record.confirmRetry = false
            record.awaitingWake = false
            record.terminal = false
            record.state = .stale
            effects.take(from: &record, result: .failure(CancellationError()))
            records[key] = record
            publishStateLocked(key, .stale)
        }
        for (id, job) in jobs {
            job.task?.cancel()
            effects.jobs.append((job.continuation, .preempted))
            jobs.removeValue(forKey: id)
        }
        lock.unlock()
        effects.run()
    }

    func register(
        key: ProjectionKey,
        spec: LoadSpec,
        loader: @escaping @Sendable () async throws -> Void
    ) -> SyncRegistration {
        let id = UUID()
        var effects = Effects()
        lock.lock()
        if var existing = records[key] {
            existing.loader = loader
            existing.spec = spec
            existing.registrationID = id
            records[key] = existing
        } else {
            registrationOrder &+= 1
            records[key] = KeyRecord(loader: loader, spec: spec, registrationID: id, order: registrationOrder)
            publishStateLocked(key, .stale)
            pumpLocked(&effects)
        }
        lock.unlock()
        effects.run()
        return SyncRegistration(id: id, key: key)
    }

    /// Cancels the key's load (cancellation is not a failure), timers and waiters.
    func unregister(_ registration: SyncRegistration) {
        var effects = Effects()
        lock.lock()
        guard var record = records[registration.key], record.registrationID == registration.id else {
            lock.unlock()
            return
        }
        record.cancelTimers()
        record.loadTask?.cancel()
        dispatcher.remove(.key(registration.key))
        effects.take(from: &record, result: .failure(CancellationError()))
        let continuations = Array(record.stateContinuations.values)
        records.removeValue(forKey: registration.key)
        coverage.forget(registration.key)
        timingKeys.remove(registration.key)
        if focused == registration.key {
            focused = nil
        }
        pumpLocked(&effects)
        lock.unlock()
        effects.run()
        continuations.forEach { $0.finish() }
    }

    func observe(_ key: ProjectionKey) -> AsyncStream<ProjectionState> {
        let id = UUID()
        return AsyncStream { continuation in
            lock.lock()
            let current = records[key]?.state ?? .stale
            if records[key] != nil {
                records[key]?.stateContinuations[id] = continuation
            }
            // Yield under the lock so a concurrent publish can't overtake this first value.
            continuation.yield(current)
            lock.unlock()
            continuation.onTermination = { [weak self] _ in
                guard let self else { return }
                self.lock.withLock { _ = self.records[key]?.stateContinuations.removeValue(forKey: id) }
            }
        }
    }

    /// The key's published state (tests and diagnostics).
    func state(of key: ProjectionKey) -> ProjectionState? {
        lock.withLock { records[key]?.state }
    }

    // MARK: Requests

    func ensureFresh(_ key: ProjectionKey) async {
        await withCheckedContinuation { (continuation: CheckedContinuation<Void, Never>) in
            var effects = Effects()
            lock.lock()
            let waits = ensureFreshLocked(key, &effects)
            if waits {
                records[key]?.waiters.append(continuation)
            }
            lock.unlock()
            effects.run()
            if !waits {
                continuation.resume()
            }
        }
    }

    /// Schedules a load of a stale key. True when the caller should wait for it.
    private func ensureFreshLocked(_ key: ProjectionKey, _ effects: inout Effects) -> Bool {
        guard var record = records[key] else { return false }
        if record.phase != .idle {
            // A quiet confirm read of a fresh key has nothing to wait for.
            return !(record.state == .fresh && record.phase == .running && record.runningQuiet)
        }
        guard record.state != .fresh else { return false }
        guard canAttemptRestLocked() else { return false }
        // An explicit request runs now, ahead of any backoff (the attempt count stays).
        record.retryTask?.cancel()
        record.retryTask = nil
        record.awaitingWake = false
        record.terminal = false
        record.requested = true
        records[key] = record
        pumpLocked(&effects)
        return records[key]?.phase != .idle
    }

    func refresh(_ key: ProjectionKey) async -> Result<Void, any Error> {
        await withCheckedContinuation { (continuation: CheckedContinuation<Result<Void, any Error>, Never>) in
            var effects = Effects()
            lock.lock()
            guard var record = records[key] else {
                lock.unlock()
                continuation.resume(returning: .failure(SyncRefreshError.notRegistered))
                return
            }
            // A load already in flight no longer counts: the refresh reads again after it.
            record.staleSerial &+= 1
            record.retryTask?.cancel()
            record.retryTask = nil
            record.retryAttempt = 0
            record.awaitingWake = false
            record.terminal = false
            record.manualPending = true
            if record.phase == .headStart {
                record.headStartTask?.cancel()
                record.headStartTask = nil
                record.phase = .idle
            }
            if record.phase == .queued {
                dispatcher.reprioritize(.key(key), to: .interactive)
            }
            if record.state == .fresh {
                record.state = .stale
                publishStateLocked(key, .stale)
            }
            record.manualWaiters.append(continuation)
            records[key] = record
            pumpLocked(&effects)
            lock.unlock()
            effects.run()
        }
    }

    func invalidate(_ key: ProjectionKey?) {
        var effects = Effects()
        lock.lock()
        invalidateLocked(key)
        pumpLocked(&effects)
        lock.unlock()
        effects.run()
    }

    private func invalidateLocked(_ key: ProjectionKey?) {
        let keys: [ProjectionKey] = key.map { records[$0] == nil ? [] : [$0] } ?? Array(records.keys)
        for item in keys {
            guard var record = records[item] else { continue }
            record.staleSerial &+= 1
            record.retryTask?.cancel()
            record.retryTask = nil
            record.retryAttempt = 0
            record.awaitingWake = false
            record.terminal = false
            if record.phase == .running {
                record.rerun = true
            }
            record.state = .stale
            records[item] = record
            publishStateLocked(item, .stale)
        }
    }

    func markFocused(_ sessionKey: ProjectionKey?) {
        var effects = Effects()
        lock.lock()
        let previous = focused
        if let sessionKey, case .transcript = sessionKey {
            focused = sessionKey
        } else {
            focused = nil
        }
        focusedAtMs = clock.nowMs()
        if let previous, previous != focused {
            dispatcher.reprioritize(.key(previous), to: priorityLocked(previous, manual: false))
        }
        if let focused {
            dispatcher.reprioritize(.key(focused), to: .interactive)
        }
        pumpLocked(&effects)
        lock.unlock()
        effects.run()
    }

    func markPainted(_ key: ProjectionKey) {
        var effects = Effects()
        lock.lock()
        records[key]?.painted = true
        if key == focused {
            pumpLocked(&effects)
        }
        lock.unlock()
        effects.run()
    }

    func visible(_ key: ProjectionKey, _ isVisible: Bool) {
        var effects = Effects()
        lock.lock()
        guard var record = records[key] else {
            lock.unlock()
            return
        }
        record.visibleCount = isVisible ? record.visibleCount + 1 : max(0, record.visibleCount - 1)
        records[key] = record
        if isVisible {
            pumpLocked(&effects)
        }
        lock.unlock()
        effects.run()
    }

    func runBackground(_ work: @escaping @Sendable () async throws -> Void) async -> BackgroundOutcome {
        let id = UUID()
        return await withTaskCancellationHandler {
            await withCheckedContinuation { (continuation: CheckedContinuation<BackgroundOutcome, Never>) in
                var effects = Effects()
                lock.lock()
                if cancelledJobs.remove(id) != nil {
                    lock.unlock()
                    continuation.resume(returning: .preempted)
                    return
                }
                jobs[id] = JobRecord(work: work, continuation: continuation)
                dispatcher.enqueue(.job(id), priority: .background)
                pumpLocked(&effects)
                lock.unlock()
                effects.run()
            }
        } onCancel: {
            var effects = Effects()
            lock.lock()
            if let job = jobs[id] {
                if let task = job.task {
                    task.cancel()
                } else {
                    dispatcher.remove(.job(id))
                    jobs.removeValue(forKey: id)
                    effects.jobs.append((job.continuation, .preempted))
                }
            } else {
                cancelledJobs.insert(id)
            }
            lock.unlock()
            effects.run()
        }
    }

    func hasPendingWork(atOrAbove priority: SyncPriority) -> Bool {
        lock.withLock { hasWorkLocked(atOrAbove: priority) }
    }

    /// Queued or running work at `priority` or more urgent, or a key of that priority waiting
    /// out its lease head start (it loads in a moment: background work must not go first).
    private func hasWorkLocked(atOrAbove priority: SyncPriority) -> Bool {
        if dispatcher.hasWork(atOrAbove: priority) { return true }
        return records.contains { key, record in
            record.phase == .headStart && priorityLocked(key, manual: false) <= priority
        }
    }

    func waitForIdle(atOrAbove priority: SyncPriority) async {
        await withCheckedContinuation { (continuation: CheckedContinuation<Void, Never>) in
            lock.lock()
            if hasWorkLocked(atOrAbove: priority) {
                idleWaiters.append((priority, continuation))
                lock.unlock()
            } else {
                lock.unlock()
                continuation.resume()
            }
        }
    }

    // MARK: Signals

    private func startCollectors() {
        let connection = connection
        let worldSignals = worldSignals
        let eventStream = eventStream
        collectors.append(Task.detached { [weak self] in
            for await state in connection.connectionStateUpdates() {
                self?.onConnectionState(state)
            }
        })
        collectors.append(Task.detached { [weak self] in
            for await snapshot in connection.snapshotUpdates() {
                self?.onSnapshot(snapshot)
            }
        })
        collectors.append(Task.detached { [weak self] in
            for await occupancy in worldSignals.occupancyUpdates() {
                self?.onOccupancy(occupancy)
            }
        })
        collectors.append(Task.detached { [weak self] in
            for await signal in worldSignals.signals() {
                self?.onWorldSignal(signal)
            }
        })
        collectors.append(Task.detached { [weak self] in
            for await event in eventStream.events() {
                self?.onEvent(event)
            }
        })
    }

    /// Stream state: retries pause while no protocol answers or credentials are rejected.
    func onConnectionState(_ state: EventStreamConnectionState) {
        var effects = Effects()
        lock.lock()
        connectionState = state
        if retriesPausedLocked() {
            pauseRetriesLocked()
        }
        pumpLocked(&effects)
        lock.unlock()
        effects.run()
    }

    /// Per-lease transitions: a lease going live wakes and confirms only the keys it covers; a
    /// lease dropping only unconfirms them.
    func onSnapshot(_ snapshot: LiveConnectionSnapshot) {
        var effects = Effects()
        lock.lock()
        connectionState = snapshot.connectionState
        let transition = coverage.update(required: snapshot.requiredTargets, live: snapshot.liveTargets)
        let now = clock.nowMs()
        timing.markLeases(live: coverage.liveTargets.count, total: snapshot.requiredTargets.count, nowMs: now)
        if transition.wentLive.contains(where: { everLiveTargets.contains($0) }) {
            timing.beginIfIdle(.reconnect, nowMs: now)
        }
        everLiveTargets.formUnion(transition.wentLive)
        // Connected: a lease went live and every required one now is (the first connect too).
        if !transition.wentLive.isEmpty, !coverage.requiredTargets.isEmpty,
           coverage.liveTargets.isSuperset(of: coverage.requiredTargets)
        {
            timing.markConnected(nowMs: now)
        }
        for target in transition.wentLive {
            wakeLocked { [coverage] key in coverage.covers(key, target: target) }
        }
        pumpLocked(&effects)
        lock.unlock()
        effects.run()
    }

    func onOccupancy(_ next: StreamOccupancy) {
        var effects = Effects()
        lock.lock()
        let previous = occupancy
        occupancy = next
        if next == .stopped {
            // Every key is unconfirmed and due; the reads run when the app is back.
            invalidateLocked(nil)
            coverage.forgetAllLoads()
            pauseRetriesLocked()
        } else if previous == .stopped {
            wakeLocked { _ in true }
        }
        pumpLocked(&effects)
        lock.unlock()
        effects.run()
    }

    func onWorldSignal(_ signal: WorldSignal) {
        var effects = Effects()
        lock.lock()
        switch signal {
        case .foreground:
            // Back from Grace: no reads unless a covering lease went silent.
            for target in coverage.liveTargets {
                if let age = connection.lastFrameAgeMs(targetKey: target), age >= SyncPolicy.silenceResyncMs {
                    forceConfirmLocked(coveredBy: target)
                }
            }
            wakeLocked { _ in true }
        case .pathLost:
            // Keys stay Fresh but unconfirmed: one quiet confirm read each when the path is back.
            pathLost = true
            coverage.requireRereadAll()
            // A read still running may answer from before the loss, and its success would stamp
            // the key confirmed again: it confirms once more after it lands (Android confirms
            // a key whose read is in flight at PathReady the same way).
            for (key, var record) in records where record.phase == .running {
                record.confirmAfterRun = true
                records[key] = record
            }
            pauseRetriesLocked()
        case .pathReady:
            pathLost = false
            wakeLocked { _ in true }
        case .profileSwitched:
            focused = nil
            invalidateLocked(nil)
        case .background, .backgroundStop:
            // Occupancy carries these.
            break
        }
        pumpLocked(&effects)
        lock.unlock()
        effects.run()
    }

    func onEvent(_ event: OpencodeEvent) {
        switch event.type {
        case "sse.parse.failed":
            var effects = Effects()
            lock.lock()
            // Same rule as Android: the lease the frame arrived on; without one, every lease.
            let target = event.sourceTarget
            let throttleKey = target ?? Self.allTargets
            let now = clock.nowMs()
            let last = lastParseResyncMs[throttleKey]
            if last == nil || now - last! >= SyncPolicy.parseFailureResyncMinIntervalMs {
                lastParseResyncMs[throttleKey] = now
                forceConfirmLocked(coveredBy: target)
                pumpLocked(&effects)
            }
            lock.unlock()
            effects.run()
        default:
            break
        }
    }

    /// One forced quiet confirm of every visible key the lease covers (nil: every lease), as
    /// Android's `confirmLocked(force = true)`. A key whose read is queued or running confirms
    /// after that read, which may answer from before the cause.
    private func forceConfirmLocked(coveredBy target: String?) {
        for (key, var record) in records
            where record.visibleCount > 0 && (target.map { coverage.covers(key, target: $0) } ?? true)
        {
            switch record.phase {
            case .queued, .running:
                record.confirmAfterRun = true
                records[key] = record
            case .idle, .headStart:
                coverage.requireReread(key)
            }
        }
    }

    // MARK: Scheduling

    private func canAttemptRestLocked() -> Bool {
        canAttemptRest(
            occupancy: occupancy,
            snapshot: LiveConnectionSnapshot(connectionState: connectionState),
            pathReady: !pathLost
        )
    }

    /// No retry timers while the server is unreachable, credentials are rejected, the path is
    /// lost or the app is stopped: this bounds traffic while the server is down.
    private func retriesPausedLocked() -> Bool {
        !canAttemptRestLocked() || connectionState == .disconnected || connectionState == .authFailed
    }

    private func pauseRetriesLocked() {
        for key in Array(records.keys) {
            guard var record = records[key], let retry = record.retryTask else { continue }
            retry.cancel()
            record.retryTask = nil
            record.awaitingWake = true
            records[key] = record
        }
    }

    /// Retries now with the attempt count reset; a head start whose lease is now live ends.
    private func wakeLocked(_ matches: (ProjectionKey) -> Bool) {
        for key in Array(records.keys) where matches(key) {
            guard var record = records[key] else { continue }
            if record.retryTask != nil || record.awaitingWake {
                record.retryTask?.cancel()
                record.retryTask = nil
                record.awaitingWake = false
                record.retryAttempt = 0
            }
            if record.phase == .headStart, coverage.isCovered(key) {
                record.headStartTask?.cancel()
                record.headStartTask = nil
                record.phase = .idle
            }
            records[key] = record
        }
    }

    private func priorityLocked(_ key: ProjectionKey, manual: Bool) -> SyncPriority {
        if manual || key == focused { return .interactive }
        return records[key]?.spec.priority ?? SyncPriority.defaultFor(key, focusedDirectory: focused?.directory)
    }

    /// P2 waits for the focused transcript's first frame, at most ``SyncPolicy/secondaryDeferMaxMs``.
    private func deferSecondaryLocked(now: Int64) -> Bool {
        guard let focused, let record = records[focused], !record.painted else { return false }
        return now - focusedAtMs < Int64(SyncPolicy.secondaryDeferMaxMs)
    }

    /// Queues every due key and starts what the dispatcher allows. Level-triggered: safe to
    /// call after any change.
    private func pumpLocked(_ effects: inout Effects) {
        let restAllowed = canAttemptRestLocked()
        let ordered = records.sorted { $0.value.order < $1.value.order }.map(\.key)
        for key in ordered {
            guard var record = records[key], record.phase == .idle else { continue }
            let manual = record.manualPending
            var quiet = false
            var due = manual
            if !due, restAllowed, !record.terminal, record.retryTask == nil, !record.awaitingWake {
                if record.state != .fresh {
                    due = record.visibleCount > 0 || record.requested || record.rerun
                } else if record.visibleCount > 0, record.confirmRetry || coverage.needsConfirm(key) {
                    due = true
                    quiet = true
                }
            }
            guard due else { continue }
            // A group already starting (queued or collecting) takes this key along: one
            // connection-wide read answers all of them, so its own head start does not apply.
            let joinsGroupStart = record.spec.group.map { group in
                groupCollectUntil[group] != nil || records.contains { other in
                    other.key != key && other.value.spec.group == group && other.value.phase == .queued
                }
            } ?? false
            // Same rule as Android: a painted key waits whenever its covering lease is not live,
            // also before the starting stream published any target (cold start, resume).
            if !manual, !quiet, !joinsGroupStart, record.painted, headStartMs > 0, !record.headStartExpired,
               !coverage.isCovered(key)
            {
                let token = UUID()
                record.phase = .headStart
                record.headStartToken = token
                record.headStartTask = scheduleHeadStart(key, token: token)
                records[key] = record
                continue
            }
            if quiet, !record.confirmRetry {
                coverage.noteConfirmAsked(key)
                timing.countConfirmRead()
            }
            record.confirmRetry = false
            record.pendingQuiet = quiet
            record.phase = .queued
            records[key] = record
            dispatcher.enqueue(.key(key), priority: priorityLocked(key, manual: manual), group: record.spec.group)
            if let group = record.spec.group, !quiet, !manual {
                collectGroupLocked(key, group: group, now: clock.nowMs())
            }
        }
        for victim in dispatcher.preemptionVictims() {
            if case let .job(id) = victim {
                jobs[id]?.task?.cancel()
            }
        }
        let now = clock.nowMs()
        let deferring = deferSecondaryLocked(now: now)
        let collect = groupCollectUntil
        for start in dispatcher.takeStartable(deferSecondary: deferring, groupReady: { group in
            guard let until = collect[group] else { return true }
            return now >= until
        }) {
            for member in start.members {
                startLocked(member, slot: start.slot)
            }
        }
        if deferring, secondaryDeferTask == nil {
            let wait = Int(Int64(SyncPolicy.secondaryDeferMaxMs) - (now - focusedAtMs))
            secondaryDeferTask = Task.detached { [weak self, clock] in
                await clock.sleep(milliseconds: max(0, wait))
                guard let self else { return }
                var effects = Effects()
                self.lock.lock()
                self.secondaryDeferTask = nil
                self.pumpLocked(&effects)
                self.lock.unlock()
                effects.run()
            }
        }
        reportTimingLocked(now: now)
        let idle = idleWaiters.filter { !hasWorkLocked(atOrAbove: $0.priority) }
        if !idle.isEmpty {
            idleWaiters.removeAll { waiter in !hasWorkLocked(atOrAbove: waiter.priority) }
            effects.waiters.append(contentsOf: idle.map(\.continuation))
        }
    }

    /// The caller stores `token` with the task in the key's record.
    /// A grouped key loads with its siblings (same rules as Android): an idle group waits
    /// ``SyncPolicy/groupCollectMs`` for keys registering with it; a start already collecting
    /// keeps its window; a running group has none (its shared read's follow-up answers). Visible
    /// siblings that are not Fresh join the queue now, also one still in its head start.
    private func collectGroupLocked(_ key: ProjectionKey, group: String, now: Int64) {
        let siblings = records.filter { $0.key != key && $0.value.spec.group == group }
        let running = siblings.contains { $0.value.phase == .running }
        let queued = siblings.contains { $0.value.phase == .queued }
        if running {
            groupCollectUntil.removeValue(forKey: group)
        } else if !queued || groupCollectUntil[group] == nil {
            let until = now + Int64(SyncPolicy.groupCollectMs)
            groupCollectUntil[group] = until
            Task.detached { [weak self, clock] in
                await clock.sleep(milliseconds: SyncPolicy.groupCollectMs)
                guard let self else { return }
                var effects = Effects()
                self.lock.lock()
                self.pumpLocked(&effects)
                self.lock.unlock()
                effects.run()
            }
        }
        for (siblingKey, sibling) in siblings {
            guard sibling.visibleCount > 0, sibling.state != .fresh, sibling.retryTask == nil else { continue }
            guard sibling.phase == .idle || sibling.phase == .headStart else { continue }
            var joined = sibling
            joined.headStartTask?.cancel()
            joined.headStartTask = nil
            joined.awaitingWake = false
            joined.pendingQuiet = false
            joined.phase = .queued
            records[siblingKey] = joined
            dispatcher.enqueue(.key(siblingKey), priority: priorityLocked(siblingKey, manual: false), group: group)
        }
    }

    private func scheduleHeadStart(_ key: ProjectionKey, token: UUID) -> Task<Void, Never> {
        let delay = headStartMs
        return Task.detached { [weak self, clock] in
            await clock.sleep(milliseconds: delay)
            guard !Task.isCancelled, let self else { return }
            var effects = Effects()
            self.lock.lock()
            if var record = self.records[key], record.phase == .headStart, record.headStartToken == token {
                record.phase = .idle
                record.headStartTask = nil
                record.headStartExpired = true
                self.records[key] = record
                self.pumpLocked(&effects)
            }
            self.lock.unlock()
            effects.run()
        }
    }

    private func startLocked(_ member: SyncWorkID, slot: UInt64) {
        switch member {
        case let .key(key):
            startKeyLocked(key, slot: slot)
        case let .job(id):
            guard var job = jobs[id] else {
                dispatcher.finish(slot: slot, member: member)
                return
            }
            let work = job.work
            job.task = Task.detached { [weak self] in
                var outcome = BackgroundOutcome.finished
                do {
                    try await work()
                } catch {
                    outcome = BackgroundOutcome(error: error)
                }
                if Task.isCancelled { outcome = .preempted }
                self?.finishJob(id, slot: slot, outcome: outcome)
            }
            jobs[id] = job
        }
    }

    private func startKeyLocked(_ key: ProjectionKey, slot: UInt64) {
        if let group = records[key]?.spec.group {
            groupCollectUntil.removeValue(forKey: group)
        }
        guard var record = records[key], record.phase == .queued else {
            dispatcher.finish(slot: slot, member: .key(key))
            return
        }
        let manual = record.manualPending
        let quiet = record.pendingQuiet && !manual
        record.phase = .running
        record.runningManual = manual
        record.runningQuiet = quiet
        record.manualPending = false
        record.pendingQuiet = false
        record.clearRequests()
        let token = UUID()
        record.loadToken = token
        let serial = record.staleSerial
        let startSeq = coverage.beginLoad()
        let generation = _profileGeneration
        let loader = record.loader
        if !quiet, record.state != .syncing {
            record.state = .syncing
            publishStateLocked(key, .syncing)
        }
        timing.markRestStarted(nowMs: clock.nowMs())
        record.loadTask = Task.detached { [weak self] in
            let outcome: LoadOutcome
            do {
                try await loader()
                outcome = .success
            } catch is CancellationError {
                outcome = .cancelled
            } catch {
                outcome = .failure(error)
            }
            self?.finishLoad(
                key: key,
                slot: slot,
                token: token,
                serial: serial,
                startSeq: startSeq,
                generation: generation,
                outcome: outcome
            )
        }
        records[key] = record
    }

    private func finishLoad(
        key: ProjectionKey,
        slot: UInt64,
        token: UUID,
        serial: UInt64,
        startSeq: UInt64,
        generation: UInt64,
        outcome: LoadOutcome
    ) {
        var effects = Effects()
        lock.lock()
        dispatcher.finish(slot: slot, member: .key(key))
        guard _profileGeneration == generation, var record = records[key], record.loadToken == token else {
            pumpLocked(&effects)
            lock.unlock()
            effects.run()
            return
        }
        record.phase = .idle
        record.loadTask = nil
        record.loadToken = nil
        let manual = record.runningManual
        let quiet = record.runningQuiet
        record.runningManual = false
        record.runningQuiet = false
        let result: Result<Void, any Error>
        switch outcome {
        case .success:
            coverage.loadSucceeded(key, startSeq: startSeq)
            if record.confirmAfterRun {
                // A parse failure arrived while this read ran: its answer may predate the
                // failure, so one more quiet read follows (Android `confirmAfterRun`).
                record.confirmAfterRun = false
                coverage.requireReread(key)
            }
            record.retryAttempt = 0
            record.retryTask?.cancel()
            record.retryTask = nil
            record.awaitingWake = false
            record.terminal = false
            record.painted = true
            if serial == record.staleSerial {
                setStateLocked(key, &record, .fresh)
                noteFreshLocked(key)
            } else {
                record.rerun = true
                setStateLocked(key, &record, .stale)
            }
            result = .success(())
        case .cancelled:
            // Not a failure: no attempt counted, no retry. It reloads when asked or woken.
            if !quiet {
                setStateLocked(key, &record, .stale)
            }
            record.awaitingWake = true
            result = .failure(CancellationError())
        case let .failure(error):
            record.retryAttempt += 1
            if quiet {
                record.confirmRetry = true
            } else {
                setStateLocked(key, &record, .stale)
            }
            if SyncFailureClassifier.isTerminal(error) {
                record.terminal = true
                record.confirmRetry = false
            } else if record.visibleCount > 0 {
                if retriesPausedLocked() {
                    record.awaitingWake = true
                } else {
                    let token = UUID()
                    record.retryToken = token
                    record.retryTask = scheduleRetry(key, attempt: record.retryAttempt, token: token)
                }
            }
            result = .failure(error)
        }
        if manual {
            effects.manual.append(contentsOf: record.manualWaiters.map { ($0, result) })
            record.manualWaiters.removeAll()
        }
        records[key] = record
        pumpLocked(&effects)
        // `ensureFresh` joins until the key settles: a load invalidated in flight runs again
        // at once, and its waiters wait for that rerun rather than return on a stale answer.
        // A manual refresh's load is the refresh caller's to wait for, not theirs.
        if var settled = records[key],
           settled.phase == .idle || settled.runningManual || settled.manualPending
        {
            effects.waiters.append(contentsOf: settled.waiters)
            settled.waiters.removeAll()
            records[key] = settled
        }
        lock.unlock()
        effects.run()
    }

    /// The caller stores `token` with the task in the key's record.
    private func scheduleRetry(_ key: ProjectionKey, attempt: Int, token: UUID) -> Task<Void, Never> {
        let delay = SyncRetryBackoff.delayMs(attempt: attempt, random: random)
        return Task.detached { [weak self, clock] in
            await clock.sleep(milliseconds: delay)
            guard !Task.isCancelled, let self else { return }
            var effects = Effects()
            self.lock.lock()
            if var record = self.records[key], record.retryToken == token, record.retryTask != nil {
                record.retryTask = nil
                self.records[key] = record
                self.pumpLocked(&effects)
            }
            self.lock.unlock()
            effects.run()
        }
    }

    private func finishJob(_ id: UUID, slot: UInt64, outcome: BackgroundOutcome) {
        var effects = Effects()
        lock.lock()
        dispatcher.finish(slot: slot, member: .job(id))
        if let job = jobs.removeValue(forKey: id) {
            effects.jobs.append((job.continuation, outcome))
        }
        pumpLocked(&effects)
        lock.unlock()
        effects.run()
    }

    // MARK: State

    private func setStateLocked(_ key: ProjectionKey, _ record: inout KeyRecord, _ state: ProjectionState) {
        guard record.state != state else { return }
        record.state = state
        // `record` is written back by the caller; publish to the continuations it holds.
        for continuation in record.stateContinuations.values {
            continuation.yield(state)
        }
    }

    /// Delivers `state` to the key's observers. Call with `lock` held, in the same critical section
    /// that changed the state, so observers see changes in the order they happened.
    private func publishStateLocked(_ key: ProjectionKey, _ state: ProjectionState) {
        guard let record = records[key] else { return }
        for continuation in record.stateContinuations.values {
            continuation.yield(state)
        }
    }

    private func noteFreshLocked(_ key: ProjectionKey) {
        let now = clock.nowMs()
        switch key {
        case .sessionList:
            let lists = records.filter { item in
                if case .sessionList = item.key { return item.value.visibleCount > 0 }
                return false
            }
            let fresh = lists.filter { $0.key == key || $0.value.state == .fresh }.count
            timing.markListsFresh(fresh: fresh, total: lists.count, nowMs: now)
        case .sessionStatuses:
            timing.markStatusesFresh(nowMs: now)
        case .transcript:
            if key == focused {
                timing.markTranscriptTailFresh(nowMs: now)
            }
        case .todos, .permissions, .questions:
            break
        }
    }

    func openTimingWindow(_ kind: ResumeTiming.Window, waitingFor key: ProjectionKey) {
        lock.lock()
        let now = clock.nowMs()
        // A session open always starts its own window (logging one still open, e.g. a cold
        // start or reconnect that cannot settle while SSE is in auth backoff): it must never
        // merge into another window, and it closes on its own transcript alone.
        timing.begin(kind, nowMs: now)
        timingWindowID = timing.openWindowID
        timingKeys = [key]
        timingFocusKey = key
        framePaintWaitWindowID = nil
        lock.unlock()
    }

    private func visibleKeysLocked() -> Set<ProjectionKey> {
        Set(records.filter { $0.value.visibleCount > 0 }.map(\.key))
    }

    /// A window settles once every key it waits on is registered, Fresh and idle, and every
    /// required lease is live; ``ResumeTiming`` logs it after its cap otherwise. A window with
    /// no key yet (cold start before anything registered) does not settle.
    private func reportTimingLocked(now: Int64) {
        guard let windowID = timing.openWindowID else {
            timingWindowID = nil
            timingKeys = []
            return
        }
        if windowID != timingWindowID {
            timingWindowID = windowID
            timingKeys = []
            timingFocusKey = nil
        }
        // A session-open window closes as soon as that transcript's tail is Fresh (an empty or
        // uncached one too), whatever other keys or leases are doing.
        if let focus = timingFocusKey {
            // Tail Fresh: close once the first frame is painted, so the line carries
            // `transcript frame`; at most ``ResumeTiming/framePaintWaitMs`` later without one.
            if isTimingSettledLocked(focus), framePaintWaitWindowID != windowID,
               !timing.finishOnceFramePainted(nowMs: now)
            {
                framePaintWaitWindowID = windowID
                let wait = Int(ResumeTiming.framePaintWaitMs)
                Task.detached { [weak self, clock, timing] in
                    await clock.sleep(milliseconds: wait)
                    guard let self else { return }
                    let current = self.lock.withLock { timing.openWindowID == windowID }
                    if current { timing.finishIfSettled(true, nowMs: clock.nowMs()) }
                }
            }
            timing.finishIfSettled(false, nowMs: now)
            return
        }
        timingKeys.formUnion(visibleKeysLocked())
        let keysSettled = !timingKeys.isEmpty && timingKeys.allSatisfy(isTimingSettledLocked)
        // The leases this coordinator has processed, not the stream's newest snapshot: a lease
        // that just went live has queued its confirm reads (keys not idle) before this runs.
        let leasesLive = coverage.liveTargets.isSuperset(of: coverage.requiredTargets)
        timing.finishIfSettled(keysSettled && leasesLive, nowMs: now)
    }

    /// Registered, Fresh, and nothing running, queued, in head start or waiting to retry.
    /// Same rule as Android.
    private func isTimingSettledLocked(_ key: ProjectionKey) -> Bool {
        guard let record = records[key] else { return false }
        return record.state == .fresh && record.phase == .idle && record.retryTask == nil
    }
}

nonisolated enum SyncRefreshError: Error, Equatable {
    case notRegistered
}

nonisolated enum SyncWorkID: Hashable, Sendable {
    case key(ProjectionKey)
    case job(UUID)
}

private nonisolated enum LoadOutcome {
    case success
    case cancelled
    case failure(any Error)
}

private nonisolated struct JobRecord {
    let work: @Sendable () async throws -> Void
    let continuation: CheckedContinuation<BackgroundOutcome, Never>
    var task: Task<Void, Never>?
}

/// Continuations to resume after the lock is released, so a resume cannot re-enter.
private nonisolated struct Effects {
    var waiters: [CheckedContinuation<Void, Never>] = []
    var manual: [(CheckedContinuation<Result<Void, any Error>, Never>, Result<Void, any Error>)] = []
    var jobs: [(CheckedContinuation<BackgroundOutcome, Never>, BackgroundOutcome)] = []

    mutating func take(from record: inout KeyRecord, result: Result<Void, any Error>) {
        waiters.append(contentsOf: record.waiters)
        record.waiters.removeAll()
        manual.append(contentsOf: record.manualWaiters.map { ($0, result) })
        record.manualWaiters.removeAll()
    }

    func run() {
        waiters.forEach { $0.resume() }
        manual.forEach { $0.0.resume(returning: $0.1) }
        jobs.forEach { $0.0.resume(returning: $0.1) }
    }
}

private nonisolated struct KeyRecord {
    enum Phase {
        case idle
        /// Painted key waiting briefly for its covering lease.
        case headStart
        case queued
        case running
    }

    var loader: @Sendable () async throws -> Void
    var spec: LoadSpec
    var registrationID: UUID
    let order: UInt64
    var state: ProjectionState = .stale
    var staleSerial: UInt64 = 1
    var visibleCount = 0
    var painted = false
    var phase: Phase = .idle
    /// The queued load is a quiet confirm read.
    var pendingQuiet = false
    var runningQuiet = false
    /// A manual refresh waits for the next load.
    var manualPending = false
    var runningManual = false
    /// Invalidated during a load: run once more.
    var rerun = false
    /// `ensureFresh` asked: load even while not visible.
    var requested = false
    /// A quiet confirm read failed: retry it quietly.
    var confirmRetry = false
    /// A forced confirm (parse failure) arrived while a read was queued or running: confirm
    /// once more after it succeeds.
    var confirmAfterRun = false
    var headStartExpired = false
    var headStartTask: Task<Void, Never>?
    var headStartToken: UUID?
    var loadTask: Task<Void, Never>?
    var loadToken: UUID?
    var retryAttempt = 0
    var retryTask: Task<Void, Never>?
    var retryToken: UUID?
    /// Failed or cancelled while retries were paused: waits for a wake.
    var awaitingWake = false
    /// 401, 403 or 404: no retry until something asks again.
    var terminal = false
    var waiters: [CheckedContinuation<Void, Never>] = []
    var manualWaiters: [CheckedContinuation<Result<Void, any Error>, Never>] = []
    var stateContinuations: [UUID: AsyncStream<ProjectionState>.Continuation] = [:]

    init(loader: @escaping @Sendable () async throws -> Void, spec: LoadSpec, registrationID: UUID, order: UInt64) {
        self.loader = loader
        self.spec = spec
        self.registrationID = registrationID
        self.order = order
    }

    mutating func cancelTimers() {
        retryTask?.cancel()
        retryTask = nil
        headStartTask?.cancel()
        headStartTask = nil
    }

    mutating func clearRequests() {
        requested = false
        rerun = false
        headStartExpired = false
    }
}
