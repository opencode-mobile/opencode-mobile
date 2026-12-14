package dev.opencode.mobile.data.remote

import dev.opencode.mobile.domain.connection.ServerProtocol
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ConnectException
import java.net.SocketException
import java.util.concurrent.atomic.AtomicInteger

class EventsApiTest {
    @Test
    fun streamEvents_connectFailureReturnsTransport() =
        runBlocking {
            val client =
                HttpClient(
                    MockEngine {
                        throw ConnectException("Failed to connect")
                    },
                )
            val outcome = EventsApi(client).streamEvents(path = "global/event") { }
            assertTrue(outcome is SseAttemptOutcome.Transport)
        }

    @Test
    fun streamEvents_nonSuccessReturnsHttp() =
        runBlocking {
            val client =
                HttpClient(
                    MockEngine {
                        respond(
                            content = "",
                            status = HttpStatusCode.Unauthorized,
                        )
                    },
                )
            val outcome = EventsApi(client).streamEvents(path = "global/event") { }
            assertEquals(SseAttemptOutcome.Http(401), outcome)
        }

    @Test
    fun streamEvents_socketAbortReturnsTransport() =
        runBlocking {
            val opened = CompletableDeferred<ByteChannel>()
            val client =
                HttpClient(
                    MockEngine {
                        val channel = ByteChannel(autoFlush = true)
                        opened.complete(channel)
                        respond(
                            content = channel,
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "text/event-stream"),
                        )
                    },
                )
            val outcomeDeferred = CompletableDeferred<SseAttemptOutcome>()
            val job =
                launch {
                    outcomeDeferred.complete(
                        EventsApi(client).streamEvents(path = "global/event") { },
                    )
                }
            opened.await().cancel(SocketException("Software caused connection abort"))
            val outcome = outcomeDeferred.await()
            job.join()
            assertTrue(
                outcome is SseAttemptOutcome.Transport || outcome is SseAttemptOutcome.Ended,
            )
        }

    @Test
    fun streamEvents_successReturnsEnded() =
        runBlocking {
            val client =
                HttpClient(
                    MockEngine {
                        respond(
                            content = "data: {\"payload\":{\"type\":\"server.connected\",\"properties\":{}}}\n\n",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "text/event-stream"),
                        )
                    },
                )
            val outcome = EventsApi(client).streamEvents(path = "global/event") { }
            assertEquals(SseAttemptOutcome.Ended, outcome)
        }

    @Test
    fun sessionEventsApi_budgetExceeded_invokesRebuildRestOnce() =
        runBlocking {
            val rebuilds = AtomicInteger(0)
            val client =
                HttpClient(
                    MockEngine {
                        awaitCancellation()
                    },
                )
            try {
                val outcome =
                    sessionEventsApi(
                        sse = client,
                        rebuildRest = { rebuilds.incrementAndGet() },
                        connectBudgetMs = 80L,
                    ).streamEvents(path = "global/event") { }
                assertTrue(outcome is SseAttemptOutcome.Transport)
                assertEquals(1, rebuilds.get())
            } finally {
                client.close()
            }
        }

    @Test
    fun streamEvents_headerBudgetExceeded_returnsTransportAndEvicts() =
        runTest {
            val evicted = AtomicInteger(0)
            val client = virtualClient { awaitCancellation() }
            try {
                val outcome =
                    EventsApi(
                        httpClient = client,
                        onEvict = { evicted.incrementAndGet() },
                        connectBudgetMs = 80L,
                    ).streamEvents(path = "global/event") { }
                assertTrue(outcome is SseAttemptOutcome.Transport)
                assertEquals(1, evicted.get())
                // Ended by the budget, not by anything later.
                assertEquals(80L, testScheduler.currentTime)
            } finally {
                client.close()
            }
        }

    @Test
    fun streamEvents_outerCancellationIsNotConnectBudget() =
        runTest {
            val evicted = AtomicInteger(0)
            val client = virtualClient { awaitCancellation() }
            try {
                var outcome: SseAttemptOutcome? = null
                val job =
                    launch {
                        outcome =
                            EventsApi(
                                httpClient = client,
                                onEvict = { evicted.incrementAndGet() },
                                connectBudgetMs = 2_000L,
                            ).streamEvents(path = "global/event") { }
                    }
                advanceTimeBy(50)
                runCurrent()
                job.cancel()
                job.join()
                assertTrue(job.isCancelled)
                assertNull(outcome)
                assertEquals(0, evicted.get())
            } finally {
                client.close()
            }
        }

    @Test
    fun markHeadersAndClaimBudgetAreExclusive() {
        val headersFirst = SseConnectRace()
        assertTrue(headersFirst.markHeaders())
        assertFalse(headersFirst.claimBudget())
        assertTrue(headersFirst.headersArrived())
        assertFalse(headersFirst.budgetClaimed())

        val budgetFirst = SseConnectRace()
        assertTrue(budgetFirst.claimBudget())
        assertFalse(budgetFirst.markHeaders())
        assertTrue(budgetFirst.budgetClaimed())
        assertFalse(budgetFirst.headersArrived())
    }

    @Test
    fun streamEvents_headersWin_budgetDoesNotEvictOrCancel() =
        runTest {
            val evicted = AtomicInteger(0)
            val race = SseConnectRace()
            assertTrue(race.markHeaders())
            val client = virtualClient { awaitCancellation() }
            try {
                val job =
                    launch {
                        EventsApi(
                            httpClient = client,
                            onEvict = { evicted.incrementAndGet() },
                            connectBudgetMs = 50L,
                            newConnectRace = { race },
                        ).streamEvents(path = "global/event") { }
                    }
                // Well past the 50 ms budget, in virtual time: the budget has fired by now.
                advanceTimeBy(200)
                runCurrent()
                assertTrue(job.isActive)
                assertEquals(0, evicted.get())
                job.cancel()
                job.join()
            } finally {
                client.close()
            }
        }

    @Test
    fun streamGlobalEvents_sendsEachTypeAsItsOwnParameter() =
        runBlocking {
            var query: List<String>? = null
            val client =
                HttpClient(
                    MockEngine { request ->
                        query = request.url.parameters.getAll("types")
                        respond(
                            content = "data: {\"id\":\"evt_1\",\"type\":\"server.connected\",\"data\":{}}\n\n",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "text/event-stream"),
                        )
                    },
                )
            EventsApi(client).streamGlobalEvents(
                protocol = ServerProtocol.V2,
                types = listOf("session.execution.started", "permission.asked"),
            ) { }
            assertEquals(listOf("session.execution.started", "permission.asked"), query)
        }

    @Test
    fun streamGlobalEvents_withoutTypesSendsNone() =
        runBlocking {
            var names: Set<String>? = null
            val client =
                HttpClient(
                    MockEngine { request ->
                        names = request.url.parameters.names()
                        respond("", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/event-stream"))
                    },
                )
            EventsApi(client).streamGlobalEvents(protocol = ServerProtocol.V2) { }
            assertEquals(emptySet<String>(), names)
        }

    @Test
    fun streamEvents_readsALineOfAboutAMegabyte() =
        runBlocking {
            // An inbox event with a photo's base64 in it, as `session.inbox.enqueued` sends it.
            val big = "{\"type\":\"session.inbox.enqueued\",\"data\":{\"data\":\"${"A".repeat(1_200_000)}\"}}"
            val small = "{\"type\":\"server.heartbeat\",\"data\":{}}"
            val client =
                HttpClient(
                    MockEngine {
                        respond(
                            content = "data: $big\n\ndata: $small\n\n",
                            status = HttpStatusCode.OK,
                            headers = headersOf(HttpHeaders.ContentType, "text/event-stream"),
                        )
                    },
                )
            val lines = mutableListOf<String>()
            val outcome = EventsApi(client).streamEvents(path = "api/event") { lines += it }
            assertEquals(SseAttemptOutcome.Ended, outcome)
            assertEquals(listOf(big.length, small.length), lines.map { it.length })
        }

    /**
     * MockEngine on the test scheduler, so the connect budget (a `delay`) runs in virtual time
     * against the test's own clock instead of racing real threads.
     */
    private fun TestScope.virtualClient(handler: MockRequestHandler): HttpClient {
        val dispatcher = StandardTestDispatcher(testScheduler)
        return HttpClient(MockEngine) {
            engine {
                this.dispatcher = dispatcher
                addHandler(handler)
            }
        }
    }
}
