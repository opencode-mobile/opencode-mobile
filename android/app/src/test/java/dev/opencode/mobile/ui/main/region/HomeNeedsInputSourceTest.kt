package dev.opencode.mobile.ui.main.region

import dev.opencode.mobile.domain.diagnostic.DiagnosticLogBuffer
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogger
import dev.opencode.mobile.domain.event.EventDomainAdapter
import dev.opencode.mobile.domain.event.EventStreamConnectionState
import dev.opencode.mobile.domain.event.FakeForegroundEventStream
import dev.opencode.mobile.domain.event.OpencodeEvent
import dev.opencode.mobile.domain.live.DefaultPermissionLiveStore
import dev.opencode.mobile.domain.live.DefaultQuestionLiveStore
import dev.opencode.mobile.domain.live.LiveStoreScope
import dev.opencode.mobile.domain.session.PermissionRequest
import dev.opencode.mobile.domain.session.QuestionRequest
import dev.opencode.mobile.domain.session.SessionRepository
import dev.opencode.mobile.domain.sync.testSyncCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

/**
 * Needs input (#1217) from the same live stores Session Chat uses: pending permissions and
 * questions per watched directory, kept live by v1 events and v2 events (forms read as
 * questions), refetched on reconnect, and rolled up to root rows.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeNeedsInputSourceTest {
    private val testDispatcher = StandardTestDispatcher()
    private val adapter = EventDomainAdapter(Json { ignoreUnknownKeys = true })

    /** Pending requests per directory, as the server lists them. */
    private class PendingServer {
        val permissions = mutableMapOf<String, List<PermissionRequest>>()
        val questions = mutableMapOf<String, List<QuestionRequest>>()
        val fetches = mutableListOf<String>()

        val repository: SessionRepository =
            Proxy.newProxyInstance(
                SessionRepository::class.java.classLoader,
                arrayOf(SessionRepository::class.java),
            ) { _, method, args ->
                when (method.name) {
                    "listPendingPermissions" -> {
                        val directory = args[0] as String
                        fetches += "permission:$directory"
                        permissions[directory].orEmpty()
                    }
                    "listPendingQuestions" -> {
                        val directory = args[0] as String
                        fetches += "question:$directory"
                        questions[directory].orEmpty()
                    }
                    "hashCode" -> 0
                    "equals" -> false
                    "toString" -> "PendingServer"
                    else -> throw UnsupportedOperationException(method.name)
                }
            } as SessionRepository
    }

    private class Harness(
        val server: PendingServer,
        val events: FakeForegroundEventStream,
        val source: HomeNeedsInputSource,
        val published: MutableStateFlow<Set<String>>,
        val ancestry: MutableStateFlow<Long>,
        val requested: MutableList<Pair<List<String>, String>>,
        val scope: CoroutineScope,
    )

    private fun TestScope.harness(parents: MutableMap<String, String> = mutableMapOf()): Harness {
        val server = PendingServer()
        val events = FakeForegroundEventStream().also { it.setConnectionState(EventStreamConnectionState.Connected) }
        val scope = CoroutineScope(SupervisorJob() + testDispatcher)
        val sync =
            testSyncCoordinator(
                eventStream = events,
                scope = scope,
                nowMs = { testDispatcher.scheduler.currentTime },
                wait = { delay(1) },
            )
        val logger = DiagnosticLogger(DiagnosticLogBuffer(clockEpochMilliseconds = { 0L }))
        val permissions = DefaultPermissionLiveStore(server.repository, events, LiveStoreScope(scope), logger, sync)
        val questions = DefaultQuestionLiveStore(server.repository, events, LiveStoreScope(scope), logger, sync)
        val published = MutableStateFlow<Set<String>>(emptySet())
        val ancestry = MutableStateFlow(0L)
        val requested = mutableListOf<Pair<List<String>, String>>()
        val source =
            HomeNeedsInputSource(
                permissionLiveStore = permissions,
                questionLiveStore = questions,
                scope = scope,
                rootOf = { id -> parents[id] },
                requestRoots = { ids, directory -> requested += ids to directory },
                ancestryChanges = ancestry,
                onChange = { published.value = it },
            )
        return Harness(server, events, source, published, ancestry, requested, scope)
    }

    @Test
    fun v1_permissionAskedAndRepliedKeepTheRowLive() =
        runTest(testDispatcher) {
            val h = harness(mutableMapOf("ses-1" to "ses-1"))
            h.source.track(setOf("/repo"))
            advanceUntilIdle()
            assertEquals(emptySet<String>(), h.published.value)

            h.server.permissions["/repo"] = listOf(permission("per-1", "ses-1"))
            h.events.emit(OpencodeEvent(type = "permission.asked", sessionId = "ses-1"))
            advanceUntilIdle()
            assertEquals(setOf("ses-1"), h.published.value)

            h.server.permissions["/repo"] = emptyList()
            h.events.emit(OpencodeEvent(type = "permission.replied", sessionId = "ses-1"))
            advanceUntilIdle()
            assertEquals(emptySet<String>(), h.published.value)
            h.scope.cancel()
        }

    @Test
    fun v1_questionAskedRepliedAndRejectedKeepTheRowLive() =
        runTest(testDispatcher) {
            val h = harness(mutableMapOf("ses-1" to "ses-1"))
            h.source.track(setOf("/repo"))
            advanceUntilIdle()

            h.server.questions["/repo"] = listOf(question("que-1", "ses-1"))
            h.events.emit(OpencodeEvent(type = "question.asked", sessionId = "ses-1"))
            advanceUntilIdle()
            assertEquals(setOf("ses-1"), h.published.value)

            h.server.questions["/repo"] = emptyList()
            h.events.emit(OpencodeEvent(type = "question.replied", sessionId = "ses-1"))
            advanceUntilIdle()
            assertEquals(emptySet<String>(), h.published.value)

            h.server.questions["/repo"] = listOf(question("que-2", "ses-1"))
            h.events.emit(OpencodeEvent(type = "question.asked", sessionId = "ses-1"))
            advanceUntilIdle()
            h.server.questions["/repo"] = emptyList()
            h.events.emit(OpencodeEvent(type = "question.rejected", sessionId = "ses-1"))
            advanceUntilIdle()
            assertEquals(emptySet<String>(), h.published.value)
            h.scope.cancel()
        }

    @Test
    fun v2_formCreatedRepliedAndCancelledKeepTheRowLive() =
        runTest(testDispatcher) {
            val h = harness(mutableMapOf("ses-1" to "ses-1"))
            h.source.track(setOf("/repo"))
            advanceUntilIdle()

            h.server.questions["/repo"] = listOf(question("frm_1", "ses-1"))
            h.events.emit(v2("""{"type":"form.created","data":{"form":{"id":"frm_1","sessionID":"ses-1","title":"Q"}}}"""))
            advanceUntilIdle()
            assertEquals(setOf("ses-1"), h.published.value)

            h.server.questions["/repo"] = emptyList()
            h.events.emit(v2("""{"type":"form.replied","data":{"id":"frm_1","sessionID":"ses-1","answer":{"q0":"A"}}}"""))
            advanceUntilIdle()
            assertEquals(emptySet<String>(), h.published.value)

            h.server.questions["/repo"] = listOf(question("frm_2", "ses-1"))
            h.events.emit(v2("""{"type":"form.created","data":{"form":{"id":"frm_2","sessionID":"ses-1","title":"Q"}}}"""))
            advanceUntilIdle()
            h.server.questions["/repo"] = emptyList()
            h.events.emit(v2("""{"type":"form.cancelled","data":{"id":"frm_2","sessionID":"ses-1"}}"""))
            advanceUntilIdle()
            assertEquals(emptySet<String>(), h.published.value)
            h.scope.cancel()
        }

    @Test
    fun v2_permissionEventsKeepTheRowLive() =
        runTest(testDispatcher) {
            val h = harness(mutableMapOf("ses-1" to "ses-1"))
            h.source.track(setOf("/repo"))
            advanceUntilIdle()

            h.server.permissions["/repo"] = listOf(permission("per-1", "ses-1"))
            h.events.emit(v2("""{"type":"permission.v2.asked","data":{"id":"per-1","sessionID":"ses-1","permission":"bash"}}"""))
            advanceUntilIdle()
            assertEquals(setOf("ses-1"), h.published.value)
            h.scope.cancel()
        }

    @Test
    fun reconnect_refetchesPendingRequests() =
        runTest(testDispatcher) {
            val h = harness(mutableMapOf("ses-1" to "ses-1"))
            h.source.track(setOf("/repo"))
            advanceUntilIdle()
            val before = h.server.fetches.size

            // Missed while offline: v2 does not replay events, so only the refetch finds it.
            h.server.permissions["/repo"] = listOf(permission("per-1", "ses-1"))
            h.events.setConnectionState(EventStreamConnectionState.Disconnected)
            h.events.openGap()
            h.events.setConnectionState(EventStreamConnectionState.Connected)
            advanceUntilIdle()

            assertTrue(h.server.fetches.size > before)
            assertTrue("permission:/repo" in h.server.fetches.drop(before))
            assertTrue("question:/repo" in h.server.fetches.drop(before))
            assertEquals(setOf("ses-1"), h.published.value)
            h.scope.cancel()
        }

    @Test
    fun childRequest_rollsUpToItsRootOnceTheAncestryKnowsIt() =
        runTest(testDispatcher) {
            val parents = mutableMapOf<String, String>()
            val h = harness(parents)
            h.server.permissions["/repo"] = listOf(permission("per-1", "child"))
            h.source.track(setOf("/repo"))
            advanceUntilIdle()

            assertEquals(setOf("child"), h.published.value)
            assertEquals(listOf(listOf("child") to "/repo"), h.requested)

            parents["child"] = "root"
            h.ancestry.value = 1
            advanceUntilIdle()
            assertEquals(setOf("root"), h.published.value)
            h.scope.cancel()
        }

    @Test
    fun track_onlyWatchedDirectoriesCountAndStoppingClearsThem() =
        runTest(testDispatcher) {
            val h = harness(mutableMapOf("a" to "a", "b" to "b"))
            h.server.permissions["/one"] = listOf(permission("per-1", "a"))
            h.server.questions["/two"] = listOf(question("que-1", "b"))
            h.source.track(setOf("/one"))
            advanceUntilIdle()
            assertEquals(setOf("a"), h.published.value)
            assertTrue(h.server.fetches.none { it.endsWith(":/two") })

            h.source.track(setOf("/one", "/two"))
            advanceUntilIdle()
            assertEquals(setOf("a", "b"), h.published.value)

            h.source.track(setOf("/two"))
            advanceUntilIdle()
            assertEquals(setOf("b"), h.published.value)

            h.source.stop()
            advanceUntilIdle()
            assertEquals(emptySet<String>(), h.published.value)
            h.scope.cancel()
        }

    private fun v2(raw: String): OpencodeEvent = requireNotNull(adapter.parseEvent(raw)) { raw }

    private fun permission(
        id: String,
        sessionId: String,
    ) = PermissionRequest(
        id = id,
        sessionId = sessionId,
        permission = "bash",
        patterns = emptyList(),
        metadata = buildJsonObject { },
        always = emptyList(),
        toolMessageId = null,
        toolCallId = null,
    )

    private fun question(
        id: String,
        sessionId: String,
    ) = QuestionRequest(
        id = id,
        sessionId = sessionId,
        questions = emptyList(),
        toolMessageId = null,
        toolCallId = null,
    )
}
