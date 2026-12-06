package dev.opencode.mobile.domain.message

import dev.opencode.mobile.domain.event.EventStreamConnectionState
import dev.opencode.mobile.domain.event.FakeForegroundEventStream
import dev.opencode.mobile.domain.event.OpencodeEvent
import dev.opencode.mobile.domain.live.LiveStoreScope
import dev.opencode.mobile.domain.sessioncache.NoOpSessionCache
import dev.opencode.mobile.domain.sessioncache.SessionActivityCacheEntry
import dev.opencode.mobile.domain.sessioncache.SessionCache
import dev.opencode.mobile.domain.sessioncache.SessionMessageCacheHandle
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
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * #1203: the opened session's own live events that arrive while the open-time REST page is in
 * flight must not cost the page. The page commits; the events' edits stay on top.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MessageSyncOpenLoadLiveEditsTest {
    private companion object {
        const val SLOT = "local\u001f/repo\u001fses-1"
    }

    private val testDispatcher = StandardTestDispatcher()

    @Test
    fun ownStreamingDeltasDuringStaleCacheOpen_keepRestHistoryAndLiveText() =
        runTest(testDispatcher) {
            val run =
                openFromStaleCache(page = serverPageMidStream()) { events ->
                    events.emit(infoEvent("msg-4", "assistant"))
                    events.emit(textPartEvent("prt-4", "msg-4", ""))
                    events.emit(deltaEvent("prt-4", "msg-4", "Work"))
                    events.emit(deltaEvent("prt-4", "msg-4", "ing"))
                }
            val last = run.frames.last()
            assertEquals(listOf("msg-1", "msg-2", "msg-3", "msg-4"), last.map { it.id })
            assertEquals("Working", last.last().text)
            // The live info is a partial projection (no times); the page's stay.
            assertEquals(5L, last.last().sentAtEpochMs)
            run.stop()
        }

    @Test
    fun ownLiveInsertAndRemovalDuringStaleCacheOpen_reconcileOnTopOfRestPage() =
        runTest(testDispatcher) {
            val run =
                openFromStaleCache(page = serverPageMidStream()) { events ->
                    events.emit(infoEvent("msg-5", "user"))
                    events.emit(textPartEvent("prt-5", "msg-5", "More"))
                    events.emit(removedEvent("msg-2"))
                }
            assertEquals(listOf("msg-1", "msg-3", "msg-4", "msg-5"), run.frames.last().map { it.id })
            run.stop()
        }

    /**
     * A live tool update can be a partial projection (v2 `tool.success` carries the state, not
     * the call). The page's fuller copy merges into it instead of being dropped.
     */
    @Test
    fun ownPartialToolUpdateDuringStaleCacheOpen_mergesThePagesToolFields() =
        runTest(testDispatcher) {
            val page =
                staleCache() +
                    Message(
                        id = "msg-2",
                        role = MessageRole.Assistant,
                        text = "",
                        parts =
                            listOf(
                                // Read while the call still waited on its permission.
                                MessagePart.Tool(
                                    toolName = "bash",
                                    status = ToolStatus.Running,
                                    title = "npm test",
                                    input = buildJsonObject { put("command", "npm test") },
                                    id = "prt-t",
                                ),
                            ),
                        sentAtEpochMs = 2,
                    )
            val run =
                openFromStaleCache(page = page) { events ->
                    events.emit(infoEvent("msg-2", "assistant"))
                    // v2 `tool.success` names neither the tool nor its input.
                    events.emit(toolPartEvent("prt-t", "msg-2", "", "completed"))
                }
            val tool =
                run.frames
                    .last()
                    .first { it.id == "msg-2" }
                    .parts
                    .single() as MessagePart.Tool
            assertEquals("bash", tool.toolName)
            assertEquals("npm test", tool.title)
            assertEquals(ToolStatus.Completed, tool.status)
            assertEquals("npm test", tool.input?.get("command")?.jsonPrimitive?.content)
            run.stop()
        }

    /**
     * The cached copy of the running part missed deltas (the app was away), so the delta that
     * arrives during the load extends a stale prefix. The page's text wins over that copy.
     */
    @Test
    fun ownDeltaOnStaleCachedPartDuringOpen_takesThePagesText() =
        runTest(testDispatcher) {
            val cachedRunning = textMessage("msg-4", MessageRole.Assistant, "prt-4", "Wo", sentAt = 5, streaming = true)
            val page =
                serverPageMidStream().dropLast(1) +
                    textMessage("msg-4", MessageRole.Assistant, "prt-4", "Working", sentAt = 5, streaming = true)
            val run =
                openFromStaleCache(page = page, cache = staleCache() + cachedRunning) { events ->
                    events.emit(deltaEvent("prt-4", "msg-4", "ing"))
                }
            val last = run.frames.last()
            assertEquals(listOf("msg-1", "msg-2", "msg-3", "msg-4"), last.map { it.id })
            assertEquals("Working", last.last().text)
            run.stop()
        }

    @Test
    fun ownRevertDuringStaleCacheOpen_reloadsInsteadOfKeepingStaleCache() =
        runTest(testDispatcher) {
            val page = serverPageMidStream().take(3)
            val run =
                openFromStaleCache(page = page) { events ->
                    events.emit(revertEvent("msg-1"))
                }
            assertTrue("loads=${run.loads()}", run.loads() >= 2)
            assertEquals(listOf("msg-1", "msg-2", "msg-3"), run.frames.last().map { it.id })
            run.stop()
        }

    /**
     * A coordinator-driven reload (foreground catch-up, pull-to-refresh) runs while the event
     * consumer keeps applying the session's live events, so nothing is queued. Those concurrent
     * edits must survive the page just like queued ones, and the missed history must land.
     */
    @Test
    fun ownLiveEditsAppliedConcurrentlyDuringCoordinatorReload_surviveThePage() =
        runTest(testDispatcher) {
            var page = staleCache()
            var gate: CompletableDeferred<Unit>? = null
            var loads = 0
            val eventStream = FakeForegroundEventStream()
            eventStream.setConnectionState(EventStreamConnectionState.Connected)
            val scope = LiveStoreScope(CoroutineScope(SupervisorJob() + testDispatcher))
            val sync =
                MessageSync(
                    listMessageTail = { _, _ ->
                        loads += 1
                        gate?.await()
                        MessagePage(messages = page, olderCursor = null, hasOlder = false)
                    },
                    listOlderMessages = { _, _, _ -> MessagePage(emptyList(), null, false) },
                    engine = SessionMessageEngine(InMemoryMessageStore(MessageDomainAdapter())),
                    eventStream = eventStream,
                    liveStoreScope = scope,
                    syncCoordinator =
                        testSyncCoordinator(
                            eventStream = eventStream,
                            scope = scope.coroutineScope,
                            nowMs = { testDispatcher.scheduler.currentTime },
                            wait = { delay(1) },
                        ),
                    nowMs = { testDispatcher.scheduler.currentTime },
                )
            val frames = mutableListOf<List<Message>>()
            val job =
                launch {
                    sync.observeMessages("ses-1", "/repo").collect { update ->
                        if (update is MessageListUpdate.Messages) frames += update.messages
                    }
                }
            advanceTimeBy(5)
            runCurrent()
            eventStream.emit(infoEvent("msg-4", "assistant"))
            eventStream.emit(textPartEvent("prt-4", "msg-4", ""))
            eventStream.emit(deltaEvent("prt-4", "msg-4", "Wo"))
            runCurrent()
            assertEquals("Wo", frames.last().last().text)

            page = serverPageMidStream()
            val held = CompletableDeferred<Unit>()
            gate = held
            val refresh = launch { sync.refreshMessages("ses-1", "/repo") }
            runCurrent()
            assertEquals(2, loads)
            eventStream.emit(deltaEvent("prt-4", "msg-4", "rk"))
            eventStream.emit(deltaEvent("prt-4", "msg-4", "ing"))
            runCurrent()
            assertEquals("Working", frames.last().last().text)
            held.complete(Unit)
            advanceTimeBy(50)
            runCurrent()

            val last = frames.last()
            assertEquals(listOf("msg-1", "msg-2", "msg-3", "msg-4"), last.map { it.id })
            assertEquals("Working", last.last().text)
            refresh.cancel()
            job.cancel()
        }

    // #1203 review follow-ups.

    @Test
    fun pageAheadOfLiveText_inFlightDeltasAfterCommit_areNotDoubled() =
        runTest(testDispatcher) {
            val run =
                openFromStaleCache(page = pageWithRunning("Working")) { events ->
                    events.emit(infoEvent("msg-4", "assistant"))
                    events.emit(textPartEvent("prt-4", "msg-4", ""))
                    events.emit(deltaEvent("prt-4", "msg-4", "Wo"))
                }
            assertEquals("Working", run.frames.last().last().text)
            // Deltas the page already holds arrive after the commit, then one new delta.
            run.emit(deltaEvent("prt-4", "msg-4", "rk"), deltaEvent("prt-4", "msg-4", "ing"), deltaEvent("prt-4", "msg-4", "!"))
            assertEquals("Working!", run.frames.last().last().text)
            run.stop()
        }

    @Test
    fun pageAheadOfLiveReasoning_inFlightDeltasAfterCommit_areNotDoubled() =
        runTest(testDispatcher) {
            val page =
                staleCache() +
                    Message(
                        id = "msg-4",
                        role = MessageRole.Assistant,
                        text = "",
                        parts = listOf(MessagePart.Reasoning(text = "Thinking", isStreaming = true, id = "prt-r")),
                        sentAtEpochMs = 5,
                    )
            val run =
                openFromStaleCache(page = page) { events ->
                    events.emit(infoEvent("msg-4", "assistant"))
                    events.emit(reasoningPartEvent("prt-r", "msg-4", ""))
                    events.emit(deltaEvent("prt-r", "msg-4", "Thi", field = "reasoning"))
                }
            assertEquals("Thinking", reasoning(run.frames.last().last()))
            run.emit(
                deltaEvent("prt-r", "msg-4", "nk", field = "reasoning"),
                deltaEvent("prt-r", "msg-4", "ing", field = "reasoning"),
                deltaEvent("prt-r", "msg-4", "!", field = "reasoning"),
            )
            assertEquals("Thinking!", reasoning(run.frames.last().last()))
            run.stop()
        }

    /** v1 sends `message.part.updated` with the part's text so far plus the `delta`. */
    @Test
    fun v1PartUpdatedCarryingDeltas_aroundTheCommit_endWithTheStreamedText() =
        runTest(testDispatcher) {
            val run =
                openFromStaleCache(page = pageWithRunning("Working")) { events ->
                    events.emit(infoEvent("msg-4", "assistant"))
                    events.emit(textPartEvent("prt-4", "msg-4", "Wo", delta = "Wo"))
                }
            assertEquals(listOf("msg-1", "msg-2", "msg-3", "msg-4"), run.frames.last().map { it.id })
            run.emit(
                textPartEvent("prt-4", "msg-4", "Work", delta = "rk"),
                textPartEvent("prt-4", "msg-4", "Working", delta = "ing"),
                textPartEvent("prt-4", "msg-4", "Working!", delta = "!"),
            )
            assertEquals("Working!", run.frames.last().last().text)
            run.stop()
        }

    /**
     * The cached copy "Wo" missed deltas; "g" arrives during the load; the page reads "Workin".
     * The page wins, so the live "g" may be lost: a follow-up page must settle it.
     */
    @Test
    fun pageNeitherPrefixNorExtensionOfLiveText_reloads() =
        runTest(testDispatcher) {
            val cachedRunning = textMessage("msg-4", MessageRole.Assistant, "prt-4", "Wo", sentAt = 5, streaming = true)
            val run =
                openFromStaleCache(
                    page = pageWithRunning("Workin"),
                    cache = staleCache() + cachedRunning,
                    laterPage = pageWithRunning("Working"),
                ) { events ->
                    events.emit(deltaEvent("prt-4", "msg-4", "g"))
                }
            assertTrue("loads=${run.loads()}", run.loads() >= 2)
            assertEquals("Working", run.frames.last().last().text)
            run.stop()
        }

    /** A message touched only through its info keeps its prior parts, finished against the page. */
    @Test
    fun infoOnlyTouch_pageWithoutParts_keepsAndFinishesThePriorParts() =
        runTest(testDispatcher) {
            val cachedRunning = textMessage("msg-4", MessageRole.Assistant, "prt-4", "Done", sentAt = 5, streaming = true)
            val page = staleCache() + Message(id = "msg-4", role = MessageRole.Assistant, text = "Done", parts = emptyList(), sentAtEpochMs = 5)
            val run =
                openFromStaleCache(page = page, cache = staleCache() + cachedRunning) { events ->
                    events.emit(infoEvent("msg-4", "assistant"))
                }
            val part =
                run.frames
                    .last()
                    .first { it.id == "msg-4" }
                    .parts
                    .single() as MessagePart.Text
            assertEquals("Done", part.text)
            assertEquals(false, part.isStreaming)
            run.stop()
        }

    @Test
    fun partRemovedDuringTheLoad_staysRemovedFromThePage() =
        runTest(testDispatcher) {
            val page =
                staleCache() +
                    Message(
                        id = "msg-2",
                        role = MessageRole.Assistant,
                        text = "AB",
                        parts =
                            listOf(
                                MessagePart.Text(text = "A", isStreaming = false, id = "prt-2a"),
                                MessagePart.Text(text = "B", isStreaming = false, id = "prt-2b"),
                            ),
                        sentAtEpochMs = 2,
                        completedAtEpochMs = 3,
                    )
            val run =
                openFromStaleCache(page = page) { events ->
                    events.emit(partRemovedEvent("prt-2b", "msg-2"))
                }
            val parts = run.frames.last().first { it.id == "msg-2" }.parts
            assertEquals(listOf("prt-2a"), parts.map { (it as MessagePart.Text).id })
            run.stop()
        }

    @Test
    fun commitRetriesWhenTheStoreChangesBetweenReadAndCommit() =
        runTest(testDispatcher) {
            var attempts = 0
            val run =
                openFromStaleCache(
                    page = pageWithRunning("Working"),
                    onCommit = { stage, engine ->
                        if (stage is LiveCommitStage.Attempt) {
                            attempts += 1
                            // Two writes land between the read and the compare-and-set.
                            if (attempts <= 2) bumpRevision(engine)
                        }
                    },
                    duringLoad = { events -> streamingWindow().forEach(events::emit) },
                )
            assertEquals(3, attempts)
            assertEquals(1, run.loads())
            assertEquals(listOf("msg-1", "msg-2", "msg-3", "msg-4"), run.frames.last().map { it.id })
            assertEquals("Working", run.frames.last().last().text)
            run.stop()
        }

    @Test
    fun commitThatNeverLandsEndsDiscardedAndReloads() =
        runTest(testDispatcher) {
            var attempts = 0
            var loads: () -> Int = { 0 }
            val run =
                openFromStaleCache(
                    page = pageWithRunning("Working"),
                    onCommit = { stage, engine ->
                        if (stage is LiveCommitStage.Attempt && loads() == 1) {
                            attempts += 1
                            bumpRevision(engine)
                        }
                    },
                    exposeLoads = { loads = it },
                    duringLoad = { events -> streamingWindow().forEach(events::emit) },
                )
            assertEquals(8, attempts)
            assertTrue("loads=${run.loads()}", run.loads() >= 2)
            assertEquals(listOf("msg-1", "msg-2", "msg-3", "msg-4"), run.frames.last().map { it.id })
            run.stop()
        }

    @Test
    fun newerInfoAppliedRightAfterTheCommit_isNotOverwrittenByAnOlderWindowInfo() =
        runTest(testDispatcher) {
            val run =
                openFromStaleCache(
                    page = pageWithRunning("Working"),
                    onCommit = { stage, engine ->
                        // The event consumer applies a newer, complete info for the same message.
                        if (stage == LiveCommitStage.Merged) {
                            engine.apply(SLOT, MessagePatch.InfoUpdated(infoJson("msg-4", "assistant", created = 5, completed = 9)))
                        }
                    },
                ) { events ->
                    events.emit(infoEvent("msg-4", "assistant", created = 5))
                    events.emit(textPartEvent("prt-4", "msg-4", ""))
                    events.emit(deltaEvent("prt-4", "msg-4", "Working"))
                }
            assertEquals(9L, run.engine.message(SLOT, "msg-4")?.completedAtEpochMs)
            run.stop()
        }

    /** A page the window set aside on the coordinator path (pull-to-refresh) reloads at once. */
    @Test
    fun revertDuringPullToRefresh_reloadsInsteadOfReportingFresh() =
        runTest(testDispatcher) {
            val pages = mutableMapOf(1 to staleCache(), 2 to staleCache())
            val run = open(cache = null, pageFor = { pages[it] ?: (staleCache() + completed("msg-2", "After the revert")) })
            assertEquals(listOf("msg-1"), run.frames.last().map { it.id })
            val held = run.hold(2)
            val refresh = launch { runCatching { run.sync.refreshMessages("ses-1", "/repo") } }
            runCurrent()
            assertEquals(2, run.loads())
            // The event consumer applies the revert while the refresh's page is in flight.
            run.emit(revertEvent("msg-1"))
            assertEquals(emptyList<String>(), run.frames.last().map { it.id })
            held.complete(Unit)
            advanceTimeBy(5_000)
            runCurrent()
            assertTrue("loads=${run.loads()}", run.loads() >= 3)
            assertEquals(listOf("msg-1", "msg-2"), run.frames.last().map { it.id })
            refresh.cancel()
            run.stop()
        }

    /**
     * A: the event consumer publishes between the loader's frame read and its publish. Its frame
     * builds on the published one, so it must not hide the page's new rows.
     */
    @Test
    fun livePublishWhileTheLoaderPublishesItsPage_keepsThePagesRows() =
        runTest(testDispatcher) {
            lateinit var run: Run
            var armed = false
            var fired = false
            run =
                open(
                    cache = null,
                    pageFor = { if (it == 1) staleCache() else pageWithRunning("Work") },
                    onCommit = { stage, _ ->
                        if (stage == LiveCommitStage.Framed && armed && !fired) {
                            fired = true
                            run.events.emit(deltaEvent("prt-4", "msg-4", "!"))
                            // Lets the event consumer run before the loader publishes.
                            delay(10)
                        }
                    },
                )
            streamingWindow().forEach(run.events::emit)
            run.settle()
            assertEquals("Wo", run.frames.last().last().text)
            armed = true
            val held = run.hold(2)
            val refresh = launch { runCatching { run.sync.refreshMessages("ses-1", "/repo") } }
            runCurrent()
            run.emit(deltaEvent("prt-4", "msg-4", "rk"))
            assertEquals("Work", run.frames.last().last().text)
            held.complete(Unit)
            run.settle()
            assertTrue(fired)
            assertEquals(listOf("msg-1", "msg-2", "msg-3", "msg-4"), run.frames.last().map { it.id })
            assertEquals("Work!", run.frames.last().last().text)
            // Later live frames keep building on the complete one.
            run.emit(deltaEvent("prt-4", "msg-4", "?"))
            assertEquals(listOf("msg-1", "msg-2", "msg-3", "msg-4"), run.frames.last().map { it.id })
            assertEquals("Work!?", run.frames.last().last().text)
            refresh.cancel()
            run.stop()
        }

    /** C: a page committed under live edits confirms the cache, even when a live frame went first. */
    @Test
    fun committedPageUnderLiveEdits_confirmsTheCache() =
        runTest(testDispatcher) {
            var fired = false
            lateinit var events: FakeForegroundEventStream
            val run =
                openFromStaleCache(
                    page = pageWithRunning("Working"),
                    onCommit = { stage, _ ->
                        if (stage == LiveCommitStage.Framed && !fired) {
                            fired = true
                            events.emit(deltaEvent("prt-4", "msg-4", "!"))
                            delay(10)
                        }
                    },
                ) { stream ->
                    events = stream
                    streamingWindow().forEach(stream::emit)
                }
            assertTrue(fired)
            val lastFromCache = run.updates.indexOfLast { it == "cache" }
            val confirmed = run.updates.indexOfLast { it == "confirmed" }
            assertTrue("updates=${run.updates}", lastFromCache >= 0 && confirmed > lastFromCache)
            assertEquals(listOf("msg-1", "msg-2", "msg-3", "msg-4"), run.frames.last().map { it.id })
            run.stop()
        }

    /**
     * B: a follow-up page that is lossy again keeps its page instead of asking for another.
     * The cached "Wo" missed deltas, so the first page ("Workin") wins over the live "Wog".
     * During the follow-up, "X" lands on "Workin" while the page reads "Working".
     */
    @Test
    fun followUpThatIsLossyAgain_doesNotChain() =
        runTest(testDispatcher) {
            val cachedRunning = textMessage("msg-4", MessageRole.Assistant, "prt-4", "Wo", sentAt = 5, streaming = true)
            val run =
                open(
                    cache = staleCache() + cachedRunning,
                    pageFor = { if (it == 1) pageWithRunning("Workin") else pageWithRunning("Working") },
                    holds = setOf(1, 2),
                )
            run.emit(deltaEvent("prt-4", "msg-4", "g"))
            run.release(1)
            advanceTimeBy(1_000)
            runCurrent()
            assertEquals(2, run.loads())
            run.emit(deltaEvent("prt-4", "msg-4", "X"))
            run.release(2)
            advanceTimeBy(30_000)
            runCurrent()
            assertEquals(2, run.loads())
            assertEquals("Working", run.frames.last().last().text)
            run.stop()
        }

    /** 2: the no-edits fast path also publishes under the lock a live frame builds on. */
    @Test
    fun livePublishWhileAPlainPageIsPublished_keepsBoth() =
        runTest(testDispatcher) {
            lateinit var run: Run
            var armed = false
            var fired = false
            run =
                open(
                    cache = null,
                    pageFor = { if (it == 1) staleCache() else pageWithRunning("Work") },
                    onCommit = { stage, _ ->
                        if (stage == LiveCommitStage.Framed && armed && !fired) {
                            fired = true
                            run.events.emit(deltaEvent("prt-4", "msg-4", "!"))
                            delay(10)
                        }
                    },
                )
            assertEquals(listOf("msg-1"), run.frames.last().map { it.id })
            armed = true
            val refresh = launch { runCatching { run.sync.refreshMessages("ses-1", "/repo") } }
            run.settle()
            assertTrue(fired)
            // A live change to another existing message is spliced onto the published frame.
            run.emit(deltaEvent("prt-3", "msg-3", "?"))
            val frame = run.frames.last()
            assertEquals(listOf("msg-1", "msg-2", "msg-3", "msg-4"), frame.map { it.id })
            assertEquals("Next?", frame.first { it.id == "msg-3" }.text)
            assertEquals("Work!", frame.first { it.id == "msg-4" }.text)
            refresh.cancel()
            run.stop()
        }

    /** 2: an older-page load publishes under the same lock as live frames. */
    @Test
    fun livePublishWhileAnOlderPageLoads_keepsBoth() =
        runTest(testDispatcher) {
            lateinit var run: Run
            var armed = false
            var fired = false
            val tail =
                listOf(
                    textMessage("msg-3", MessageRole.User, "prt-3", "Next", sentAt = 4),
                    textMessage("msg-4", MessageRole.Assistant, "prt-4", "Wo", sentAt = 5, streaming = true),
                )
            run =
                open(
                    cache = null,
                    pageFor = { tail },
                    olderPage = staleCache() + completed("msg-2", "Earlier reply"),
                    onCommit = { stage, _ ->
                        if (stage == LiveCommitStage.Framed && armed && !fired) {
                            fired = true
                            run.events.emit(deltaEvent("prt-4", "msg-4", "!"))
                            delay(10)
                        }
                    },
                )
            assertEquals(listOf("msg-3", "msg-4"), run.frames.last().map { it.id })
            armed = true
            val older = run.sync.loadOlderMessages("ses-1", "/repo")
            run.settle()
            assertTrue(fired)
            assertEquals(listOf("msg-1", "msg-2", "msg-3", "msg-4"), older.messages.map { it.id })
            run.emit(deltaEvent("prt-3", "msg-3", "?"))
            val frame = run.frames.last()
            assertEquals(listOf("msg-1", "msg-2", "msg-3", "msg-4"), frame.map { it.id })
            assertEquals("Wo!", frame.first { it.id == "msg-4" }.text)
            run.stop()
        }

    /** A seed a plain page confirmed is not confirmed again by a later live-edits commit. */
    @Test
    fun seedConfirmedByAPlainPage_isNotConfirmedAgainLater() =
        runTest(testDispatcher) {
            val run =
                openFromStaleCache(page = serverPageMidStream(), laterPage = pageWithRunning("Working")) { }
            assertEquals(listOf("msg-1", "msg-2", "msg-3", "msg-4"), run.frames.last().map { it.id })
            val held = run.hold(2)
            val refresh = launch { runCatching { run.sync.refreshMessages("ses-1", "/repo") } }
            runCurrent()
            run.emit(deltaEvent("prt-4", "msg-4", "ing"))
            held.complete(Unit)
            run.settle()
            assertEquals("Working", run.frames.last().last().text)
            assertEquals("updates=${run.updates}", 0, run.updates.count { it == "confirmed" })
            refresh.cancel()
            run.stop()
        }

    private class Run(
        val frames: List<List<Message>>,
        val updates: List<String>,
        val loads: () -> Int,
        val events: FakeForegroundEventStream,
        val engine: SessionMessageEngine,
        val sync: MessageSync,
        val hold: (load: Int) -> CompletableDeferred<Unit>,
        val release: (load: Int) -> Unit,
        val settle: () -> Unit,
        val stop: () -> Unit,
    ) {
        fun emit(vararg events: OpencodeEvent) {
            events.forEach(this.events::emit)
            settle()
        }
    }

    private suspend fun TestScope.open(
        cache: List<Message>?,
        pageFor: (load: Int) -> List<Message>,
        holds: Set<Int> = emptySet(),
        olderPage: List<Message>? = null,
        onCommit: (suspend (LiveCommitStage, SessionMessageEngine) -> Unit)? = null,
    ): Run {
        val gates = holds.associateWith { CompletableDeferred<Unit>() }.toMutableMap()
        var loads = 0
        val eventStream = FakeForegroundEventStream()
        eventStream.setConnectionState(EventStreamConnectionState.Connected)
        val scope = LiveStoreScope(CoroutineScope(SupervisorJob() + testDispatcher))
        val engine = SessionMessageEngine(InMemoryMessageStore(MessageDomainAdapter()))
        val sync =
            MessageSync(
                listMessageTail = { _, _ ->
                    loads += 1
                    val load = loads
                    gates[load]?.await()
                    if (olderPage != null) {
                        MessagePage(messages = pageFor(load), olderCursor = "older-1", hasOlder = true)
                    } else {
                        MessagePage(messages = pageFor(load), olderCursor = null, hasOlder = false)
                    }
                },
                listOlderMessages = { _, _, _ -> MessagePage(olderPage.orEmpty(), null, false) },
                engine = engine,
                eventStream = eventStream,
                liveStoreScope = scope,
                syncCoordinator =
                    testSyncCoordinator(
                        eventStream = eventStream,
                        scope = scope.coroutineScope,
                        nowMs = { testDispatcher.scheduler.currentTime },
                        wait = { delay(1) },
                    ),
                nowMs = { testDispatcher.scheduler.currentTime },
                sessionCache = cache?.let(::SeedOnlySessionCache) ?: NoOpSessionCache,
                liveCommitObserver = onCommit?.let { hook -> { stage -> hook(stage, engine) } },
            )
        val frames = mutableListOf<List<Message>>()
        val updates = mutableListOf<String>()
        val job =
            launch {
                sync.observeMessages("ses-1", "/repo").collect { update ->
                    when (update) {
                        is MessageListUpdate.Messages -> {
                            frames += update.messages
                            updates += if (update.isFromCache) "cache" else "live"
                        }
                        is MessageListUpdate.CacheSyncConfirmed -> updates += "confirmed"
                        else -> Unit
                    }
                }
            }
        advanceTimeBy(1)
        runCurrent()
        val settle = {
            advanceTimeBy(50)
            runCurrent()
        }
        return Run(
            frames = frames,
            updates = updates,
            loads = { loads },
            events = eventStream,
            engine = engine,
            sync = sync,
            hold = { load -> CompletableDeferred<Unit>().also { gates[load] = it } },
            release = { load -> gates[load]?.complete(Unit) },
            settle = settle,
        ) { job.cancel() }
    }

    private suspend fun TestScope.openFromStaleCache(
        page: List<Message>,
        cache: List<Message> = staleCache(),
        laterPage: List<Message> = page,
        onCommit: (suspend (LiveCommitStage, SessionMessageEngine) -> Unit)? = null,
        exposeLoads: ((() -> Int) -> Unit)? = null,
        duringLoad: (FakeForegroundEventStream) -> Unit,
    ): Run {
        val run = open(cache = cache, pageFor = { if (it == 1) page else laterPage }, holds = setOf(1), onCommit = onCommit)
        exposeLoads?.invoke(run.loads)
        assertEquals(1, run.loads())
        duringLoad(run.events)
        runCurrent()
        run.release(1)
        run.settle()
        return run
    }

    private fun staleCache() = listOf(textMessage("msg-1", MessageRole.User, "prt-1", "Hello", sentAt = 1))

    /** Two turns the cache never saw, and the running reply part-way through its text. */
    private fun serverPageMidStream() =
        staleCache() +
            listOf(
                textMessage("msg-2", MessageRole.Assistant, "prt-2", "Earlier reply", sentAt = 2, completedAt = 3),
                textMessage("msg-3", MessageRole.User, "prt-3", "Next", sentAt = 4),
                textMessage("msg-4", MessageRole.Assistant, "prt-4", "Work", sentAt = 5, streaming = true),
            )

    private fun pageWithRunning(text: String) =
        serverPageMidStream().dropLast(1) +
            textMessage("msg-4", MessageRole.Assistant, "prt-4", text, sentAt = 5, streaming = true)

    private fun completed(
        id: String,
        text: String,
    ) = textMessage(id, MessageRole.Assistant, "$id-text", text, sentAt = 2, completedAt = 3)

    private fun streamingWindow() =
        listOf(
            infoEvent("msg-4", "assistant"),
            textPartEvent("prt-4", "msg-4", ""),
            deltaEvent("prt-4", "msg-4", "Wo"),
        )

    private fun bumpRevision(engine: SessionMessageEngine) {
        engine.apply(SLOT, MessagePatch.InfoUpdated(infoJson("msg-1", "user")))
    }

    private fun reasoning(message: Message) = message.parts.filterIsInstance<MessagePart.Reasoning>().firstOrNull()?.text

    private fun textMessage(
        id: String,
        role: MessageRole,
        partId: String,
        text: String,
        sentAt: Long,
        completedAt: Long? = null,
        streaming: Boolean = false,
    ) = Message(
        id = id,
        role = role,
        text = text,
        parts = listOf(MessagePart.Text(text = text, isStreaming = streaming, id = partId)),
        sentAtEpochMs = sentAt,
        completedAtEpochMs = completedAt,
    )

    private fun infoJson(
        id: String,
        role: String,
        created: Long? = null,
        completed: Long? = null,
    ) = buildJsonObject {
        put("id", id)
        put("role", role)
        put("sessionID", "ses-1")
        if (created != null || completed != null) {
            put(
                "time",
                buildJsonObject {
                    created?.let { put("created", it) }
                    completed?.let { put("completed", it) }
                },
            )
        }
    }

    private fun infoEvent(
        id: String,
        role: String,
        created: Long? = null,
    ) = OpencodeEvent(
        type = "message.updated",
        sessionId = "ses-1",
        rawProperties = buildJsonObject { put("info", infoJson(id, role, created)) },
    )

    private fun textPartEvent(
        partId: String,
        messageId: String,
        text: String,
        delta: String? = null,
        type: String = "text",
    ) = OpencodeEvent(
        type = "message.part.updated",
        sessionId = "ses-1",
        rawProperties =
            buildJsonObject {
                put(
                    "part",
                    buildJsonObject {
                        put("id", partId)
                        put("messageID", messageId)
                        put("sessionID", "ses-1")
                        put("type", type)
                        put("text", text)
                    },
                )
                delta?.let { put("delta", it) }
            },
    )

    private fun reasoningPartEvent(
        partId: String,
        messageId: String,
        text: String,
    ) = textPartEvent(partId, messageId, text, type = "reasoning")

    private fun partRemovedEvent(
        partId: String,
        messageId: String,
    ) = OpencodeEvent(
        type = "message.part.removed",
        sessionId = "ses-1",
        rawProperties =
            buildJsonObject {
                put("sessionID", "ses-1")
                put("messageID", messageId)
                put("partID", partId)
            },
    )

    private fun deltaEvent(
        partId: String,
        messageId: String,
        delta: String,
        field: String = "text",
    ) = OpencodeEvent(
        type = "message.part.delta",
        sessionId = "ses-1",
        rawProperties =
            buildJsonObject {
                put("sessionID", "ses-1")
                put("messageID", messageId)
                put("partID", partId)
                put("field", field)
                put("delta", delta)
            },
    )

    private fun toolPartEvent(
        partId: String,
        messageId: String,
        tool: String,
        status: String,
    ) = OpencodeEvent(
        type = "message.part.updated",
        sessionId = "ses-1",
        rawProperties =
            buildJsonObject {
                put(
                    "part",
                    buildJsonObject {
                        put("id", partId)
                        put("messageID", messageId)
                        put("sessionID", "ses-1")
                        put("type", "tool")
                        put("tool", tool)
                        put("state", buildJsonObject { put("status", status) })
                    },
                )
            },
    )

    private fun removedEvent(messageId: String) =
        OpencodeEvent(
            type = "message.removed",
            sessionId = "ses-1",
            rawProperties =
                buildJsonObject {
                    put("sessionID", "ses-1")
                    put("messageID", messageId)
                },
        )

    private fun revertEvent(messageId: String) =
        OpencodeEvent(
            type = "session.revert.committed",
            sessionId = "ses-1",
            rawProperties =
                buildJsonObject {
                    put("sessionID", "ses-1")
                    put("messageID", messageId)
                },
        )
}

private class SeedOnlySessionCache(
    private val seed: List<Message>,
) : SessionCache {
    override suspend fun seedSessions(worktree: String) = null

    override suspend fun rememberSessions(
        worktree: String,
        sessions: List<dev.opencode.mobile.domain.session.Session>,
    ) = Unit

    override suspend fun seedActivity(directory: String) = null

    override suspend fun rememberActivity(
        directory: String,
        entries: List<SessionActivityCacheEntry>,
    ) = Unit

    override fun openMessages(
        sessionId: String,
        worktree: String,
    ) = object : SessionMessageCacheHandle {
        override suspend fun seed(): List<Message>? = seed

        override fun note(messages: List<Message>) = Unit

        override suspend fun flush() = Unit

        override fun close() = Unit
    }

    override suspend fun purgeWorktree(
        serverBaseUrl: String,
        worktree: String,
    ) = Unit

    override suspend fun clearAll() = Unit

    override suspend fun estimatedSizeBytes() = 0L
}
