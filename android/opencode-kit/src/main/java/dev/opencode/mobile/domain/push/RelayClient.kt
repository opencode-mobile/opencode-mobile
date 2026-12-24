package dev.opencode.mobile.domain.push

import dev.opencode.mobile.domain.diagnostic.LogSafeCause
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI
import java.time.Instant

/** A callback URL the relay minted, and when it stops working. */
data class RelayCallback(
    val callbackURL: String,
    val expiresAtMillis: Long,
)

/** Mints callback URLs on the notification relay (`POST /v2/register`). */
interface RelayClient {
    /** Throws [RelayException] when the relay refuses or can't be reached. */
    suspend fun register(
        token: String,
        platform: String,
        ref: String,
    ): RelayCallback
}

class RelayException(
    val reason: Reason,
    val status: Int? = null,
) : Exception("relay ${reason.name.lowercase()}${status?.let { " $it" }.orEmpty()}"),
    LogSafeCause {
    override val logCause: String get() = reason.name + status?.let { " HTTP $it" }.orEmpty()

    enum class Reason { Unavailable, Rejected, RateLimited, InvalidResponse, Network }
}

/**
 * The relay origin this build was given (`https://host[:port]`, no path), or null when it has none
 * or the value isn't one, in which case push is unavailable.
 */
object PushRelayOrigin {
    fun parse(configured: String?): String? {
        val trimmed = configured?.trim()?.trimEnd('/').orEmpty()
        if (trimmed.isEmpty()) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        if (uri.scheme != "https" || uri.host.isNullOrEmpty()) return null
        if (uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null) return null
        if (!uri.rawPath.isNullOrEmpty()) return null
        val canonical = "https://" + uri.host.lowercase() + (if (uri.port == -1 || uri.port == 443) "" else ":${uri.port}")
        return canonical.takeIf { it == trimmed }
    }
}

/**
 * Accepts only a callback on exactly [relayOrigin] whose path is `/v2/notify/<token>`, with no
 * userinfo, query or fragment, in the canonical form the opencode server compares.
 */
object PushCallbackUrl {
    private val TOKEN = Regex("^[A-Za-z0-9_-]{1,1024}$")

    fun isValid(
        url: String,
        relayOrigin: String,
    ): Boolean {
        if (PushRelayOrigin.parse(relayOrigin) != relayOrigin) return false
        val prefix = "$relayOrigin/v2/notify/"
        if (!url.startsWith(prefix)) return false
        return TOKEN.matches(url.substring(prefix.length))
    }
}

/**
 * [RelayClient] over HTTPS: 3 s timeout, no redirects, no cache. [appCheckToken] adds the
 * `X-Firebase-AppCheck` header. Never logs the token, the callback or the response.
 */
class HttpRelayClient(
    private val relayOrigin: String,
    private val appCheckToken: suspend () -> String?,
    private val httpClient: HttpClient = defaultClient(),
    private val json: Json = Json { ignoreUnknownKeys = true },
) : RelayClient {
    @Serializable
    private data class RegisterRequest(
        val token: String,
        val platform: String,
        val ref: String,
    )

    @Serializable
    private data class RegisterResponse(
        val callbackURL: String? = null,
        val expiresAt: String? = null,
    )

    override suspend fun register(
        token: String,
        platform: String,
        ref: String,
    ): RelayCallback {
        val appCheck = appCheckToken()
        val response =
            try {
                httpClient.post("$relayOrigin/v2/register") {
                    contentType(ContentType.Application.Json)
                    appCheck?.let { header(APP_CHECK_HEADER, it) }
                    setBody(json.encodeToString(RegisterRequest.serializer(), RegisterRequest(token, platform, ref)))
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                throw RelayException(RelayException.Reason.Network)
            }
        val status = response.status.value
        val text = runCatching { response.bodyAsText() }.getOrDefault("")
        if (!response.status.isSuccess()) {
            val reason =
                when (status) {
                    400, 401, 403 -> RelayException.Reason.Rejected
                    429 -> RelayException.Reason.RateLimited
                    else -> RelayException.Reason.Unavailable
                }
            throw RelayException(reason, status)
        }
        val body =
            runCatching { json.decodeFromString(RegisterResponse.serializer(), text) }
                .getOrNull() ?: throw RelayException(RelayException.Reason.InvalidResponse, status)
        val callback = body.callbackURL?.takeIf { PushCallbackUrl.isValid(it, relayOrigin) }
        val expires = body.expiresAt?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
        if (callback == null || expires == null) throw RelayException(RelayException.Reason.InvalidResponse, status)
        return RelayCallback(callback, expires)
    }

    companion object {
        private const val APP_CHECK_HEADER = "X-Firebase-AppCheck"
        private const val TIMEOUT_MS = 3_000L

        fun defaultClient(): HttpClient =
            HttpClient(OkHttp) {
                followRedirects = false
                expectSuccess = false
                engine {
                    config {
                        followRedirects(false)
                        followSslRedirects(false)
                        cache(null)
                    }
                }
                install(HttpTimeout) {
                    connectTimeoutMillis = TIMEOUT_MS
                    requestTimeoutMillis = TIMEOUT_MS
                    socketTimeoutMillis = TIMEOUT_MS
                }
            }
    }
}
