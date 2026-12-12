package dev.opencode.mobile.domain.sync

import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.event.EventStreamConnectionState
import dev.opencode.mobile.domain.event.FakeForegroundEventStream
import dev.opencode.mobile.domain.event.FakeWorldSignals
import dev.opencode.mobile.domain.event.OpencodeEvent
import dev.opencode.mobile.domain.event.ResumeTiming
import dev.opencode.mobile.domain.event.WorldSignal
import dev.opencode.mobile.domain.message.MessageError
import dev.opencode.mobile.domain.session.CoalescedRead
import dev.opencode.mobile.domain.session.SessionError
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultSyncCoordinatorTest {
    private val dispatcher = StandardTestDispatcher()

    // region Basics kept from the gated coordinator

    @Test
    fun register_startsStale_untilSuccessfulLoader() =
        runTest(dispatcher) {
            val env = env()
            val key = ProjectionKey.SessionList("/repo")
            env.coordinator.register(key) { }
            env.coordinator.visible(key, true)
            assertEquals(ProjectionState.Stale, env.coordinator.observe(key).first())

            env.coordinator.ensureFresh(key)
            runCurrent()
            assertEquals(ProjectionState.Fresh, env.coordinator.observe(key).first())
        }

    @Test
    fun ensureFresh_singleFlight() =
        runTest(dispatcher) {
            val env = env()
            val key = ProjectionKey.SessionList("/repo")
            val started = AtomicInteger(0)
            val gate = CompletableDeferred<Unit>()
            env.coordinator.register(key) {
                started.incrementAndGet()
                gate.await()
            }
            env.coordinator.visible(key, true)
            val first = async { env.coordinator.ensureFresh(key) }
            val second = async { env.coordinator.ensureFresh(key) }
            runCurrent()
            assertEquals(1, started.get())
            assertEquals(ProjectionState.Syncing, env.coordinator.observe(key).first())
            gate.complete(Unit)
            first.await()
            second.await()
            assertEquals(1, started.get())
            assertEquals(ProjectionState.Fresh, env.coordinator.observe(key).first())
        }

    @Test
    fun invalidate_doesNotCallNetwork() =
        runTest(dispatcher) {
            val env = env()
            val key = ProjectionKey.SessionList("/repo")
            val loads = AtomicInteger(0)
            env.coordinator.register(key) { loads.incrementAndGet() }
            env.coordinator.visible(key, true)
            env.coordinator.ensureFresh(key)
            runCurrent()
            assertEquals(1, loads.get())

            env.coordinator.invalidate(key)
            runCurrent()
            assertEquals(ProjectionState.Stale, env.coordinator.observe(key).first())
            assertEquals(1, loads.get())
        }

    @Test
    fun invalidateDuringLoad_letsItCommitThenRunsOnceMore() =
        runTest(dispatcher) {
            val env = env()
            val key = ProjectionKey.SessionList("/repo")
            val loads = AtomicInteger(0)
            val gate = CompletableDeferred<Unit>()
            env.coordinator.register(key) {
                loads.incrementAndGet()
                if (loads.get() == 1) gate.await()
            }
            env.coordinator.visible(key, true)
            val job = async { env.coordinator.ensureFresh(key) }
            runCurrent()
            env.coordinator.invalidate(key)
            gate.complete(Unit)
            job.await()
            runCurrent()
            assertEquals(2, loads.get())
            assertEquals(ProjectionState.Fresh, env.coordinator.observe(key).first())
        }

    /** Race found on iOS: a waiter must not return on the answer of a load invalidated in flight. */
    @Test
    fun ensureFreshWaiter_waitsForTheRerunOfALoadInvalidatedInFlight() =
        runTest(dispatcher) {
            val env = env()
            val key = ProjectionKey.SessionList("/repo")
            val gates = listOf(CompletableDeferred<Unit>(), CompletableDeferred<Unit>())
            val loads = AtomicInteger(0)
            env.coordinator.register(key) { gates[loads.getAndIncrement()].await() }
            env.coordinator.visible(key, true)
            val waiter = async { env.coordinator.ensureFresh(key) }
            runCurrent()
            assertEquals(1, loads.get())

            env.coordinator.invalidate(key)
            gates[0].complete(Unit)
            runCurrent()

            assertEquals("the rerun started", 2, loads.get())
            assertFalse("the waiter is not released by the stale answer", waiter.isCompleted)
            assertEquals(ProjectionState.Syncing, env.coordinator.observe(key).first())

            gates[1].complete(Unit)
            runCurrent()
            assertTrue(waiter.isCompleted)
            assertEquals(ProjectionState.Fresh, env.coordinator.observe(key).first())
        }

    @Test
    fun ensureFreshWaiter_doesNotWaitForAManualRefreshThatInvalidatedItsLoad() =
        runTest(dispatcher) {
            val env = env()
            val key = ProjectionKey.SessionList("/repo")
            val gates = listOf(CompletableDeferred<Unit>(), CompletableDeferred<Unit>())
            val loads = AtomicInteger(0)
            env.coordinator.register(key) { gates[loads.getAndIncrement()].await() }
            env.coordinator.visible(key, true)
            val waiter = async { env.coordinator.ensureFresh(key) }
            runCurrent()

            val refresh = async { env.coordinator.refresh(key) }
            runCurrent()
            gates[0].complete(Unit)
            runCurrent()

            assertTrue(waiter.isCompleted)
            assertEquals(2, loads.get())
            assertFalse("the refresh caller waits for its own read", refresh.isCompleted)
            gates[1].complete(Unit)
            assertTrue(refresh.await().isSuccess)
        }

    @Test
    fun bootstrap_leavesInvisibleStale() =
        runTest(dispatcher) {
            val env = env()
            val hidden = ProjectionKey.Questions("/repo")
            val loads = AtomicInteger(0)
            env.coordinator.register(hidden) { loads.incrementAndGet() }
            env.coordinator.visible(hidden, false)
            env.coordinator.bootstrap(SyncBootstrapReason.Manual)
            runCurrent()
            assertEquals(0, loads.get())
            assertEquals(ProjectionState.Stale, env.coordinator.observe(hidden).first())
        }

    @Test
    fun oldFlowTeardown_keepsTheNewFlowVisible() =
        runTest(dispatcher) {
            val env = env()
            val key = ProjectionKey.SessionStatuses("/repo")
            var loads = 0
            val old = env.coordinator.register(key) { loads += 1 }
            env.coordinator.visible(key, true)
            val new = env.coordinator.register(key) { loads += 1 }
            env.coordinator.visible(key, true)

            env.coordinator.visible(key, false)
            env.coordinator.unregister(old)
            env.coordinator.invalidate(key)
            env.coordinator.bootstrap(SyncBootstrapReason.Manual)
            runCurrent()

            assertEquals(1, loads)
            env.coordinator.unregister(new)
        }

    @Test
    fun beginProfileSwitch_discardsInFlightLoaderFromOldGeneration() =
        runTest(dispatcher) {
            val env = env()
            val key = ProjectionKey.SessionList("/repo")
            val started = CompletableDeferred<Unit>()
            val finish = CompletableDeferred<Unit>()
            var committed = false
            env.coordinator.register(key) {
                started.complete(Unit)
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    finish.await()
                    committed = true
                }
            }
            env.coordinator.visible(key, true)
            val job = async { env.coordinator.ensureFresh(key) }
            runCurrent()
            started.await()
            env.coordinator.beginProfileSwitch(2)
            job.cancel()
            finish.complete(Unit)
            runCurrent()
            assertTrue(committed)
            assertEquals(ProjectionState.Stale, env.coordinator.observe(key).first())
            assertEquals(2, env.coordinator.profileGeneration)
        }

    @Test
    fun loadStamp_fromAnotherConnectionIsNotCurrent_evenInTheSameGeneration() =
        runTest(dispatcher) {
            var connection = "server-a"
            val coordinator =
                DefaultSyncCoordinator(
                    liveConnection = FakeForegroundEventStream(),
                    worldSignals = FakeWorldSignals(),
                    scope = backgroundScope,
                    nowMs = { dispatcher.scheduler.currentTime },
                    wait = { delay(it) },
                    connectionIdentity = { connection },
                )
            coordinator.beginProfileSwitch(2)
            val startedOnA = coordinator.loadStamp()
            assertTrue(coordinator.isCurrent(startedOnA))

            connection = "server-b"

            assertFalse(coordinator.isCurrent(startedOnA))
        }

    // endregion

    // region REST never waits for SSE; per-key confirmation

    @Test
    fun firstLoad_runsWhileNoLeaseIsLive() =
        runTest(dispatcher) {
            val env = env(connected = false)
            val key = ProjectionKey.SessionList("/repo")
            val loads = AtomicInteger(0)
            env.coordinator.register(key) { loads.incrementAndGet() }
            env.coordinator.visible(key, true)

            env.coordinator.ensureFresh(key)
            runCurrent()

            assertEquals(1, loads.get())
            assertEquals(ProjectionState.Fresh, env.coordinator.observe(key).first())
        }

    @Test
    fun laterLoads_runWhileLeasesAreDown() =
        runTest(dispatcher) {
            val env = env()
            val key = ProjectionKey.SessionList("/repo")
            val loads = AtomicInteger(0)
            env.coordinator.register(key) { loads.incrementAndGet() }
            env.coordinator.visible(key, true)
            env.coordinator.ensureFresh(key)
            runCurrent()

            env.stream.setConnectionState(EventStreamConnectionState.Reconnecting)
            runCurrent()
            // A drop marks nothing stale and reads nothing.
            assertEquals(ProjectionState.Fresh, env.coordinator.observe(key).first())
            assertEquals(1, loads.get())

            env.coordinator.invalidate(key)
            env.coordinator.ensureFresh(key)
            runCurrent()
            assertEquals(2, loads.get())
            assertEquals(ProjectionState.Fresh, env.coordinator.observe(key).first())
        }

    @Test
    fun loadStartedBeforeLeaseWentLive_isReReadExactlyOnce_quietly() =
        runTest(dispatcher) {
            val env = env(connected = false, protocol = ServerProtocol.V2)
            val key = ProjectionKey.SessionList("/repo")
            val loads = AtomicInteger(0)
            val states = CopyOnWriteArrayList<ProjectionState>()
            env.coordinator.register(key) { loads.incrementAndGet() }
            env.coordinator.visible(key, true)
            env.coordinator.ensureFresh(key)
            runCurrent()
            assertEquals(1, loads.get())
            backgroundScope.launch { env.coordinator.observe(key).collect { states += it } }
            runCurrent()

            env.stream.openTarget("api/event")
            runCurrent()
            assertEquals(2, loads.get())

            advanceTimeBy(60_000)
            runCurrent()
            assertEquals("one confirm per lease-live transition", 2, loads.get())
            assertEquals("a confirm read is quiet", listOf(ProjectionState.Fresh), states.distinct())
        }

    @Test
    fun loadStartedAfterLeaseWentLive_isNotReRead() =
        runTest(dispatcher) {
            val env = env(connected = false, protocol = ServerProtocol.V2)
            env.stream.openTarget("api/event")
            runCurrent()
            val key = ProjectionKey.SessionList("/repo")
            val loads = AtomicInteger(0)
            env.coordinator.register(key) { loads.incrementAndGet() }
            env.coordinator.visible(key, true)
            env.coordinator.ensureFresh(key)
            runCurrent()

            advanceTimeBy(60_000)
            runCurrent()

            assertEquals(1, loads.get())
        }

    /** PR review: a key shown after its lease went live (while it was hidden) gets its confirm read. */
    @Test
    fun aKeyBecomingVisibleAfterItsLeaseWentLive_isConfirmedOnce() =
        runTest(dispatcher) {
            val env = env(connected = false, protocol = ServerProtocol.V2)
            val key = ProjectionKey.SessionList("/repo")
            val loads = AtomicInteger(0)
            env.coordinator.register(key) { loads.incrementAndGet() }
            env.coordinator.visible(key, true)
            env.coordinator.ensureFresh(key)
            runCurrent()
            env.coordinator.visible(key, false)
            env.stream.openTarget("api/event")
            runCurrent()
            assertEquals("hidden: no confirm yet", 1, loads.get())

            env.coordinator.visible(key, true)
            runCurrent()
            assertEquals(2, loads.get())
            assertEquals(ProjectionState.Fresh, env.coordinator.observe(key).first())

            env.coordinator.visible(key, false)
            env.coordinator.visible(key, true)
            runCurrent()
            assertEquals("once per lease-live transition", 2, loads.get())
        }

    /** PR review: 401/403/404 are terminal for the key (same rule as iOS), others retry. */
    @Test
    fun aTerminalFailureStopsRetries_untilAnExplicitRequest() =
        runTest(dispatcher) {
            val env = env()
            val key = ProjectionKey.Transcript("/repo", "ses-gone")
            val attempts = AtomicInteger(0)
            env.coordinator.register(key) {
                attempts.incrementAndGet()
                // As a store wraps it.
                throw IllegalStateException("load failed", SessionError.Http(404, "Session not found"))
            }
            env.coordinator.visible(key, true)
            env.coordinator.ensureFresh(key)
            runCurrent()
            advanceTimeBy(60_000)
            env.world.emit(WorldSignal.PathReady)
            env.coordinator.bootstrap(SyncBootstrapReason.ServerConnected)
            runCurrent()
            assertEquals("no retry, no wake, no pass", 1, attempts.get())
            assertEquals(ProjectionState.Stale, env.coordinator.observe(key).first())

            env.coordinator.ensureFresh(key)
            runCurrent()
            assertEquals("an explicit request reads once more", 2, attempts.get())
        }

    @Test
    fun failureClassifier_terminalOnly401_403_404_throughWrappers() {
        fun http(code: Int) = IllegalStateException("wrapped", SessionError.Http(code, null))
        assertTrue(SyncFailureClassifier.isTerminal(http(401)))
        assertTrue(SyncFailureClassifier.isTerminal(http(403)))
        assertTrue(SyncFailureClassifier.isTerminal(http(404)))
        assertTrue(SyncFailureClassifier.isTerminal(MessageError.Http(404, null)))
        assertFalse(SyncFailureClassifier.isTerminal(http(500)))
        assertFalse(SyncFailureClassifier.isTerminal(http(429)))
        assertFalse(SyncFailureClassifier.isTerminal(java.io.IOException("offline")))
    }

    @Test
    fun leaseThatGoesLiveDuringALoad_confirmsOnceAfterIt() =
        runTest(dispatcher) {
            val env = env(connected = false, protocol = ServerProtocol.V2)
            val key = ProjectionKey.SessionList("/repo")
            val loads = AtomicInteger(0)
            val gate = CompletableDeferred<Unit>()
            env.coordinator.register(key) {
                if (loads.incrementAndGet() == 1) gate.await()
            }
            env.coordinator.visible(key, true)
            val first = async { env.coordinator.ensureFresh(key) }
            runCurrent()
            env.stream.openTarget("api/event")
            runCurrent()
            assertEquals(1, loads.get())

            gate.complete(Unit)
            first.await()
            runCurrent()

            assertEquals(2, loads.get())
        }

    @Test
    fun v1_slowProjectLeaseDefersOnlyItsOwnKeys_andOneDropLeavesOthersAlone() =
        runTest(dispatcher) {
            val env = env(connected = false, protocol = ServerProtocol.V1, directories = listOf("/a", "/b"))
            env.stream.openTarget("global/event")
            env.stream.openTarget("event:/a")
            runCurrent()
            val listA = ProjectionKey.SessionList("/a")
            val listB = ProjectionKey.SessionList("/b")
            val loadsA = AtomicInteger(0)
            val loadsB = AtomicInteger(0)
            env.coordinator.register(listA) { loadsA.incrementAndGet() }
            env.coordinator.register(listB) { loadsB.incrementAndGet() }
            env.coordinator.visible(listA, true)
            env.coordinator.visible(listB, true)

            env.coordinator.ensureFresh(listA)
            env.coordinator.ensureFresh(listB)
            runCurrent()
            assertEquals("/b loads while its lease is still connecting", 1, loadsB.get())
            assertEquals(ProjectionState.Fresh, env.coordinator.observe(listB).first())

            env.stream.openTarget("event:/b")
            runCurrent()
            assertEquals(1, loadsA.get())
            assertEquals(2, loadsB.get())

            env.stream.closeTarget("event:/a")
            runCurrent()
            assertEquals(ProjectionState.Fresh, env.coordinator.observe(listA).first())
            assertEquals(ProjectionState.Fresh, env.coordinator.observe(listB).first())
            assertEquals(1, loadsA.get())
            assertEquals(2, loadsB.get())

            env.stream.openTarget("event:/a")
            runCurrent()
            assertEquals("only /a confirms after its own reconnect", 2, loadsA.get())
            assertEquals(2, loadsB.get())
        }

    @Test
    fun headStart_paintedKeyWaitsAtMost250ms_forItsLease() =
        runTest(dispatcher) {
            val env = env(connected = false, protocol = ServerProtocol.V2)
            val key = ProjectionKey.SessionList("/repo")
            val loadedAt = CopyOnWriteArrayList<Long>()
            env.coordinator.register(key) { loadedAt += dispatcher.scheduler.currentTime }
            env.coordinator.visible(key, true)
            env.coordinator.markPainted(key)

            backgroundScope.launch { env.coordinator.ensureFresh(key) }
            runCurrent()
            assertTrue(loadedAt.isEmpty())
            advanceTimeBy(SyncPolicy.LEASE_HEAD_START_MS - 1)
            runCurrent()
            assertTrue(loadedAt.isEmpty())
            advanceTimeBy(2)
            runCurrent()

            assertEquals(listOf(SyncPolicy.LEASE_HEAD_START_MS), loadedAt.map { it })
        }

    @Test
    fun headStart_endsWhenTheLeaseGoesLive_soOneReadIsEnough() =
        runTest(dispatcher) {
            val env = env(connected = false, protocol = ServerProtocol.V2)
            val key = ProjectionKey.SessionList("/repo")
            val loadedAt = CopyOnWriteArrayList<Long>()
            env.coordinator.register(key) { loadedAt += dispatcher.scheduler.currentTime }
            env.coordinator.visible(key, true)
            env.coordinator.markPainted(key)

            backgroundScope.launch { env.coordinator.ensureFresh(key) }
            advanceTimeBy(100)
            env.stream.openTarget("api/event")
            runCurrent()
            advanceTimeBy(10_000)
            runCurrent()

            assertEquals(listOf(100L), loadedAt.toList())
        }

    @Test
    fun headStart_isZeroWithoutAPaintedFrame() =
        runTest(dispatcher) {
            val env = env(connected = false, protocol = ServerProtocol.V2)
            val key = ProjectionKey.SessionList("/repo")
            val loadedAt = CopyOnWriteArrayList<Long>()
            env.coordinator.register(key) { loadedAt += dispatcher.scheduler.currentTime }
            env.coordinator.visible(key, true)

            backgroundScope.launch { env.coordinator.ensureFresh(key) }
            runCurrent()

            assertEquals(listOf(0L), loadedAt.toList())
        }

    // endregion

    // region Manual refresh

    @Test
    fun manualRefresh_runsWithoutALiveLease_andReturnsItsFailure() =
        runTest(dispatcher) {
            val env = env(connected = false)
            val key = ProjectionKey.SessionList("/repo")
            val loads = AtomicInteger(0)
            env.coordinator.register(key) {
                loads.incrementAndGet()
                error("server down")
            }
            env.coordinator.visible(key, true)
            env.coordinator.markPainted(key)

            val result = env.coordinator.refresh(key)

            assertTrue(result.isFailure)
            assertEquals("server down", result.exceptionOrNull()?.message)
            assertEquals(1, loads.get())
            assertEquals(0L, dispatcher.scheduler.currentTime)
        }

    @Test
    fun manualRefresh_runsEvenWithoutANetworkPath() =
        runTest(dispatcher) {
            val env = env()
            val key = ProjectionKey.SessionList("/repo")
            val loads = AtomicInteger(0)
            env.coordinator.register(key) { loads.incrementAndGet() }
            env.coordinator.visible(key, true)
            env.world.emit(WorldSignal.PathLost)
            runCurrent()

            val result = env.coordinator.refresh(key)

            assertTrue(result.isSuccess)
            assertEquals(1, loads.get())
        }

    @Test
    fun manualRefreshDuringALoad_returnsTheReadThatStartedAfterIt() =
        runTest(dispatcher) {
            val env = env()
            val key = ProjectionKey.SessionList("/repo")
            val loads = AtomicInteger(0)
            val gate = CompletableDeferred<Unit>()
            env.coordinator.register(key) {
                val n = loads.incrementAndGet()
                if (n == 1) gate.await()
                if (n == 2) error("second read failed")
            }
            env.coordinator.visible(key, true)
            backgroundScope.launch { env.coordinator.ensureFresh(key) }
            runCurrent()

            val refresh = async { env.coordinator.refresh(key) }
            runCurrent()
            gate.complete(Unit)
            val result = refresh.await()

            assertEquals(2, loads.get())
            assertEquals("second read failed", result.exceptionOrNull()?.message)
        }

    // endregion

    // region Scheduling

    @Test
    fun focusedTranscriptGetsASlot_andListsDoNotWaitForIt() =
        runTest(dispatcher) {
            val env = env()
            val running = CopyOnWriteArrayList<String>()
            val gates = mutableMapOf<String, CompletableDeferred<Unit>>()
            val transcript = ProjectionKey.Transcript("/repo", "ses-1")
            val lists = (1..5).map { ProjectionKey.SessionList("/p$it") }

            fun register(
                key: ProjectionKey,
                name: String,
            ) {
                val gate = CompletableDeferred<Unit>().also { gates[name] = it }
                env.coordinator.register(key) {
                    running += name
                    try {
                        gate.await()
                    } finally {
                        running -= name
                    }
                }
                env.coordinator.visible(key, true)
            }
            lists.forEachIndexed { index, key -> register(key, "list${index + 1}") }
            register(transcript, "transcript")
            env.coordinator.markFocused(transcript)

            lists.forEach { key -> launch { env.coordinator.ensureFresh(key) } }
            launch { env.coordinator.ensureFresh(transcript) }
            runCurrent()

            assertEquals(4, running.size)
            assertTrue("transcript" in running)
            assertEquals(3, running.count { it.startsWith("list") })

            gates.getValue("list1").complete(Unit)
            runCurrent()
            assertTrue("a list starts while the transcript still runs", "list4" in running)
            assertTrue("transcript" in running)
            gates.values.forEach { it.complete(Unit) }
        }

    @Test
    fun neverMoreThanFourLoads_secondaryAtMostTwo() =
        runTest(dispatcher) {
            val env = env()
            val concurrent = AtomicInteger(0)
            var peak = 0
            var peakSecondary = 0
            val secondaryRunning = AtomicInteger(0)
            val release = CompletableDeferred<Unit>()
            val keys =
                (1..4).map { ProjectionKey.Todos("/repo", "s$it") } +
                    (1..4).map { ProjectionKey.SessionList("/p$it") }
            keys.forEach { key ->
                env.coordinator.register(key) {
                    val now = concurrent.incrementAndGet()
                    peak = maxOf(peak, now)
                    if (key is ProjectionKey.Todos) peakSecondary = maxOf(peakSecondary, secondaryRunning.incrementAndGet())
                    try {
                        release.await()
                    } finally {
                        concurrent.decrementAndGet()
                        if (key is ProjectionKey.Todos) secondaryRunning.decrementAndGet()
                    }
                }
                env.coordinator.visible(key, true)
            }
            keys.forEach { key -> launch { env.coordinator.ensureFresh(key) } }
            runCurrent()
            assertEquals(3, concurrent.get())
            release.complete(Unit)
            runCurrent()

            assertTrue(peak <= SyncPolicy.MAX_CONCURRENT_LOADS)
            assertTrue(peakSecondary <= SyncPolicy.MAX_SECONDARY_AND_BACKGROUND_LOADS)
            keys.forEach { assertEquals(ProjectionState.Fresh, env.coordinator.observe(it).first()) }
        }

    @Test
    fun backgroundWorkIsPreemptedByInteractiveWhenSlotsAreFull() =
        runTest(dispatcher) {
            val env = env()
            val gate = CompletableDeferred<Unit>()
            val lists = (1..2).map { ProjectionKey.SessionList("/p$it") }
            val transcript = ProjectionKey.Transcript("/repo", "ses-1")
            (lists + transcript).forEach { key ->
                env.coordinator.register(key) { gate.await() }
                env.coordinator.visible(key, true)
            }
            val manual = ProjectionKey.SessionList("/manual")
            val manualLoads = AtomicInteger(0)
            env.coordinator.register(manual) { manualLoads.incrementAndGet() }
            env.coordinator.visible(manual, true)
            env.coordinator.markFocused(transcript)

            val prefetch = async { env.coordinator.runBackground { awaitCancellation() } }
            runCurrent()
            (lists + transcript).forEach { key -> launch { env.coordinator.ensureFresh(key) } }
            runCurrent()

            val refresh = async { env.coordinator.refresh(manual) }
            runCurrent()

            assertFalse("prefetch was preempted", prefetch.await())
            assertTrue(refresh.await().isSuccess)
            assertEquals(1, manualLoads.get())
            gate.complete(Unit)
        }

    @Test
    fun groupedKeysStartTogether_andTakeOneSlot() =
        runTest(dispatcher) {
            val env = env()
            val running = AtomicInteger(0)
            var peak = 0
            val release = CompletableDeferred<Unit>()
            val statuses = (1..3).map { ProjectionKey.SessionStatuses("/p$it") }
            val lists = (1..2).map { ProjectionKey.SessionList("/p$it") }
            statuses.forEach { key ->
                env.coordinator.register(key, LoadSpec(group = "statuses")) {
                    peak = maxOf(peak, running.incrementAndGet())
                    release.await()
                }
                env.coordinator.visible(key, true)
            }
            lists.forEach { key ->
                env.coordinator.register(key) {
                    peak = maxOf(peak, running.incrementAndGet())
                    release.await()
                }
                env.coordinator.visible(key, true)
            }

            env.coordinator.bootstrap(SyncBootstrapReason.Manual)
            advanceTimeBy(SyncPolicy.GROUP_COLLECT_MS)
            runCurrent()

            assertEquals("three statuses in one slot plus two lists", 5, running.get())
            release.complete(Unit)
        }

    /** E2E: a v2 cold start sent one `/api/session/active` per project as their keys arrived apart. */
    @Test
    fun coldStart_statusesOfThreeProjectsRegisteringApart_sendOneActiveRead() =
        runTest(dispatcher) {
            val env = env(connected = false, protocol = ServerProtocol.V2)
            val active = CoalescedRead<Int>(backgroundScope)
            var activeRequests = 0
            val startedAt = CopyOnWriteArrayList<Long>()
            val keys = (1..3).map { ProjectionKey.SessionStatuses("/p$it") }

            keys.forEachIndexed { index, key ->
                env.coordinator.register(key, LoadSpec(group = "statuses")) {
                    startedAt += dispatcher.scheduler.currentTime
                    active.read {
                        activeRequests += 1
                        activeRequests
                    }
                }
                env.coordinator.visible(key, true)
                backgroundScope.launch { env.coordinator.ensureFresh(key) }
                runCurrent()
                if (index < keys.lastIndex) advanceTimeBy(20)
            }
            advanceTimeBy(1_000)
            runCurrent()

            assertEquals(1, activeRequests)
            assertEquals("all three started together", 1, startedAt.distinct().size)
            keys.forEach { assertEquals(ProjectionState.Fresh, env.coordinator.observe(it).first()) }
        }

    @Test
    fun aGroupStartTakesSiblingsStillInTheirHeadStart() {
        val dispatcherUnderTest = SyncDispatcher<String>()
        dispatcherUnderTest.enqueue("status-a", SyncPriority.Visible, group = "statuses")
        dispatcherUnderTest.enqueue("status-b", SyncPriority.Visible, group = "statuses")

        val started = dispatcherUnderTest.select { it == "status-a" }

        assertEquals(listOf(listOf("status-a", "status-b")), started)
    }

    @Test
    fun secondaryKeysOfTheFocusedDirectoryWaitForItsFirstFrame_atMostOneSecond() =
        runTest(dispatcher) {
            val env = env()
            val transcript = ProjectionKey.Transcript("/repo", "ses-1")
            val todos = ProjectionKey.Todos("/repo", "ses-1")
            val loadedAt = CopyOnWriteArrayList<Long>()
            val transcriptGate = CompletableDeferred<Unit>()
            env.coordinator.register(transcript) { transcriptGate.await() }
            env.coordinator.register(todos) { loadedAt += dispatcher.scheduler.currentTime }
            env.coordinator.visible(transcript, true)
            env.coordinator.visible(todos, true)
            env.coordinator.markFocused(transcript)

            launch { env.coordinator.ensureFresh(transcript) }
            launch { env.coordinator.ensureFresh(todos) }
            advanceTimeBy(SyncPolicy.SECONDARY_DEFER_MAX_MS - 1)
            runCurrent()
            assertTrue(loadedAt.isEmpty())
            advanceTimeBy(2)
            runCurrent()
            assertEquals(listOf(SyncPolicy.SECONDARY_DEFER_MAX_MS), loadedAt.toList())
            transcriptGate.complete(Unit)
        }

    // endregion

    // region Retry

    @Test
    fun backoffSequenceWithJitter_capsAtEightSeconds() =
        runTest(dispatcher) {
            val env = env(unitRandom = 0.0)
            val key = ProjectionKey.SessionList("/repo")
            val attemptsAt = CopyOnWriteArrayList<Long>()
            env.coordinator.register(key) {
                attemptsAt += dispatcher.scheduler.currentTime
                error("down")
            }
            env.coordinator.visible(key, true)
            backgroundScope.launch { env.coordinator.ensureFresh(key) }
            advanceTimeBy(40_000)
            runCurrent()

            val gaps = attemptsAt.zipWithNext { a, b -> b - a }
            // 0.5, 1, 2, 4, 8, 8 s at -20%.
            assertEquals(listOf(400L, 800L, 1_600L, 3_200L, 6_400L, 6_400L), gaps.take(6))
        }

    @Test
    fun retriesPauseOnPathLoss_andWakeOnPathReady() =
        runTest(dispatcher) {
            val env = env()
            val key = ProjectionKey.SessionList("/repo")
            val attempts = AtomicInteger(0)
            env.coordinator.register(key) {
                attempts.incrementAndGet()
                error("down")
            }
            env.coordinator.visible(key, true)
            backgroundScope.launch { env.coordinator.ensureFresh(key) }
            runCurrent()
            assertEquals(1, attempts.get())

            env.world.emit(WorldSignal.PathLost)
            runCurrent()
            advanceTimeBy(60_000)
            runCurrent()
            assertEquals("no timers while the path is lost", 1, attempts.get())

            env.world.emit(WorldSignal.PathReady)
            runCurrent()
            assertEquals(2, attempts.get())
        }

    @Test
    fun pathLossChangesNoState_andPathReadyConfirmsQuietlyOnce() =
        runTest(dispatcher) {
            val env = env()
            val key = ProjectionKey.Transcript("/repo", "ses-1")
            val loads = AtomicInteger(0)
            val states = CopyOnWriteArrayList<ProjectionState>()
            env.coordinator.register(key) { loads.incrementAndGet() }
            env.coordinator.visible(key, true)
            env.coordinator.ensureFresh(key)
            runCurrent()
            backgroundScope.launch { env.coordinator.observe(key).collect { states += it } }

            env.world.emit(WorldSignal.PathLost)
            runCurrent()
            assertEquals(1, loads.get())
            env.world.emit(WorldSignal.PathReady)
            runCurrent()
            advanceTimeBy(30_000)
            runCurrent()

            assertEquals(2, loads.get())
            assertEquals(listOf(ProjectionState.Fresh), states.distinct())
        }

    @Test
    fun retriesPauseWhileTheServerAnswersNoProtocol() =
        runTest(dispatcher) {
            val env = env()
            val key = ProjectionKey.SessionList("/repo")
            val attempts = AtomicInteger(0)
            env.coordinator.register(key) {
                attempts.incrementAndGet()
                error("down")
            }
            env.coordinator.visible(key, true)
            env.stream.setConnectionState(EventStreamConnectionState.Disconnected)
            runCurrent()
            backgroundScope.launch { env.coordinator.ensureFresh(key) }
            advanceTimeBy(60_000)
            runCurrent()

            assertEquals(1, attempts.get())
        }

    @Test
    fun aCoveringLeaseGoingLive_wakesTheRetryAtOnce() =
        runTest(dispatcher) {
            val env = env(connected = false, protocol = ServerProtocol.V2)
            val key = ProjectionKey.SessionList("/repo")
            val attempts = AtomicInteger(0)
            env.coordinator.register(key) {
                if (attempts.incrementAndGet() < 4) error("down")
            }
            env.coordinator.visible(key, true)
            backgroundScope.launch { env.coordinator.ensureFresh(key) }
            advanceTimeBy(500 + 1_000 + 1)
            runCurrent()
            assertEquals(3, attempts.get())

            env.stream.openTarget("api/event")
            runCurrent()

            assertEquals(4, attempts.get())
            assertEquals(ProjectionState.Fresh, env.coordinator.observe(key).first())
        }

    @Test
    fun cancellationIsNotAFailedAttempt_andUnregisterCancelsTheLoad() =
        runTest(dispatcher) {
            val env = env()
            val key = ProjectionKey.SessionList("/repo")
            val cancelled = CompletableDeferred<Unit>()
            val attempts = AtomicInteger(0)
            val registration =
                env.coordinator.register(key) {
                    attempts.incrementAndGet()
                    try {
                        awaitCancellation()
                    } finally {
                        cancelled.complete(Unit)
                    }
                }
            env.coordinator.visible(key, true)
            val waiter = async { env.coordinator.ensureFresh(key) }
            runCurrent()

            env.coordinator.unregister(registration)
            runCurrent()
            waiter.await()
            assertTrue(cancelled.isCompleted)

            advanceTimeBy(30_000)
            runCurrent()
            assertEquals("no retry after a cancellation", 1, attempts.get())
        }

    @Test
    fun aRefreshCancelledByAProfileSwitch_reportsCancelled_withoutBackoff() =
        runTest(dispatcher) {
            val env = env()
            val key = ProjectionKey.SessionList("/repo")
            val attempts = AtomicInteger(0)
            env.coordinator.register(key) {
                attempts.incrementAndGet()
                awaitCancellation()
            }
            env.coordinator.visible(key, true)
            val refresh = async { env.coordinator.refresh(key) }
            runCurrent()

            env.coordinator.beginProfileSwitch(2)
            val result = refresh.await()
            advanceTimeBy(30_000)
            runCurrent()

            assertTrue(result.exceptionOrNull() is SyncCancelledException)
            assertEquals(1, attempts.get())
            assertEquals(ProjectionState.Stale, env.coordinator.observe(key).first())
        }

    // endregion

    // region Timing windows

    private fun syncLines(): List<String> =
        dev.opencode.mobile.domain.diagnostic.DiagnosticLogBuffer.shared
            .snapshot()
            .entries
            .map { it.message }
            .filter { it.startsWith("sync[") }

    @Test
    fun timingWindow_settlesOnceKeysAreFreshAndLeasesLive_countingTheConfirmReadTheLastLeaseTriggered() =
        runTest(dispatcher) {
            ResumeTiming.reset()
            val env = env(connected = false, protocol = ServerProtocol.V2)
            val key = ProjectionKey.SessionList("/repo")
            env.coordinator.register(key) { }
            env.coordinator.visible(key, true)
            ResumeTiming.begin(dev.opencode.mobile.domain.event.SyncWindowKind.ResumeStopped, dispatcher.scheduler.currentTime)
            env.coordinator.ensureFresh(key)
            runCurrent()
            assertTrue("the lease is not live yet", ResumeTiming.isOpen())

            env.stream.openTarget("api/event")
            runCurrent()

            assertFalse(ResumeTiming.isOpen())
            val line = syncLines().last()
            assertTrue(line, line.startsWith("sync[resume-stopped]: "))
            assertTrue(line, line.contains("confirm reads 1,"))
            assertTrue(line, line.contains("leases 1/1"))
        }

    /** E2E: a load ending as the late first frame lands must not close the window before the confirm read. */
    @Test
    fun timingWindow_waitsForTheLeaseTheCoordinatorHasProcessed_notTheNewestSnapshot() =
        runTest(dispatcher) {
            ResumeTiming.reset()
            val env = env(connected = false, protocol = ServerProtocol.V2)
            val key = ProjectionKey.SessionList("/repo")
            val gate = CompletableDeferred<Unit>()
            val loads = AtomicInteger(0)
            env.coordinator.register(key) { if (loads.incrementAndGet() == 1) gate.await() }
            env.coordinator.visible(key, true)
            ResumeTiming.begin(dev.opencode.mobile.domain.event.SyncWindowKind.ColdStart, dispatcher.scheduler.currentTime)
            backgroundScope.launch { env.coordinator.ensureFresh(key) }
            runCurrent()

            // The load ends first in this round; the snapshot already says the lease is live.
            gate.complete(Unit)
            env.stream.openTarget("api/event")
            runCurrent()

            assertEquals("the lease going live re-read the key once", 2, loads.get())
            assertFalse(ResumeTiming.isOpen())
            val line = syncLines().last()
            assertTrue(line, line.startsWith("sync[cold-start]: "))
            assertTrue(line, line.contains("leases 1/1"))
            assertTrue(line, line.contains("confirm reads 1,"))
        }

    @Test
    fun timingWindow_withNoWaitedKeyDoesNotSettle() =
        runTest(dispatcher) {
            ResumeTiming.reset()
            val env = env()
            ResumeTiming.begin(dev.opencode.mobile.domain.event.SyncWindowKind.ColdStart, dispatcher.scheduler.currentTime)
            env.coordinator.bootstrap(SyncBootstrapReason.Manual)
            runCurrent()

            assertTrue(ResumeTiming.isOpen())
            ResumeTiming.reset()
        }

    @Test
    fun sessionOpenWindow_waitsForTheTranscriptsTail() =
        runTest(dispatcher) {
            ResumeTiming.reset()
            val env = env()
            val key = ProjectionKey.Transcript("/repo", "ses-1")
            val gate = CompletableDeferred<Unit>()
            env.coordinator.register(key) { gate.await() }
            env.coordinator.visible(key, true)
            env.coordinator.markFocused(key)
            env.coordinator.openTimingWindow(dev.opencode.mobile.domain.event.SyncWindowKind.SessionOpen, key)
            backgroundScope.launch { env.coordinator.ensureFresh(key) }
            runCurrent()
            assertEquals(dev.opencode.mobile.domain.event.SyncWindowKind.SessionOpen, ResumeTiming.openWindowKind())

            gate.complete(Unit)
            runCurrent()
            assertTrue("tail Fresh: waits for the first painted frame", ResumeTiming.isOpen())
            ResumeTiming.markTranscriptFrame(dispatcher.scheduler.currentTime, "rest")

            assertFalse(ResumeTiming.isOpen())
            val line = syncLines().last()
            assertTrue(line, line.startsWith("sync[session-open]: ") && line.contains("transcript tail +"))
            assertTrue(line, line.contains("transcript frame rest +"))
        }

    /** iOS E2E gap: an empty or uncached session's window waited on Home's keys and leases. */
    @Test
    fun sessionOpenWindow_closesWhenItsTailIsFresh_whateverElseIsBusy() =
        runTest(dispatcher) {
            ResumeTiming.reset()
            val env = env(connected = false, protocol = ServerProtocol.V2)
            val busyList = ProjectionKey.SessionList("/home")
            val listGate = CompletableDeferred<Unit>()
            env.coordinator.register(busyList) { listGate.await() }
            env.coordinator.visible(busyList, true)
            backgroundScope.launch { env.coordinator.ensureFresh(busyList) }
            val transcript = ProjectionKey.Transcript("/repo", "ses-empty")
            env.coordinator.register(transcript) { }
            env.coordinator.visible(transcript, true)
            env.coordinator.markFocused(transcript)
            env.coordinator.openTimingWindow(dev.opencode.mobile.domain.event.SyncWindowKind.SessionOpen, transcript)

            backgroundScope.launch { env.coordinator.ensureFresh(transcript) }
            runCurrent()

            // Tail Fresh with a list still loading and no lease live: only the frame is awaited.
            ResumeTiming.markTranscriptFrame(dispatcher.scheduler.currentTime, "rest")
            assertFalse(ResumeTiming.isOpen())
            assertTrue(syncLines().last().startsWith("sync[session-open]: "))
            assertEquals(0L, dispatcher.scheduler.currentTime)
            listGate.complete(Unit)
        }

    /** Same as iOS: a session open never merges into an open window; leases and auth do not matter. */
    @Test
    fun aSessionOpenNeverMergesIntoAnOpenWindow() =
        runTest(dispatcher) {
            ResumeTiming.reset()
            // v1 with no lease live (as in an auth backoff): a reconnect window cannot settle.
            val env = env(connected = false, protocol = ServerProtocol.V1, directories = listOf("/repo"))
            val before = syncLines().size
            ResumeTiming.begin(dev.opencode.mobile.domain.event.SyncWindowKind.Reconnect, dispatcher.scheduler.currentTime)
            val transcript = ProjectionKey.Transcript("/repo", "ses-1")
            env.coordinator.openTimingWindow(dev.opencode.mobile.domain.event.SyncWindowKind.SessionOpen, transcript)
            assertEquals(before + 1, syncLines().size)
            assertTrue(syncLines().last().startsWith("sync[reconnect]:"))
            assertEquals(dev.opencode.mobile.domain.event.SyncWindowKind.SessionOpen, ResumeTiming.openWindowKind())
            env.coordinator.register(transcript) { }
            env.coordinator.visible(transcript, true)
            env.coordinator.ensureFresh(transcript)
            runCurrent()
            ResumeTiming.markTranscriptFrame(dispatcher.scheduler.currentTime, "rest")
            assertEquals(before + 2, syncLines().size)
            assertTrue(syncLines().last().startsWith("sync[session-open]:"))

            // A second open while the first is still open: a new window too.
            val other = ProjectionKey.Transcript("/repo", "ses-2")
            ResumeTiming.begin(dev.opencode.mobile.domain.event.SyncWindowKind.Reconnect, dispatcher.scheduler.currentTime)
            env.coordinator.openTimingWindow(dev.opencode.mobile.domain.event.SyncWindowKind.SessionOpen, other)
            env.coordinator.openTimingWindow(dev.opencode.mobile.domain.event.SyncWindowKind.SessionOpen, transcript)
            assertEquals(before + 4, syncLines().size)
            assertTrue(syncLines().last().startsWith("sync[session-open]:"))
            ResumeTiming.reset()
        }

    /** Same as iOS: before the starting stream published any target, a painted key still waits its head start. */
    @Test
    fun coldStartPaintedKeysWaitTheHeadStartBeforeAnyTargetIsPublished() =
        runTest(dispatcher) {
            val stream = FakeForegroundEventStream()
            val coordinator =
                DefaultSyncCoordinator(
                    liveConnection = stream,
                    worldSignals = FakeWorldSignals(),
                    scope = backgroundScope,
                    nowMs = { dispatcher.scheduler.currentTime },
                    wait = { delay(it) },
                    unitRandom = { 0.5 },
                )
            runCurrent()
            val key = ProjectionKey.SessionList("/repo")
            val loadedAt = CopyOnWriteArrayList<Long>()
            coordinator.register(key) { loadedAt += dispatcher.scheduler.currentTime }
            coordinator.visible(key, true)
            coordinator.markPainted(key)
            backgroundScope.launch { coordinator.ensureFresh(key) }
            advanceTimeBy(100)
            runCurrent()
            assertTrue(loadedAt.isEmpty())

            stream.applyConfig("profile", ServerProtocol.V1, listOf("/repo"))
            stream.setConnectionState(EventStreamConnectionState.Connecting)
            stream.openTarget("global/event")
            stream.openTarget("event:/repo")
            runCurrent()
            advanceTimeBy(10_000)
            runCurrent()

            assertEquals("one read, once its lease is live", listOf(100L), loadedAt.toList())
        }

    /** #1263 E2E: closes when the first frame is painted, or after the bounded wait (same as iOS). */
    @Test
    fun aSessionOpenWindowWaitsBoundedlyForTheFirstPaintedFrame() =
        runTest(dispatcher) {
            ResumeTiming.reset()
            val env = env()
            val painted = ProjectionKey.Transcript("/repo", "ses-painted")
            env.coordinator.openTimingWindow(dev.opencode.mobile.domain.event.SyncWindowKind.SessionOpen, painted)
            env.coordinator.register(painted) { }
            env.coordinator.visible(painted, true)
            env.coordinator.ensureFresh(painted)
            runCurrent()
            assertTrue(ResumeTiming.isOpen())
            val before = syncLines().size
            ResumeTiming.markTranscriptFrame(dispatcher.scheduler.currentTime, "rest")
            assertEquals(before + 1, syncLines().size)
            assertTrue(syncLines().last().contains("transcript frame rest"))

            // No frame ever comes: the window closes after the bounded wait. The first window's
            // wait is still pending (it closed on its frame, so it does nothing).
            advanceTimeBy(ResumeTiming.FRAME_PAINT_WAIT_MS / 2)
            val unpainted = ProjectionKey.Transcript("/repo", "ses-unpainted")
            env.coordinator.openTimingWindow(dev.opencode.mobile.domain.event.SyncWindowKind.SessionOpen, unpainted)
            env.coordinator.register(unpainted) { }
            env.coordinator.visible(unpainted, true)
            env.coordinator.ensureFresh(unpainted)
            runCurrent()

            advanceTimeBy(ResumeTiming.FRAME_PAINT_WAIT_MS / 2 + 1)
            runCurrent()
            assertTrue("the earlier window's timer did nothing", ResumeTiming.isOpen())
            assertEquals(before + 1, syncLines().size)

            advanceTimeBy(ResumeTiming.FRAME_PAINT_WAIT_MS / 2)
            runCurrent()
            assertFalse(ResumeTiming.isOpen())
            assertEquals(before + 2, syncLines().size)
            assertTrue(syncLines().last().startsWith("sync[session-open]: "))
            assertFalse(syncLines().last().contains("transcript frame"))
        }

    // endregion

    // region External cancellation

    @Test
    fun aRequestCancelledUnderTheLoad_isNotAFailure_runsOnceMore_thenWaitsForAWake() =
        runTest(dispatcher) {
            val env = env()
            val key = ProjectionKey.SessionList("/repo")
            val attempts = AtomicInteger(0)
            var cancelUnderLoad = true
            env.coordinator.register(key) {
                attempts.incrementAndGet()
                // OkHttp's answer when the call was cancelled under us (a pool rebuild).
                if (cancelUnderLoad) throw java.io.IOException("Canceled")
            }
            env.coordinator.visible(key, true)
            val states = CopyOnWriteArrayList<ProjectionState>()
            backgroundScope.launch { env.coordinator.observe(key).collect { states += it } }

            val refresh = env.coordinator.refresh(key)
            runCurrent()
            assertTrue(refresh.exceptionOrNull() is SyncCancelledException)
            assertEquals("cancelled once more at once", 2, attempts.get())
            advanceTimeBy(60_000)
            runCurrent()
            assertEquals("no backoff retries: it waits for a wake", 2, attempts.get())

            cancelUnderLoad = false
            env.world.emit(WorldSignal.PathReady)
            runCurrent()
            assertEquals(3, attempts.get())
            assertEquals(ProjectionState.Fresh, env.coordinator.observe(key).first())
        }

    @Test
    fun parentJobCompleted_isReportedAsCancelled() =
        runTest(dispatcher) {
            val env = env()
            val key = ProjectionKey.Permissions("/repo")
            env.coordinator.register(key) {
                throw kotlinx.coroutines.CancellationException("Parent job is Completed")
            }
            env.coordinator.visible(key, true)

            val result = env.coordinator.refresh(key)

            assertTrue(result.exceptionOrNull() is SyncCancelledException)
        }

    // endregion

    // region World signals

    @Test
    fun graceAllowsLoads_stoppedBlocksThem() =
        runTest(dispatcher) {
            val env = env()
            val key = ProjectionKey.SessionList("/repo")
            val loads = AtomicInteger(0)
            env.coordinator.register(key) { loads.incrementAndGet() }
            env.coordinator.visible(key, true)

            env.world.emit(WorldSignal.Background)
            runCurrent()
            env.coordinator.ensureFresh(key)
            runCurrent()
            assertEquals(1, loads.get())

            env.world.emit(WorldSignal.BackgroundStop)
            runCurrent()
            assertEquals(ProjectionState.Stale, env.coordinator.observe(key).first())
            env.coordinator.ensureFresh(key)
            runCurrent()
            assertEquals(1, loads.get())

            env.world.emit(WorldSignal.Foreground)
            runCurrent()
            assertEquals("foreground after a stop reads at once", 2, loads.get())
            assertEquals(ProjectionState.Fresh, env.coordinator.observe(key).first())
        }

    @Test
    fun foregroundWithinGrace_readsNothingWhileFramesKeptFlowing() =
        runTest(dispatcher) {
            val env = env()
            val key = ProjectionKey.SessionList("/repo")
            val loads = AtomicInteger(0)
            env.coordinator.register(key) { loads.incrementAndGet() }
            env.coordinator.visible(key, true)
            env.coordinator.ensureFresh(key)
            runCurrent()

            env.world.emit(WorldSignal.Background)
            advanceTimeBy(10_000)
            env.stream.lastFrames["api/event"] = dispatcher.scheduler.currentTime - 1_000
            env.world.emit(WorldSignal.Foreground)
            runCurrent()

            assertEquals(1, loads.get())
        }

    @Test
    fun foregroundWithinGrace_confirmsQuietlyWhenTheLeaseWentSilent() =
        runTest(dispatcher) {
            val env = env()
            val key = ProjectionKey.SessionList("/repo")
            val loads = AtomicInteger(0)
            val states = CopyOnWriteArrayList<ProjectionState>()
            env.coordinator.register(key) { loads.incrementAndGet() }
            env.coordinator.visible(key, true)
            env.coordinator.ensureFresh(key)
            runCurrent()
            backgroundScope.launch { env.coordinator.observe(key).collect { states += it } }

            env.world.emit(WorldSignal.Background)
            advanceTimeBy(SyncPolicy.SILENCE_RESYNC_MS + 1_000)
            env.stream.lastFrames["api/event"] = dispatcher.scheduler.currentTime - SyncPolicy.SILENCE_RESYNC_MS - 1
            env.world.emit(WorldSignal.Foreground)
            runCurrent()

            assertEquals(2, loads.get())
            assertEquals(listOf(ProjectionState.Fresh), states.distinct())
        }

    /** iOS review: a parse failure during a key's first load must not be dropped. */
    @Test
    fun parseFailureDuringTheFirstLoad_rereadsExactlyOnceAfterIt() =
        runTest(dispatcher) {
            val env = env(connected = false, protocol = ServerProtocol.V1, directories = listOf("/a"))
            listOf("global/event", "event:/a").forEach(env.stream::openTarget)
            runCurrent()
            val key = ProjectionKey.SessionList("/a")
            val gate = CompletableDeferred<Unit>()
            val loads = AtomicInteger(0)
            env.coordinator.register(key) { if (loads.incrementAndGet() == 1) gate.await() }
            env.coordinator.visible(key, true)
            backgroundScope.launch { env.coordinator.ensureFresh(key) }
            runCurrent()
            assertEquals(ProjectionState.Syncing, env.coordinator.observe(key).first())

            env.stream.emit(OpencodeEvent(type = "sse.parse.failed", sourceTarget = "event:/a"))
            runCurrent()
            gate.complete(Unit)
            runCurrent()
            advanceTimeBy(60_000)
            runCurrent()

            assertEquals("the first load plus exactly one confirm after it", 2, loads.get())
            assertEquals(ProjectionState.Fresh, env.coordinator.observe(key).first())
        }

    @Test
    fun parseFailure_rereadsOnlyTheDeliveringLeasesKeys_atMostOncePer30s() =
        runTest(dispatcher) {
            val env = env(connected = false, protocol = ServerProtocol.V1, directories = listOf("/a", "/b"))
            listOf("global/event", "event:/a", "event:/b").forEach(env.stream::openTarget)
            runCurrent()
            val listA = ProjectionKey.SessionList("/a")
            val listB = ProjectionKey.SessionList("/b")
            val loadsA = AtomicInteger(0)
            val loadsB = AtomicInteger(0)
            env.coordinator.register(listA) { loadsA.incrementAndGet() }
            env.coordinator.register(listB) { loadsB.incrementAndGet() }
            env.coordinator.visible(listA, true)
            env.coordinator.visible(listB, true)
            env.coordinator.ensureFresh(listA)
            env.coordinator.ensureFresh(listB)
            runCurrent()

            env.stream.emit(OpencodeEvent(type = "sse.parse.failed", sourceTarget = "event:/a"))
            runCurrent()
            env.stream.emit(OpencodeEvent(type = "sse.parse.failed", sourceTarget = "event:/a"))
            runCurrent()
            assertEquals(2, loadsA.get())
            assertEquals(1, loadsB.get())

            advanceTimeBy(SyncPolicy.PARSE_FAILURE_RESYNC_MIN_INTERVAL_MS)
            env.stream.emit(OpencodeEvent(type = "sse.parse.failed", sourceTarget = "event:/a"))
            runCurrent()
            assertEquals(3, loadsA.get())
            assertEquals(1, loadsB.get())
        }

    // endregion

    private fun TestScope.env(
        connected: Boolean = true,
        protocol: ServerProtocol? = null,
        directories: List<String> = emptyList(),
        unitRandom: Double = 0.5,
    ): Env {
        val stream = FakeForegroundEventStream()
        if (protocol != null) stream.applyConfig("profile", protocol, directories)
        stream.setConnectionState(if (connected) EventStreamConnectionState.Connected else EventStreamConnectionState.Connecting)
        if (!connected) stream.modelLeasesExplicitly()
        val world = FakeWorldSignals()
        val coordinator =
            DefaultSyncCoordinator(
                liveConnection = stream,
                worldSignals = world,
                scope = backgroundScope,
                nowMs = { dispatcher.scheduler.currentTime },
                wait = { delay(it) },
                unitRandom = { unitRandom },
            )
        runCurrent()
        return Env(coordinator, stream, world)
    }

    private class Env(
        val coordinator: DefaultSyncCoordinator,
        val stream: FakeForegroundEventStream,
        val world: FakeWorldSignals,
    )
}
