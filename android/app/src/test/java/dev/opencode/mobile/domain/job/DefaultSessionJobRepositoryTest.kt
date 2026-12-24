package dev.opencode.mobile.domain.job

import dev.opencode.mobile.data.remote.JobApi
import dev.opencode.mobile.domain.event.EventDomainAdapter
import dev.opencode.mobile.domain.event.EventStreamConnectionState
import dev.opencode.mobile.domain.event.ForegroundEventStream
import dev.opencode.mobile.domain.event.OpencodeEvent
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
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
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultSessionJobRepositoryTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val stream = FakeEventStream()
    private val requests = mutableListOf<HttpRequestData>()

    @Test
    fun listsRunningJobsOfTheSessionAndItsDescendants() =
        runTest {
            val updates = collect { ok(job()) }

            assertEquals(listOf(listOf("job_1")), updates.ids())
            val url = requests.single().url
            assertEquals("/api/experimental/job", url.encodedPath)
            assertEquals("ses_root", url.parameters["sessionID"])
            assertEquals("true", url.parameters["descendants"])
            assertEquals("running", url.parameters["status"])
        }

    @Test
    fun eventsAddAndRemoveJobs() =
        runTest {
            val updates = collect { ok() }

            stream.send(event(job()))
            runCurrent()
            assertEquals(listOf("job_1"), updates.ids().last())
            stream.send(event(job(status = "completed")))
            runCurrent()

            assertEquals(listOf(emptyList(), listOf("job_1"), emptyList()), updates.ids())
        }

    @Test
    fun anEventSentWhileTheListLoadsAppliesAfterIt() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            val updates =
                collect {
                    gate.await()
                    ok(job())
                }

            stream.send(event(job(status = "completed")))
            runCurrent()
            gate.complete(Unit)
            runCurrent()

            assertEquals(emptyList<String>(), updates.ids().last())
        }

    @Test
    fun reconnectReadsTheListAgainAndAFailureDropsTheJobs() =
        runTest {
            val updates = collect { if (requests.size == 1) ok(job()) else "" to HttpStatusCode.InternalServerError }
            assertEquals(listOf("job_1"), updates.ids().last())

            stream.connectionState.value = EventStreamConnectionState.Reconnecting
            runCurrent()
            assertEquals(listOf("job_1"), updates.ids().last())
            stream.connectionState.value = EventStreamConnectionState.Connected
            runCurrent()

            assertEquals(2, requests.size)
            assertNull(updates.last())
        }

    @Test
    fun aMissingRouteOrAnUnreadableAnswerIsNoJobData() =
        runTest {
            for (answer in listOf(
                "{}" to HttpStatusCode.NotFound,
                "{}" to HttpStatusCode.OK,
                """{"data":[{"id":"job_1"}]}""" to HttpStatusCode.OK,
            )) {
                assertEquals(listOf(null), collect { answer })
            }
        }

    @Test
    fun v1IsNeverAsked() =
        runTest {
            assertEquals(listOf(null), collect(isV2 = false) { ok(job()) })
            assertTrue(requests.isEmpty())
        }

    private fun TestScope.collect(
        isV2: Boolean = true,
        answer: suspend () -> Pair<String, HttpStatusCode>,
    ): List<SessionRunningJobs?> {
        val updates = mutableListOf<SessionRunningJobs?>()
        val api =
            JobApi(
                client { request ->
                    requests += request
                    val (body, status) = answer()
                    respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
                },
                json,
            )
        backgroundScope.launch {
            DefaultSessionJobRepository(api, json, stream) { isV2 }.runningJobs("ses_root").collect(updates::add)
        }
        runCurrent()
        return updates
    }

    private fun TestScope.client(handler: MockRequestHandler): HttpClient {
        val dispatcher = StandardTestDispatcher(testScheduler)
        return HttpClient(MockEngine) {
            engine {
                this.dispatcher = dispatcher
                addHandler(handler)
            }
            expectSuccess = false
            install(ContentNegotiation) { json(json) }
        }
    }

    private fun List<SessionRunningJobs?>.ids() = map { update -> update?.jobs?.map { it.id } }

    private fun ok(vararg jobs: String) = """{"data":[${jobs.joinToString(",")}]}""" to HttpStatusCode.OK

    private fun job(
        id: String = "job_1",
        session: String = "ses_child",
        status: String = "running",
    ) = """{"kind":"shell","id":"$id","sessionID":"$session","status":"$status","shellID":"sh_1","command":"sleep 60",""" +
        """"time":{"started":1793548739990}}"""

    private fun event(info: String): OpencodeEvent =
        EventDomainAdapter(json)
            .parseEvent("""{"id":"evt_1","created":1793548740025,"type":"experimental.job.updated","data":{"info":$info}}""")!!

    private class FakeEventStream : ForegroundEventStream {
        override val events = MutableSharedFlow<OpencodeEvent>(extraBufferCapacity = 8)
        override val connectionState = MutableStateFlow(EventStreamConnectionState.Connected)

        override fun start() = Unit

        override suspend fun stop() = Unit

        fun send(event: OpencodeEvent) = check(events.tryEmit(event))
    }
}
