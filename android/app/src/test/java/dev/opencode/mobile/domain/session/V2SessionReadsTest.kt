package dev.opencode.mobile.domain.session

import dev.opencode.mobile.data.remote.MessagesApi
import dev.opencode.mobile.data.remote.ProjectsApi
import dev.opencode.mobile.data.remote.SessionsApi
import dev.opencode.mobile.data.remote.dto.V2LocationInfoDto
import dev.opencode.mobile.domain.message.FirstFrameInbox
import dev.opencode.mobile.domain.message.MessageDomainAdapter
import dev.opencode.mobile.domain.message.MessageHistoryQuery
import dev.opencode.mobile.domain.message.MessageHistoryWindow
import dev.opencode.mobile.domain.message.V2MessageRemote
import dev.opencode.mobile.domain.project.V2LocationSource
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList

/** v2 request reduction (design 5.1, 5.2, 6.3): location cache, one active read, tail with inbox. */
@OptIn(ExperimentalCoroutinesApi::class)
class V2SessionReadsTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun location_isRequestedOncePerDirectory_andAgainAfterInvalidation() =
        runTest {
            val requests = CopyOnWriteArrayList<HttpRequestData>()
            val remote =
                V2SessionRemote(SessionsApi(client(requests) { listOrLocation(it) }, json), SessionDomainAdapter(), V2LocationCache())

            remote.listRootSessionsWindow("/a", 50)
            remote.listRootSessionsWindow("/a", 50)
            remote.listRootSessionsWindow("/b", 50)
            assertEquals(2, requests.locationCalls())
            assertEquals(3, requests.count { it.url.encodedPath.endsWith("/api/session") })

            remote.invalidateListScope("/a")
            remote.listRootSessionsWindow("/a", 50)
            remote.listRootSessionsWindow("/b", 50)
            assertEquals(3, requests.locationCalls())

            remote.invalidateListScope(null)
            remote.listRootSessionsWindow("/b", 50)
            assertEquals(4, requests.locationCalls())
        }

    @Test
    fun location_reportsAMissingFolder_butNotAServerWithoutTheRoute() =
        runTest {
            val reports = mutableListOf<Pair<String, Boolean>>()
            val cache = V2LocationCache(onFolderAnswer = { directory, isMissing -> reports += directory to isMissing })
            val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
            val client =
                HttpClient(
                    MockEngine { request ->
                        val directory = request.url.parameters["location[directory]"]
                        when (directory) {
                            "/gone" -> respond("""{"_tag":"LocationNotFoundError"}""", HttpStatusCode.NotFound, jsonHeaders)
                            "/old" -> respond("Not Found", HttpStatusCode.NotFound)
                            else -> respond("""{"directory":"/a"}""", HttpStatusCode.OK, jsonHeaders)
                        }
                    },
                ) { install(ContentNegotiation) { json(json) } }
            val api = ProjectsApi(client)

            listOf("/a", "/gone", "/old").forEach { directory ->
                runCatching { cache.location(directory) { api.locationV2(directory) } }
            }

            assertEquals(listOf("/a" to false, "/gone" to true), reports)
        }

    @Test
    fun location_expiresAfterItsTtl() =
        runTest {
            var now = 0L
            val requests = CopyOnWriteArrayList<HttpRequestData>()
            val remote =
                V2SessionRemote(
                    SessionsApi(client(requests) { listOrLocation(it) }, json),
                    SessionDomainAdapter(),
                    V2LocationCache(nowMs = { now }),
                )
            remote.listRootSessionsWindow("/a", 50)
            now = V2LocationCache.TTL_MS - 1
            remote.listRootSessionsWindow("/a", 50)
            assertEquals(1, requests.locationCalls())
            now = V2LocationCache.TTL_MS
            remote.listRootSessionsWindow("/a", 50)
            assertEquals(2, requests.locationCalls())
        }

    @Test
    fun location_coldStartUsesThePersistedScope_andRevalidatesInTheBackground() =
        runTest {
            val requests = CopyOnWriteArrayList<HttpRequestData>()
            val revalidations = mutableListOf<suspend () -> Unit>()
            val persisted = mutableMapOf<String, SessionListScope>()
            val cache =
                V2LocationCache(
                    seed = { directory -> if (directory == "/a") SessionListScope("proj-old") else null },
                    persist = { directory, scope -> persisted[directory] = scope },
                    revalidateInBackground = { revalidations += it },
                )
            val remote = V2SessionRemote(SessionsApi(client(requests) { listOrLocation(it) }, json), SessionDomainAdapter(), cache)

            val window = remote.listRootSessionsWindow("/a", 50)

            assertEquals("proj-old", window.projectId)
            assertEquals(0, requests.locationCalls())
            assertEquals(1, revalidations.size)
            revalidations.single().invoke()
            assertEquals(1, requests.locationCalls())
            assertEquals(SessionListScope("proj"), persisted["/a"])
            assertEquals("proj", remote.listRootSessionsWindow("/a", 50).projectId)
            assertEquals(1, requests.locationCalls())
        }

    @Test
    fun aSeededScopeIsReadOnceForProjectResolution_andThatReadIsTheRevalidation() =
        runTest {
            var fetches = 0
            val revalidations = mutableListOf<suspend () -> Unit>()
            val cache =
                V2LocationCache(
                    seed = { SessionListScope("proj-old") },
                    revalidateInBackground = { revalidations += it },
                )
            val fetch: suspend () -> V2LocationInfoDto = {
                fetches += 1
                json.decodeFromString(
                    V2LocationInfoDto.serializer(),
                    """{"directory":"/a","project":{"id":"proj","directory":"/a","canonical":"/a"}}""",
                )
            }

            assertEquals("proj-old", cache.scope("/a", fetch).projectId)
            assertEquals(0, fetches)
            assertEquals("proj", cache.location("/a", fetch).project?.id)
            assertEquals(1, fetches)
            revalidations.single().invoke()
            assertEquals("already fresh: the revalidation reads nothing", 1, fetches)
            assertEquals("proj", cache.scope("/a", fetch).projectId)
        }

    @Test
    fun location_withoutTheRoute_isUnavailableForProjectResolution() =
        runTest {
            val cache = V2LocationCache()
            val result = runCatching { cache.location("/a") { throw IllegalStateException("html") } }
            assertTrue(result.exceptionOrNull() is V2LocationSource.LocationUnavailable)
            assertNull(cache.scope("/a") { error("cached") }.projectId)
        }

    @Test
    fun firstFrameInbox_isReadOnceForATwoStepOpen() =
        runTest {
            val requests = CopyOnWriteArrayList<HttpRequestData>()
            val client =
                client(requests) { request ->
                    if (request.url.encodedPath.contains("/inbox")) {
                        respondJson("""{"data":[]}""")
                    } else {
                        respondJson("""{"data":[],"cursor":{"next":null}}""")
                    }
                }
            var now = 0L
            val remote =
                V2MessageRemote(
                    MessagesApi(client, json),
                    SessionsApi(client, json),
                    MessageDomainAdapter(),
                    FirstFrameInbox(nowMs = { now }),
                )

            fun inboxReads() = requests.count { it.url.encodedPath.contains("/inbox") }

            remote.listMessagePage("ses_1", "/repo", MessageHistoryQuery.tail(MessageHistoryWindow.FIRST_FRAME_LIMIT))
            remote.listMessagePage("ses_1", "/repo", MessageHistoryQuery.tail())
            assertEquals("one inbox read for the open", 1, inboxReads())

            // Used once: the next tail reads the inbox again.
            remote.listMessagePage("ses_1", "/repo", MessageHistoryQuery.tail())
            assertEquals(2, inboxReads())

            // Unused for 5 s: dropped.
            remote.listMessagePage("ses_1", "/repo", MessageHistoryQuery.tail(MessageHistoryWindow.FIRST_FRAME_LIMIT))
            now += FirstFrameInbox.MAX_AGE_MS
            remote.listMessagePage("ses_1", "/repo", MessageHistoryQuery.tail())
            assertEquals(4, inboxReads())
        }

    @Test
    fun firstFrameInbox_invalidateDropsTheHandOff() {
        val inbox = FirstFrameInbox(nowMs = { 0L })
        inbox.store("ses_1", emptyList())
        inbox.invalidate("ses_1")
        assertNull(inbox.take("ses_1"))
        inbox.store("ses_1", emptyList())
        assertEquals(emptyList<Any>(), inbox.take("ses_1"))
        assertNull(inbox.take("ses_1"))
    }

    /** iOS E2E gap: a cold start on a persisted scope sent a location call before its first list. */
    @Test
    fun coldStartOnAPersistedScope_sendsNoLocationBeforeTheFirstList() =
        runTest {
            val requests = CopyOnWriteArrayList<HttpRequestData>()
            val revalidations = mutableListOf<suspend () -> Unit>()
            val cache =
                V2LocationCache(
                    seed = { SessionListScope("proj") },
                    revalidateInBackground = { block -> revalidations += block },
                )
            val api = SessionsApi(client(requests) { listOrLocation(it) }, json)
            val remote = V2SessionRemote(api, SessionDomainAdapter(), cache)

            // Project resolution asks first, as Home does right after the cache paint.
            val resolution = async { cache.location("/a") { api.locationForSessionList("/a") } }
            testScheduler.runCurrent()
            assertEquals(0, requests.size)

            remote.listRootSessionsWindow("/a", 50)
            revalidations.forEach { launch { it() } }
            resolution.await()
            testScheduler.advanceUntilIdle()

            val paths = requests.map { it.url.encodedPath.substringAfterLast("/api/") }
            assertEquals(listOf("session", "location"), paths)
        }

    @Test
    fun coalescedRead_callersDuringAReadShareOneFollowUp_newerThanTheirCalls() =
        runTest {
            val read = CoalescedRead<Int>(backgroundScope)
            val gate = CompletableDeferred<Unit>()
            var requests = 0
            val startedAt = mutableListOf<Long>()
            val fetch: suspend () -> Int = {
                requests += 1
                startedAt += testScheduler.currentTime
                if (requests == 1) gate.await()
                requests
            }

            // The E2E pattern: calls 3 ms and 86 ms apart during a run.
            val first = async { read.read(fetch) }
            testScheduler.advanceTimeBy(3)
            val second = async { read.read(fetch) }
            testScheduler.advanceTimeBy(CoalescedRead.SHARED_READ_COLLECT_MS)
            testScheduler.runCurrent()
            assertEquals(1, requests)
            val third = async { read.read(fetch) }
            testScheduler.advanceTimeBy(86)
            val fourth = async { read.read(fetch) }
            testScheduler.runCurrent()
            val calledBy = testScheduler.currentTime
            gate.complete(Unit)

            assertEquals(listOf(1, 1), listOf(first.await(), second.await()))
            // Both arrived while read 1 was in flight: one follow-up, started after both called.
            assertEquals(listOf(2, 2), listOf(third.await(), fourth.await()))
            assertEquals(2, requests)
            assertTrue(startedAt[1] >= calledBy)

            // Nothing in flight: the next caller opens a fresh collect window.
            assertEquals(3, read.read(fetch))
        }

    /** iOS review: a caller suspended in seeding must reuse the answer another caller stored. */
    @Test
    fun aCallerSuspendedInSeeding_reusesTheAnswerStoredMeanwhile() =
        runTest {
            val seedGate = CompletableDeferred<Unit>()
            var seeds = 0
            var fetches = 0
            val cache =
                V2LocationCache(
                    seed = {
                        // The first caller's seed read is slow (disk); no scope is persisted.
                        if (++seeds == 1) seedGate.await()
                        null
                    },
                )
            val fetch: suspend () -> V2LocationInfoDto = {
                fetches += 1
                json.decodeFromString(
                    V2LocationInfoDto.serializer(),
                    """{"directory":"/a","project":{"id":"proj","directory":"/a","canonical":"/a"}}""",
                )
            }

            val slow = async { cache.scope("/a", fetch) }
            testScheduler.runCurrent()
            val fast = cache.scope("/a", fetch)
            assertEquals(1, fetches)
            seedGate.complete(Unit)

            assertEquals("proj", slow.await().projectId)
            assertEquals("proj", fast.projectId)
            assertEquals("one location read", 1, fetches)
        }

    @Test
    fun location_transportFailureWithoutAKnownAnswer_failsTheRead() =
        runTest {
            val requests = CopyOnWriteArrayList<HttpRequestData>()
            val remote =
                V2SessionRemote(
                    SessionsApi(
                        client(requests) { request ->
                            if (request.url.encodedPath.endsWith("/api/location")) throw IOException("offline")
                            respondJson(EMPTY_LIST)
                        },
                        json,
                    ),
                    SessionDomainAdapter(),
                    V2LocationCache(),
                )

            val result = runCatching { remote.listRootSessionsWindow("/a", 50) }

            assertTrue(result.isFailure)
            assertEquals("no list of a different scope", 0, requests.count { it.url.encodedPath.endsWith("/api/session") })
        }

    @Test
    fun location_transportFailureUsesTheLastKnownAnswer() =
        runTest {
            var now = 0L
            var offline = false
            val requests = CopyOnWriteArrayList<HttpRequestData>()
            val remote =
                V2SessionRemote(
                    SessionsApi(
                        client(requests) { request ->
                            if (offline && request.url.encodedPath.endsWith("/api/location")) throw IOException("offline")
                            listOrLocation(request)
                        },
                        json,
                    ),
                    SessionDomainAdapter(),
                    V2LocationCache(nowMs = { now }),
                )
            remote.listRootSessionsWindow("/a", 50)
            offline = true
            now = V2LocationCache.TTL_MS + 1

            val window = remote.listRootSessionsWindow("/a", 50)

            assertEquals("proj", window.projectId)
            assertEquals("proj", requests.last().url.parameters["project"])
        }

    @Test
    fun location_answerWithoutTheRoute_listsTheDirectoryAlone() =
        runTest {
            val requests = CopyOnWriteArrayList<HttpRequestData>()
            val remote =
                V2SessionRemote(
                    SessionsApi(
                        client(requests) { request ->
                            if (request.url.encodedPath.endsWith("/api/location")) {
                                respond("not found", HttpStatusCode.NotFound, headersOf(HttpHeaders.ContentType, "text/plain"))
                            } else {
                                respondJson(EMPTY_LIST)
                            }
                        },
                        json,
                    ),
                    SessionDomainAdapter(),
                    V2LocationCache(),
                )

            val window = remote.listRootSessionsWindow("/a", 50)

            assertNull(window.projectId)
            assertEquals("/a", requests.last().url.parameters["directory"])
        }

    @Test
    fun active_oneRequestAnswersEveryDirectoryThatAsksTogether() =
        runTest {
            val requests = CopyOnWriteArrayList<HttpRequestData>()
            val api =
                SessionsApi(
                    client(requests) { respondJson("""{"data":{"ses_busy":{"type":"running"}},"watermarks":{}}""") },
                    json,
                )
            val remote =
                V2SessionRemote(api, SessionDomainAdapter(), V2LocationCache(), CoalescedRead(backgroundScope))

            val answers =
                listOf("/a", "/b", "/c", "/d")
                    .map { directory -> async { remote.getAllSessionStatuses(directory) } }
                    .awaitAll()

            assertEquals(1, requests.count { it.url.encodedPath.endsWith("/api/session/active") })
            answers.forEach { assertEquals("ses_busy", it.single().sessionId) }
        }

    @Test
    fun active_aCallerArrivingAfterTheReadStarted_waitsForTheNextOne() =
        runTest {
            val requests = CopyOnWriteArrayList<HttpRequestData>()
            val firstOnTheWire = CompletableDeferred<Unit>()
            val releaseFirst = CompletableDeferred<Unit>()
            val api =
                SessionsApi(
                    client(requests) {
                        if (requests.size == 1) {
                            firstOnTheWire.complete(Unit)
                            releaseFirst.await()
                        }
                        respondJson("""{"data":{},"watermarks":{}}""")
                    },
                    json,
                )
            val remote = V2SessionRemote(api, SessionDomainAdapter(), V2LocationCache(), CoalescedRead(backgroundScope))

            val early = async { remote.getAllSessionStatuses("/a") }
            firstOnTheWire.await()
            val late = async { remote.getAllSessionStatuses("/b") }
            testScheduler.advanceTimeBy(CoalescedRead.SHARED_READ_COLLECT_MS + 1)
            releaseFirst.complete(Unit)
            early.await()
            late.await()

            assertEquals(2, requests.size)
        }

    @Test
    fun tailAndInbox_goOutTogether() =
        runTest {
            val inboxStarted = CompletableDeferred<Unit>()
            val requests = CopyOnWriteArrayList<HttpRequestData>()
            val client =
                client(requests) { request ->
                    if (request.url.encodedPath.contains("/inbox")) {
                        inboxStarted.complete(Unit)
                        respondJson("""{"data":[]}""")
                    } else {
                        // Answers only once the inbox read is already on the wire.
                        withTimeout(5_000) { inboxStarted.await() }
                        respondJson("""{"data":[{"id":"msg_1","type":"user","text":"Hi","time":{"created":1}}],"cursor":{"next":null}}""")
                    }
                }
            val remote = V2MessageRemote(MessagesApi(client, json), SessionsApi(client, json), MessageDomainAdapter())

            val page = remote.listMessagePage("ses_1", "/repo", MessageHistoryQuery.tail())

            assertEquals(listOf("msg_1"), page.messages.map { it.id })
            assertEquals(2, requests.size)
        }

    /**
     * Answers on the test scheduler. On MockEngine's default IO dispatcher the scheduler sees the
     * test idle mid-request and jumps virtual time past the cache's wait for the first list.
     */
    private fun TestScope.client(
        requests: MutableList<HttpRequestData>,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> io.ktor.client.request.HttpResponseData,
    ): HttpClient {
        val recording: MockRequestHandler = { request ->
            requests += request
            handler(request)
        }
        val dispatcher = StandardTestDispatcher(testScheduler)
        return HttpClient(MockEngine) {
            engine {
                this.dispatcher = dispatcher
                addHandler(recording)
            }
            expectSuccess = false
            install(ContentNegotiation) { json(json) }
        }
    }

    private fun MockRequestHandleScope.listOrLocation(request: HttpRequestData) =
        if (request.url.encodedPath.endsWith("/api/location")) {
            respondJson("""{"directory":"/a","project":{"id":"proj","directory":"/a","canonical":"/a"}}""")
        } else {
            respondJson(EMPTY_LIST)
        }

    private fun List<HttpRequestData>.locationCalls(): Int = count { it.url.encodedPath.endsWith("/api/location") }

    private fun MockRequestHandleScope.respondJson(content: String) =
        respond(content = content, status = HttpStatusCode.OK, headers = headersOf(HttpHeaders.ContentType, "application/json"))

    private companion object {
        const val EMPTY_LIST = """{"data":[],"cursor":{"previous":null,"next":null}}"""
    }
}
