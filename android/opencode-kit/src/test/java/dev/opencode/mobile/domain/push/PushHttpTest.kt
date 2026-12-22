package dev.opencode.mobile.domain.push

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class PushHttpTest {
    private val ref = "3f1c2b8e-9d4a-4c6e-8b7f-2a1d0e9c8b7a"
    private val requests = mutableListOf<HttpRequestData>()
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

    private fun client(
        status: HttpStatusCode,
        body: String,
    ): HttpClient =
        HttpClient(
            MockEngine { request ->
                requests += request
                respond(body, status, jsonHeaders)
            },
        ) {
            defaultRequest { url("https://server.example.com/") }
        }

    private val registration =
        PushDeviceRegistration(
            callbackURL = "https://relay.example.com/v2/notify/abc",
            expiresAtMillis = 1_800_000_000_000,
            publicKey = "BAAA",
            platform = "android",
            name = "Test phone",
            level = PushLevel.NeedsMe,
        )

    @Test
    fun registerSendsTheContractBodyAndReadsDataPublicKey() =
        runTest {
            val remote = HttpPushRemote(client(HttpStatusCode.OK, """{"data":{"publicKey":"server-key"}}"""))
            assertEquals("server-key", remote.register(ref, registration))
            val request = requests.single()
            assertEquals(HttpMethod.Put, request.method)
            assertEquals("/api/experimental/push/device/$ref", request.url.encodedPath)
            val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
            assertEquals("https://relay.example.com/v2/notify/abc", body.getValue("callbackURL").jsonPrimitive.content)
            assertEquals(1_800_000_000_000, body.getValue("expiresAt").jsonPrimitive.long)
            assertEquals("android", body.getValue("platform").jsonPrimitive.content)
            assertEquals("attention", (body.getValue("settings") as JsonObject).getValue("default").jsonPrimitive.content)
        }

    @Test
    fun registerAlsoReadsATopLevelPublicKey() =
        runTest {
            val remote = HttpPushRemote(client(HttpStatusCode.OK, """{"publicKey":"server-key"}"""))
            assertEquals("server-key", remote.register(ref, registration))
        }

    @Test
    fun aRefusedRelayIsItsOwnReason() =
        runTest {
            val body = """{"_tag":"InvalidError","reason":"callbackURL must be a /v2/notify/ URL on a notification relay"}"""
            val remote = HttpPushRemote(client(HttpStatusCode.BadRequest, body))
            assertReason(PushRemoteException.Reason.RelayNotAllowed) { remote.register(ref, registration) }
            val other = HttpPushRemote(client(HttpStatusCode.BadRequest, """{"_tag":"InvalidError","reason":"bad key"}"""))
            assertReason(PushRemoteException.Reason.Rejected) { other.register(ref, registration) }
        }

    @Test
    fun aServerWithoutCorePushAnswersNotOffered() =
        runTest {
            val remote = HttpPushRemote(client(HttpStatusCode.NotFound, ""))
            assertReason(PushRemoteException.Reason.NotOffered) { remote.register(ref, registration) }
        }

    @Test
    fun availabilityFollowsTheStatus() =
        runTest {
            assertEquals(PushAvailability.Offered, HttpPushRemote(client(HttpStatusCode.OK, "{}")).availability())
            assertEquals(PushAvailability.NotOffered, HttpPushRemote(client(HttpStatusCode.NotFound, "")).availability())
            assertReason(PushRemoteException.Reason.Failed) {
                HttpPushRemote(client(HttpStatusCode.InternalServerError, "")).availability()
            }
        }

    @Test
    fun unregisterAcceptsAnUnknownDevice() =
        runTest {
            HttpPushRemote(client(HttpStatusCode.NotFound, "")).unregister(ref)
            assertEquals(HttpMethod.Delete, requests.single().method)
        }

    @Test
    fun deviceIdsMustBeRefs() =
        runTest {
            val remote = HttpPushRemote(client(HttpStatusCode.OK, "{}"))
            val failed = runCatching { remote.unregister("../session") }.isFailure
            assertTrue(failed)
            assertTrue(requests.isEmpty())
        }

    @Test
    fun theRelayMintsACheckedCallback() =
        runTest {
            val relay =
                HttpRelayClient(
                    relayOrigin = "https://relay.example.com",
                    appCheckToken = { "app-check" },
                    httpClient =
                        client(
                            HttpStatusCode.OK,
                            """{"callbackURL":"https://relay.example.com/v2/notify/AQ_x-1","expiresAt":"2027-01-01T00:00:00.000Z"}""",
                        ),
                )
            val callback = relay.register("fcm-token", "android", ref)
            assertEquals("https://relay.example.com/v2/notify/AQ_x-1", callback.callbackURL)
            assertEquals(1_798_761_600_000, callback.expiresAtMillis)
            val request = requests.single()
            assertEquals("/v2/register", request.url.encodedPath)
            assertEquals("app-check", request.headers["X-Firebase-AppCheck"])
            val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
            assertEquals("fcm-token", body.getValue("token").jsonPrimitive.content)
            assertEquals(ref, body.getValue("ref").jsonPrimitive.content)
        }

    @Test
    fun theRelaysCallbackMustBeOnItsOwnOrigin() =
        runTest {
            val relay =
                HttpRelayClient(
                    relayOrigin = "https://relay.example.com",
                    appCheckToken = { null },
                    httpClient =
                        client(
                            HttpStatusCode.OK,
                            """{"callbackURL":"https://evil.example.com/v2/notify/x","expiresAt":"2027-01-01T00:00:00.000Z"}""",
                        ),
                )
            val error = runCatching { relay.register("t", "android", ref) }.exceptionOrNull() as? RelayException
            assertEquals(RelayException.Reason.InvalidResponse, error?.reason)
            assertNull(requests.single().headers["X-Firebase-AppCheck"])
        }

    @Test
    fun relayStatusesMapToReasons() =
        runTest {
            suspend fun reason(status: HttpStatusCode): RelayException.Reason? =
                (
                    runCatching {
                        HttpRelayClient("https://relay.example.com", { null }, client(status, "")).register("t", "android", ref)
                    }.exceptionOrNull() as? RelayException
                )?.reason
            assertEquals(RelayException.Reason.Rejected, reason(HttpStatusCode.Unauthorized))
            assertEquals(RelayException.Reason.RateLimited, reason(HttpStatusCode.TooManyRequests))
            assertEquals(RelayException.Reason.Unavailable, reason(HttpStatusCode.ServiceUnavailable))
        }

    private suspend fun assertReason(
        reason: PushRemoteException.Reason,
        block: suspend () -> Unit,
    ) {
        try {
            block()
            fail("expected $reason")
        } catch (error: PushRemoteException) {
            assertEquals(reason, error.reason)
        }
    }
}
