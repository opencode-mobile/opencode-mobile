package dev.opencode.mobile.data.remote

import dev.opencode.mobile.data.remote.dto.AgentDto
import dev.opencode.mobile.data.remote.dto.ApiListEnvelope
import dev.opencode.mobile.data.remote.dto.V2AgentDto
import dev.opencode.mobile.network.OpencodeHttpClient
import dev.opencode.mobile.network.applyDirectory
import dev.opencode.mobile.network.applyLocationDirectory
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class AgentsApi private constructor(
    private val httpClient: ClientProvider,
) {
    constructor(httpClient: OpencodeHttpClient) : this(ClientProvider(httpClient::get))

    constructor(httpClient: HttpClient) : this(ClientProvider { httpClient })

    suspend fun listAgents(directory: String? = null): List<AgentDto> =
        httpClient
            .get()
            .get("agent") {
                applyDirectory(directory)
            }.body()

    suspend fun listAgentsV2(directory: String? = null): List<V2AgentDto> =
        httpClient
            .get()
            .get("api/agent") {
                applyLocationDirectory(directory)
            }.body<ApiListEnvelope<V2AgentDto>>()
            .data

    /**
     * v2 `PATCH /api/experimental/config` with `{agents:{<agentId>:{model}}}`: sets the agent's
     * default model in the global config. [model] is `provider/model` or `provider/model#variant`;
     * null removes the agent's model so it follows the config default again. 204 on success.
     */
    suspend fun setAgentModelV2(
        agentId: String,
        model: String?,
    ) {
        val body =
            buildJsonObject {
                put(
                    "agents",
                    buildJsonObject {
                        put(
                            agentId,
                            buildJsonObject { put("model", model?.let(::JsonPrimitive) ?: JsonNull) },
                        )
                    },
                )
            }
        val response =
            httpClient.get().patch("api/experimental/config") {
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
        val text = runCatching { response.bodyAsText() }.getOrDefault("")
        if (!response.status.isSuccess()) {
            throw HttpBodyResponseException(response, text.ifBlank { "HTTP ${response.status.value}: ${response.status.description}" })
        }
    }

    private fun interface ClientProvider {
        fun get(): HttpClient
    }
}
