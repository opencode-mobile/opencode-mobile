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

    /** The app's client does not check the status: the error body must not decode as an empty catalog. */
    @Test
    fun jsonErrorBody_isAnErrorWithItsBody_notAnEmptyCatalog() =
        runTest {
            val body = """{"_tag":"LocationNotFoundError","message":"Location not found: /repo"}"""
            val repository =
                repository(expectSuccess = false) {
                    respond(body, HttpStatusCode.NotFound, headersOf(HttpHeaders.ContentType, "application/json"))
                }

            try {
                repository.listModelOptions("/repo")
                fail("expected an http error")
            } catch (error: ModelSelectionError) {
                assertEquals(ModelSelectionError.Http(404, body), error)
            }
        }

    @Test
    fun v1ConfigModel_isTheServerDefault() =
        runTest {
            val body =
                """{"providers":[{"id":"anthropic","name":"Anthropic","models":{
                  "a":{"id":"a","name":"A"},"b":{"id":"b","name":"B"}}}],"default":{"anthropic":"a"}}"""
            val repository =
                repository(configBody = """{"model":"anthropic/b"}""") {
                    respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                }

            val catalog = repository.listModelOptions("/repo")

            assertEquals("b", catalog.serverDefault?.modelId)
        }

    /** `GET /config` (the v1 config model) answers [configBody] and is left out of [handler]'s count. */
    private fun repository(
        configBody: String? = null,
        expectSuccess: Boolean = true,
        handler: MockRequestHandler,
    ): DefaultModelRepository {
        val json = Json { ignoreUnknownKeys = true }
        val engine =
            MockEngine { request ->
                if (request.url.encodedPath.endsWith("/config")) {
                    if (configBody == null) {
                        respond("{}", HttpStatusCode.NotFound)
                    } else {
                        respond(configBody, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                    }
                } else {
                    handler(this, request)
                }
            }
        val client =
            HttpClient(engine) {
                this.expectSuccess = expectSuccess
                install(ContentNegotiation) { json(json) }
            }
        return DefaultModelRepository(ModelsApi(client, json), ModelDomainAdapter())
    }
}
