package dev.opencode.mobile.domain.live

import dev.opencode.mobile.domain.connection.ServerCapabilities
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.event.EventDomainAdapter
import dev.opencode.mobile.domain.event.EventStreamConnectionState
import dev.opencode.mobile.domain.event.FakeForegroundEventStream
import dev.opencode.mobile.domain.event.OpencodeEvent
import dev.opencode.mobile.domain.event.SessionListChange
import dev.opencode.mobile.domain.event.SilentWorldSignals
import dev.opencode.mobile.domain.event.sessionListChange
import dev.opencode.mobile.domain.session.Session
import dev.opencode.mobile.domain.sessioncache.NoOpSessionCache
import dev.opencode.mobile.domain.sync.testSyncCoordinator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/** Session list sync (design 5.3 to 5.5): directory filter, throttle, subscribe-first, patching. */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionListSyncTest {
    private val dispatcher = StandardTestDispatcher()

    // region Throttle

    @Test
    fun throttle_firstRequestAfterQuietSettles150ms() =
        runTest(dispatcher) {
            val readsAt = CopyOnWriteArrayList<Long>()
            val throttle = throttle(readsAt)
            backgroundScope.launch { throttle.run() }
            runCurrent()

            throttle.request()
            advanceTimeBy(LiveStoreRefreshPolicy.LIST_REFRESH_SETTLE_MS - 1)
            runCurrent()
            assertTrue(readsAt.isEmpty())
            advanceTimeBy(1)
            runCurrent()
            assertEquals(listOf(LiveStoreRefreshPolicy.LIST_REFRESH_SETTLE_MS), readsAt.toList())
        }

    @Test
    fun throttle_aSteadyEventStreamStillReadsAboutOnceASecond() =
        runTest(dispatcher) {
            val readsAt = CopyOnWriteArrayList<Long>()
            val throttle = throttle(readsAt)
            backgroundScope.launch { throttle.run() }
            runCurrent()

            // An event every 100 ms for 5 s: a trailing debounce would never fire.
            repeat(50) {
                throttle.request()
                advanceTimeBy(100)
                runCurrent()
            }

            assertTrue("reads=$readsAt", readsAt.size >= 4)
            assertEquals(LiveStoreRefreshPolicy.LIST_REFRESH_SETTLE_MS, readsAt.first())
            readsAt.zipWithNext { a, b -> assertTrue(b - a >= LiveStoreRefreshPolicy.LIST_REFRESH_MIN_INTERVAL_MS) }
            readsAt.zipWithNext { a, b -> assertTrue(b - a <= LiveStoreRefreshPolicy.LIST_REFRESH_MIN_INTERVAL_MS + 100) }
        }

    @Test
    fun throttle_neverCancelsAReadInFlight_andAnswersEventsDuringItOnceMore() =
        runTest(dispatcher) {
            val started = CopyOnWriteArrayList<Long>()
            val finished = CopyOnWriteArrayList<Long>()
            val gate = CompletableDeferred<Unit>()
            val throttle =
                ListRefreshThrottle(nowMs = { dispatcher.scheduler.currentTime }, wait = { delay(it) }) {
                    started += dispatcher.scheduler.currentTime
                    if (started.size == 1) gate.await()
                    finished += dispatcher.scheduler.currentTime
                }
            backgroundScope.launch { throttle.run() }
            runCurrent()
            throttle.request()
            advanceTimeBy(200)
            runCurrent()
            assertEquals(1, started.size)

            repeat(5) {
                throttle.request()
                advanceTimeBy(10)
                runCurrent()
            }
            gate.complete(Unit)
            advanceTimeBy(2_000)
            runCurrent()

            assertEquals(2, started.size)
            assertEquals(2, finished.size)
        }

    // endregion

    // region Event filter and typed change

    @Test
    fun concerns_aListReactsOnlyToItsOwnDirectoryProjectOrSessions() {
        val snapshot = SessionListSnapshot(sessions = listOf(session("ses-a")))
        val refetch = SessionListChange.Refetch
        assertTrue(SessionListEvents.concerns(event("session.updated", "ses-a", directory = "/b"), refetch, "/a", snapshot))
        assertTrue(SessionListEvents.concerns(event("session.created", "ses-new", directory = "/a/"), refetch, "/a", snapshot))
        assertFalse(SessionListEvents.concerns(event("session.created", "ses-new", directory = "/b"), refetch, "/a", snapshot))
        // Neither directory nor project: unknown, so read (the safe default).
        assertTrue(SessionListEvents.concerns(event("session.created", "ses-new"), refetch, "/a", snapshot))

        val projectList = SessionListSnapshot(sessions = emptyList(), projectId = "proj")
        assertTrue(
            SessionListEvents.concerns(event("session.created", "x", directory = "/wt", projectId = "proj"), refetch, "/a", projectList),
        )
        assertFalse(
            SessionListEvents.concerns(event("session.created", "x", directory = "/wt", projectId = "other"), refetch, "/a", projectList),
        )
        // Same as iOS: another directory naming no project is not this list's.
        assertFalse(SessionListEvents.concerns(event("session.created", "x", directory = "/wt"), refetch, "/a", projectList))
    }

    @Test
    fun concerns_eventsThatCannotAddARow_onlyConcernTheListHoldingTheSession() {
        val holding = SessionListSnapshot(sessions = listOf(session("ses-a")))
        val other = SessionListSnapshot(sessions = listOf(session("ses-b")))
        // v2 run end: `session.idle` with no directory and no project.
        val runEnd = event("session.idle", "ses-a")
        assertTrue(SessionListEvents.concerns(runEnd, SessionListChange.Refetch, "/a", holding, canAddRow = false))
        assertFalse(SessionListEvents.concerns(runEnd, SessionListChange.Refetch, "/b", other, canAddRow = false))
        // Delete, archive and rename of a session the list does not hold.
        val unknown = event("session.deleted", "ses-x")
        assertFalse(SessionListEvents.concerns(unknown, SessionListChange.Remove("ses-x"), "/a", holding))
        assertFalse(SessionListEvents.concerns(unknown, SessionListChange.PatchTitle("ses-x", "T"), "/a", holding))
        assertTrue(SessionListEvents.concerns(event("session.deleted", "ses-a"), SessionListChange.Remove("ses-a"), "/a", holding))
    }

    @Test
    fun v2RunEnd_rereadsOnlyTheListHoldingTheSession() =
        runTest(dispatcher) {
            val env = env(ServerProtocol.V2)
            env.repository.sessions = listOf(session("ses-a"))
            val jobA = launch { env.store.observeSessions("/a").collect { } }
            runCurrent()
            env.repository.sessions = listOf(session("ses-b"))
            val jobB = launch { env.store.observeSessions("/b").collect { } }
            runCurrent()
            val reads = env.repository.listSessionsCallCount

            // `session.execution.succeeded` projects to `session.idle` with no directory.
            env.stream.emit(OpencodeEvent(type = "session.idle", sessionId = "ses-a"))
            advanceTimeBy(5_000)
            runCurrent()

            assertEquals("only /a re-reads", reads + 1, env.repository.listSessionsCallCount)
            jobA.cancel()
            jobB.cancel()
        }

    @Test
    fun sessionListChange_mapsEachEventToItsChange() {
        val v1Info = v1Info("ses-1", "Renamed", updated = 9)
        assertEquals(
            SessionListChange.Upsert("ses-1", v1Info),
            OpencodeEvent("session.updated", "ses-1", rawProperties = buildJsonObject { put("info", v1Info) })
                .sessionListChange(fullSessionPayloads = true, runEndChangesRows = false),
        )
        val v2Rename =
            buildJsonObject {
                putJsonObject("info") {
                    put("id", "ses-1")
                    put("title", "New")
                }
            }
        assertEquals(
            SessionListChange.PatchTitle("ses-1", "New"),
            OpencodeEvent("session.updated", "ses-1", rawProperties = v2Rename).sessionListChange(false, true),
        )
        assertEquals(
            SessionListChange.Remove("ses-1"),
            OpencodeEvent("session.deleted", "ses-1").sessionListChange(true, false),
        )
        assertEquals(
            SessionListChange.Remove("ses-1"),
            OpencodeEvent("session.archived", "ses-1").sessionListChange(false, true),
        )
        assertEquals(SessionListChange.Refetch, OpencodeEvent("session.unarchived", "ses-1").sessionListChange(false, true))
        assertEquals(SessionListChange.Refetch, OpencodeEvent("session.created", "ses-1").sessionListChange(false, true))
        // A v2 agent or model switch changes no row.
        val agentSwitch =
            buildJsonObject {
                put("sessionID", "ses-1")
                put("agent", "plan")
            }
        assertNull(OpencodeEvent("session.updated", "ses-1", rawProperties = agentSwitch).sessionListChange(false, true))
        // A run end only changes rows where read state is tracked (v2).
        assertNull(OpencodeEvent("session.idle", "ses-1").sessionListChange(true, false))
        assertEquals(SessionListChange.Refetch, OpencodeEvent("session.idle", "ses-1").sessionListChange(false, true))
        assertNull(OpencodeEvent("message.part.delta", "ses-1").sessionListChange(true, true))
    }

    @Test
    fun apply_upsertsSortsTrimsAndIgnoresWhatIsNotInTheList() {
        val rows = listOf(session("ses-2", updated = 20), session("ses-1", updated = 10))
        val decode: (JsonObject) -> Session? = { info -> session(info["id"].toString().trim('"'), updated = 30) }

        val upserted = SessionListEvents.apply(SessionListChange.Upsert("ses-3", v1Info("ses-3")), rows, false, 2, decode)
        upserted as SessionListEvents.Patch.Applied
        assertEquals(listOf("ses-3", "ses-2"), upserted.sessions.map { it.id })
        assertTrue("trimmed rows mean more exist", upserted.hasMore)

        assertEquals(SessionListEvents.Patch.Ignored, SessionListEvents.apply(SessionListChange.Remove("ses-x"), rows, false, 50, decode))
        assertEquals(
            SessionListEvents.Patch.Ignored,
            SessionListEvents.apply(SessionListChange.PatchTitle("ses-x", "T"), rows, false, 50, decode),
        )
        assertEquals(
            SessionListEvents.Patch.Refetch,
            SessionListEvents.apply(
                SessionListChange.Upsert("ses-3", v1Info("ses-3")),
                rows,
                false,
                50,
            ) {
                null
            },
        )
        val child =
            SessionListEvents.apply(SessionListChange.Upsert("ses-3", v1Info("ses-3")), rows, false, 50) {
                session("ses-3").copy(parentId = "p")
            }
        assertEquals(SessionListEvents.Patch.Ignored, child)
        val archived =
            SessionListEvents.apply(SessionListChange.Upsert("ses-1", v1Info("ses-1")), rows, false, 50) {
                session("ses-1").copy(archivedAtEpochMs = 5)
            }
        assertEquals(listOf("ses-2"), (archived as SessionListEvents.Patch.Applied).sessions.map { it.id })
    }

    @Test
    fun ledger_aReadYieldsToNewerPatchedRows_andRemovalsStick() {
        val ledger = SessionListPatchLedger()
        ledger.beginRead()
        ledger.notePatched(session("ses-1", updated = 30).copy(title = "Live"))
        ledger.notePatched(session("ses-2", updated = 5).copy(title = "Old live"))
        ledger.noteRemoved("ses-3")

        val merged =
            ledger.merge(
                listOf(
                    session("ses-1", updated = 20).copy(title = "Rest"),
                    session("ses-2", updated = 10).copy(title = "Rest"),
                    session("ses-3", updated = 10),
                ),
            )

        assertEquals(listOf("Live", "Rest"), merged.map { it.title })
    }

    // endregion

    // region Store

    @Test
    fun anEventForAnotherDirectory_readsNothing() =
        runTest(dispatcher) {
            val env = env(ServerProtocol.V2)
            val job = launch { env.store.observeSessions("/a").collect { } }
            runCurrent()
            val reads = env.repository.listSessionsCallCount

            env.stream.emit(event("session.created", "ses-x", directory = "/b"))
            advanceTimeBy(5_000)
            runCurrent()

            assertEquals(reads, env.repository.listSessionsCallCount)
            job.cancel()
        }

    @Test
    fun aSteadyEventStream_stillRefetchesWithinOneAndAHalfSeconds() =
        runTest(dispatcher) {
            val env = env(ServerProtocol.V2)
            val job = launch { env.store.observeSessions("/a").collect { } }
            runCurrent()
            val reads = env.repository.listSessionsCallCount

            repeat(15) {
                env.stream.emit(event("session.created", "ses-$it", directory = "/a"))
                advanceTimeBy(100)
                runCurrent()
            }

            assertTrue(env.repository.listSessionsCallCount - reads >= 1)
            job.cancel()
        }

    @Test
    fun anEventDuringTheFirstLoad_causesAFollowUpRead() =
        runTest(dispatcher) {
            val env = env(ServerProtocol.V2)
            val gate = CompletableDeferred<Unit>()
            env.repository.nextListGate = gate
            val emissions = CopyOnWriteArrayList<SessionListSnapshot>()
            val job = launch { env.store.observeSessions("/a").collect { emissions += it } }
            runCurrent()
            assertEquals(1, env.repository.listSessionsCallCount)

            env.repository.sessions = listOf(session("ses-new"))
            env.stream.emit(event("session.created", "ses-new", directory = "/a"))
            runCurrent()
            gate.complete(Unit)
            advanceTimeBy(2_000)
            runCurrent()

            assertEquals(2, env.repository.listSessionsCallCount)
            assertEquals(listOf("ses-new"), emissions.last().sessions.map { it.id })
            job.cancel()
        }

    @Test
    fun v1_fullSessionPayloadsPatchTheListWithoutAnyRead() =
        runTest(dispatcher) {
            val env = env(ServerProtocol.V1)
            env.repository.sessions = listOf(session("ses-1", updated = 10))
            val emissions = CopyOnWriteArrayList<SessionListSnapshot>()
            val job = launch { env.store.observeSessions("/a").collect { emissions += it } }
            runCurrent()
            val reads = env.repository.listSessionsCallCount

            env.stream.emit(
                OpencodeEvent(
                    type = "session.created",
                    sessionId = "ses-2",
                    rawProperties = buildJsonObject { put("info", v1Info("ses-2", "Second", updated = 20)) },
                    directory = "/a",
                ),
            )
            env.stream.emit(
                OpencodeEvent(
                    type = "session.updated",
                    sessionId = "ses-1",
                    rawProperties = buildJsonObject { put("info", v1Info("ses-1", "Renamed", updated = 30)) },
                    directory = "/a",
                ),
            )
            env.stream.emit(OpencodeEvent(type = "session.deleted", sessionId = "ses-2", directory = "/a"))
            advanceTimeBy(5_000)
            runCurrent()

            assertEquals(reads, env.repository.listSessionsCallCount)
            assertEquals(listOf("ses-1"), emissions.last().sessions.map { it.id })
            assertEquals(
                "Renamed",
                emissions
                    .last()
                    .sessions
                    .single()
                    .title,
            )
            job.cancel()
        }

    @Test
    fun v2_renamePatchesTheTitle_andArchiveRemovesTheRow() =
        runTest(dispatcher) {
            val env = env(ServerProtocol.V2)
            env.repository.sessions = listOf(session("ses-1"), session("ses-2"))
            val emissions = CopyOnWriteArrayList<SessionListSnapshot>()
            val job = launch { env.store.observeSessions("/a").collect { emissions += it } }
            runCurrent()
            val reads = env.repository.listSessionsCallCount

            env.stream.emit(
                OpencodeEvent(
                    type = "session.updated",
                    sessionId = "ses-1",
                    rawProperties =
                        buildJsonObject {
                            putJsonObject("info") {
                                put("id", "ses-1")
                                put("title", "New")
                            }
                        },
                ),
            )
            env.stream.emit(OpencodeEvent(type = "session.archived", sessionId = "ses-2"))
            advanceTimeBy(5_000)
            runCurrent()

            assertEquals(reads, env.repository.listSessionsCallCount)
            assertEquals(listOf("New"), emissions.last().sessions.map { it.title })
            job.cancel()
        }

    /** PR review: a delete or rename during an uncached first load is not lost. */
    @Test
    fun aDeleteAndRenameDuringAnUncachedFirstLoad_applyOnItsCommit() =
        runTest(dispatcher) {
            val env = env(ServerProtocol.V2)
            val gate = CompletableDeferred<Unit>()
            env.repository.nextListGate = gate
            // The read answers with the server state from before the events.
            env.repository.sessions = listOf(session("ses-1"), session("ses-2"))
            val emissions = CopyOnWriteArrayList<SessionListSnapshot>()
            val job = launch { env.store.observeSessions("/a").collect { emissions += it } }
            runCurrent()
            assertTrue(emissions.isEmpty())

            env.stream.emit(OpencodeEvent(type = "session.deleted", sessionId = "ses-2"))
            env.stream.emit(
                OpencodeEvent(
                    type = "session.updated",
                    sessionId = "ses-1",
                    rawProperties =
                        buildJsonObject {
                            putJsonObject("info") {
                                put("id", "ses-1")
                                put("title", "Renamed")
                            }
                        },
                ),
            )
            runCurrent()
            gate.complete(Unit)
            runCurrent()

            assertEquals(listOf("ses-1"), emissions.first().sessions.map { it.id })
            val renamed = emissions.first().sessions.single()
            assertEquals("Renamed", renamed.title)
            job.cancel()
        }

    @Test
    fun throttle_aRequestDuringAReadIsTimedFromItsOwnArrival() =
        runTest(dispatcher) {
            val waits = CopyOnWriteArrayList<Long>()
            val throttle =
                ListRefreshThrottle(nowMs = { dispatcher.scheduler.currentTime }, wait = { delay(it) }) { eventWaitMs ->
                    waits += eventWaitMs
                    delay(300)
                }
            backgroundScope.launch { throttle.run() }
            runCurrent()
            throttle.request()
            advanceTimeBy(LiveStoreRefreshPolicy.LIST_REFRESH_SETTLE_MS + 100)
            throttle.request()
            advanceTimeBy(5_000)
            runCurrent()

            // Second request at 250: the next read starts 1000 after the first (at 1150).
            assertEquals(listOf(LiveStoreRefreshPolicy.LIST_REFRESH_SETTLE_MS, 900L), waits.toList())
        }

    @Test
    fun aCancelledListRead_isNotPublishedAsAFailedLoad() =
        runTest(dispatcher) {
            val env = env(ServerProtocol.V2)
            env.repository.listError = java.io.IOException("Canceled")
            val emissions = CopyOnWriteArrayList<SessionListSnapshot>()
            val job = launch { env.store.observeSessions("/a").collect { emissions += it } }
            runCurrent()

            assertTrue(emissions.none { it.loadFailed })

            env.repository.listError = null
            env.repository.sessions = listOf(session("ses-1"))
            env.store.invalidate("/a")
            runCurrent()
            assertEquals(listOf("ses-1"), emissions.last().sessions.map { it.id })
            job.cancel()
        }

    @Test
    fun manualRefresh_readsWhileSseIsDown() =
        runTest(dispatcher) {
            val env = env(ServerProtocol.V2, connected = false)
            val job = launch { env.store.observeSessions("/a").collect { } }
            runCurrent()
            val reads = env.repository.listSessionsCallCount

            env.store.invalidate("/a")
            runCurrent()

            assertEquals(reads + 1, env.repository.listSessionsCallCount)
            job.cancel()
        }

    // endregion

    private fun throttle(readsAt: MutableList<Long>) =
        ListRefreshThrottle(nowMs = { dispatcher.scheduler.currentTime }, wait = { delay(it) }) {
            readsAt += dispatcher.scheduler.currentTime
        }

    private fun TestScope.env(
        protocol: ServerProtocol,
        connected: Boolean = true,
    ): Env {
        val repository = FakeSessionRepository()
        val stream = FakeForegroundEventStream()
        stream.setConnectionState(if (connected) EventStreamConnectionState.Connected else EventStreamConnectionState.Reconnecting)
        val scope = CoroutineScope(SupervisorJob() + dispatcher)
        val store =
            DefaultSessionLiveStore(
                repository,
                stream,
                LiveStoreScope(scope),
                sessionCache = NoOpSessionCache,
                syncCoordinator =
                    testSyncCoordinator(
                        eventStream = stream,
                        worldSignals = SilentWorldSignals,
                        scope = scope,
                        nowMs = { dispatcher.scheduler.currentTime },
                    ),
                eventDomainAdapter = EventDomainAdapter(Json { ignoreUnknownKeys = true }),
                capabilities = { ServerCapabilities.forProtocol(protocol) },
                nowMs = { dispatcher.scheduler.currentTime },
                wait = { delay(it) },
            )
        return Env(store, repository, stream)
    }

    private class Env(
        val store: DefaultSessionLiveStore,
        val repository: FakeSessionRepository,
        val stream: FakeForegroundEventStream,
    )

    private fun event(
        type: String,
        sessionId: String,
        directory: String? = null,
        projectId: String? = null,
    ) = OpencodeEvent(type = type, sessionId = sessionId, directory = directory, projectId = projectId)

    private fun session(
        id: String,
        updated: Long = 1,
    ) = Session(id = id, title = id, directory = "/a", updatedAtEpochMs = updated)

    private fun v1Info(
        id: String,
        title: String = id,
        updated: Long = 1,
    ): JsonObject =
        buildJsonObject {
            put("id", id)
            put("title", title)
            put("projectID", "proj")
            put("directory", "/a")
            putJsonObject("time") {
                put("created", 1)
                put("updated", updated)
            }
        }
}
