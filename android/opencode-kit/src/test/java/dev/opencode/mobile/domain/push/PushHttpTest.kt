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

    // The notifications plugin's RPC, with the error bodies measured on opencode 2.4.3.

    private val unavailable = """{"_tag":"RpcError","type":"rpc.unavailable","message":"RPC opencode-mobile-push is unavailable"}"""
    private val retryDelays = mutableListOf<Long>()

    /** A plugin remote whose server answers [replies] in turn; the last one repeats. */
    private fun plugin(vararg replies: Pair<HttpStatusCode, String>): HttpPushRemote {
        var index = 0
        val client =
            HttpClient(
                MockEngine { request ->
                    requests += request
                    val (status, body) = replies[minOf(index++, replies.lastIndex)]
                    respond(body, status, jsonHeaders)
                },
            ) {
                defaultRequest { url("https://server.example.com/") }
            }
        return HttpPushRemote(client, retryDelay = { retryDelays += it })
    }

    private suspend fun registerFailure(vararg replies: Pair<HttpStatusCode, String>): PushRemoteException =
        runCatching { plugin(*replies).pluginRegister(ref, registration) }.exceptionOrNull() as PushRemoteException

    @Test
    fun pluginInfoReadsTheOutput() =
        runTest {
            val remote = plugin(HttpStatusCode.OK to """{"output":{"version":"1.2.0","protocol":1}}""")
            assertEquals(PushPluginInfo("1.2.0", 1), remote.pluginInfo())
            val request = requests.single()
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("/api/rpc/opencode-mobile-push/info", request.url.encodedPath)
            assertTrue(request.url.parameters.isEmpty())
            assertEquals("""{"input":{}}""", (request.body as TextContent).text)
        }

    @Test
    fun anUnavailablePluginIsAskedOnceMoreAfterASecond() =
        runTest {
            val loaded = """{"output":{"version":"1.0.0","protocol":1}}"""
            val remote = plugin(HttpStatusCode.BadRequest to unavailable, HttpStatusCode.OK to loaded)
            assertEquals(PushPluginInfo("1.0.0", 1), remote.pluginInfo())
            assertEquals(2, requests.size)
            assertEquals(listOf(1_000L), retryDelays)
        }

    @Test
    fun aPluginStillUnavailableAfterTheRetryIsNotThere() =
        runTest {
            assertNull(plugin(HttpStatusCode.BadRequest to unavailable).pluginInfo())
            assertEquals(2, requests.size)
            assertEquals(listOf(1_000L), retryDelays)
        }

    @Test
    fun aMissingMethodIsNoPluginWithoutARetry() =
        runTest {
            val notFound = """{"_tag":"RpcError","type":"rpc.method_not_found","message":"no such method"}"""
            assertNull(plugin(HttpStatusCode.BadRequest to notFound).pluginInfo())
            assertEquals(1, requests.size)
            assertTrue(retryDelays.isEmpty())
        }

    @Test
    fun anInternalErrorFromInfoIsAFailureNotAMissingPlugin() =
        runTest {
            val internal = """{"_tag":"RpcInternalError","type":"rpc.internal","message":"boom"}"""
            val error = runCatching { plugin(HttpStatusCode.InternalServerError to internal).pluginInfo() }.exceptionOrNull()
            assertEquals(PushRemoteException.Reason.Failed, (error as PushRemoteException).reason)
        }

    @Test
    fun pluginRegisterSendsCoresFieldsAsInputAndReadsTheKey() =
        runTest {
            val remote = plugin(HttpStatusCode.OK to """{"output":{"publicKey":"plugin-key"}}""")
            assertEquals("plugin-key", remote.pluginRegister(ref, registration))
            val request = requests.single()
            assertEquals("/api/rpc/opencode-mobile-push/register", request.url.encodedPath)
            val body = Json.parseToJsonElement((request.body as TextContent).text).jsonObject
            val input = body.getValue("input").jsonObject
            assertEquals(ref, input.getValue("deviceID").jsonPrimitive.content)
            assertEquals("https://relay.example.com/v2/notify/abc", input.getValue("callbackURL").jsonPrimitive.content)
            assertEquals(1_800_000_000_000, input.getValue("expiresAt").jsonPrimitive.long)
            assertEquals("BAAA", input.getValue("publicKey").jsonPrimitive.content)
            assertEquals("android", input.getValue("platform").jsonPrimitive.content)
            assertEquals("Test phone", input.getValue("name").jsonPrimitive.content)
            assertEquals("attention", (input.getValue("settings") as JsonObject).getValue("default").jsonPrimitive.content)
        }

    @Test
    fun pluginRegisterErrorsFollowTheBodysType() =
        runTest {
            val invalid =
                registerFailure(
                    HttpStatusCode.BadRequest to
                        """{"_tag":"RpcError","type":"invalid","message":"expiresAt is in the past","data":{"reason":"expiresAt is in the past"}}""",
                )
            assertEquals(PushRemoteException.Reason.Invalid, invalid.reason)
            assertEquals("expiresAt is in the past", invalid.detail)

            val messageOnly = registerFailure(HttpStatusCode.BadRequest to """{"_tag":"RpcError","type":"invalid","message":"bad key"}""")
            assertEquals("bad key", messageOnly.detail)

            val schema = registerFailure(HttpStatusCode.BadRequest to """{"_tag":"RpcError","type":"rpc.invalid_input","message":"x"}""")
            assertEquals(PushRemoteException.Reason.Invalid, schema.reason)
            assertNull(schema.detail)

            val notJson = registerFailure(HttpStatusCode.BadRequest to """{"_tag":"InvalidRequestError","message":"x"}""")
            assertEquals(PushRemoteException.Reason.Invalid, notJson.reason)

            assertEquals(PushRemoteException.Reason.PluginMissing, registerFailure(HttpStatusCode.BadRequest to unavailable).reason)
            assertEquals(
                PushRemoteException.Reason.Rejected,
                registerFailure(HttpStatusCode.Unauthorized to """{"_tag":"UnauthorizedError"}""").reason,
            )
            assertEquals(
                PushRemoteException.Reason.Failed,
                registerFailure(HttpStatusCode.InternalServerError to """{"_tag":"RpcInternalError","type":"rpc.internal"}""").reason,
            )
            // Only rpc.unavailable is retried.
            assertEquals(listOf(1_000L), retryDelays)
        }

    @Test
    fun pluginRemoveTreatsAnUnknownDeviceOrNoPluginAsRemoved() =
        runTest {
            val notFound = """{"_tag":"RpcError","type":"not_found","message":"unknown device","data":{"deviceID":"$ref"}}"""
            plugin(HttpStatusCode.BadRequest to notFound).pluginRemove(ref)
            plugin(HttpStatusCode.BadRequest to unavailable).pluginRemove(ref)
            plugin(HttpStatusCode.OK to """{"output":{}}""").pluginRemove(ref)
            assertEquals("/api/rpc/opencode-mobile-push/remove", requests.first().url.encodedPath)
            assertEquals("""{"input":{"deviceID":"$ref"}}""", (requests.first().body as TextContent).text)
            val internal = """{"_tag":"RpcInternalError","type":"rpc.internal"}"""
            val error = runCatching { plugin(HttpStatusCode.InternalServerError to internal).pluginRemove(ref) }.exceptionOrNull()
            assertEquals(PushRemoteException.Reason.Failed, (error as PushRemoteException).reason)
        }

    @Test
    fun pluginUpdateReportsAnUnknownDevice() =
        runTest {
            val notFound = """{"_tag":"RpcError","type":"not_found","data":{"deviceID":"$ref"}}"""
            val error = runCatching { plugin(HttpStatusCode.BadRequest to notFound).pluginUpdate(ref, paused = true) }.exceptionOrNull()
            assertEquals(PushRemoteException.Reason.DeviceNotFound, (error as PushRemoteException).reason)
        }
}
