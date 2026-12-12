package dev.opencode.mobile.domain.message

import dev.opencode.mobile.domain.event.EventStreamConnectionState
import dev.opencode.mobile.domain.event.FakeForegroundEventStream
import dev.opencode.mobile.domain.event.OpencodeEvent
import dev.opencode.mobile.domain.live.LiveStoreRefreshPolicy
import dev.opencode.mobile.domain.live.LiveStoreScope
import dev.opencode.mobile.domain.sessioncache.SessionCache
import dev.opencode.mobile.domain.sessioncache.SessionMessageCacheHandle
import dev.opencode.mobile.domain.sync.DefaultSyncCoordinator
import dev.opencode.mobile.domain.sync.ProjectionKey
import dev.opencode.mobile.domain.sync.ProjectionState
import dev.opencode.mobile.domain.sync.testSyncCoordinator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

/** Transcript open (design 6): the loader returns after the tail; backfill runs beside live events. */
@OptIn(ExperimentalCoroutinesApi::class)
class MessageSyncBackfillTest {
    private val dispatcher = StandardTestDispatcher()
    private val projection = ProjectionKey.Transcript("/repo", "ses-1")

    @Test
    fun loaderCompletesBeforeTheSplitTurnBackfill() =
        runTest(dispatcher) {
            val backfillGate = CompletableDeferred<Unit>()
            val env = env(olderGate = backfillGate)
            val frames = CopyOnWriteArrayList<List<String>>()
            val job =
                launch {
                    env.sync.observeMessages("ses-1", "/repo").collect {
                        if (it is MessageListUpdate.Messages) {
                            frames +=
                                it.messages.map { m -> m.id }
                        }
                    }
                }
            runCurrent()

            assertEquals(ProjectionState.Fresh, env.coordinator.observe(projection).first())
            assertEquals(listOf("a20"), frames.last())
            assertEquals("the backfill page is in flight", 1, env.olderCalls.size)

            backfillGate.complete(Unit)
            runCurrent()
            assertEquals(listOf("u1", "a20"), frames.last())
            job.cancel()
        }

    @Test
    fun liveEventsApplyDuringTheBackfill() =
        runTest(dispatcher) {
            val backfillGate = CompletableDeferred<Unit>()
            val env = env(olderGate = backfillGate)
            val frames = CopyOnWriteArrayList<List<String>>()
            val job =
                launch {
                    env.sync.observeMessages("ses-1", "/repo").collect {
                        if (it is MessageListUpdate.Messages) {
                            frames +=
                                it.messages.map { m -> m.id }
                        }
                    }
                }
            runCurrent()

            env.stream.emit(newMessageEvent("a21", created = 30))
            env.stream.emit(textPartEvent("prt-21", "a21", "Streaming"))
            runCurrent()
            assertEquals("streaming keeps moving while backfill waits", listOf("a20", "a21"), frames.last())

            backfillGate.complete(Unit)
            runCurrent()
            assertEquals(listOf("u1", "a20", "a21"), frames.last())
            job.cancel()
        }

    @Test
    fun releasingTheTranscript_cancelsTheBackfill() =
        runTest(dispatcher) {
            val backfillGate = CompletableDeferred<Unit>()
            val env = env(olderGate = backfillGate)
            val job = launch { env.sync.observeMessages("ses-1", "/repo").collect { } }
            runCurrent()
            assertEquals(1, env.olderCalls.size)

            job.cancel()
            advanceTimeBy(LiveStoreRefreshPolicy.SUBSCRIBER_STOP_TIMEOUT_MS + 1)
            runCurrent()

            assertEquals(1, env.backfillCancellations.size)
        }

    @Test
    fun uncachedOpen_paintsAShortTailFirst_thenTheAuthoritativeOne() =
        runTest(dispatcher) {
            val env = env(firstFrame = true)
            val frames = CopyOnWriteArrayList<List<String>>()
            val job =
                launch {
                    env.sync.observeMessages("ses-1", "/repo").collect {
                        if (it is MessageListUpdate.Messages) {
                            frames +=
                                it.messages.map { m -> m.id }
                        }
                    }
                }
            runCurrent()

            val shortFrame = (1 until MessageHistoryWindow.FIRST_FRAME_LIMIT).map { "old-$it" } + "a20"
            assertEquals(shortFrame, frames.first { it.isNotEmpty() })
            assertEquals(listOf("first-frame", "tail"), env.fetches.toList().take(2))
            job.cancel()
        }

    /** E2E: an empty v2 session read limit=12, then limit=20. */
    @Test
    fun aShortFirstPageIsTheWholeTail_noSecondRead() =
        runTest(dispatcher) {
            val env = env(firstFrame = true, firstFramePage = emptyList())
            val job = launch { env.sync.observeMessages("ses-1", "/repo").collect { } }
            runCurrent()

            assertEquals(listOf("first-frame"), env.fetches.toList())
            assertEquals(ProjectionState.Fresh, env.coordinator.observe(projection).first())
            job.cancel()
        }

    @Test
    fun cachedOpen_skipsTheShortFirstFrame() =
        runTest(dispatcher) {
            val env = env(firstFrame = true, cached = listOf(Message(id = "a20", role = MessageRole.Assistant, text = "a20")))
            val job = launch { env.sync.observeMessages("ses-1", "/repo").collect { } }
            runCurrent()

            assertTrue("first-frame" !in env.fetches)
            job.cancel()
        }

    @Test
    fun leavingTheSession_flushesItsCacheWriteAtOnce() =
        runTest(dispatcher) {
            val cache = FlushCountingCache()
            val env = env(cache = cache)
            val job = launch { env.sync.observeMessages("ses-1", "/repo").collect { } }
            runCurrent()
            assertEquals(0, cache.flushes.get())

            job.cancel()
            runCurrent()

            assertEquals("flushed on leave, before any debounce or grace", 1, cache.flushes.get())
        }

    @Test
    fun goingToTheBackground_flushesOpenTranscripts() =
        runTest(dispatcher) {
            val cache = FlushCountingCache()
            val env = env(cache = cache)
            val job = launch { env.sync.observeMessages("ses-1", "/repo").collect { } }
            runCurrent()

            env.world.emit(dev.opencode.mobile.domain.event.WorldSignal.Background)
            runCurrent()

            assertEquals(1, cache.flushes.get())
            job.cancel()
        }

    private class FlushCountingCache : SessionCache by dev.opencode.mobile.domain.sessioncache.NoOpSessionCache {
        val flushes =
            java.util.concurrent.atomic
                .AtomicInteger(0)

        override fun openMessages(
            sessionId: String,
            worktree: String,
        ): SessionMessageCacheHandle =
            object : SessionMessageCacheHandle {
                override suspend fun seed(): List<Message>? = null

                override fun note(messages: List<Message>) = Unit

                override suspend fun flush() {
                    flushes.incrementAndGet()
                }

                override fun close() = Unit
            }
    }

    private fun TestScope.env(
        olderGate: CompletableDeferred<Unit>? = null,
        firstFrame: Boolean = false,
        cached: List<Message>? = null,
        cache: SessionCache? = null,
        /** A full first page: as many messages as the first-frame limit, newest `a20` last. */
        firstFramePage: List<Message> =
            (1 until MessageHistoryWindow.FIRST_FRAME_LIMIT).map { assistant("old-$it") } + assistant("a20"),
    ): Env {
        val world =
            dev.opencode.mobile.domain.event
                .FakeWorldSignals()
        val stream = FakeForegroundEventStream()
        stream.setConnectionState(EventStreamConnectionState.Connected)
        val scope = LiveStoreScope(CoroutineScope(SupervisorJob() + dispatcher))
        val coordinator =
            testSyncCoordinator(
                eventStream = stream,
                scope = scope.coroutineScope,
                nowMs = { dispatcher.scheduler.currentTime },
                wait = { delay(it) },
            )
        val olderCalls = CopyOnWriteArrayList<String>()
        val cancellations = CopyOnWriteArrayList<String>()
        val fetches = CopyOnWriteArrayList<String>()
        val older: MessageOlderFetcher = { _, _, cursor ->
            olderCalls += cursor
            try {
                olderGate?.await()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                cancellations += cursor
                throw cancelled
            }
            MessagePage(listOf(user("u1"), assistant("a20")), olderCursor = null, hasOlder = false)
        }
        val sync =
            MessageSync(
                listMessageTail = { _, _ ->
                    fetches += "tail"
                    if (firstFrame) {
                        MessagePage(listOf(user("u1"), assistant("a20")), olderCursor = null, hasOlder = false)
                    } else {
                        MessagePage(listOf(assistant("a20")), olderCursor = "c1", hasOlder = true)
                    }
                },
                listFirstFrame =
                    if (firstFrame) {
                        { _, _ ->
                            fetches += "first-frame"
                            MessagePage(firstFramePage, olderCursor = "c-short", hasOlder = firstFramePage.isNotEmpty())
                        }
                    } else {
                        null
                    },
                listOlderMessages = older,
                listSplitTurnMessages = older,
                engine = SessionMessageEngine(InMemoryMessageStore(MessageDomainAdapter())),
                eventStream = stream,
                liveStoreScope = scope,
                syncCoordinator = coordinator,
                nowMs = { dispatcher.scheduler.currentTime },
                sessionCache = cache ?: cached?.let(::SeededCache) ?: dev.opencode.mobile.domain.sessioncache.NoOpSessionCache,
                worldSignals = world,
            )
        return Env(sync, coordinator, stream, olderCalls, cancellations, fetches, world)
    }

    private class Env(
        val sync: MessageSync,
        val coordinator: DefaultSyncCoordinator,
        val stream: FakeForegroundEventStream,
        val olderCalls: List<String>,
        val backfillCancellations: List<String>,
        val fetches: List<String>,
        val world: dev.opencode.mobile.domain.event.FakeWorldSignals,
    )

    private fun user(id: String) = Message(id = id, role = MessageRole.User, text = id, sentAtEpochMs = 10)

    private fun assistant(id: String) = Message(id = id, role = MessageRole.Assistant, text = id, sentAtEpochMs = 20)

    private fun newMessageEvent(
        id: String,
        created: Long,
    ) = OpencodeEvent(
        type = "message.updated",
        sessionId = "ses-1",
        rawProperties =
            buildJsonObject {
                putJsonObject("info") {
                    put("id", id)
                    put("role", "assistant")
                    put("sessionID", "ses-1")
                    putJsonObject("time") { put("created", created) }
                }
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
                putJsonObject("part") {
                    put("id", partId)
                    put("messageID", messageId)
                    put("sessionID", "ses-1")
                    put("type", "text")
                    put("text", text)
                }
            },
    )

    private class SeededCache(
        private val messages: List<Message>,
    ) : SessionCache by dev.opencode.mobile.domain.sessioncache.NoOpSessionCache {
        override fun openMessages(
            sessionId: String,
            worktree: String,
        ): SessionMessageCacheHandle =
            object : SessionMessageCacheHandle {
                override suspend fun seed(): List<Message> = messages

                override fun note(messages: List<Message>) = Unit

                override suspend fun flush() = Unit

                override fun close() = Unit
            }
    }
}
