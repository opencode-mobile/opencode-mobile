import Foundation

public nonisolated struct AgentDTO: Codable, Sendable {
    public let name: String
    public let description: String?
    public let mode: String
    public let hidden: Bool?
    /// The agent's configured model (`model: { modelID, providerID }`), if any.
    public let model: AgentModelDTO?
    /// The configured reasoning variant, set apart from `model` on v1.
    public let variant: String?

    public init(
        name: String,
        description: String?,
        mode: String,
        hidden: Bool?,
        model: AgentModelDTO? = nil,
        variant: String? = nil
    ) {
        self.name = name
        self.description = description
        self.mode = mode
        self.hidden = hidden
        self.model = model
        self.variant = variant
    }

    private enum CodingKeys: String, CodingKey {
        case name, description, mode, hidden, model, variant
    }

    /// An agent's model is optional detail: a shape the app does not know drops it, not the agent.
    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        name = try container.decode(String.self, forKey: .name)
        description = try container.decodeIfPresent(String.self, forKey: .description)
        mode = try container.decode(String.self, forKey: .mode)
        hidden = try container.decodeIfPresent(Bool.self, forKey: .hidden)
        model = try? container.decodeIfPresent(AgentModelDTO.self, forKey: .model)
        variant = try? container.decodeIfPresent(String.self, forKey: .variant)
    }
}

/// v1 `Agent.model`.
public nonisolated struct AgentModelDTO: Codable, Sendable, Equatable {
    public let modelID: String
    public let providerID: String

    public init(modelID: String, providerID: String) {
        self.modelID = modelID
        self.providerID = providerID
    }
}

public nonisolated struct V2AgentDTO: Decodable, Sendable {
    public let id: String
    public let description: String?
    public let mode: String
    public let hidden: Bool?
    /// `Model.Ref`: `{ id, providerID, variant? }`.
    public let model: V2ModelRefDTO?

    public init(
        id: String,
        description: String?,
        mode: String,
        hidden: Bool?,
        model: V2ModelRefDTO? = nil
    ) {
        self.id = id
        self.description = description
        self.mode = mode
        self.hidden = hidden
        self.model = model
    }

    private enum CodingKeys: String, CodingKey {
        case id, description, mode, hidden, model
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        id = try container.decode(String.self, forKey: .id)
        description = try container.decodeIfPresent(String.self, forKey: .description)
        mode = try container.decode(String.self, forKey: .mode)
        hidden = try container.decodeIfPresent(Bool.self, forKey: .hidden)
        model = try? container.decodeIfPresent(V2ModelRefDTO.self, forKey: .model)
    }
}
