package dev.opencode.mobile.domain.sessioncache

import dev.opencode.mobile.domain.home.ResolvedHomePath
import dev.opencode.mobile.domain.home.WorktreeLayout
import dev.opencode.mobile.domain.message.Message
import dev.opencode.mobile.domain.message.MessagePart
import dev.opencode.mobile.domain.message.MessageRole
import dev.opencode.mobile.domain.message.NoticeModelRef
import dev.opencode.mobile.domain.message.TimelineNotice
import dev.opencode.mobile.domain.message.ToolStatus
import dev.opencode.mobile.domain.session.Session
import dev.opencode.mobile.domain.session.SessionActivity
import dev.opencode.mobile.domain.session.SessionIdleOutcome
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultSessionCacheTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            explicitNulls = false
        }

    @Test
    fun projectResolutionRoundTripsPerConnection() =
        runTest {
            val connectionId = "http://localhost:4096/|opencode"
            val cache =
                DefaultSessionCache(
                    store = InMemorySessionCacheStore(),
                    connectionIdProvider = { connectionId },
                    scope = backgroundScope,
                    json = json,
                )
            val resolution = ResolvedHomePath(projectId = "prj_repo", canonicalWorktree = "/repo", name = "Repo", isRepository = true)
            cache.rememberProjectResolution("/repo", resolution)
            runCurrent()

            assertEquals(resolution, cache.seedProjectResolution("/repo"))
            assertEquals(resolution, cache.seedProjectResolution("/repo", connectionId))
            assertNull(cache.seedProjectResolution("/repo", "other"))

            cache.purgeWorktree("http://localhost:4096/", "/repo")
            assertNull(cache.seedProjectResolution("/repo"))
        }

    @Test
    fun projectResolutionKeepsTheProfileActiveWhenItWasRemembered() =
        runTest {
            var connectionId = "profile-a"
            val cache =
                DefaultSessionCache(
                    store = InMemorySessionCacheStore(),
                    connectionIdProvider = { connectionId },
                    scope = backgroundScope,
                    json = json,
                )
            val resolution = ResolvedHomePath(projectId = "prj_a", canonicalWorktree = "/repo", isRepository = true)
            cache.rememberProjectResolution("/repo", resolution)
            connectionId = "profile-b"
            runCurrent()

            assertEquals(resolution, cache.seedProjectResolution("/repo", "profile-a"))
            assertNull(cache.seedProjectResolution("/repo", "profile-b"))
        }

    @Test
    fun purgeDropsAProjectResolutionStillQueued() =
        runTest {
            val cache =
                DefaultSessionCache(
                    store = InMemorySessionCacheStore(),
                    connectionIdProvider = { "profile-a" },
                    scope = backgroundScope,
                    json = json,
                )
            cache.rememberProjectResolution("/repo", ResolvedHomePath(projectId = "prj_a", canonicalWorktree = "/repo"))
            cache.purgeWorktree("http://localhost:4096/", "/repo")
            runCurrent()

            assertNull(cache.seedProjectResolution("/repo"))
        }

    @Test
    fun worktreeLayoutRoundTripsPerConnection() =
        runTest {
            val connectionId = "http://localhost:4096/|opencode"
            val cache =
                DefaultSessionCache(
                    store = InMemorySessionCacheStore(),
                    connectionIdProvider = { connectionId },
                    scope = backgroundScope,
                    json = json,
                )
            val layout =
                WorktreeLayout(
                    directories = listOf("/repo", "/wt/tax"),
                    branches = mapOf("/repo" to "main", "/wt/tax" to "feature/tax-rounding"),
                )
            cache.rememberWorktreeLayout("/repo", layout)
            runCurrent()

            assertEquals(layout, cache.seedWorktreeLayout("/repo"))
            assertEquals(layout, cache.seedWorktreeLayout("/repo", connectionId))
            assertNull(cache.seedWorktreeLayout("/repo", "other"))
            // Its own record: the project resolution of the same path is untouched.
            assertNull(cache.seedProjectResolution("/repo"))

            cache.purgeWorktree("http://localhost:4096/", "/repo")
            assertNull(cache.seedWorktreeLayout("/repo"))
        }

    @Test
    fun activityAndBusyRootsAreReadByConnectionAndPurged() =
        runTest {
            val store = InMemorySessionCacheStore()

            fun cache(connectionId: String) =
                DefaultSessionCache(
                    store = store,
                    connectionIdProvider = { connectionId },
                    scope = backgroundScope,
                    json = json,
                    clock = { 2_000L },
                    activityDebounceMs = 0,
                )
            val entries = listOf(SessionActivityCacheEntry("child", SessionActivity.Running, 1_000L))
            val target = cache("target")
            target.rememberActivity("/repo", entries)
            target.rememberBusyRoots("/repo", mapOf("child" to "root"))
            runCurrent()

            // Another server is bound; the switch reads this one by its id.
            val bound = cache("other")
            assertEquals(entries, bound.seedActivity("/repo", "target"))
            assertEquals(mapOf("child" to "root"), bound.seedBusyRoots("/repo", "target"))
            assertNull(bound.seedActivity("/repo"))
            assertNull(bound.seedBusyRoots("/repo"))

            target.purgeWorktree("http://localhost:4096/", "/repo")
            assertNull(target.seedBusyRoots("/repo"))
        }

    @Test
    fun purgeDropsAWorktreeLayoutStillQueued() =
        runTest {
            val cache =
                DefaultSessionCache(
                    store = InMemorySessionCacheStore(),
                    connectionIdProvider = { "profile-a" },
                    scope = backgroundScope,
                    json = json,
                )
            cache.rememberWorktreeLayout("/repo", WorktreeLayout(directories = listOf("/repo")))
            cache.rememberWorktreeLayout("/other", WorktreeLayout(directories = listOf("/other")))
            cache.purgeWorktree("http://localhost:4096/", "/repo")
            runCurrent()

            assertNull(cache.seedWorktreeLayout("/repo"))
            assertEquals(WorktreeLayout(directories = listOf("/other")), cache.seedWorktreeLayout("/other"))

            cache.rememberWorktreeLayout("/other", WorktreeLayout(directories = listOf("/other", "/wt/x")))
            cache.clearAll()
            runCurrent()
            assertNull(cache.seedWorktreeLayout("/other"))
        }

    @Test
    fun projectResolutionsLandInTheOrderTheyWereRemembered() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            val store = FirstCommitGatedStore(gate)
            val cache =
                DefaultSessionCache(
                    store = store,
                    connectionIdProvider = { "profile-a" },
                    scope = backgroundScope,
                    json = json,
                )
            val older = ResolvedHomePath(projectId = "prj_old", canonicalWorktree = "/repo")
            val newer = ResolvedHomePath(projectId = "prj_new", canonicalWorktree = "/repo")
            cache.rememberProjectResolution("/repo", older)
            runCurrent()
            cache.rememberProjectResolution("/repo", newer)
            runCurrent()
            gate.complete(Unit)
            runCurrent()

            assertEquals(newer, cache.seedProjectResolution("/repo"))
        }

    @Test
    fun seedAndRememberSessionsRoundTrip() =
        runTest {
            val store = InMemorySessionCacheStore()
            val cache =
                DefaultSessionCache(
                    store = store,
                    connectionIdProvider = { "http://localhost:4096/|opencode" },
                    scope = backgroundScope,
                    json = json,
                    clock = { 1_000L },
                )
            val sessions = listOf(Session(id = "s1", title = "One"))
            cache.rememberSessions("/repo", sessions)
            assertEquals(sessions, cache.seedSessions("/repo"))
        }

    @Test
    fun seedSessionsNoopsWithoutConnection() =
        runTest {
            val cache =
                DefaultSessionCache(
                    store = InMemorySessionCacheStore(),
                    connectionIdProvider = { null },
                    scope = backgroundScope,
                    json = json,
                )
            assertNull(cache.seedSessions("/repo"))
        }

    @Test
    fun messageHandleSeedsAfterFlush() =
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val scope = TestScope(dispatcher)
            val cache =
                DefaultSessionCache(
                    store = InMemorySessionCacheStore(),
                    connectionIdProvider = { "http://localhost:4096/|opencode" },
                    scope = scope,
                    json = json,
                    clock = { 2_000L },
                    debounceMs = 3_000L,
                )
            val handle = cache.openMessages("s1", "/repo")
            val messages =
                listOf(
                    Message(
                        id = "m1",
                        role = MessageRole.Assistant,
                        text = "hello",
                        parts =
                            listOf(
                                MessagePart.Text(text = "hello"),
                                MessagePart.Tool(
                                    toolName = "bash",
                                    status = ToolStatus.Completed,
                                    title = "done",
                                ),
                            ),
                    ),
                )
            handle.note(messages)
            scope.runCurrent()
            scope.advanceTimeBy(2_999)
            scope.runCurrent()
            assertNull(handle.seed())
            scope.advanceTimeBy(1)
            scope.runCurrent()
            assertEquals(messages, handle.seed())
        }

    @Test
    fun messageHandleRoundTripsTimelineNotices() =
        runTest {
            val cache =
                DefaultSessionCache(
                    store = InMemorySessionCacheStore(),
                    connectionIdProvider = { "http://localhost:4096/|opencode" },
                    scope = backgroundScope,
                    json = json,
                    debounceMs = 60_000L,
                )
            val handle = cache.openMessages("s1", "/repo")
            val messages =
                listOf(
                    TimelineNotice.Moved("/repo/b", previousDirectory = "/repo"),
                    TimelineNotice.AgentChanged("plan", previous = "build"),
                    TimelineNotice.ModelChanged(NoticeModelRef("openai", "gpt-5", "high"), NoticeModelRef("openai", "gpt-5")),
                    TimelineNotice.InstructionsUpdated(listOf("AGENTS.md", "CLAUDE.md")),
                    TimelineNotice.Restart,
                ).mapIndexed { index, notice ->
                    Message(
                        id = "msg_$index",
                        role = MessageRole.Notice,
                        text = "",
                        parts = listOf(MessagePart.Notice(id = "msg_$index", notice = notice)),
                        sentAtEpochMs = index.toLong(),
                    )
                }
            handle.note(messages)
            testScheduler.runCurrent()
            handle.flush()
            assertEquals(messages, handle.seed())
        }

    @Test
    fun flushWritesImmediately() =
        runTest {
            val cache =
                DefaultSessionCache(
                    store = InMemorySessionCacheStore(),
                    connectionIdProvider = { "http://localhost:4096/|opencode" },
                    scope = backgroundScope,
                    json = json,
                    debounceMs = 60_000L,
                )
            val handle = cache.openMessages("s1", "/repo")
            val messages = listOf(Message(id = "m1", role = MessageRole.User, text = "hi"))
            handle.note(messages)
            testScheduler.runCurrent()
            handle.flush()
            assertEquals(messages, handle.seed())
        }

    @Test
    fun purgeWorktreeRemovesRows() =
        runTest {
            val cache =
                DefaultSessionCache(
                    store = InMemorySessionCacheStore(),
                    connectionIdProvider = { "http://localhost:4096/|opencode" },
                    scope = backgroundScope,
                    json = json,
                )
            cache.rememberSessions("/repo", listOf(Session(id = "s1", title = "One")))
            cache.purgeWorktree("http://localhost:4096", "/repo")
            assertNull(cache.seedSessions("/repo"))
            assertEquals(0L, cache.estimatedSizeBytes())
        }

    @Test
    fun purgeConnectionKeepsServersThatOnlyShareAUrlPrefix() =
        runTest {
            val store = InMemorySessionCacheStore()

            fun cacheFor(connectionId: String) =
                DefaultSessionCache(
                    store = store,
                    connectionIdProvider = { connectionId },
                    scope = backgroundScope,
                    json = json,
                )
            val removed = cacheFor("http://localhost:4096/|opencode")
            val removedNoSlash = cacheFor("http://localhost:4096|other")
            val otherPort = cacheFor("http://localhost:40960/|opencode")
            val otherHost = cacheFor("http://localhost:4096.example/|opencode")
            listOf(removed, removedNoSlash, otherPort, otherHost).forEach {
                it.rememberSessions("/repo", listOf(Session(id = "s1", title = "One")))
            }

            removed.purgeConnection(profileId = "", serverBaseUrl = "http://localhost:4096/")

            assertNull(removed.seedSessions("/repo"))
            assertNull(removedNoSlash.seedSessions("/repo"))
            assertEquals(1, otherPort.seedSessions("/repo")?.size)
            assertEquals(1, otherHost.seedSessions("/repo")?.size)
        }

    @Test
    fun purgeWorktreeRemovesRowsKeyedByProfileId() =
        runTest {
            val cache =
                DefaultSessionCache(
                    store = InMemorySessionCacheStore(),
                    connectionIdProvider = { "profile-abc" },
                    scope = backgroundScope,
                    json = json,
                )
            cache.rememberSessions("/repo", listOf(Session(id = "s1", title = "One")))
            cache.purgeWorktree("http://localhost:4096", "/repo")
            assertNull(cache.seedSessions("/repo"))
            assertEquals(0L, cache.estimatedSizeBytes())
        }

    @Test
    fun codecRoundTripsCurrentMessageParts() {
        val messages =
            listOf(
                Message(
                    id = "m1",
                    role = MessageRole.User,
                    text = "file",
                    parts =
                        listOf(
                            MessagePart.File(
                                id = "f1",
                                filename = "a.png",
                                mime = "image/png",
                                kind = dev.opencode.mobile.domain.message.AttachmentKind.Image,
                                dataUrl = "",
                            ),
                        ),
                ),
            )
        val encoded = SessionCacheCodec.encodeMessages(messages, json)
        val decoded = SessionCacheCodec.decodeMessages(encoded, json)
        assertEquals(messages, decoded)
        assertTrue(encoded.contains("\"schemaVersion\":1"))
        assertTrue(!encoded.contains("data:image/png"))
    }

    @Test
    fun codecRoundTripsServerReadState() {
        val sessions =
            listOf(
                Session(
                    id = "ses-unread",
                    title = "Unread",
                    idleAtEpochMs = 30L,
                    viewedAtEpochMs = 20L,
                    idleOutcome = SessionIdleOutcome.Failed,
                ),
                Session(id = "ses-plain", title = "Plain"),
            )

        val decoded = SessionCacheCodec.decodeSessions(SessionCacheCodec.encodeSessions(sessions, json), json)

        assertEquals(sessions, decoded)
    }

    @Test
    fun codecDecodesPayloadWrittenBeforeReadStateExisted() {
        val legacy =
            """{"schemaVersion":${SessionCacheCodec.SCHEMA_VERSION},"sessions":{"sessions":[{"id":"ses-1","title":"Old","updatedAtEpochMs":5}]}}"""

        val decoded = SessionCacheCodec.decodeSessions(legacy, json)?.single()

        assertEquals("ses-1", decoded?.id)
        assertNull(decoded?.idleAtEpochMs)
        assertNull(decoded?.viewedAtEpochMs)
        assertNull(decoded?.idleOutcome)
    }

    @Test
    fun codecRoundTripsCompletedAtEpochMs() {
        val messages =
            listOf(
                Message(
                    id = "m1",
                    role = MessageRole.Assistant,
                    text = "done",
                    sentAtEpochMs = 1_000L,
                    completedAtEpochMs = 2_000L,
                ),
            )
        val encoded = SessionCacheCodec.encodeMessages(messages, json)
        val decoded = SessionCacheCodec.decodeMessages(encoded, json)
        assertEquals(messages, decoded)
        assertEquals(2_000L, decoded?.single()?.completedAtEpochMs)

        val legacy =
            SessionCacheCodec.encodeMessages(
                listOf(Message(id = "m2", role = MessageRole.User, text = "hi", sentAtEpochMs = 1_000L)),
                json,
            )
        assertTrue(!legacy.contains("completedAtEpochMs"))
        val decodedLegacy = SessionCacheCodec.decodeMessages(legacy, json)
        assertEquals(null, decodedLegacy?.single()?.completedAtEpochMs)
    }

    @Test
    fun activityRoundTripPerDirectory() =
        runTest {
            val cache = activityCache(clock = { 1_000L })
            val entries =
                listOf(
                    SessionActivityCacheEntry("s1", SessionActivity.Running, 1_000L),
                    SessionActivityCacheEntry("s2", SessionActivity.Retrying(attempt = 2), 1_000L),
                )
            cache.rememberActivity("/repo", entries)
            testScheduler.runCurrent()
            advanceTimeBy(1_000)
            testScheduler.runCurrent()
            assertEquals(entries, cache.seedActivity("/repo"))
            assertNull(cache.seedActivity("/other"))
        }

    @Test
    fun activitySeedDropsEntriesOlderThanSixHours() =
        runTest {
            var now = 0L
            val cache = activityCache(clock = { now })
            cache.rememberActivity(
                "/repo",
                listOf(
                    SessionActivityCacheEntry("fresh", SessionActivity.Running, 0L),
                    SessionActivityCacheEntry("stale", SessionActivity.Running, 0L),
                ),
            )
            testScheduler.runCurrent()
            advanceTimeBy(1_000)
            testScheduler.runCurrent()
            now = 6L * 60L * 60L * 1_000L + 1L
            val seeded = cache.seedActivity("/repo")
            assertNull(seeded)
        }

    @Test
    fun activitySeedKeepsEntriesInsideSixHours() =
        runTest {
            var now = 1_000L
            val cache = activityCache(clock = { now })
            cache.rememberActivity(
                "/repo",
                listOf(SessionActivityCacheEntry("s1", SessionActivity.Running, 1_000L)),
            )
            testScheduler.runCurrent()
            advanceTimeBy(1_000)
            testScheduler.runCurrent()
            now = 1_000L + 6L * 60L * 60L * 1_000L
            assertEquals(
                listOf(SessionActivityCacheEntry("s1", SessionActivity.Running, 1_000L)),
                cache.seedActivity("/repo"),
            )
        }

    @Test
    fun activityClearAllAndPurgeDropPersistedRows() =
        runTest {
            val cache = activityCache(clock = { 1_000L })
            cache.rememberActivity(
                "/repo",
                listOf(SessionActivityCacheEntry("s1", SessionActivity.Running, 1_000L)),
            )
            testScheduler.runCurrent()
            advanceTimeBy(1_000)
            testScheduler.runCurrent()
            cache.purgeWorktree("http://localhost:4096", "/repo")
            assertNull(cache.seedActivity("/repo"))

            cache.rememberActivity(
                "/repo",
                listOf(SessionActivityCacheEntry("s1", SessionActivity.Running, 1_000L)),
            )
            testScheduler.runCurrent()
            advanceTimeBy(1_000)
            testScheduler.runCurrent()
            cache.clearAll()
            assertNull(cache.seedActivity("/repo"))
        }

    @Test
    fun activityDebounceSkipsUnchanged() =
        runTest {
            val store = CountingSessionCacheStore()
            val cache =
                DefaultSessionCache(
                    store = store,
                    connectionIdProvider = { "profile-1" },
                    scope = backgroundScope,
                    json = json,
                    clock = { 1_000L },
                    activityDebounceMs = 1_000L,
                )
            val entries = listOf(SessionActivityCacheEntry("s1", SessionActivity.Running, 1_000L))
            cache.rememberActivity("/repo", entries)
            testScheduler.runCurrent()
            advanceTimeBy(999)
            testScheduler.runCurrent()
            assertEquals(0, store.commits)
            advanceTimeBy(1)
            testScheduler.runCurrent()
            assertEquals(1, store.commits)
            cache.rememberActivity("/repo", entries)
            testScheduler.runCurrent()
            advanceTimeBy(1_000)
            testScheduler.runCurrent()
            assertEquals(1, store.commits)
        }

    @Test
    fun purgeConnectionCancelsAPendingActivityFlush() =
        runTest {
            val store = CountingSessionCacheStore()
            val cache =
                DefaultSessionCache(
                    store = store,
                    connectionIdProvider = { "profile-1" },
                    scope = backgroundScope,
                    json = json,
                    clock = { 1_000L },
                    activityDebounceMs = 1_000L,
                )
            cache.rememberActivity("/repo", listOf(SessionActivityCacheEntry("s1", SessionActivity.Running, 1_000L)))
            testScheduler.runCurrent()
            cache.purgeConnection(profileId = "profile-1", serverBaseUrl = "http://localhost:4096/")
            advanceTimeBy(2_000)
            testScheduler.runCurrent()
            assertEquals(0, store.commits)
            assertNull(cache.seedActivity("/repo"))
        }

    @Test
    fun delayedTranscriptWrite_keepsTheProfileItWasOpenedUnder() =
        runTest {
            var connectionId = "profile-a"
            val store = InMemorySessionCacheStore()
            val cache =
                DefaultSessionCache(
                    store = store,
                    connectionIdProvider = { connectionId },
                    scope = backgroundScope,
                    json = json,
                    debounceMs = 1_000L,
                )
            val handle = cache.openMessages("ses-1", "/repo")
            handle.note(listOf(Message(id = "msg-1", role = MessageRole.User, text = "from a")))
            runCurrent()

            connectionId = "profile-b"
            advanceTimeBy(2_000)
            runCurrent()

            val keyFor = { id: String ->
                SessionCacheKey(connectionId = id, worktree = "/repo", kind = SessionCacheKind.MessageTimeline, entryId = "ses-1")
            }
            assertTrue(store.load(keyFor("profile-a")) != null)
            assertNull(store.load(keyFor("profile-b")))
        }

    @Test
    fun pendingTranscriptWrite_doesNotUndoClearAll() =
        runTest {
            val store = InMemorySessionCacheStore()
            val cache =
                DefaultSessionCache(
                    store = store,
                    connectionIdProvider = { "profile-a" },
                    scope = backgroundScope,
                    json = json,
                    debounceMs = 1_000L,
                )
            val handle = cache.openMessages("ses-1", "/repo")
            handle.note(listOf(Message(id = "msg-1", role = MessageRole.User, text = "secret")))
            runCurrent()

            cache.clearAll()
            advanceTimeBy(2_000)
            runCurrent()
            handle.flush()

            assertEquals(0L, store.report(SessionCacheEvictSelector.All).entryCount)
        }

    @Test
    fun transcripts_keepTheNewestPerProfile_andNeverEvictOtherRows() =
        runTest {
            var now = 1_000L
            var connectionId = "profile-a"
            val store = InMemorySessionCacheStore()
            val cache =
                DefaultSessionCache(
                    store = store,
                    connectionIdProvider = { connectionId },
                    scope = backgroundScope,
                    json = json,
                    clock = { now },
                    debounceMs = 1L,
                )
            cache.rememberSessions("/repo", listOf(Session(id = "ses-listed", title = "Listed")))

            suspend fun write(sessionId: String) {
                now += 1
                val handle = cache.openMessages(sessionId, "/repo")
                handle.note(listOf(Message(id = "msg-$sessionId", role = MessageRole.User, text = "text")))
                runCurrent()
                handle.flush()
            }
            write("ses-oldest")
            write("ses-reopened")
            repeat(MAX_TRANSCRIPTS_PER_PROFILE - 2) { write("ses-$it") }
            now += 1
            cache.openMessages("ses-reopened", "/repo").seed()
            connectionId = "profile-b"
            write("ses-other-profile")
            connectionId = "profile-a"

            write("ses-newest")

            val transcript = { id: String, connection: String ->
                SessionCacheKey(connectionId = connection, worktree = "/repo", kind = SessionCacheKind.MessageTimeline, entryId = id)
            }
            assertNull(store.load(transcript("ses-oldest", "profile-a")))
            assertTrue(store.load(transcript("ses-reopened", "profile-a")) != null)
            assertTrue(store.load(transcript("ses-newest", "profile-a")) != null)
            assertTrue(store.load(transcript("ses-other-profile", "profile-b")) != null)
            assertEquals(MAX_TRANSCRIPTS_PER_PROFILE + 1, store.messageTimelineEntries().count { it.first == "profile-a" } + 1)
            assertEquals(1, cache.seedSessions("/repo", "profile-a")?.size)
        }

    @Test
    fun pendingTranscriptWrite_doesNotRecreateARemovedProject() =
        runTest {
            val store = InMemorySessionCacheStore()
            val cache =
                DefaultSessionCache(
                    store = store,
                    connectionIdProvider = { "profile-a" },
                    scope = backgroundScope,
                    json = json,
                    debounceMs = 1_000L,
                )
            val removed = cache.openMessages("ses-1", "/repo")
            val kept = cache.openMessages("ses-2", "/other")
            removed.note(listOf(Message(id = "msg-1", role = MessageRole.User, text = "removed")))
            kept.note(listOf(Message(id = "msg-2", role = MessageRole.User, text = "kept")))
            runCurrent()

            cache.purgeWorktree("http://192.0.2.1:4096/", "/repo")
            advanceTimeBy(2_000)
            runCurrent()

            assertEquals(listOf("profile-a" to "ses-2"), store.messageTimelineEntries())
        }

    @Test
    fun activityDedupe_isPerConnection() =
        runTest {
            var connectionId = "profile-a"
            val store = CountingSessionCacheStore()
            val cache =
                DefaultSessionCache(
                    store = store,
                    connectionIdProvider = { connectionId },
                    scope = backgroundScope,
                    json = json,
                    clock = { 1_000L },
                    activityDebounceMs = 1_000L,
                )
            val entries = listOf(SessionActivityCacheEntry("ses-1", SessionActivity.Running, 1_000L))
            cache.rememberActivity("/repo", entries)
            advanceTimeBy(2_000)
            runCurrent()

            connectionId = "profile-b"
            cache.rememberActivity("/repo", entries)
            advanceTimeBy(2_000)
            runCurrent()

            assertEquals(2, store.commits)
            assertEquals(1, cache.seedActivity("/repo")?.size)
        }

    private fun TestScope.activityCache(clock: () -> Long) =
        DefaultSessionCache(
            store = InMemorySessionCacheStore(),
            connectionIdProvider = { "profile-1" },
            scope = backgroundScope,
            json = json,
            clock = clock,
            activityDebounceMs = 1_000L,
        )
}

private class CountingSessionCacheStore : SessionCacheStore {
    var commits = 0
    private val inner = InMemorySessionCacheStore()

    override suspend fun load(key: SessionCacheKey) = inner.load(key)

    override suspend fun commit(
        key: SessionCacheKey,
        value: SessionCacheValue,
        meta: SessionCacheCommitMeta,
    ) {
        commits += 1
        inner.commit(key, value, meta)
    }

    override suspend fun retain(
        key: SessionCacheKey,
        reason: SessionCacheRetainReason,
        atEpochMs: Long,
    ) = inner.retain(key, reason, atEpochMs)

    override suspend fun evict(selector: SessionCacheEvictSelector) = inner.evict(selector)

    override suspend fun report(selector: SessionCacheEvictSelector) = inner.report(selector)
}

/** Holds the first commit until [gate] opens, so a newer write queues behind a slow one. */
private class FirstCommitGatedStore(
    private val gate: CompletableDeferred<Unit>,
    private val delegate: SessionCacheStore = InMemorySessionCacheStore(),
) : SessionCacheStore by delegate {
    private var commits = 0

    override suspend fun commit(
        key: SessionCacheKey,
        value: SessionCacheValue,
        meta: SessionCacheCommitMeta,
    ) {
        if (commits++ == 0) gate.await()
        delegate.commit(key, value, meta)
    }
}
