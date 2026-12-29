package dev.opencode.mobile.data.remote

import dev.opencode.mobile.data.remote.dto.ApiListEnvelope
import dev.opencode.mobile.data.remote.dto.ApiLocatedEnvelope
import dev.opencode.mobile.data.remote.dto.ConfigProvidersResponseDto
import dev.opencode.mobile.data.remote.dto.V2ModelInfoDto
import dev.opencode.mobile.data.remote.dto.V2ProviderInfoDto
import dev.opencode.mobile.network.OpencodeHttpClient
import dev.opencode.mobile.network.applyDirectory
import dev.opencode.mobile.network.applyLocationDirectory
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class ModelsApi private constructor(
    private val httpClient: ClientProvider,
    @Suppress("unused") private val json: Json,
) {
    constructor(httpClient: OpencodeHttpClient, json: Json) : this(ClientProvider(httpClient::get), json)

    constructor(httpClient: HttpClient, json: Json) : this(ClientProvider { httpClient }, json)

    suspend fun listProviders(directory: String? = null): ConfigProvidersResponseDto =
        httpClient
            .get()
            .get("config/providers") {
                applyDirectory(directory)
                applyCatalogTimeout()
            }.requireSuccess()
            .body()

    /**
     * v1 `GET /config`: the config's `model` (`provider/model`), the model a session runs with
     * when nobody picked one. Null when the config names none.
     */
    suspend fun getConfigModel(directory: String? = null): String? =
        httpClient
            .get()
            .get("config") {
                applyDirectory(directory)
                applyCatalogTimeout()
            }.requireSuccess()
            .body<JsonObject>()
            .let { config -> (config["model"] as? JsonPrimitive)?.takeIf { it.isString }?.content }

    suspend fun listProvidersV2(directory: String? = null): List<V2ProviderInfoDto> =
        httpClient
            .get()
            .get("api/provider") {
                applyLocationDirectory(directory)
                applyCatalogTimeout()
            }.requireSuccess()
            .body<ApiListEnvelope<V2ProviderInfoDto>>()
            .data

    suspend fun listModelsV2(directory: String? = null): List<V2ModelInfoDto> =
        httpClient
            .get()
            .get("api/model") {
                applyLocationDirectory(directory)
                applyCatalogTimeout()
            }.requireSuccess()
            .body<ApiListEnvelope<V2ModelInfoDto>>()
            .data

    suspend fun getDefaultModelV2(directory: String? = null): V2ModelInfoDto =
        httpClient
            .get()
            .get("api/model/default") {
                applyLocationDirectory(directory)
                applyCatalogTimeout()
            }.requireSuccess()
            .body<ApiLocatedEnvelope<V2ModelInfoDto>>()
            .data

    /**
     * A catalog request that goes quiet fails fast instead of holding the model chip on the 60 s
     * REST ceiling; the repository retries it once. Matches the iOS 15 s idle timeout, so a
     * large catalog still arriving byte by byte is not cut off.
     */
    private fun HttpRequestBuilder.applyCatalogTimeout() {
        timeout { socketTimeoutMillis = CATALOG_IDLE_TIMEOUT_MS }
    }

    private fun interface ClientProvider {
        fun get(): HttpClient
    }
}

internal const val CATALOG_IDLE_TIMEOUT_MS = 15_000L
