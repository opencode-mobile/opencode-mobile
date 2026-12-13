import Foundation

struct AgentDomainAdapter: Sendable {
    func toSelectableAgents(_ dtos: [AgentDTO]) -> [SelectableAgent] {
        dtos.compactMap { dto in
            selectableAgent(
                id: dto.name,
                mode: dto.mode,
                hidden: dto.hidden,
                description: dto.description,
                model: modelReference(dto)
            )
        }
    }

    func toSelectableAgents(_ dtos: [V2AgentDTO]) -> [SelectableAgent] {
        dtos.compactMap { dto in
            selectableAgent(
                id: dto.id,
                mode: dto.mode,
                hidden: dto.hidden,
                description: dto.description,
                model: modelReference(dto.model)
            )
        }
    }

    func toAgentModelDefaults(_ dtos: [AgentDTO]) -> [AgentModelDefault] {
        dtos.compactMap { dto in
            agentModelDefault(
                id: dto.name,
                mode: dto.mode,
                hidden: dto.hidden,
                description: dto.description,
                model: modelReference(dto)
            )
        }
    }

    func toAgentModelDefaults(_ dtos: [V2AgentDTO]) -> [AgentModelDefault] {
        dtos.compactMap { dto in
            agentModelDefault(
                id: dto.id,
                mode: dto.mode,
                hidden: dto.hidden,
                description: dto.description,
                model: modelReference(dto.model)
            )
        }
    }

    /// v1: `model: { modelID, providerID }` plus a separate `variant`.
    func modelReference(_ dto: AgentDTO) -> ModelReference? {
        guard let model = dto.model, !model.modelID.isEmpty, !model.providerID.isEmpty else { return nil }
        return ModelReference(providerID: model.providerID, modelID: model.modelID, variant: normalizedVariant(dto.variant))
    }

    /// v2: `Model.Ref` `{ id, providerID, variant? }`.
    func modelReference(_ dto: V2ModelRefDTO?) -> ModelReference? {
        guard let dto, let id = dto.id, !id.isEmpty, let provider = dto.providerID, !provider.isEmpty else { return nil }
        return ModelReference(providerID: provider, modelID: id, variant: normalizedVariant(dto.variant))
    }

    /// `""` and the server's `"default"` both mean no variant.
    private func normalizedVariant(_ variant: String?) -> String? {
        guard let variant, !variant.isEmpty, variant != ModelVariants.serverDefault else { return nil }
        return variant
    }

    private func agentModelDefault(
        id: String,
        mode: String,
        hidden: Bool?,
        description: String?,
        model: ModelReference?
    ) -> AgentModelDefault? {
        if hidden == true { return nil }
        let normalized = mode.lowercased()
        return AgentModelDefault(
            id: id,
            displayName: SelectableAgent.displayName(for: id),
            description: description?.trimmingCharacters(in: .whitespacesAndNewlines).nilIfEmpty,
            isSubagent: normalized == "subagent",
            model: model
        )
    }

    func toMentionableAgents(_ dtos: [AgentDTO]) -> [MentionableAgent] {
        dtos.compactMap { dto in
            if dto.mode.lowercased() == "primary" { return nil }
            if dto.hidden == true { return nil }
            return MentionableAgent(
                name: dto.name,
                description: dto.description?.trimmingCharacters(in: .whitespacesAndNewlines).nilIfEmpty
            )
        }
    }

    func toMentionableAgents(_ dtos: [V2AgentDTO]) -> [MentionableAgent] {
        dtos.compactMap { dto in
            if dto.mode.lowercased() == "primary" { return nil }
            if dto.hidden == true { return nil }
            return MentionableAgent(
                name: dto.id,
                description: dto.description?.trimmingCharacters(in: .whitespacesAndNewlines).nilIfEmpty
            )
        }
    }

    func mapError(_ error: Error) -> AgentError {
        if let agentError = error as? AgentError {
            return agentError
        }
        if let apiError = error as? AgentsAPIError {
            switch apiError {
            case .invalidResponse, .noActiveConnection:
                return .transport("Invalid response")
            case let .httpStatus(code, message):
                return .http(statusCode: code, message: message)
            }
        }
        if error is DecodingError {
            return .decoding(error.localizedDescription)
        }
        return .transport(error.localizedDescription)
    }

    private func selectableAgent(
        id: String,
        mode: String,
        hidden: Bool?,
        description: String?,
        model: ModelReference?
    ) -> SelectableAgent? {
        let normalized = mode.lowercased()
        guard normalized == "primary" || normalized == "all" else { return nil }
        if hidden == true { return nil }
        return SelectableAgent(
            id: id,
            displayName: SelectableAgent.displayName(for: id),
            description: description?.trimmingCharacters(in: .whitespacesAndNewlines).nilIfEmpty,
            model: model
        )
    }
}

private extension String {
    var nilIfEmpty: String? {
        isEmpty ? nil : self
    }
}
