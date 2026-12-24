package dev.opencode.mobile.domain.push

import dev.opencode.mobile.domain.diagnostic.LogSafeCause
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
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
) : Exception("push ${reason.name.lowercase()}${status?.let { " $it" }.orEmpty()}"),
    LogSafeCause {
    override val logCause: String get() = reason.name + status?.let { " HTTP $it" }.orEmpty()

    enum class Reason {
        /**
         * 400 because the server's allowlist doesn't include this app's relay: opencode before
         * 2.4.5 only accepted its own relays.
         */
        RelayNotAllowed,

        /** 404: the server has no push API, or no longer knows the device. */
        NotOffered,
        Unsupported,
        Rejected,
        InvalidResponse,
        Failed,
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
}

/** [PushRemote] over a v2 server's authenticated client. */
class HttpPushRemote(
    private val httpClient: HttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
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
        /** The server's reason when its allowlist doesn't include the callback's relay. */
        fun isRelayRefusal(body: String): Boolean = body.contains("/v2/notify/") || body.contains("notification relay")
    }
}
