import Foundation
import Testing
@testable import OpenCode_Mobile

/// Settings › Agents (#1278): defaults read on both protocols, saved only where the v2 contract
/// declares agent models on the config patch.
@MainActor
struct AgentsSettingsViewModelTests {
    private static let sonnet = ModelSelectionOption(
        providerID: "anthropic",
        providerName: "Anthropic",
        modelID: "claude-sonnet",
        modelName: "Claude Sonnet",
        variants: []
    )

    private func manager(_ serverProtocol: ServerProtocol, agentModelConfig: Bool = false) async -> ActiveConnectionManager {
        let manager = ActiveConnectionManager(connectionProbing: AgentsProbe(serverProtocol: serverProtocol, agentModelConfig: agentModelConfig))
        manager.apply(
            ConnectionProfile(baseURL: "http://127.0.0.1:4096/", username: "opencode", password: ""),
            serverProtocol: serverProtocol
        )
        _ = try? await manager.probeActive()
        return manager
    }

    private func model(
        repository: AgentsRepositoryStub,
        manager: ActiveConnectionManager
    ) -> AgentsSettingsViewModel {
        AgentsSettingsViewModel(
            agentRepository: repository,
            modelRepository: CatalogStub(catalog: ModelSelectionCatalog(options: [Self.sonnet], serverDefault: Self.sonnet)),
            activeConnectionManager: manager
        )
    }

    @Test func v1_listsDefaultsReadOnly() async {
        let repository = AgentsRepositoryStub(agents: [
            AgentModelDefault(id: "build", displayName: "Build", description: nil, isSubagent: false,
                              model: ModelReference(providerID: "anthropic", modelID: "claude-sonnet")),
            AgentModelDefault(id: "explore", displayName: "Explore", description: nil, isSubagent: true, model: nil),
        ])
        let viewModel = model(repository: repository, manager: await manager(.v1))

        await viewModel.load()

        #expect(viewModel.phase == .loaded)
        #expect(!viewModel.isEditable)
        #expect(viewModel.primaryAgents.map(\.id) == ["build"])
        #expect(viewModel.subagents.map(\.id) == ["explore"])
        #expect(viewModel.option(for: viewModel.primaryAgents[0].model) == Self.sonnet)

        await viewModel.setModel(nil, for: viewModel.primaryAgents[0])
        #expect(repository.saved.isEmpty)
    }

    @Test func v2WithContract_savesAndClearsTheDefault() async {
        let repository = AgentsRepositoryStub(agents: [
            AgentModelDefault(id: "build", displayName: "Build", description: nil, isSubagent: false, model: nil),
        ])
        let viewModel = model(repository: repository, manager: await manager(.v2, agentModelConfig: true))
        await viewModel.load()
        #expect(viewModel.isEditable)

        await viewModel.setModel(Self.sonnet, for: viewModel.agents[0])

        #expect(repository.saved == [SavedModel(agentID: "build", model: ModelReference(providerID: "anthropic", modelID: "claude-sonnet"))])
        #expect(viewModel.message == .saved(agentName: "Build"))
        #expect(viewModel.agents[0].model?.modelID == "claude-sonnet")

        // Choosing what the agent already runs sends nothing.
        await viewModel.setModel(Self.sonnet, for: viewModel.agents[0])
        #expect(repository.saved.count == 1)

        await viewModel.setModel(nil, for: viewModel.agents[0])
        #expect(repository.saved.last == SavedModel(agentID: "build", model: nil))
    }

    @Test func v2WithoutContract_staysReadOnly() async {
        let viewModel = model(repository: AgentsRepositoryStub(agents: []), manager: await manager(.v2))
        await viewModel.load()
        #expect(!viewModel.isEditable)
    }

    @Test func failedSave_reportsAndKeepsTheDefault() async {
        let repository = AgentsRepositoryStub(agents: [
            AgentModelDefault(id: "build", displayName: "Build", description: nil, isSubagent: false, model: nil),
        ])
        repository.failSave = true
        let viewModel = model(repository: repository, manager: await manager(.v2, agentModelConfig: true))
        await viewModel.load()

        await viewModel.setModel(Self.sonnet, for: viewModel.agents[0])

        #expect(viewModel.message == .saveFailed)
        #expect(viewModel.agents[0].model == nil)
        #expect(viewModel.savingAgentID == nil)
    }
}

private struct AgentsProbe: ConnectionProbing {
    let serverProtocol: ServerProtocol
    let agentModelConfig: Bool

    func probe(connection _: ServerConnection) async throws -> ServerProtocol { serverProtocol }

    func probeV2Features(connection _: ServerConnection) async throws -> V2ServerFeatures {
        V2ServerFeatures(agentModelConfig: agentModelConfig)
    }
}

private struct SavedModel: Equatable {
    let agentID: String
    let model: ModelReference?
}

private final class AgentsRepositoryStub: AgentRepository, @unchecked Sendable {
    var agents: [AgentModelDefault]
    var saved: [SavedModel] = []
    var failSave = false

    init(agents: [AgentModelDefault]) {
        self.agents = agents
    }

    func listSelectableAgents(directory _: String?) async throws -> [SelectableAgent] { [] }
    func listMentionableAgents(directory _: String?) async throws -> [MentionableAgent] { [] }
    func listAgentModelDefaults(directory _: String?) async throws -> [AgentModelDefault] { agents }

    func setAgentModel(agentID: String, model: ModelReference?) async throws {
        if failSave { throw AgentError.http(statusCode: 500, message: nil) }
        saved.append(SavedModel(agentID: agentID, model: model))
        if let index = agents.firstIndex(where: { $0.id == agentID }) {
            let agent = agents[index]
            agents[index] = AgentModelDefault(
                id: agent.id,
                displayName: agent.displayName,
                description: agent.description,
                isSubagent: agent.isSubagent,
                model: model
            )
        }
    }
}

private struct CatalogStub: ModelRepository {
    let catalog: ModelSelectionCatalog

    func listModelOptions(directory _: String?) async throws -> ModelSelectionCatalog { catalog }
}
