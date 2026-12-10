package dev.opencode.mobile.domain.model

import dev.opencode.mobile.data.remote.ModelsApi
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.SocketTimeoutException

class DefaultModelRepositoryTest {
    private val providersBody =
        """{"providers":[{"id":"anthropic","name":"Anthropic","models":{"claude-sonnet":{"id":"claude-sonnet","name":"Claude Sonnet"}}}],"default":{}}"""

    @Test
    fun stalledCatalogRequest_isRetriedOnce() =
        runTest {
            var calls = 0
            val repository =
                repository {
                    calls += 1
                    if (calls == 1) throw SocketTimeoutException("stalled")
                    respond(providersBody, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                }

            val catalog = repository.listModelOptions("/repo")

            assertEquals(2, calls)
            assertEquals("claude-sonnet", catalog.options.single().modelId)
        }

    @Test
    fun secondStall_failsAsTransportError() =
        runTest {
            var calls = 0
            val repository =
                repository {
                    calls += 1
                    throw SocketTimeoutException("stalled")
                }

            try {
                repository.listModelOptions("/repo")
                fail("expected a transport error")
            } catch (error: ModelSelectionError) {
                assertTrue(error is ModelSelectionError.Transport)
            }
            assertEquals(2, calls)
        }

    @Test
    fun httpError_isNotRetried() =
        runTest {
            var calls = 0
            val repository =
                repository {
                    calls += 1
                    respond("nope", HttpStatusCode.InternalServerError)
                }

            try {
                repository.listModelOptions("/repo")
                fail("expected an http error")
            } catch (error: ModelSelectionError) {
                assertTrue(error is ModelSelectionError.Http)
            }
            assertEquals(1, calls)
        }

    private fun repository(handler: MockRequestHandler): DefaultModelRepository {
        val json = Json { ignoreUnknownKeys = true }
        val client =
            HttpClient(MockEngine(handler)) {
                expectSuccess = true
                install(ContentNegotiation) { json(json) }
            }
        return DefaultModelRepository(ModelsApi(client, json), ModelDomainAdapter())
    }
}
