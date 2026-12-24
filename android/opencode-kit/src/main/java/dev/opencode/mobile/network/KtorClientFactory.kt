package dev.opencode.mobile.network

import dev.opencode.kit.BuildConfig
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpRequestRetryEvent
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.auth.Auth
import io.ktor.client.plugins.auth.providers.BasicAuthCredentials
import io.ktor.client.plugins.auth.providers.basic
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.utils.HttpResponseReceived
import io.ktor.http.HttpHeaders
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import okhttp3.Dispatcher
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

object KtorClientFactory {
    fun create(
        connection: ServerConnection,
        json: Json,
        contentNegotiation: Boolean = true,
        /**
         * SSE streams stay open for long quiet gaps (heartbeats can be sparse). OkHttp's default
         * 10s read timeout kills `/global/event` and forces a reconnect/fullReload loop — match
         * iOS infinite request/resource timeouts for the SSE client only.
         */
        sse: Boolean = false,
        probe: Boolean = false,
        /** Replaces the fail-fast [probe] limits, to connect and overall, while a person waits on one host. */
        probeTimeoutMillis: Long? = null,
        allowRedirects: Boolean = true,
    ): HttpClient {
        HttpEngineShutdownGuard.install()
        val writeSeconds = if (probe) 60L else 0L
        val connectMillis =
            when {
                probe -> probeTimeoutMillis ?: 3_000L
                sse -> 5_000L
                else -> 10_000L
            }
        val client =
            HttpClient(OkHttp) {
                followRedirects = allowRedirects
                engine {
                    config {
                        // Keep connect fail-fast. Read/call stay open so Ktor HttpTimeout (and
                        // per-request overrides) can bound normal calls without OkHttp's 10s default
                        // cutting long ops like POST …/summarize mid-compaction.
                        connectTimeout(connectMillis, TimeUnit.MILLISECONDS)
                        readTimeout(0, TimeUnit.MILLISECONDS)
                        writeTimeout(writeSeconds, TimeUnit.SECONDS)
                        callTimeout(0, TimeUnit.MILLISECONDS)
                        dispatcher(nonAbortingDispatcher())
                    }
                }
                if (!sse) {
                    install(HttpRequestRetry) {
                        // Default policy retries 5xx. A prompt POST that reached the server must not
                        // be sent again. Only the zero-byte status-line EOF is replayed.
                        noRetry()
                        retryOnExceptionIf(maxRetries = StalePooledConnection.MAX_RETRIES) { _, cause ->
                            StalePooledConnection.isRetryable(cause)
                        }
                        delayMillis(respectRetryAfterHeader = false) { 0L }
                    }
                }
                install(HttpTimeout) {
                    connectTimeoutMillis = connectMillis
                    if (sse) {
                        requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
                        socketTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
                    } else if (probe) {
                        requestTimeoutMillis = probeTimeoutMillis ?: 5_000
                        socketTimeoutMillis = probeTimeoutMillis ?: 5_000
                    } else {
                        // Default REST ceiling; long endpoints override per request.
                        requestTimeoutMillis = 60_000
                        socketTimeoutMillis = 60_000
                    }
                }
                if (contentNegotiation) {
                    install(ContentNegotiation) { json(json) }
                }
                // Request/response lines (URLs with directories, status, headers) are a debug aid
                // only; release builds ship without the Logging plugin.
                if (BuildConfig.DEBUG) {
                    install(Logging) {
                        logger = AndroidApiLogger
                        level = LogLevel.INFO
                        sanitizeHeader { header -> header == HttpHeaders.Authorization }
                    }
                }
                defaultRequest { url(connection.apiBaseUrl) }
                val password = connection.password
                if (!password.isNullOrEmpty()) {
                    install(Auth) {
                        basic {
                            credentials {
                                BasicAuthCredentials(username = connection.username, password = password)
                            }
                            sendWithoutRequest { true }
                        }
                    }
                }
            }
        if (!sse && !probe) {
            client.monitor.subscribe(HttpResponseReceived) { NetworkActivity.shared.markRestResponse() }
        }
        if (!sse) {
            client.monitor.subscribe(HttpRequestRetryEvent) { event ->
                DiagnosticLog.warning(
                    DiagnosticLogArea.Connection,
                    "stale connection retry attempt=${event.retryCount}",
                    event.cause,
                )
            }
        }
        return client
    }

    /**
     * OkHttp's default AbortPolicy turns [HttpClient.close] into
     * [java.util.concurrent.RejectedExecutionException] on the next enqueue.
     * Drop those tasks so a rebuild cannot kill the process.
     */
    private fun nonAbortingDispatcher(): Dispatcher {
        val executor =
            ThreadPoolExecutor(
                0,
                Int.MAX_VALUE,
                60L,
                TimeUnit.SECONDS,
                SynchronousQueue(),
                { runnable -> Thread(runnable, "OkHttp Dispatcher").apply { isDaemon = true } },
                ThreadPoolExecutor.DiscardPolicy(),
            )
        // Sync uses at most 4 concurrent loads, leaving two calls for user actions (send,
        // permission reply) that must never queue behind sync. Same limit on iOS.
        return Dispatcher(executor).apply { maxRequestsPerHost = MAX_REQUESTS_PER_HOST }
    }

    /**
     * Concurrent calls per host on one client: the sync coordinator's `MAX_CONCURRENT_LOADS` (4)
     * plus two for user actions (send, permission reply), which must never queue behind sync.
     * Change both together. Same value on iOS (`httpMaximumConnectionsPerHost`).
     */
    const val MAX_REQUESTS_PER_HOST = 6

    private object AndroidApiLogger : Logger {
        override fun log(message: String) {
            DiagnosticLog.debug(DiagnosticLogArea.Connection, ApiLogLines.describe(message))
        }
    }
}
