package dev.opencode.mobile.domain.push

import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The server's notification level for this phone. */
enum class PushLevel(
    val wireValue: String,
) {
    /** Nothing; the device is unregistered. */
    Off("none"),

    /** Only messages that wait for an answer: permissions and forms. */
    NeedsMe("attention"),

    /** Everything, including finished and failed turns. */
    Everything("all"),
    ;

    companion object {
        fun fromWire(value: String?): PushLevel? = entries.firstOrNull { it.wireValue == value }
    }
}

/** What a server says about push before the phone registers. */
enum class PushAvailability {
    Offered,

    /** `GET /api/experimental/push` answered 404. */
    NotOffered,

    /** A v1 server, which has no push API. */
    Unsupported,
}

/** One phone's registration with a server. */
data class PushDeviceRegistration(
    val callbackURL: String,
    val expiresAtMillis: Long,
    val publicKey: String,
    val platform: String,
    val name: String,
    val level: PushLevel,
)

class PushRemoteException(
    val reason: Reason,
    val status: Int? = null,
    /** The plugin's `invalid` reason, when it sent one. Not logged. */
    val detail: String? = null,
) : Exception("push ${reason.name.lowercase()}${status?.let { " $it" }.orEmpty()}") {
    enum class Reason {
        /** 400 because the server's allowlist doesn't include this app's relay. */
        RelayNotAllowed,
        NotOffered,
        Unsupported,
        Rejected,

        /** The plugin refused the input: `invalid`, `rpc.invalid_input` or a malformed request. */
        Invalid,

        /** The plugin isn't loaded: `rpc.unavailable` after a retry, or `rpc.method_not_found`. */
        PluginMissing,

        /** The plugin doesn't know the device (`not_found`). */
        DeviceNotFound,
        InvalidResponse,
        Failed,
    }
}

/** What the notifications plugin's `info` answered. */
data class PushPluginInfo(
    val version: String?,
    val protocol: Int?,
)

/** How a profile's phone is registered for push: with core push or through the plugin. */
enum class PushPath(
    val wireValue: String,
) {
    Core("core"),
    Plugin("plugin"),
    ;

    companion object {
        fun fromWire(value: String?): PushPath? = entries.firstOrNull { it.wireValue == value }
    }
}

/** The opencode server's push API (`/api/experimental/push`, v2 only). */
interface PushRemote {
    suspend fun availability(): PushAvailability

    /** Registers or updates the device and returns the server's base64 public key. */
    suspend fun register(
        deviceID: String,
        registration: PushDeviceRegistration,
    ): String

    /** Removes the device. A device the server no longer knows is not an error. */
    suspend fun unregister(deviceID: String)

    suspend fun update(
        deviceID: String,
        paused: Boolean? = null,
        level: PushLevel? = null,
    )

    /**
     * The notifications plugin's `info` (`POST /api/rpc/opencode-mobile-push/info`); null when the
     * plugin isn't loaded, which is any answer other than 2xx.
     */
    suspend fun pluginInfo(): PushPluginInfo?

    /** Registers through the plugin and returns the plugin's base64 public key. */
    suspend fun pluginRegister(
        deviceID: String,
        registration: PushDeviceRegistration,
    ): String

    /** Removes the device from the plugin. A missing plugin or device is not an error. */
    suspend fun pluginRemove(deviceID: String)

    suspend fun pluginUpdate(
        deviceID: String,
        paused: Boolean? = null,
        level: PushLevel? = null,
    )
}

/** A v1 server: push is not part of its API. */
object UnsupportedPushRemote : PushRemote {
    override suspend fun availability(): PushAvailability = PushAvailability.Unsupported

    override suspend fun register(
        deviceID: String,
        registration: PushDeviceRegistration,
    ): String = throw PushRemoteException(PushRemoteException.Reason.Unsupported)

    override suspend fun unregister(deviceID: String) = Unit

    override suspend fun update(
        deviceID: String,
        paused: Boolean?,
        level: PushLevel?,
    ) = throw PushRemoteException(PushRemoteException.Reason.Unsupported)

    override suspend fun pluginInfo(): PushPluginInfo? = null

    override suspend fun pluginRegister(
        deviceID: String,
        registration: PushDeviceRegistration,
    ): String = throw PushRemoteException(PushRemoteException.Reason.Unsupported)

    override suspend fun pluginRemove(deviceID: String) = Unit

    override suspend fun pluginUpdate(
        deviceID: String,
        paused: Boolean?,
        level: PushLevel?,
    ) = throw PushRemoteException(PushRemoteException.Reason.Unsupported)
}

/** [PushRemote] over a v2 server's authenticated client. */
class HttpPushRemote(
    private val httpClient: HttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
    /** Waits before the one retry of an `rpc.unavailable` plugin call; tests pass a no-op. */
    private val retryDelay: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
) : PushRemote {
    @Serializable
    private data class Settings(
        val default: String,
    )

    @Serializable
    private data class RegisterBody(
        val callbackURL: String,
        val expiresAt: Long,
        val publicKey: String,
        val platform: String,
        val name: String,
        val settings: Settings,
    )

    @Serializable
    private data class UpdateBody(
        val paused: Boolean? = null,
        val settings: Settings? = null,
    )

    override suspend fun availability(): PushAvailability {
        val response = call { httpClient.get("api/experimental/push") }
        return when {
            response.status.isSuccess() -> PushAvailability.Offered.also { response.drain() }
            response.status.value == 404 -> PushAvailability.NotOffered.also { response.drain() }
            else -> throw response.failure()
        }
    }

    override suspend fun register(
        deviceID: String,
        registration: PushDeviceRegistration,
    ): String {
        requireDevice(deviceID)
        val body =
            RegisterBody(
                callbackURL = registration.callbackURL,
                expiresAt = registration.expiresAtMillis,
                publicKey = registration.publicKey,
                platform = registration.platform,
                name = registration.name,
                settings = Settings(registration.level.wireValue),
            )
        val response =
            call {
                httpClient.put("api/experimental/push/device/$deviceID") {
                    contentType(ContentType.Application.Json)
                    setBody(json.encodeToString(RegisterBody.serializer(), body))
                }
            }
        if (!response.status.isSuccess()) throw response.failure()
        return serverPublicKey(response.bodyAsText())
            ?: throw PushRemoteException(PushRemoteException.Reason.InvalidResponse, response.status.value)
    }

    override suspend fun unregister(deviceID: String) {
        requireDevice(deviceID)
        val response = call { httpClient.delete("api/experimental/push/device/$deviceID") }
        if (response.status.isSuccess() || response.status.value == 404) {
            response.drain()
            return
        }
        throw response.failure()
    }

    override suspend fun update(
        deviceID: String,
        paused: Boolean?,
        level: PushLevel?,
    ) {
        requireDevice(deviceID)
        val body = UpdateBody(paused = paused, settings = level?.let { Settings(it.wireValue) })
        val response =
            call {
                httpClient.patch("api/experimental/push/device/$deviceID") {
                    contentType(ContentType.Application.Json)
                    setBody(json.encodeToString(UpdateBody.serializer(), body))
                }
            }
        if (!response.status.isSuccess()) throw response.failure()
        response.drain()
    }

    @Serializable
    private data class PluginRegisterInput(
        val deviceID: String,
        val callbackURL: String,
        val expiresAt: Long,
        val publicKey: String,
        val platform: String,
        val name: String,
        val settings: Settings,
    )

    @Serializable
    private data class PluginDeviceInput(
        val deviceID: String,
    )

    @Serializable
    private data class PluginUpdateInput(
        val deviceID: String,
        val paused: Boolean? = null,
        val settings: Settings? = null,
    )

    override suspend fun pluginInfo(): PushPluginInfo? =
        when (val result = rpc("info", JsonObject(emptyMap()))) {
            is RpcResult.Output ->
                PushPluginInfo(
                    version = (result.output["version"] as? JsonPrimitive)?.takeIf { it.isString }?.content,
                    protocol = (result.output["protocol"] as? JsonPrimitive)?.takeUnless { it.isString }?.content?.toIntOrNull(),
                )
            is RpcResult.Unavailable -> null
            else -> throw result.toException()
        }

    override suspend fun pluginRegister(
        deviceID: String,
        registration: PushDeviceRegistration,
    ): String {
        requireDevice(deviceID)
        val input =
            PluginRegisterInput(
                deviceID = deviceID,
                callbackURL = registration.callbackURL,
                expiresAt = registration.expiresAtMillis,
                publicKey = registration.publicKey,
                platform = registration.platform,
                name = registration.name,
                settings = Settings(registration.level.wireValue),
            )
        val result = rpc("register", json.encodeToJsonElement(PluginRegisterInput.serializer(), input))
        if (result !is RpcResult.Output) throw result.toException()
        return (result.output["publicKey"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?: throw PushRemoteException(PushRemoteException.Reason.InvalidResponse, 200)
    }

    override suspend fun pluginRemove(deviceID: String) {
        requireDevice(deviceID)
        when (val result = rpc("remove", json.encodeToJsonElement(PluginDeviceInput.serializer(), PluginDeviceInput(deviceID)))) {
            // An unknown device, or no plugin at all, is already removed.
            is RpcResult.Output, RpcResult.DeviceNotFound, is RpcResult.Unavailable -> Unit
            else -> throw result.toException()
        }
    }

    override suspend fun pluginUpdate(
        deviceID: String,
        paused: Boolean?,
        level: PushLevel?,
    ) {
        requireDevice(deviceID)
        val input = PluginUpdateInput(deviceID, paused, level?.let { Settings(it.wireValue) })
        val result = rpc("update", json.encodeToJsonElement(PluginUpdateInput.serializer(), input))
        if (result !is RpcResult.Output) throw result.toException()
    }

    /** A plugin RPC reply, classified by the error body's `type` (measured on opencode 2.4.3). */
    private sealed interface RpcResult {
        data class Output(
            val output: JsonObject,
        ) : RpcResult

        /** `rpc.unavailable` ([retryable]) or `rpc.method_not_found`: no usable plugin. */
        data class Unavailable(
            val retryable: Boolean,
        ) : RpcResult

        /** `not_found` from `update` and `remove`: the plugin doesn't know the device. */
        data object DeviceNotFound : RpcResult

        /** `invalid`, `rpc.invalid_input` or a non-JSON request: the input was refused. */
        data class Invalid(
            val status: Int,
            val reason: String?,
        ) : RpcResult

        data class Unauthorized(
            val status: Int,
        ) : RpcResult

        /** `rpc.internal`, any other error, or a reply that can't be read: try again later. */
        data class Failed(
            val status: Int,
        ) : RpcResult

        fun toException(): PushRemoteException =
            when (this) {
                is Output -> PushRemoteException(PushRemoteException.Reason.InvalidResponse)
                is Unavailable -> PushRemoteException(PushRemoteException.Reason.PluginMissing)
                DeviceNotFound -> PushRemoteException(PushRemoteException.Reason.DeviceNotFound)
                is Invalid -> PushRemoteException(PushRemoteException.Reason.Invalid, status, reason)
                is Unauthorized -> PushRemoteException(PushRemoteException.Reason.Rejected, status)
                is Failed -> PushRemoteException(PushRemoteException.Reason.Failed, status)
            }
    }

    /**
     * `POST /api/rpc/opencode-mobile-push/<method>` with `{"input": …}`, without a location. An
     * `rpc.unavailable` reply is retried once after [UNAVAILABLE_RETRY_MS]: the server answers it
     * while a plugin is still loading, including on the first call after every cold start.
     */
    private suspend fun rpc(
        method: String,
        input: JsonElement,
    ): RpcResult {
        val first = rpcOnce(method, input)
        if (first !is RpcResult.Unavailable || !first.retryable) return first
        retryDelay(UNAVAILABLE_RETRY_MS)
        return rpcOnce(method, input)
    }

    private suspend fun rpcOnce(
        method: String,
        input: JsonElement,
    ): RpcResult {
        val response =
            call {
                httpClient.post("api/rpc/$PLUGIN_RPC/$method") {
                    contentType(ContentType.Application.Json)
                    setBody(json.encodeToString(JsonElement.serializer(), JsonObject(mapOf("input" to input))))
                }
            }
        val status = response.status.value
        val body = runCatching { json.parseToJsonElement(response.bodyAsText()) }.getOrNull() as? JsonObject
        if (response.status.isSuccess()) {
            return (body?.get("output") as? JsonObject)?.let { RpcResult.Output(it) } ?: RpcResult.Failed(status)
        }
        val type = body.text("type")
        return when {
            type == TYPE_UNAVAILABLE -> RpcResult.Unavailable(retryable = true)
            type == "rpc.method_not_found" -> RpcResult.Unavailable(retryable = false)
            type == "not_found" -> RpcResult.DeviceNotFound
            type == "invalid" -> RpcResult.Invalid(status, (body?.get("data") as? JsonObject).text("reason") ?: body.text("message"))
            type == "rpc.invalid_input" || body.text("_tag") == "InvalidRequestError" -> RpcResult.Invalid(status, null)
            status == 401 || status == 403 -> RpcResult.Unauthorized(status)
            else -> RpcResult.Failed(status)
        }
    }

    private fun JsonObject?.text(key: String): String? = (this?.get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content

    /** `data.publicKey` (today's envelope) or a top-level `publicKey`. */
    private fun serverPublicKey(text: String): String? {
        val root = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: return null
        val data = root["data"] as? JsonObject
        val key = (data?.get("publicKey") ?: root["publicKey"]) as? JsonPrimitive
        return key?.takeIf { it.isString }?.content
    }

    private fun requireDevice(deviceID: String) {
        if (!PushCrypto.isValidRef(deviceID)) throw PushCryptoException(PushCryptoException.Reason.Ref)
    }

    private suspend fun call(request: suspend () -> HttpResponse): HttpResponse =
        try {
            request()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            throw PushRemoteException(PushRemoteException.Reason.Failed)
        }

    private suspend fun HttpResponse.drain() {
        runCatching { bodyAsText() }
    }

    private suspend fun HttpResponse.failure(): PushRemoteException {
        val status = status.value
        val text = runCatching { bodyAsText() }.getOrDefault("")
        val reason =
            when {
                status == 400 && isRelayRefusal(text) -> PushRemoteException.Reason.RelayNotAllowed
                status == 404 -> PushRemoteException.Reason.NotOffered
                status in 400..499 -> PushRemoteException.Reason.Rejected
                else -> PushRemoteException.Reason.Failed
            }
        return PushRemoteException(reason, status)
    }

    private companion object {
        /** The notifications plugin's RPC id. */
        const val PLUGIN_RPC = "opencode-mobile-push"

        const val TYPE_UNAVAILABLE = "rpc.unavailable"
        const val UNAVAILABLE_RETRY_MS = 1_000L

        /** The server's reason when its allowlist doesn't include the callback's relay. */
        fun isRelayRefusal(body: String): Boolean = body.contains("/v2/notify/") || body.contains("notification relay")
    }
}
