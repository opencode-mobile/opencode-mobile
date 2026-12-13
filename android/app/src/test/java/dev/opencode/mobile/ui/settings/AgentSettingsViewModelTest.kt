package dev.opencode.mobile.ui.settings

import dev.opencode.mobile.domain.agent.AgentKind
import dev.opencode.mobile.domain.agent.AgentModelRef
import dev.opencode.mobile.domain.agent.AgentRepository
import dev.opencode.mobile.domain.agent.ConfigurableAgent
import dev.opencode.mobile.domain.agent.MentionableAgent
import dev.opencode.mobile.domain.agent.SelectableAgent
import dev.opencode.mobile.domain.connection.ConnectionProbing
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.connection.ConnectionProfileStore
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.connection.V2ServerFeatures
import dev.opencode.mobile.domain.model.ModelCatalogStore
import dev.opencode.mobile.domain.model.ModelRepository
import dev.opencode.mobile.domain.model.ModelSelectionCatalog
import dev.opencode.mobile.domain.model.ModelSelectionOption
import dev.opencode.mobile.network.ActiveConnectionManager
import dev.opencode.mobile.network.ServerConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AgentSettingsViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    private val sonnet = ModelSelectionOption("anthropic", "Anthropic", "sonnet", "Sonnet")
    private val gpt = ModelSelectionOption("openai", "OpenAI", "gpt-5.5", "GPT-5.5", variants = listOf("high"))

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun v2WithTheConfigRoute_savesTheAgentsModel() =
        runTest(dispatcher) {
            val agents = FakeAgents()
            val viewModel = viewModel(agents, ServerProtocol.V2, editable = true)

            viewModel.refresh()
            advanceUntilIdle()
            val state = viewModel.state.value
            assertEquals(AgentSettingsPhase.Loaded, state.phase)
            assertTrue(state.canEdit)
            assertEquals(listOf("build", "plan"), state.primary.map { it.id })
            assertEquals(listOf("explore"), state.subagents.map { it.id })
            assertEquals(gpt, state.rows.first { it.id == "plan" }.model)

            viewModel.saveModel("build", gpt)
            advanceUntilIdle()
            assertEquals(listOf("build" to AgentModelRef("openai", "gpt-5.5")), agents.saved)
            assertEquals(AgentModelRef("openai", "gpt-5.5"), viewModel.state.value.rows.first { it.id == "build" }.agent.model)
            assertNull(viewModel.state.value.savingAgentId)

            // Null clears the agent's model, so it follows the session default again.
            viewModel.saveModel("plan", null)
            advanceUntilIdle()
            assertEquals("plan" to null, agents.saved.last())
        }

    @Test
    fun v1_isReadOnly_andSavingIsSkipped() =
        runTest(dispatcher) {
            val agents = FakeAgents()
            val viewModel = viewModel(agents, ServerProtocol.V1, editable = false)

            viewModel.refresh()
            advanceUntilIdle()
            assertFalse(viewModel.state.value.canEdit)

            viewModel.saveModel("build", gpt)
            advanceUntilIdle()
            assertTrue(agents.saved.isEmpty())
        }

    @Test
    fun unchangedModel_isNotSavedAgain() =
        runTest(dispatcher) {
            val agents = FakeAgents()
            val viewModel = viewModel(agents, ServerProtocol.V2, editable = true)
            viewModel.refresh()
            advanceUntilIdle()

            viewModel.saveModel("plan", gpt)
            advanceUntilIdle()
            assertTrue(agents.saved.isEmpty())
        }

    private suspend fun viewModel(
        agents: FakeAgents,
        protocol: ServerProtocol,
        editable: Boolean,
    ): AgentSettingsViewModel {
        val probing =
            object : ConnectionProbing {
                override suspend fun probe(connection: ServerConnection): ServerProtocol = protocol

                override suspend fun probeV2Features(connection: ServerConnection): V2ServerFeatures =
                    V2ServerFeatures(agentModelConfig = editable)
            }
        val manager = ActiveConnectionManager(FakeProfileStore(), probing)
        manager.applyProfile(ConnectionProfile(baseUrl = "http://127.0.0.1:4096/", username = "opencode", id = "p1"), protocol)
        manager.probeActive()
        val catalogStore =
            ModelCatalogStore(
                modelRepository =
                    object : ModelRepository {
                        override suspend fun listModelOptions(directory: String?) = ModelSelectionCatalog(listOf(sonnet, gpt), sonnet)
                    },
                agentRepository = agents,
                currentProfile = manager::currentProfile,
                scope = CoroutineScope(SupervisorJob() + dispatcher),
            )
        return AgentSettingsViewModel(agents, catalogStore, manager).apply { ioDispatcher = dispatcher }
    }

    private class FakeAgents : AgentRepository {
        val saved = mutableListOf<Pair<String, AgentModelRef?>>()

        override suspend fun listSelectableAgents(directory: String?): List<SelectableAgent> = emptyList()

        override suspend fun listMentionableAgents(directory: String?): List<MentionableAgent> = emptyList()

        override suspend fun listConfigurableAgents(directory: String?): List<ConfigurableAgent> =
            listOf(
                ConfigurableAgent("build", "Build", null, AgentKind.Primary, null),
                ConfigurableAgent("plan", "Plan", null, AgentKind.Primary, AgentModelRef("openai", "gpt-5.5", "high")),
                ConfigurableAgent("explore", "Explore", null, AgentKind.Subagent, null),
            )

        override suspend fun setAgentModel(
            agentId: String,
            model: AgentModelRef?,
        ) {
            saved += agentId to model
        }
    }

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
}
