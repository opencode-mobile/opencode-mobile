package dev.opencode.mobile.domain.agent

import dev.opencode.mobile.data.remote.AgentsApi
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.connection.ConnectionProfileStore
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.network.ActiveConnectionManager
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentProtocolRepositoryTest {
    @Test
    fun v2ListAgents_mapsIdAndFiltersPrimary() =
        runTest {
            val requests = mutableListOf<HttpRequestData>()
            val client =
                testClient { request ->
                    requests += request
                    respondJson(
                        """
                        {"data":[
                          {"id":"build","mode":"primary","hidden":false,"description":"Primary"},
                          {"id":"explore","mode":"subagent","hidden":false,"description":"Explorer"}
                        ]}
                        """.trimIndent(),
                    )
                }
            val repository =
                DefaultAgentRepository(
                    AgentsApi(client),
                    AgentDomainAdapter(),
                    activeConnectionManager = manager(ServerProtocol.V2),
                )

            val agents = repository.listMentionableAgents("/repo")

            assertEquals(listOf("explore"), agents.map { it.name })
            assertEquals("Explorer", agents.single().description)
            assertTrue(
                requests
                    .single()
                    .url.encodedPath
                    .contains("/api/agent"),
            )
            assertEquals("/repo", requests.single().url.parameters["location[directory]"])
        }

    @Test
    fun v2ListSelectableAgents_mapsIdAndKeepsPrimary() =
        runTest {
            val requests = mutableListOf<HttpRequestData>()
            val client =
                testClient { request ->
                    requests += request
                    respondJson(
                        """
                        {"data":[
                          {"id":"build","mode":"primary","hidden":false,"description":"Primary"},
                          {"id":"review","mode":"all","hidden":false,"description":"Reviews work"},
                          {"id":"title","mode":"primary","hidden":true,"description":"Hidden"},
                          {"id":"explore","mode":"subagent","hidden":false,"description":"Explorer"}
                        ]}
                        """.trimIndent(),
                    )
                }
            val repository =
                DefaultAgentRepository(
                    AgentsApi(client),
                    AgentDomainAdapter(),
                    activeConnectionManager = manager(ServerProtocol.V2),
                )

            val agents = repository.listSelectableAgents("/repo")

            assertEquals(listOf("build", "review"), agents.map { it.id })
            assertEquals(listOf("Build", "Review"), agents.map { it.displayName })
            assertTrue(
                requests
                    .single()
                    .url.encodedPath
                    .contains("/api/agent"),
            )
            assertEquals("/repo", requests.single().url.parameters["location[directory]"])
        }

    @Test
    fun agentsCarryTheirConfiguredModel_onBothProtocols() =
        runTest {
            val v2 =
                DefaultAgentRepository(
                    AgentsApi(
                        testClient {
                            respondJson(
                                """
                                {"data":[
                                  {"id":"build","mode":"primary","hidden":false},
                                  {"id":"plan","mode":"primary","hidden":false,"model":{"id":"gpt-5.5","providerID":"openai","variant":"high"}},
                                  {"id":"explore","mode":"subagent","hidden":false,"model":{"id":"haiku","providerID":"anthropic"}},
                                  {"id":"title","mode":"subagent","hidden":true}
                                ]}
                                """.trimIndent(),
                            )
                        },
                    ),
                    AgentDomainAdapter(),
                    activeConnectionManager = manager(ServerProtocol.V2),
                )
            val v1 =
                DefaultAgentRepository(
                    AgentsApi(
                        testClient {
                            respondJson(
                                """
                                [
                                  {"name":"build","mode":"primary","permission":[],"options":{}},
                                  {"name":"plan","mode":"primary","model":{"modelID":"gpt-5.5","providerID":"openai"},"variant":"high",
                                   "permission":[],"options":{}}
                                ]
                                """.trimIndent(),
                            )
                        },
                    ),
                    AgentDomainAdapter(),
                    activeConnectionManager = manager(ServerProtocol.V1),
                )

            val expected = AgentModelRef("openai", "gpt-5.5", "high")
            assertEquals(listOf(null, expected), v2.listSelectableAgents("/repo").map { it.model })
            assertEquals(listOf(null, expected), v1.listSelectableAgents("/repo").map { it.model })
            val configurable = v2.listConfigurableAgents(null)
            assertEquals(listOf("build", "plan", "explore"), configurable.map { it.id })
            assertEquals(AgentKind.Subagent, configurable.last().kind)
            assertEquals(AgentModelRef("anthropic", "haiku"), configurable.last().model)
        }

    @Test
    fun setAgentModelV2_patchesTheGlobalConfig() =
        runTest {
            val requests = mutableListOf<HttpRequestData>()
            val api =
                AgentsApi(
                    testClient { request ->
                        requests += request
                        respond("", HttpStatusCode.NoContent)
                    },
                )

            api.setAgentModelV2("plan", "openai/gpt-5.5#high")
            api.setAgentModelV2("plan", null)

            assertEquals("PATCH", requests.first().method.value)
            assertTrue(requests.first().url.encodedPath.endsWith("/api/experimental/config"))
            assertEquals(
                """{"agents":{"plan":{"model":"openai/gpt-5.5#high"}}}""",
                (requests[0].body as io.ktor.http.content.TextContent).text,
            )
            assertEquals("""{"agents":{"plan":{"model":null}}}""", (requests[1].body as io.ktor.http.content.TextContent).text)
        }

    @Test
    fun setAgentModel_isUnsupportedOnV1() =
        runTest {
            val repository =
                DefaultAgentRepository(
                    AgentsApi(testClient { respond("", HttpStatusCode.NoContent) }),
                    AgentDomainAdapter(),
                    activeConnectionManager = manager(ServerProtocol.V1),
                )

            try {
                repository.setAgentModel("plan", AgentModelRef("openai", "gpt-5.5"))
                org.junit.Assert.fail("expected Unsupported")
            } catch (error: AgentError) {
                assertEquals(AgentError.Unsupported, error)
            }
        }

    private suspend fun manager(protocol: ServerProtocol): ActiveConnectionManager {
        val manager = ActiveConnectionManager(FakeProfileStore())
        manager.applyProfile(
            ConnectionProfile(baseUrl = "http://127.0.0.1:4096/", username = "opencode", password = ""),
            serverProtocol = protocol,
        )
        return manager
    }

    private fun testClient(handler: MockRequestHandler): HttpClient =
        HttpClient(MockEngine(handler)) {
            expectSuccess = false
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
}

private fun io.ktor.client.engine.mock.MockRequestHandleScope.respondJson(content: String) =
    respond(
        content = content,
        status = HttpStatusCode.OK,
        headers = headersOf(HttpHeaders.ContentType, "application/json"),
    )

private class FakeProfileStore : ConnectionProfileStore {
    private var profile: ConnectionProfile? = null

    override suspend fun activeProfile(): ConnectionProfile? = profile

    override suspend fun saveProfile(profile: ConnectionProfile) {
        this.profile = profile
    }

    override suspend fun addedWorktrees(serverBaseUrl: String): List<String> = emptyList()

    override suspend fun addWorktree(
        serverBaseUrl: String,
        worktree: String,
    ) {}

    override suspend fun removeWorktree(
        serverBaseUrl: String,
        worktree: String,
    ) {}

    override suspend fun setAddedWorktrees(
        serverBaseUrl: String,
        worktrees: List<String>,
    ) {}

    override suspend fun clearAll() {
        profile = null
    }
}
