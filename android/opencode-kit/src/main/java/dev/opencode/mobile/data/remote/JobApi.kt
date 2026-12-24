package dev.opencode.mobile.data.remote

import dev.opencode.mobile.data.remote.dto.JobInfoDto
import dev.opencode.mobile.data.remote.dto.decodeDataEnvelope
import dev.opencode.mobile.network.OpencodeHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** v2 background jobs (`/api/experimental/job`). v1 has no job routes. */
class JobApi private constructor(
    private val httpClient: ClientProvider,
    private val json: Json,
) {
    constructor(httpClient: OpencodeHttpClient, json: Json) : this(ClientProvider(httpClient::get), json)

    constructor(httpClient: HttpClient, json: Json) : this(ClientProvider { httpClient }, json)

    /** Running background jobs of [sessionId] and every session below it. */
    suspend fun listRunningV2(sessionId: String): List<JobInfoDto> {
        val response =
            httpClient
                .get()
                .get("api/experimental/job") {
                    parameter("sessionID", sessionId)
                    parameter("descendants", "true")
                    parameter("status", "running")
                }
        if (!response.status.isSuccess()) {
            throw ResponseException(response, "HTTP ${response.status.value}: ${response.status.description}")
        }
        return json.decodeDataEnvelope(response.body<JsonElement>())
    }

    private fun interface ClientProvider {
        fun get(): HttpClient
    }
}
