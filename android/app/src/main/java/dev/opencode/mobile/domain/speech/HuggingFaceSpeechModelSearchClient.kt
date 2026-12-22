package dev.opencode.mobile.domain.speech

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Hugging Face's public model API, anonymous: the query and repository ids are all it is sent. */
@Singleton
class HuggingFaceSpeechModelSearchClient
    @Inject
    constructor() : SpeechModelSearchClient {
        private val json = Json { ignoreUnknownKeys = true }

        // Created on first use; one per process.
        private val http by lazy {
            HttpClient(OkHttp) {
                expectSuccess = false
                install(HttpTimeout) {
                    connectTimeoutMillis = 15_000
                    requestTimeoutMillis = 30_000
                }
            }
        }

        override suspend fun search(
            query: String,
            author: String?,
        ): List<HfModelSummary> {
            val response =
                http.get("$BASE/api/models") {
                    header(HttpHeaders.UserAgent, USER_AGENT)
                    if (query.isNotBlank()) parameter("search", query.trim())
                    author?.let { parameter("author", it) }
                    parameter("filter", "gguf")
                    parameter("sort", "downloads")
                    parameter("direction", "-1")
                    parameter("limit", "20")
                }
            if (!response.status.isSuccess()) throw IOException("Hugging Face search answered ${response.status.value}")
            return json.decodeFromString(response.bodyAsText())
        }

        override suspend fun details(repo: String): HfModelDetails {
            require(SpeechModelSearchFilter.isRepoId(repo)) { "Not a repository id" }
            val response =
                http.get("$BASE/api/models/$repo") {
                    header(HttpHeaders.UserAgent, USER_AGENT)
                    parameter("blobs", "true")
                }
            if (!response.status.isSuccess()) throw IOException("Hugging Face details answered ${response.status.value}")
            return json.decodeFromString(response.bodyAsText())
        }

        private companion object {
            const val BASE = "https://huggingface.co"

            // The platform's default names the phone model and OS build.
            const val USER_AGENT = "SpeechModelSearch/1"
        }
    }
