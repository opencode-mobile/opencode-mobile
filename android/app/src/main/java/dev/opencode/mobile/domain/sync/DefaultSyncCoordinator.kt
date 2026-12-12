package dev.opencode.mobile.domain.sync

import dev.opencode.mobile.domain.event.EventStreamConnectionState
import dev.opencode.mobile.domain.event.LiveConnection
import dev.opencode.mobile.domain.event.ResumeTiming
import dev.opencode.mobile.domain.event.StreamOccupancy
import dev.opencode.mobile.domain.event.SyncWindowKind
import dev.opencode.mobile.domain.event.WorldSignal
import dev.opencode.mobile.domain.event.WorldSignals
import dev.opencode.mobile.domain.event.canAttemptRest
import dev.opencode.mobile.domain.event.coveringTarget
import dev.opencode.mobile.domain.live.LiveStoreScope
import dev.opencode.mobile.network.ActiveConnectionManager
import dev.opencode.mobile.network.isCancellation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/**
 * Decides when projections load. REST runs as soon as [canAttemptRest] allows; SSE liveness is
 * never awaited. A key loaded before the lease covering it went live is re-read once, quietly,
 * when it does ([LeaseCoverage]). Loads queue by priority with bounded concurrency
 * ([SyncDispatcher]); failures retry with jittered backoff that pauses while the server or the
 * network is unusable and wakes on lease-live, path-ready, foreground, and manual refresh.
 */
@Singleton
class DefaultSyncCoordinator(
    private val liveConnection: LiveConnection,
    private val worldSignals: WorldSignals,
    private val scope: CoroutineScope,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val wait: suspend (Long) -> Unit = { delay(it) },
    private val connectionIdentity: () -> Any? = { null },
    /** Uniform in `[0, 1)`; tests pass a fixed source for deterministic jitter. */
    private val unitRandom: () -> Double = { Random.nextDouble() },
    private val headStartMs: Long = SyncPolicy.LEASE_HEAD_START_MS,
) : SyncCoordinator {
    @Inject
    constructor(
        liveConnection: LiveConnection,
        worldSignals: WorldSignals,
        liveStoreScope: LiveStoreScope,
        activeConnectionManager: ActiveConnectionManager,
    ) : this(
        liveConnection = liveConnection,
        worldSignals = worldSignals,
        scope = liveStoreScope.coroutineScope,
        connectionIdentity = activeConnectionManager::connectionIdentity,
    )

    private val lock = Any()
    private val entries = HashMap<ProjectionKey, Entry>()
    private val backgroundWorks = HashMap<BackgroundWork, BackgroundState>()
    private val dispatcher = SyncDispatcher<Any>()
    private val coverage = LeaseCoverage<ProjectionKey>()
    private var registrationIds = 0L
    private var backgroundIds = 0L

    // Guarded by [lock].
    private var focused: ProjectionKey.Transcript? = null
    private var focusedSinceMs = 0L
    private var pathLost = false
    private var lastCanAttempt = false
    private var lastPaused = true
    private var stoppedSinceForeground = false
    private var timerJob: Job? = null
    private var timerAtMs: Long? = null
    private val lastParseResyncMs = HashMap<String, Long>()
    private val everLiveTargets = HashSet<String>()
    private var appliedRequiredTargets: Set<String> = emptySet()
    private var timingWindowId: Long? = null
    private var timingSessionKey: ProjectionKey? = null
    private var framePaintWaitWindowId: Long? = null
    private val timingKeys = HashSet<ProjectionKey>()

    @Volatile
    private var generation = 0L

    init {
        synchronized(lock) {
            lastCanAttempt = canAttemptNowLocked()
            lastPaused = pausedLocked()
            coverage.updateLive(liveConnection.snapshot.value.liveTargets)
        }
        scope.launch { liveConnection.snapshot.collect { onConditionsChanged() } }
        scope.launch { liveConnection.connectionState.collect { onConditionsChanged() } }
        scope.launch {
            worldSignals.occupancy.collect { occupancy ->
                if (occupancy == StreamOccupancy.Stopped) synchronized(lock) { stoppedSinceForeground = true }
                onConditionsChanged()
            }
        }
        scope.launch { worldSignals.signals.collect(::onWorldSignal) }
        scope.launch {
            liveConnection.events.collect { event ->
                if (event.type == "sse.parse.failed") onParseFailed(event.sourceTarget)
            }
        }
    }

    // region Public API

    override fun register(
        key: ProjectionKey,
        spec: LoadSpec,
        loader: suspend () -> Unit,
    ): SyncRegistration =
        synchronized(lock) {
            val id = ++registrationIds
            val entry = entries.getOrPut(key) { Entry(key) }
            entry.loader = loader
            entry.spec = spec
            entry.handles += id
            Handle(id, key)
        }

    override fun unregister(registration: SyncRegistration) {
        val handle = registration as? Handle ?: return
        val cancel =
            synchronized(lock) {
                val entry = entries[handle.key] ?: return
                entry.handles -= handle.id
                if (entry.handles.isNotEmpty()) return
                entries.remove(handle.key)
                dispatcher.remove(handle.key)
                coverage.forget(handle.key)
                entry.retryJob?.cancel()
                entry.retryJob = null
                entry.settle()
                entry.failAttemptWaiters(SyncCancelledException("unregistered"))
                entry.job
            }
        cancel?.cancel(SyncCancelledException("unregistered"))
        pump()
    }

    override fun observe(key: ProjectionKey): Flow<ProjectionState> = synchronized(lock) { entries.getOrPut(key) { Entry(key) }.state }

    override suspend fun ensureFresh(key: ProjectionKey) {
        val waiter =
            synchronized(lock) {
                val entry = entries[key] ?: return
                if (entry.loader == null) return
                val running = entry.job != null
                if (entry.state.value == ProjectionState.Fresh && !(running && !entry.runningQuiet)) return
                entry.demand = true
                // An explicit request reads a terminal key once more.
                entry.terminal = false
                if (!running && !dispatcher.isPending(key) && entry.retryJob == null) {
                    if (!canAttemptNowLocked()) return
                    entry.awaitingWake = false
                    enqueueLocked(entry, quiet = false, headStart = true)
                }
                CompletableDeferred<Unit>().also { entry.settleWaiters += it }
            }
        pump()
        waiter.await()
    }

    override suspend fun refresh(key: ProjectionKey): Result<Unit> {
        val waiter =
            synchronized(lock) {
                val entry = entries[key] ?: return Result.success(Unit)
                if (entry.loader == null) return Result.success(Unit)
                invalidateLocked(entry)
                wakeLocked(entry)
                entry.demand = true
                entry.manual = true
                // A read queued to start but whose loader has not begun answers this refresh too.
                val pendingStart = entry.job != null && !entry.loaderStarted
                val minAttempt = if (pendingStart) entry.attemptsStarted else entry.attemptsStarted + 1
                val attemptWaiter = AttemptWaiter(minAttempt)
                entry.attemptWaiters += attemptWaiter
                if (entry.job == null) {
                    dispatcher.remove(key)
                    enqueueLocked(entry, quiet = false, headStart = false)
                }
                attemptWaiter.result
            }
        pump()
        return waiter.await()
    }

    override fun invalidate(key: ProjectionKey?) {
        synchronized(lock) {
            val targets = if (key == null) entries.values.toList() else listOfNotNull(entries[key])
            targets.forEach(::invalidateLocked)
        }
    }

    override fun bootstrap(reason: SyncBootstrapReason) {
        synchronized(lock) { schedulePassLocked(headStart = reason != SyncBootstrapReason.Manual) }
        pump()
    }

    override fun markFocused(sessionKey: ProjectionKey.Transcript?) {
        synchronized(lock) {
            if (focused == sessionKey) return
            focused = sessionKey
            focusedSinceMs = nowMs()
        }

        pump()
    }

    override fun markPainted(key: ProjectionKey) {
        val focusPainted =
            synchronized(lock) {
                val entry = entries.getOrPut(key) { Entry(key) }
                val first = !entry.painted
                entry.painted = true
                first && key == focused
            }
        if (focusPainted) pump()
    }

    override fun visible(
        key: ProjectionKey,
        visible: Boolean,
    ) {
        synchronized(lock) {
            val entry = entries.getOrPut(key) { Entry(key) }
            // Counted: a replaced flow's teardown must not hide the flow that took over this key.
            val wasVisible = entry.visible
            entry.visibleHolders = if (visible) entry.visibleHolders + 1 else maxOf(0, entry.visibleHolders - 1)
            // Shown after its lease went live while it was hidden: the confirm read it missed
            // (at most once per lease-live transition, as everywhere else).
            if (!wasVisible && entry.visible && entry.loader != null) confirmLocked(entry, force = false)
        }
        if (visible) pump()
    }

    override suspend fun runBackground(block: suspend () -> Unit): Boolean {
        val work: BackgroundWork
        val state = BackgroundState()
        synchronized(lock) {
            work = BackgroundWork(++backgroundIds)
            backgroundWorks[work] = state
            dispatcher.enqueue(work, SyncPriority.Background)
        }
        try {
            pump()
            state.granted.await()
            return coroutineScope {
                val inner = launch { block() }
                val preempted =
                    synchronized(lock) {
                        state.job = inner
                        state.preempted
                    }
                if (preempted) inner.cancel(SyncCancelledException("preempted"))
                inner.join()
                !inner.isCancelled
            }
        } finally {
            synchronized(lock) {
                dispatcher.remove(work)
                dispatcher.finish(work)
                backgroundWorks.remove(work)
            }
            pump()
        }
    }

    override fun hasForegroundWork(): Boolean =
        synchronized(lock) {
            entries.values.any { entry ->
                val priority = priorityOfLocked(entry)
                (priority == SyncPriority.Interactive || priority == SyncPriority.Visible) &&
                    (entry.job != null || dispatcher.isPending(entry.key))
            }
        }

    override val profileGeneration: Long
        get() = generation

    override fun loadStamp(): SyncLoadStamp = SyncLoadStamp(profileGeneration, connectionIdentity())

    override fun beginProfileSwitch(generation: Long) {
        val jobs =
            synchronized(lock) {
                this.generation = generation
                focused = null
                coverage.reset()
                everLiveTargets.clear()
                lastParseResyncMs.clear()
                coverage.updateLive(liveConnection.snapshot.value.liveTargets)
                entries.values.mapNotNull { entry ->
                    dispatcher.remove(entry.key)
                    entry.retryJob?.cancel()
                    entry.retryJob = null
                    entry.awaitingWake = false
                    entry.terminal = false
                    entry.attempt = 0
                    entry.hasSucceededOnce = false
                    entry.painted = false
                    entry.staleSerial += 1
                    entry.state.value = ProjectionState.Stale
                    entry.job
                }
            }
        jobs.forEach { it.cancel(SyncCancelledException("profile switched")) }
    }

    // endregion

    // region Signals

    private fun onWorldSignal(signal: WorldSignal) {
        when (signal) {
            WorldSignal.BackgroundStop -> {
                // Keys stay painted; they read again at once on Foreground.
                synchronized(lock) { stoppedSinceForeground = true }
                invalidate(null)
                onConditionsChanged()
            }
            WorldSignal.PathLost -> {
                synchronized(lock) { pathLost = true }
                onConditionsChanged()
            }
            WorldSignal.PathReady -> {
                synchronized(lock) {
                    val wasLost = pathLost
                    pathLost = false
                    entries.values.forEach(::wakeLocked)
                    schedulePassLocked(headStart = true)
                    // Keys were unconfirmed while the path was gone. A lease that survived the
                    // outage gets one quiet re-read now; one that dropped confirms when it is back.
                    if (wasLost) {
                        val live = liveConnection.snapshot.value.liveTargets
                        confirmTargetsLocked(live.toSet(), force = true)
                    }
                }
                onConditionsChanged()
            }
            WorldSignal.ProfileSwitched -> {
                synchronized(lock) {
                    focused = null
                    coverage.reset()
                    everLiveTargets.clear()
                    coverage.updateLive(liveConnection.snapshot.value.liveTargets)
                    entries.values.forEach { entry ->
                        entry.hasSucceededOnce = false
                        entry.painted = false
                        invalidateLocked(entry)
                    }
                }
            }
            WorldSignal.Foreground -> onForeground()
            WorldSignal.Background -> Unit
        }
        pump()
    }

    private fun onForeground() {
        synchronized(lock) {
            val fromStop = stoppedSinceForeground
            stoppedSinceForeground = false
            entries.values.forEach(::wakeLocked)
            if (fromStop) {
                schedulePassLocked(headStart = true)
                return
            }
            // Back within grace: the stream stayed up. Re-read only what a silent lease may have missed.
            val now = nowMs()
            val silent =
                liveConnection.snapshot.value.liveTargets.filter { target ->
                    val last = liveConnection.lastFrameAtMs(target) ?: return@filter false
                    now - last >= SyncPolicy.SILENCE_RESYNC_MS
                }
            if (silent.isNotEmpty()) confirmTargetsLocked(silent.toSet(), force = true)
            schedulePassLocked(headStart = true)
        }
    }

    private fun onParseFailed(target: String?) {
        synchronized(lock) {
            val now = nowMs()
            val key = target ?: ALL_TARGETS
            val last = lastParseResyncMs[key]
            if (last != null && now - last < SyncPolicy.PARSE_FAILURE_RESYNC_MIN_INTERVAL_MS) return
            lastParseResyncMs[key] = now
            if (target == null) {
                entries.values.filter { it.visible && it.loader != null }.forEach { confirmLocked(it, force = true) }
            } else {
                confirmTargetsLocked(setOf(target), force = true)
            }
        }
        pump()
    }

    private fun onConditionsChanged() {
        synchronized(lock) {
            val snapshot = liveConnection.snapshot.value
            val change = coverage.updateLive(snapshot.liveTargets)
            appliedRequiredTargets = snapshot.requiredTargets.toSet()
            val now = nowMs()
            ResumeTiming.markLeases(now, snapshot.liveTargets.size, snapshot.requiredTargets.size)
            // A lease that was live before coming back is a reconnect (same as iOS).
            if (change.wentLive.any { it in everLiveTargets }) ResumeTiming.beginIfIdle(SyncWindowKind.Reconnect, now)
            everLiveTargets += change.wentLive
            if (change.wentLive.isNotEmpty() &&
                snapshot.requiredTargets.isNotEmpty() &&
                snapshot.liveTargets.containsAll(snapshot.requiredTargets)
            ) {
                ResumeTiming.markConnected(now)
            }
            val canAttempt = canAttemptNowLocked()
            val paused = pausedLocked()
            val rose = canAttempt && !lastCanAttempt
            val unpaused = !paused && lastPaused
            lastCanAttempt = canAttempt
            lastPaused = paused
            if (paused) pauseRetriesLocked()
            if (rose || unpaused) {
                entries.values.forEach(::wakeLocked)
                schedulePassLocked(headStart = true)
            }
            if (change.wentLive.isNotEmpty()) {
                entries.values
                    .filter { coveringLocked(it.key) in change.wentLive }
                    .forEach(::wakeLocked)
                confirmTargetsLocked(change.wentLive, force = false)
            }
        }
        pump()
    }

    // endregion

    // region Scheduling (all *Locked functions run under [lock])

    private fun canAttemptNowLocked(): Boolean =
        canAttemptRest(
            occupancy = worldSignals.occupancy.value,
            snapshot = liveConnection.snapshot.value,
            pathReady = !pathLost,
        )

    /** No retry timers: the server answered no protocol, auth failed, no path, or the stream is stopped. */
    private fun pausedLocked(): Boolean =
        !canAttemptNowLocked() || liveConnection.connectionState.value == EventStreamConnectionState.Disconnected

    private fun coveringLocked(key: ProjectionKey): String? = liveConnection.snapshot.value.coveringTarget(key.directory)

    private fun invalidateLocked(entry: Entry) {
        entry.terminal = false
        entry.staleSerial += 1
        if (entry.state.value != ProjectionState.Syncing) entry.state.value = ProjectionState.Stale
    }

    /** Loads every visible key that is not Fresh. */
    private fun schedulePassLocked(headStart: Boolean) {
        if (!canAttemptNowLocked()) return
        entries.values
            .filter { it.visible && it.loader != null && it.state.value != ProjectionState.Fresh && !it.terminal }
            .forEach { entry ->
                entry.demand = true
                if (entry.job == null && !dispatcher.isPending(entry.key) && entry.retryJob == null) {
                    entry.awaitingWake = false
                    enqueueLocked(entry, quiet = false, headStart = headStart)
                }
            }
    }

    /** Quiet confirm reads for visible Fresh keys covered by [targets]. */
    private fun confirmTargetsLocked(
        targets: Set<String>,
        force: Boolean,
    ) {
        entries.values
            .filter { it.visible && it.loader != null && coveringLocked(it.key) in targets }
            .forEach { confirmLocked(it, force) }
    }

    /**
     * One quiet re-read of a Fresh key: at most once per `(key, liveSinceSeq)` unless [force]d
     * (a parse failure or a silent lease). A load already queued or running started late enough.
     */
    private fun confirmLocked(
        entry: Entry,
        force: Boolean,
    ) {
        if (entry.job != null || dispatcher.isPending(entry.key)) {
            // A load in flight or queued (a first load too) may answer from before the failure
            // that forced this: confirm once more after it succeeds (as iOS).
            if (force) entry.confirmAfterRun = true
            return
        }
        if (entry.state.value != ProjectionState.Fresh) return
        val target = coveringLocked(entry.key)
        if (!force && !coverage.needsConfirm(entry.key, target)) return
        coverage.markConfirmIssued(entry.key, target)
        // Counted when the read starts: one per request, never per key merged into one.
        entry.confirmQueued = true
        enqueueLocked(entry, quiet = true, headStart = false)
    }

    private fun enqueueLocked(
        entry: Entry,
        quiet: Boolean,
        headStart: Boolean,
    ) {
        entry.queuedQuiet = quiet
        val waitForLease =
            headStart &&
                !quiet &&
                !entry.manual &&
                headStartMs > 0 &&
                entry.painted &&
                !coverage.isLive(coveringLocked(entry.key))
        entry.notBeforeMs = if (waitForLease) nowMs() + headStartMs else null
        val group = entry.spec.group
        if (group != null && !quiet && !entry.manual) collectGroupLocked(entry, group)
        dispatcher.enqueue(entry.key, priorityOfLocked(entry), group)
    }

    /**
     * A grouped key loads with its siblings: an idle group waits [SyncPolicy.GROUP_COLLECT_MS]
     * for keys registering with it, and visible siblings that are not Fresh join the queue now.
     */
    private fun collectGroupLocked(
        entry: Entry,
        group: String,
    ) {
        val siblings = entries.values.filter { it !== entry && it.spec.group == group && it.loader != null }
        val running = siblings.any { it.job != null }
        val waiting = siblings.filter { dispatcher.isPending(it.key) }
        val collectUntil =
            when {
                // Running: nothing to collect for; the shared read's follow-up answers this one.
                running -> null
                // A start already collecting: join its window.
                waiting.isNotEmpty() -> waiting.mapNotNull { it.collectUntilMs }.maxOrNull()
                else -> nowMs() + SyncPolicy.GROUP_COLLECT_MS
            }
        entry.collectUntilMs = collectUntil
        siblings
            .filter {
                it.visible &&
                    it.state.value != ProjectionState.Fresh &&
                    it.job == null &&
                    !dispatcher.isPending(it.key) &&
                    it.retryJob == null
            }.forEach { sibling ->
                sibling.demand = true
                sibling.queuedQuiet = false
                sibling.notBeforeMs = null
                sibling.collectUntilMs = collectUntil
                dispatcher.enqueue(sibling.key, priorityOfLocked(sibling), group)
            }
    }

    private fun priorityOfLocked(entry: Entry): SyncPriority = SyncPriorities.of(entry.key, entry.spec, focused, entry.manual)

    private fun wakeLocked(entry: Entry) {
        val hadRetry = entry.retryJob != null || entry.awaitingWake
        entry.retryJob?.cancel()
        entry.retryJob = null
        entry.attempt = 0
        if (!hadRetry) return
        entry.awaitingWake = false
        if (entry.job == null && !dispatcher.isPending(entry.key) && (entry.visible || entry.hasWaiters)) {
            enqueueLocked(entry, quiet = entry.retryQuiet, headStart = false)
        }
    }

    private fun pauseRetriesLocked() {
        entries.values.filter { it.retryJob != null }.forEach { entry ->
            entry.retryJob?.cancel()
            entry.retryJob = null
            entry.awaitingWake = true
            entry.settle()
        }
    }

    private fun isReadyLocked(
        id: Any,
        now: Long,
    ): Boolean {
        if (id is BackgroundWork) return canAttemptNowLocked()
        val entry = entries[id as ProjectionKey] ?: return false
        if (entry.loader == null) return false
        if (!entry.manual && !canAttemptNowLocked()) return false
        val notBefore = entry.notBeforeMs
        if (notBefore != null && now < notBefore && !coverage.isLive(coveringLocked(entry.key))) return false
        entry.collectUntilMs?.let { if (now < it) return false }
        return !secondaryDeferredLocked(entry, now)
    }

    /** Secondary keys of the focused directory wait for its first frame, at most [SyncPolicy.SECONDARY_DEFER_MAX_MS]. */
    private fun secondaryDeferredLocked(
        entry: Entry,
        now: Long,
    ): Boolean {
        val focus = focused ?: return false
        if (priorityOfLocked(entry) != SyncPriority.Secondary) return false
        if (entry.key.directory != focus.directory) return false
        if (entries[focus]?.painted == true) return false
        return now < focusedSinceMs + SyncPolicy.SECONDARY_DEFER_MAX_MS
    }

    private fun nextDeferredWakeLocked(now: Long): Long? =
        dispatcher
            .pendingIds()
            .mapNotNull { id ->
                val entry = (id as? ProjectionKey)?.let(entries::get) ?: return@mapNotNull null
                listOfNotNull(
                    entry.notBeforeMs?.takeIf { it > now },
                    entry.collectUntilMs?.takeIf { it > now },
                    focusedSinceMs.plus(SyncPolicy.SECONDARY_DEFER_MAX_MS).takeIf { secondaryDeferredLocked(entry, now) },
                ).minOrNull()
            }.minOrNull()

    private fun pump() {
        val starts = mutableListOf<Run>()
        val grants = mutableListOf<BackgroundState>()
        val cancels = mutableListOf<Job>()
        var timerDelay: Long? = null
        synchronized(lock) {
            val now = nowMs()
            dispatcher.pendingIds().filterIsInstance<ProjectionKey>().forEach { key ->
                entries[key]?.let { dispatcher.reprioritize(key, priorityOfLocked(it)) }
            }
            val ready: (Any) -> Boolean = { isReadyLocked(it, now) }
            dispatcher.preemptionVictims(ready).forEach { victim ->
                when (victim) {
                    is BackgroundWork ->
                        backgroundWorks[victim]?.let { state ->
                            state.preempted = true
                            state.job?.let(cancels::add)
                        }
                    is ProjectionKey ->
                        entries[victim]?.let { entry ->
                            entry.preempted = true
                            entry.job?.let(cancels::add)
                        }
                }
            }
            dispatcher.select(ready).flatten().forEach { id ->
                when (id) {
                    is BackgroundWork -> backgroundWorks[id]?.let(grants::add)
                    is ProjectionKey -> entries[id]?.let { starts += beginRunLocked(it) }
                }
            }
            reportTimingLocked(now)
            val wakeAt = nextDeferredWakeLocked(now)
            if (wakeAt != null && (timerAtMs == null || wakeAt < timerAtMs!!)) {
                timerJob?.cancel()
                timerAtMs = wakeAt
                timerDelay = wakeAt - now
            }
        }
        cancels.forEach { it.cancel(SyncCancelledException("preempted")) }
        grants.forEach { it.granted.complete(Unit) }
        timerDelay?.let { delayMs ->
            val job =
                scope.launch {
                    wait(delayMs)
                    synchronized(lock) { timerAtMs = null }
                    pump()
                }
            synchronized(lock) { timerJob = job }
        }
        starts.forEach(::launchRun)
    }

    private fun noteFreshLocked(key: ProjectionKey) {
        val now = nowMs()
        when (key) {
            is ProjectionKey.SessionList -> {
                val lists = entries.values.filter { it.key is ProjectionKey.SessionList && it.visible }
                val fresh = lists.count { it.key == key || it.state.value == ProjectionState.Fresh }
                ResumeTiming.markListsFresh(fresh, lists.size, now)
            }
            is ProjectionKey.SessionStatuses -> ResumeTiming.markStatusesFresh(now)
            is ProjectionKey.Transcript -> if (key == focused) ResumeTiming.markTranscriptTailFresh(now)
            else -> Unit
        }
    }

    override fun openTimingWindow(
        kind: SyncWindowKind,
        waitingFor: ProjectionKey,
    ) {
        synchronized(lock) {
            if (kind == SyncWindowKind.SessionOpen) {
                // A session open always starts its own window (logging one still open, e.g. a cold
                // start or reconnect that cannot settle while SSE is in auth backoff): it never
                // merges into another window and closes on its own transcript alone (as iOS).
                ResumeTiming.begin(kind, nowMs())
                timingWindowId = ResumeTiming.openWindowId()
                timingKeys.clear()
                timingKeys += waitingFor
                timingSessionKey = waitingFor
                framePaintWaitWindowId = null
            } else if (ResumeTiming.beginIfIdle(kind, nowMs())) {
                timingWindowId = ResumeTiming.openWindowId()
                timingKeys.clear()
                timingKeys += visibleKeysLocked() + waitingFor
                timingSessionKey = null
            }
        }
        pump()
    }

    private fun visibleKeysLocked(): Set<ProjectionKey> =
        entries.values
            .filter { it.visible }
            .map { it.key }
            .toSet()

    /**
     * A window settles once every key it waits on (visible at its start, visible since, or named
     * by [openTimingWindow]) is registered, Fresh and idle, and every required lease is live.
     * A window with no key yet (cold start before anything registered) does not settle; the
     * timing log closes it after its cap instead. Same rule as iOS.
     */
    private fun reportTimingLocked(now: Long) {
        val windowId = ResumeTiming.openWindowId()
        if (windowId == null) {
            timingWindowId = null
            timingKeys.clear()
            return
        }
        if (windowId != timingWindowId) {
            timingWindowId = windowId
            timingKeys.clear()
            timingSessionKey = null
        }
        timingSessionKey?.let { transcript ->
            // Tail Fresh (an empty or uncached one too): close once the first frame is painted,
            // so the line carries `transcript frame`; at most FRAME_PAINT_WAIT_MS later without
            // one. A wait left from an earlier window does nothing. Same as iOS.
            if (isSettledLocked(transcript) &&
                framePaintWaitWindowId != windowId &&
                !ResumeTiming.finishOnceFramePainted(now)
            ) {
                framePaintWaitWindowId = windowId
                scope.launch {
                    wait(ResumeTiming.FRAME_PAINT_WAIT_MS)
                    if (ResumeTiming.openWindowId() == windowId) ResumeTiming.finishIfSettled(true, nowMs())
                }
            }
            ResumeTiming.finishIfSettled(false, now)
            return
        }
        timingKeys += visibleKeysLocked()
        val keysSettled = timingKeys.isNotEmpty() && timingKeys.all(::isSettledLocked)
        // The leases this coordinator has processed, not the stream's newest snapshot: a lease
        // that just went live has not triggered its confirm reads yet, so the window must wait.
        val leasesLive = coverage.liveTargets().containsAll(appliedRequiredTargets)
        ResumeTiming.finishIfSettled(keysSettled && leasesLive, now)
    }

    /** Registered, Fresh, and nothing running, queued or waiting to retry. */
    private fun isSettledLocked(key: ProjectionKey): Boolean {
        val entry = entries[key] ?: return false
        return entry.loader != null &&
            entry.state.value == ProjectionState.Fresh &&
            entry.job == null &&
            entry.retryJob == null &&
            !dispatcher.isPending(key)
    }

    private fun beginRunLocked(entry: Entry): Run {
        val quiet = entry.queuedQuiet && entry.state.value == ProjectionState.Fresh
        entry.manual = false
        entry.notBeforeMs = null
        entry.collectUntilMs = null
        entry.attemptsStarted += 1
        entry.loaderStarted = false
        val run =
            Run(
                entry = entry,
                serial = entry.staleSerial,
                startSeq = coverage.beginLoad(),
                quiet = quiet,
                attemptNumber = entry.attemptsStarted,
            )
        entry.runningQuiet = quiet
        if (quiet && entry.confirmQueued) ResumeTiming.countConfirmRead()
        entry.confirmQueued = false
        if (!quiet) entry.state.value = ProjectionState.Syncing
        // Placeholder until launchRun stores the real job, so joins and cancels see a running load.
        entry.job = Job()
        ResumeTiming.markRestStarted(nowMs())
        return run
    }

    private fun launchRun(run: Run) {
        val entry = run.entry
        val loader = entry.loader
        val placeholder = entry.job
        val stamp = loadStamp()
        val job =
            scope.launch {
                // An invalidation that lands before the loader starts is answered by this read.
                synchronized(lock) {
                    run.serial = entry.staleSerial
                    entry.loaderStarted = true
                }
                val outcome =
                    try {
                        if (loader == null) error("no loader")
                        loader()
                        if (isCurrent(stamp)) Outcome.Success else Outcome.Cancelled()
                    } catch (failure: Throwable) {
                        // Cancelled, not failed: our cancel, or the request cancelled under the
                        // load (a client closed by a pool rebuild, `Parent job is Completed`).
                        if (failure is CancellationException || isCancellation(failure)) {
                            Outcome.Cancelled(external = isActive)
                        } else {
                            Outcome.Failure(failure)
                        }
                    }
                onRunEnd(run, outcome)
            }
        synchronized(lock) {
            if (entry.job === placeholder) entry.job = job
            if (entry.preempted || entries[entry.key] !== entry) job.cancel(SyncCancelledException("preempted"))
        }
        placeholder?.cancel()
    }

    private fun onRunEnd(
        run: Run,
        outcome: Outcome,
    ) {
        synchronized(lock) {
            val entry = run.entry
            dispatcher.finish(entry.key)
            entry.job = null
            val preempted = entry.preempted
            entry.preempted = false
            if (entries[entry.key] !== entry) return@synchronized
            when (outcome) {
                Outcome.Success -> onSuccessLocked(entry, run)
                is Outcome.Failure -> onFailureLocked(entry, run, outcome.error)
                is Outcome.Cancelled -> onCancelledLocked(entry, run, preempted, outcome.external)
            }
        }
        pump()
    }

    private fun onSuccessLocked(
        entry: Entry,
        run: Run,
    ) {
        entry.hasSucceededOnce = true
        entry.painted = true
        entry.attempt = 0
        entry.awaitingWake = false
        entry.terminal = false
        entry.externalCancelRequeued = false
        coverage.recordSuccess(entry.key, run.startSeq)
        noteFreshLocked(entry.key)
        entry.completeAttemptWaiters(run.attemptNumber, Result.success(Unit))
        if (entry.staleSerial == run.serial) {
            if (!run.quiet || entry.state.value != ProjectionState.Stale) entry.state.value = ProjectionState.Fresh
            if (entry.state.value == ProjectionState.Fresh) {
                entry.demand = false
                entry.settle()
            }
        } else {
            entry.state.value = ProjectionState.Stale
            // Invalidated in flight: `ensureFresh` waiters wait for the rerun below, not this
            // stale answer. A manual refresh's rerun is its caller's to wait for, not theirs.
            if (entry.manual) entry.settle()
        }
        if (entry.state.value != ProjectionState.Fresh && (entry.demand || entry.manual)) {
            enqueueLocked(entry, quiet = false, headStart = false)
            return
        }
        val forced = entry.confirmAfterRun
        entry.confirmAfterRun = false
        if (entry.visible) confirmLocked(entry, force = forced)
    }

    private fun onFailureLocked(
        entry: Entry,
        run: Run,
        error: Throwable,
    ) {
        entry.completeAttemptWaiters(run.attemptNumber, Result.failure(error))
        if (!run.quiet) entry.state.value = ProjectionState.Stale
        entry.attempt += 1
        entry.retryQuiet = run.quiet
        if (entry.manual) {
            // A manual refresh arrived during this attempt: it runs now, not after a backoff.
            enqueueLocked(entry, quiet = false, headStart = false)
            return
        }
        if (SyncFailureClassifier.isTerminal(error)) {
            // 401/403 or a missing session: retrying cannot help. The store surfaced it; the key
            // waits for an explicit request (ensureFresh, refresh, invalidate) or a new profile.
            entry.terminal = true
            entry.settle()
            return
        }
        if (!(entry.visible || entry.hasWaiters)) {
            entry.settle()
            return
        }
        if (pausedLocked()) {
            entry.awaitingWake = true
            entry.settle()
            return
        }
        val delayMs = SyncRetryBackoff.delayMs(entry.attempt - 1, unitRandom())
        entry.retryJob =
            scope.launch {
                wait(delayMs)
                onRetryDue(entry)
            }
    }

    private fun onRetryDue(entry: Entry) {
        synchronized(lock) {
            if (entries[entry.key] !== entry) return
            entry.retryJob = null
            if (pausedLocked()) {
                entry.awaitingWake = true
                entry.settle()
                return
            }
            if (!(entry.visible || entry.hasWaiters)) {
                entry.settle()
                return
            }
            if (entry.job == null && !dispatcher.isPending(entry.key)) {
                enqueueLocked(entry, quiet = entry.retryQuiet && entry.state.value == ProjectionState.Fresh, headStart = false)
            }
        }
        pump()
    }

    /**
     * Cancellation is not a failed attempt: the attempt count stays, nothing backs off. A request
     * cancelled under a load the coordinator did not cancel runs once more at once; when that is
     * cancelled too the key waits for a wake (lease live, path ready, foreground, manual).
     */
    private fun onCancelledLocked(
        entry: Entry,
        run: Run,
        preempted: Boolean,
        external: Boolean,
    ) {
        if (!run.quiet && entry.state.value == ProjectionState.Syncing) entry.state.value = ProjectionState.Stale
        if (preempted && (entry.demand || run.quiet)) {
            enqueueLocked(entry, quiet = run.quiet, headStart = false)
            return
        }
        if (external && (entry.visible || entry.hasWaiters)) {
            if (!entry.externalCancelRequeued) {
                entry.externalCancelRequeued = true
                enqueueLocked(entry, quiet = run.quiet && entry.state.value == ProjectionState.Fresh, headStart = false)
                return
            }
            entry.awaitingWake = true
            entry.retryQuiet = run.quiet
        }
        entry.failAttemptWaiters(SyncCancelledException())
        entry.settle()
    }

    // endregion

    private inner class Handle(
        val id: Long,
        val key: ProjectionKey,
    ) : SyncRegistration {
        override fun close() {
            unregister(this)
        }
    }

    private data class BackgroundWork(
        val id: Long,
    )

    private class BackgroundState {
        val granted = CompletableDeferred<Unit>()
        var job: Job? = null
        var preempted = false
    }

    private class AttemptWaiter(
        val minAttempt: Long,
    ) {
        val result = CompletableDeferred<Result<Unit>>()
    }

    private class Run(
        val entry: Entry,
        var serial: Long,
        val startSeq: Long,
        val quiet: Boolean,
        val attemptNumber: Long,
    )

    private sealed interface Outcome {
        data object Success : Outcome

        /** [external]: the request was cancelled while this load was not (not our cancel). */
        data class Cancelled(
            val external: Boolean = false,
        ) : Outcome

        data class Failure(
            val error: Throwable,
        ) : Outcome
    }

    /** Guarded by [lock], except [state] which observers read. */
    private class Entry(
        val key: ProjectionKey,
    ) {
        val state = MutableStateFlow(ProjectionState.Stale)
        val handles = mutableSetOf<Long>()
        var loader: (suspend () -> Unit)? = null
        var spec = LoadSpec()
        var visibleHolders = 0
        val visible: Boolean get() = visibleHolders > 0
        var hasSucceededOnce = false
        var painted = false
        var staleSerial = 0L
        var demand = false
        var manual = false
        var queuedQuiet = false
        var runningQuiet = false
        var retryQuiet = false
        var confirmAfterRun = false
        var confirmQueued = false
        var externalCancelRequeued = false

        /** The last read failed terminally ([SyncFailureClassifier]): no retries, no passes. */
        var terminal = false
        var preempted = false
        var notBeforeMs: Long? = null

        /** Load-group collect window ([SyncPolicy.GROUP_COLLECT_MS]); holds even with a live lease. */
        var collectUntilMs: Long? = null
        var job: Job? = null
        var attempt = 0
        var attemptsStarted = 0L
        var loaderStarted = false
        var retryJob: Job? = null
        var awaitingWake = false
        val settleWaiters = mutableListOf<CompletableDeferred<Unit>>()
        val attemptWaiters = mutableListOf<AttemptWaiter>()

        val hasWaiters: Boolean get() = settleWaiters.isNotEmpty() || attemptWaiters.isNotEmpty()

        fun settle() {
            settleWaiters.forEach { it.complete(Unit) }
            settleWaiters.clear()
        }

        fun completeAttemptWaiters(
            attemptNumber: Long,
            result: Result<Unit>,
        ) {
            val done = attemptWaiters.filter { it.minAttempt <= attemptNumber }
            done.forEach { it.result.complete(result) }
            attemptWaiters.removeAll(done)
        }

        fun failAttemptWaiters(error: Throwable) {
            attemptWaiters.forEach { it.result.complete(Result.failure(error)) }
            attemptWaiters.clear()
        }
    }

    private companion object {
        const val ALL_TARGETS = "*"
    }
}
