import FactoryKit
import Foundation
import Observation

/// Settings › Agents (#1278): the active server's agents and the default model each runs.
/// On v2 servers whose config takes agent models, a default can be changed; otherwise the
/// defaults are read-only.
@MainActor
@Observable
final class AgentsSettingsViewModel {
    enum Phase: Equatable {
        case idle
        case loading
        case loaded
        case noServer
        case failed
    }

    enum Message: Equatable {
        case saved(agentName: String)
        case saveFailed
    }

    private(set) var phase: Phase = .idle
    private(set) var agents: [AgentModelDefault] = []
    /// Models the server lists, for names and for choosing a default.
    private(set) var catalog: ModelSelectionCatalog?
    /// Defaults can be saved to the server (v2 with config agent models).
    private(set) var isEditable = false
    private(set) var savingAgentID: String?
    private(set) var message: Message?

    @ObservationIgnored private let agentRepository: any AgentRepository
    @ObservationIgnored private let modelRepository: any ModelRepository
    @ObservationIgnored private let activeConnectionManager: ActiveConnectionManager
    @ObservationIgnored private let onSaved: () -> Void

    init(
        agentRepository: any AgentRepository,
        modelRepository: any ModelRepository,
        activeConnectionManager: ActiveConnectionManager,
        onSaved: @escaping () -> Void = {}
    ) {
        self.agentRepository = agentRepository
        self.modelRepository = modelRepository
        self.activeConnectionManager = activeConnectionManager
        self.onSaved = onSaved
    }

    static func live() -> AgentsSettingsViewModel {
        AgentsSettingsViewModel(
            agentRepository: Container.shared.agentRepository(),
            modelRepository: Container.shared.modelRepository(),
            activeConnectionManager: Container.shared.activeConnectionManager(),
            // Open chats and new ones read the agent's new model on their next agent load.
            onSaved: { Container.shared.modelCatalogStore().forgetSelectableAgents() }
        )
    }

    var primaryAgents: [AgentModelDefault] { agents.filter { !$0.isSubagent } }
    var subagents: [AgentModelDefault] { agents.filter(\.isSubagent) }

    func loadIfNeeded() async {
        guard phase == .idle else { return }
        await load()
    }

    func load() async {
        guard activeConnectionManager.currentProfile() != nil else {
            phase = .noServer
            DiagnosticLog.info(.chat, "agent.model.capability skipped reason=no-server")
            return
        }
        phase = agents.isEmpty ? .loading : phase
        let serverProtocol = await activeConnectionManager.currentProtocolOrProbe()
        let editable = serverProtocol == .v2 && activeConnectionManager.capabilities.supportsAgentModelConfig
        isEditable = editable
        let reason = editable ? "supported" : serverProtocol == .v1 ? "v1" : "undeclared"
        DiagnosticLog.info(
            .chat,
            "agent.model.capability protocol=\(serverProtocol.wireValue) version=\(activeConnectionManager.serverVersion ?? "-") "
                + "editable=\(editable ? 1 : 0) reason=\(reason)"
        )
        do {
            async let agentsLoad = agentRepository.listAgentModelDefaults(directory: nil)
            async let catalogLoad = try? modelRepository.listModelOptions(directory: nil)
            let (loadedAgents, loadedCatalog) = try await (agentsLoad, catalogLoad)
            agents = loadedAgents
            if let loadedCatalog, !loadedCatalog.isEmpty { catalog = loadedCatalog }
            phase = .loaded
            DiagnosticLog.info(
                .chat,
                "agent.model.list success agents=\(loadedAgents.count) configured=\(loadedAgents.filter { $0.model != nil }.count)"
            )
        } catch is CancellationError {
            DiagnosticLog.info(.chat, "agent.model.list cancelled")
        } catch {
            if agents.isEmpty { phase = .failed }
            DiagnosticLog.warning(.chat, "agent.model.list failed", error: error)
        }
    }

    /// The catalog's model for `reference`, if listed.
    func option(for reference: ModelReference?) -> ModelSelectionOption? {
        guard let reference else { return nil }
        return catalog?.option(providerID: reference.providerID, modelID: reference.modelID)
    }

    /// Saves `option` as the agent's default, or clears it with nil (session default). A model
    /// chosen here keeps the agent's variant when the new model has it.
    func setModel(_ option: ModelSelectionOption?, for agent: AgentModelDefault) async {
        let target = option.map { "\($0.providerID)/\($0.modelID)" } ?? "default"
        let current = agent.model.map { "\($0.providerID)/\($0.modelID)" } ?? "default"
        if !isEditable { return logSkipped(agent.id, target, "unsupported") }
        if savingAgentID != nil { return logSkipped(agent.id, target, "in-flight") }
        if target == current { return logSkipped(agent.id, target, "unchanged") }
        let variant = agent.model?.variant.flatMap { variant in option?.variants.contains(variant) == true ? variant : nil }
        let reference = option.map { ModelReference(providerID: $0.providerID, modelID: $0.modelID, variant: variant) }
        DiagnosticLog.info(.chat, "agent.model.save start agent=\(agent.id) model=\(target)")
        savingAgentID = agent.id
        defer { savingAgentID = nil }
        do {
            try await agentRepository.setAgentModel(agentID: agent.id, model: reference)
            DiagnosticLog.info(.chat, "agent.model.save success agent=\(agent.id) model=\(target)")
            if let index = agents.firstIndex(where: { $0.id == agent.id }) {
                let saved = agents[index]
                agents[index] = AgentModelDefault(
                    id: saved.id,
                    displayName: saved.displayName,
                    description: saved.description,
                    isSubagent: saved.isSubagent,
                    model: reference
                )
            }
            message = .saved(agentName: agent.displayName)
            onSaved()
        } catch is CancellationError {
            DiagnosticLog.info(.chat, "agent.model.save cancelled agent=\(agent.id)")
        } catch {
            let outcome = if case let AgentError.http(status, _) = error { "rejected status=\(status)" } else { "failed" }
            DiagnosticLog.warning(.chat, "agent.model.save \(outcome) agent=\(agent.id)", error: error)
            message = .saveFailed
        }
    }

    private func logSkipped(_ agentID: String, _ target: String, _ reason: String) {
        DiagnosticLog.info(.chat, "agent.model.save skipped agent=\(agentID) model=\(target) reason=\(reason)")
    }

    func dismissMessage() {
        message = nil
    }
}
