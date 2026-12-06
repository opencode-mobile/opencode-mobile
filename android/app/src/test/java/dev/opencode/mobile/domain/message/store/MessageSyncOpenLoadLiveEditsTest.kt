package dev.opencode.mobile.domain.message

import dev.opencode.mobile.domain.event.EventStreamConnectionState
import dev.opencode.mobile.domain.event.FakeForegroundEventStream
import dev.opencode.mobile.domain.event.OpencodeEvent
import dev.opencode.mobile.domain.live.LiveStoreScope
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

    private class Run(
        val frames: List<List<Message>>,
        val loads: () -> Int,
        val stop: () -> Unit,
    )

    private suspend fun TestScope.openFromStaleCache(
        page: List<Message>,
        cache: List<Message> = staleCache(),
        duringLoad: (FakeForegroundEventStream) -> Unit,
    ): Run {
        val gate = CompletableDeferred<Unit>()
        var loads = 0
        val eventStream = FakeForegroundEventStream()
        eventStream.setConnectionState(EventStreamConnectionState.Connected)
        val scope = LiveStoreScope(CoroutineScope(SupervisorJob() + testDispatcher))
        val sync =
            MessageSync(
                listMessageTail = { _, _ ->
                    loads += 1
                    if (loads == 1) gate.await()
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
                sessionCache = SeedOnlySessionCache(cache),
            )
        val frames = mutableListOf<List<Message>>()
        val job =
            launch {
                sync.observeMessages("ses-1", "/repo").collect { update ->
                    if (update is MessageListUpdate.Messages) frames += update.messages
                }
            }
        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, loads)
        duringLoad(eventStream)
        runCurrent()
        gate.complete(Unit)
        advanceTimeBy(50)
        runCurrent()
        return Run(frames, { loads }) { job.cancel() }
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

    private fun infoEvent(
        id: String,
        role: String,
    ) = OpencodeEvent(
        type = "message.updated",
        sessionId = "ses-1",
        rawProperties =
            buildJsonObject {
                put(
                    "info",
                    buildJsonObject {
                        put("id", id)
                        put("role", role)
                        put("sessionID", "ses-1")
                    },
                )
            },
    )

    private fun textPartEvent(
        partId: String,
        messageId: String,
        text: String,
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
                        put("type", "text")
                        put("text", text)
                    },
                )
            },
    )

    private fun deltaEvent(
        partId: String,
        messageId: String,
        delta: String,
    ) = OpencodeEvent(
        type = "message.part.delta",
        sessionId = "ses-1",
        rawProperties =
            buildJsonObject {
                put("sessionID", "ses-1")
                put("messageID", messageId)
                put("partID", partId)
                put("field", "text")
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
