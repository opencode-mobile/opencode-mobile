import Foundation

protocol AgentRepository: Sendable {
    func listSelectableAgents(directory: String?) async throws -> [SelectableAgent]
    func listMentionableAgents(directory: String?) async throws -> [MentionableAgent]
    /// Every visible agent with its configured default model (Settings › Agents).
    func listAgentModelDefaults(directory: String?) async throws -> [AgentModelDefault]
    /// Saves the agent's default model to the server's global config; nil clears it (v2).
    func setAgentModel(agentID: String, model: ModelReference?) async throws
}

extension AgentRepository {
    func listAgentModelDefaults(directory _: String?) async throws -> [AgentModelDefault] { [] }
    func setAgentModel(agentID _: String, model _: ModelReference?) async throws {
        throw AgentError.transport("unsupported")
    }
}

struct DefaultAgentRepository: AgentRepository, Sendable {
    private let api: AgentsAPIClient
    private let adapter: AgentDomainAdapter
    private let activeConnectionManager: ActiveConnectionManager?

    init(
        api: AgentsAPIClient,
        adapter: AgentDomainAdapter,
        activeConnectionManager: ActiveConnectionManager? = nil
    ) {
        self.api = api
        self.adapter = adapter
        self.activeConnectionManager = activeConnectionManager
    }

    func listSelectableAgents(directory: String?) async throws -> [SelectableAgent] {
        do {
            if await activeConnectionManager?.currentProtocolOrProbe() == .v2 {
                return try adapter.toSelectableAgents(await api.listAgentsV2(directory: directory))
            }
            return try adapter.toSelectableAgents(await api.listAgents(directory: directory))
        } catch {
            throw adapter.mapError(error)
        }
    }

    func listAgentModelDefaults(directory: String?) async throws -> [AgentModelDefault] {
        do {
            if await activeConnectionManager?.currentProtocolOrProbe() == .v2 {
                return try adapter.toAgentModelDefaults(await api.listAgentsV2(directory: directory))
            }
            return try adapter.toAgentModelDefaults(await api.listAgents(directory: directory))
        } catch {
            if error is CancellationError || Task.isCancelled { throw CancellationError() }
            throw adapter.mapError(error)
        }
    }

    func setAgentModel(agentID: String, model: ModelReference?) async throws {
        do {
            try await api.setAgentModelV2(agentID: agentID, model: model?.shortForm)
        } catch {
            if error is CancellationError || Task.isCancelled { throw CancellationError() }
            throw adapter.mapError(error)
        }
    }

    func listMentionableAgents(directory: String?) async throws -> [MentionableAgent] {
        do {
            if await activeConnectionManager?.currentProtocolOrProbe() == .v2 {
                return try adapter.toMentionableAgents(await api.listAgentsV2(directory: directory))
            }
            return try adapter.toMentionableAgents(await api.listAgents(directory: directory))
        } catch {
            throw adapter.mapError(error)
        }
    }
}
