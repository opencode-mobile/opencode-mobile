package dev.opencode.mobile.domain.message

import dev.opencode.mobile.domain.connection.DeviceNetworkPath
import dev.opencode.mobile.domain.connection.DeviceNetworkPathStatus
import dev.opencode.mobile.domain.event.LiveConnectionSnapshot
import dev.opencode.mobile.domain.sessioncache.NoOpSessionCache
import dev.opencode.mobile.domain.sessioncache.SessionCache
import dev.opencode.mobile.domain.sessioncache.SessionMessageCacheHandle
import dev.opencode.mobile.domain.sync.NoOpSyncCoordinator
import dev.opencode.mobile.domain.sync.SyncCoordinator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

@OptIn(ExperimentalCoroutinesApi::class)
class TranscriptPrefetchTest {
    @Test
    fun plan_takesThreeFromHotDirectories_runningOrUnreadFirst_thenNewest() {
        val candidates =
            listOf(
                PrefetchCandidate("old", "/a", updatedAtEpochMs = 1),
                PrefetchCandidate("new", "/a", updatedAtEpochMs = 50),
                PrefetchCandidate("cold", "/cold", updatedAtEpochMs = 99, running = true),
                PrefetchCandidate("running", "/b", updatedAtEpochMs = 2, running = true),
                PrefetchCandidate("unread", "/a", updatedAtEpochMs = 3, unread = true),
                PrefetchCandidate("mid", "/b", updatedAtEpochMs = 40),
            )

        val plan = PrefetchPlan.select(candidates, isHot = { it != "/cold" })

        assertEquals(listOf("unread", "running", "new"), plan.map { it.sessionId })
    }

    @Test
    fun plan_capsHotDirectories() {
        val candidates = (1..10).map { PrefetchCandidate("s$it", "/d$it", updatedAtEpochMs = it.toLong()) }

        val plan = PrefetchPlan.select(candidates, isHot = { true }, count = 10)

        assertEquals(PrefetchPlan.MAX_HOT_DIRECTORIES, plan.size)
    }

    @Test
    fun freshness_isTheUpdatedAtTheTranscriptWasFetchedAgainst() {
        assertTrue(PrefetchPlan.isFresh(fetchedAgainst = 100, updatedAtEpochMs = 100))
        assertTrue(PrefetchPlan.isFresh(fetchedAgainst = 101, updatedAtEpochMs = 100))
        assertFalse(PrefetchPlan.isFresh(fetchedAgainst = 100, updatedAtEpochMs = 101))
        assertFalse(PrefetchPlan.isFresh(fetchedAgainst = null, updatedAtEpochMs = 1))
        assertFalse(PrefetchPlan.isFresh(fetchedAgainst = 5, updatedAtEpochMs = null))
    }

    @Test
    fun aLaterColdStartSkipsTranscriptsFetchedAgainstTheSameUpdatedAt_evenEmptyOnes() =
        runTest {
            val cache = FreshnessCache()
            val fetched = CopyOnWriteArrayList<String>()

            fun prefetcher() =
                TranscriptPrefetcher(
                    fetchFirstFrame = { sessionId, _ ->
                        fetched += sessionId
                        // "empty" has no messages; "full" has one sent 1 ms before its updatedAt (v1).
                        val messages =
                            if (sessionId == "full") {
                                listOf(Message(id = "m", role = MessageRole.User, text = "hi", sentAtEpochMs = 99))
                            } else {
                                emptyList()
                            }
                        MessagePage(messages, null, false)
                    },
                    sessionCache = cache,
                    syncCoordinator = NoOpSyncCoordinator,
                    deviceNetworkPath =
                        object : DeviceNetworkPath {
                            override val status = MutableStateFlow(DeviceNetworkPathStatus.Ready)
                        },
                    isWarm = { _, _ -> false },
                    isHot = { true },
                    scope = backgroundScope,
                )
            val candidates =
                listOf(PrefetchCandidate("full", "/a", updatedAtEpochMs = 100), PrefetchCandidate("empty", "/a", updatedAtEpochMs = 50))

            prefetcher().offer(candidates)
            runCurrent()
            assertEquals(listOf("full", "empty"), fetched.toList())
            assertEquals(mapOf("full" to 100L, "empty" to 50L), cache.freshness.toMap())
            assertEquals(listOf("full"), cache.written.toList())

            prefetcher().offer(candidates)
            runCurrent()
            assertEquals("the cold start reads nothing again", 2, fetched.size)

            prefetcher().offer(listOf(PrefetchCandidate("full", "/a", updatedAtEpochMs = 120)))
            runCurrent()
            assertEquals("a newer session reads again", 3, fetched.size)
        }

    private class FreshnessCache : SessionCache by NoOpSessionCache {
        val freshness = java.util.concurrent.ConcurrentHashMap<String, Long>()
        val written = CopyOnWriteArrayList<String>()

        override suspend fun seedTranscriptFreshness(
            sessionId: String,
            worktree: String,
        ): Long? = freshness[sessionId]

        override suspend fun rememberTranscriptFreshness(
            sessionId: String,
            worktree: String,
            updatedAtEpochMs: Long,
        ) {
            freshness[sessionId] = updatedAtEpochMs
        }

        override fun openMessages(
            sessionId: String,
            worktree: String,
        ): SessionMessageCacheHandle =
            object : SessionMessageCacheHandle {
                override suspend fun seed(): List<Message>? = null

                override fun note(messages: List<Message>) {
                    written += sessionId
                }

                override suspend fun flush() = Unit

                override fun close() = Unit
            }
    }

    @Test
    fun hotOnV1MeansTheInstanceLeaseIsLive_onV2Always() {
        val v1 = LiveConnectionSnapshot(liveTargets = listOf("global/event", "event:/a"))
        assertTrue(v1.isHotForPrefetch("/a"))
        assertFalse(v1.isHotForPrefetch("/b"))
        assertTrue(LiveConnectionSnapshot(liveTargets = listOf("api/event")).isHotForPrefetch("/b"))
    }

    @Test
    fun prefetchReadsOneSessionAtATime_atMostThree_andNeverOnAConstrainedNetwork() =
        runTest {
            val fetched = CopyOnWriteArrayList<String>()
            var constrained = false
            val path =
                object : DeviceNetworkPath {
                    override val status = MutableStateFlow(DeviceNetworkPathStatus.Ready)
                    override val isConstrained: Boolean get() = constrained
                }
            val prefetcher =
                TranscriptPrefetcher(
                    fetchFirstFrame = { sessionId, _ ->
                        fetched += sessionId
                        MessagePage(emptyList(), null, false)
                    },
                    sessionCache = NoOpSessionCache,
                    syncCoordinator = NoOpSyncCoordinator,
                    deviceNetworkPath = path,
                    isWarm = { id, _ -> id == "warm" },
                    isHot = { true },
                    scope = backgroundScope,
                )
            val candidates =
                (1..5).map { PrefetchCandidate("s$it", "/a", updatedAtEpochMs = it.toLong()) } + PrefetchCandidate("warm", "/a", 99)

            constrained = true
            prefetcher.offer(candidates)
            runCurrent()
            assertTrue(fetched.isEmpty())

            constrained = false
            prefetcher.offer(candidates)
            runCurrent()
            assertEquals(listOf("s5", "s4"), fetched.toList())

            // The plan stays the top three: a later offer reads nothing again.
            prefetcher.offer(candidates)
            runCurrent()
            assertEquals(listOf("s5", "s4"), fetched.toList())
        }

    /** E2E: each event of a running session moved its updatedAt and caused another read. */
    @Test
    fun aRunningSessionIsPrefetchedOnceWhileItRuns_thenOnceMoreWhenItStops() =
        runTest {
            val fetched = CopyOnWriteArrayList<String>()
            val prefetcher =
                TranscriptPrefetcher(
                    fetchFirstFrame = { sessionId, _ ->
                        fetched += sessionId
                        MessagePage(emptyList(), null, false)
                    },
                    sessionCache = NoOpSessionCache,
                    syncCoordinator = NoOpSyncCoordinator,
                    deviceNetworkPath =
                        object : DeviceNetworkPath {
                            override val status = MutableStateFlow(DeviceNetworkPathStatus.Ready)
                        },
                    isWarm = { _, _ -> false },
                    isHot = { true },
                    scope = backgroundScope,
                )

            listOf(100L, 101L, 105L).forEach { updated ->
                prefetcher.offer(listOf(PrefetchCandidate("run", "/a", updatedAtEpochMs = updated, running = true)))
                runCurrent()
            }
            assertEquals(listOf("run"), fetched.toList())

            prefetcher.offer(listOf(PrefetchCandidate("run", "/a", updatedAtEpochMs = 110, running = false)))
            runCurrent()
            assertEquals(listOf("run", "run"), fetched.toList())
        }

    @Test
    fun prefetchWaitsWhileForegroundWorkIsQueued() =
        runTest {
            val fetched = CopyOnWriteArrayList<String>()
            val busy: SyncCoordinator =
                object : SyncCoordinator by NoOpSyncCoordinator {
                    override fun hasForegroundWork(): Boolean = true
                }
            val prefetcher =
                TranscriptPrefetcher(
                    fetchFirstFrame = { sessionId, _ ->
                        fetched += sessionId
                        MessagePage(emptyList(), null, false)
                    },
                    sessionCache = NoOpSessionCache,
                    syncCoordinator = busy,
                    deviceNetworkPath =
                        object : DeviceNetworkPath {
                            override val status = MutableStateFlow(DeviceNetworkPathStatus.Ready)
                        },
                    isWarm = { _, _ -> false },
                    isHot = { true },
                    scope = backgroundScope,
                )

            prefetcher.offer(listOf(PrefetchCandidate("s1", "/a", 1)))
            runCurrent()

            assertTrue(fetched.isEmpty())
        }
}
