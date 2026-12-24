package dev.opencode.mobile.domain.serverhealth

import dev.opencode.mobile.data.remote.SseAttemptOutcome
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.network.ServerConnection
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

class KtorServerHealthPingerTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val connection = ServerConnection(baseUrl = "http://192.168.1.2:4096", password = "test-password")
    private val requestedPaths = mutableListOf<String>()

    private fun pinger(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): KtorServerHealthPinger =
        KtorServerHealthPinger(json) { server ->
            HttpClient(
                MockEngine { request ->
                    requestedPaths += request.url.encodedPath
                    handler(request)
                },
            ) {
                install(ContentNegotiation) { json(json) }
                defaultRequest { url(server.apiBaseUrl) }
            }
        }

    private fun MockRequestHandleScope.jsonBody(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
    ) = respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))

    private fun ping(
        protocol: ServerProtocol = ServerProtocol.V1,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): ServerHealthPingResult = runBlocking { pinger(handler).ping(connection, protocol) }

    @Test
    fun healthyResponse_isASuccessWithPidAndVersion() {
        val result = ping { jsonBody("""{"healthy":true,"version":"1.2.3","pid":4321}""") }

        val success = result as ServerHealthPingResult.Success
        assertEquals(4321, success.pid)
        assertEquals("1.2.3", success.version)
        assertEquals(listOf("/global/health"), requestedPaths)
    }

    @Test
    fun v2_pingsApiInfo() {
        ping(ServerProtocol.V2) { jsonBody("""{"healthy":true}""") }

        assertEquals(listOf("/api/info"), requestedPaths)
    }

    @Test
    fun statusCodes_areClassified() {
        assertEquals(ServerHealthFailureCategory.Auth, category(ping { jsonBody("{}", HttpStatusCode.Unauthorized) }))
        assertEquals(ServerHealthFailureCategory.Auth, category(ping { jsonBody("{}", HttpStatusCode.Forbidden) }))
        assertEquals(ServerHealthFailureCategory.Server, category(ping { jsonBody("{}", HttpStatusCode.ServiceUnavailable) }))
        assertEquals(ServerHealthFailureCategory.Other, category(ping { jsonBody("{}", HttpStatusCode.NotFound) }))
    }

    @Test
    fun unhealthyBody_isAServerFailure() {
        assertEquals(ServerHealthFailureCategory.Server, category(ping { jsonBody("""{"healthy":false}""") }))
    }

    @Test
    fun undecodableBody_isOther() {
        assertEquals(ServerHealthFailureCategory.Other, category(ping { jsonBody("not json") }))
    }

    @Test
    fun transportErrors_areNetworkOrTimeout() {
        assertEquals(ServerHealthFailureCategory.Network, category(ping { throw IOException("connection refused") }))
        assertEquals(ServerHealthFailureCategory.Timeout, category(ping { throw SocketTimeoutException("read timed out") }))
    }

    @Test
    fun failedChecks_keepTheRequestStatusAndErrorText() {
        assertEquals(
            ServerHealthFailureDetail(request = "GET /api/info", httpStatus = 503),
            detail(ping(ServerProtocol.V2) { jsonBody("{}", HttpStatusCode.ServiceUnavailable) }),
        )
        assertEquals(
            ServerHealthFailureDetail(request = "GET /global/health", httpStatus = 200, error = "healthy: false"),
            detail(ping { jsonBody("""{"healthy":false}""") }),
        )
        assertEquals(
            ServerHealthFailureDetail(request = "GET /global/health", error = "IOException: connection refused"),
            detail(ping { throw IOException("connection refused") }),
        )
    }

    @Test
    fun streamFailures_keepTheRequestStatusAndErrorText() {
        assertEquals(
            ServerHealthStreamFailure(
                ServerHealthFailureCategory.Auth,
                ServerHealthFailureDetail(request = "GET /api/event", httpStatus = 401),
            ),
            ServerHealthStreamFailure.outcome(SseAttemptOutcome.Http(401), "api/event"),
        )
        assertEquals(
            ServerHealthStreamFailure(ServerHealthFailureCategory.Server, ServerHealthFailureDetail(request = "GET /global/event")),
            ServerHealthStreamFailure.outcome(SseAttemptOutcome.Ended, "global/event"),
        )
        assertEquals(
            ServerHealthStreamFailure(
                ServerHealthFailureCategory.Network,
                ServerHealthFailureDetail(request = "GET /event", error = "IOException: reset"),
            ),
            ServerHealthStreamFailure.outcome(SseAttemptOutcome.Transport(IOException("reset")), "/event"),
        )
        assertNull(ServerHealthStreamFailure.outcome(SseAttemptOutcome.Cancelled, "event"))
        assertEquals("GET /api/event", ServerHealthStreamFailure.heartbeat("api/event").detail?.request)
    }

    @Test
    fun errorText_keepsTheMessageOfTransportErrorsOnly() {
        assertEquals("SocketTimeoutException: read timed out", ServerHealthFailureDetail.errorText(SocketTimeoutException("read timed out")))
        assertEquals("IOException", ServerHealthFailureDetail.errorText(IOException()))
        // Anything else, such as a failure while handling an event, can carry content.
        assertEquals(
            "IllegalStateException",
            ServerHealthFailureDetail.errorText(IllegalStateException("Unexpected JSON token in {\"text\":\"private\"}")),
        )
        assertEquals(
            ServerHealthFailureDetail(request = "GET /event", error = "IllegalStateException"),
            ServerHealthStreamFailure.outcome(SseAttemptOutcome.Transport(IllegalStateException("private")), "event")?.detail,
        )
    }

    @Test
    fun storedDetail_dropsUrlQueriesAndRequestQueries() {
        val timeout =
            "Request timeout has expired [url=http://192.168.1.2:4096/event?directory=%2FUsers%2Fexample%2Fproject, request_timeout=unknown ms]"
        assertEquals(
            // The query runs to the next space, so its trailing comma goes with it.
            "Request timeout has expired [url=http://192.168.1.2:4096/event request_timeout=unknown ms]",
            ServerHealthFailureDetail.of(error = timeout).error,
        )
        assertEquals("see https://example.com/a", ServerHealthFailureDetail.of(error = "see https://example.com/a#frag").error)
        assertEquals("GET /event", ServerHealthFailureDetail.request("/event?directory=/Users/example/project"))
        assertEquals("GET /event", ServerHealthStreamFailure.heartbeat("event?directory=%2FUsers%2Fexample").detail?.request)
    }

    @Test
    fun failureDetail_roundTripsAsJsonAndDropsSecrets() {
        val detail = ServerHealthFailureDetail.of(request = "GET /api/info", httpStatus = 503, error = "line one\n  Authorization: Basic abc123==")
        assertEquals("line one Authorization: [REDACTED]", detail.error)
        assertEquals("""{"error":"line one Authorization: [REDACTED]","request":"GET /api/info","status":503}""", detail.encoded)
        assertEquals(detail, ServerHealthFailureDetail.decode(detail.encoded))
        assertNull(ServerHealthFailureDetail().encoded)
        assertNull(ServerHealthFailureDetail.decode(null))
        // A restart event keeps the previous version in the same column.
        assertNull(ServerHealthFailureDetail.decode("2.2.4"))
        assertEquals(ServerHealthFailureDetail.MAX_ERROR_LENGTH, ServerHealthFailureDetail.of(error = "x".repeat(900)).error?.length)
        // A cut that would split an emoji drops the whole character and is marked.
        assertEquals("x".repeat(299) + "…", ServerHealthFailureDetail.of(error = "x".repeat(299) + "\uD83D\uDE00").error)
    }

    @Test
    fun sseOutcomes_areClassified() {
        assertNull(ServerHealthFailureClassifier.classify(SseAttemptOutcome.Cancelled))
        assertEquals(ServerHealthFailureCategory.Server, ServerHealthFailureClassifier.classify(SseAttemptOutcome.Ended))
        assertEquals(ServerHealthFailureCategory.Auth, ServerHealthFailureClassifier.classify(SseAttemptOutcome.Http(401)))
        assertEquals(ServerHealthFailureCategory.Server, ServerHealthFailureClassifier.classify(SseAttemptOutcome.Http(502)))
        assertEquals(ServerHealthFailureCategory.Other, ServerHealthFailureClassifier.classify(SseAttemptOutcome.Http(404)))
        assertEquals(
            ServerHealthFailureCategory.Timeout,
            ServerHealthFailureClassifier.classify(SseAttemptOutcome.Transport(IOException("wrapped", SocketTimeoutException()))),
        )
        assertEquals(ServerHealthFailureCategory.Network, ServerHealthFailureClassifier.classify(SseAttemptOutcome.Transport(null)))
    }

    private fun category(result: ServerHealthPingResult): ServerHealthFailureCategory? = (result as? ServerHealthPingResult.Failure)?.category

    private fun detail(result: ServerHealthPingResult): ServerHealthFailureDetail? = (result as? ServerHealthPingResult.Failure)?.detail
}
