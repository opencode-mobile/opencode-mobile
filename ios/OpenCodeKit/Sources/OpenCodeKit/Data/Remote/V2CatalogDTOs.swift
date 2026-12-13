import Foundation

public nonisolated struct V2CommandDTO: Decodable, Sendable {
    public let name: String
    public let template: String?
    public let description: String?
    public let agent: String?
    public let source: String?
    public let subtask: Bool?

    private enum CodingKeys: String, CodingKey {
        case name, template, description, agent, source, subtask
    }

    public init(
        name: String,
        template: String? = nil,
        description: String? = nil,
        agent: String? = nil,
        source: String? = nil,
        subtask: Bool? = nil
    ) {
        self.name = name
        self.template = template
        self.description = description
        self.agent = agent
        self.source = source
        self.subtask = subtask
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        name = try container.decode(String.self, forKey: .name)
        template = try? container.decode(String.self, forKey: .template)
        description = try container.decodeIfPresent(String.self, forKey: .description)
        agent = try container.decodeIfPresent(String.self, forKey: .agent)
        source = try container.decodeIfPresent(String.self, forKey: .source)
        subtask = try container.decodeIfPresent(Bool.self, forKey: .subtask)
    }
}

public nonisolated struct V2SkillDTO: Decodable, Sendable {
    public let id: String?
    public let name: String
    public let description: String?
    public let slash: Bool?
    public let location: String?
    public let path: String?
    public let content: String?

    public init(
        id: String? = nil,
        name: String,
        description: String? = nil,
        slash: Bool? = nil,
        location: String? = nil,
        path: String? = nil,
        content: String? = nil
    ) {
        self.id = id
        self.name = name
        self.description = description
        self.slash = slash
        self.location = location
        self.path = path
        self.content = content
    }
}

public nonisolated struct V2ProviderInfoDTO: Decodable, Sendable {
    public let id: String
    public let name: String?
    public let disabled: Bool?

    public init(
        id: String,
        name: String?,
        disabled: Bool?
    ) {
        self.id = id
        self.name = name
        self.disabled = disabled
    }
}

public nonisolated struct V2ModelInfoDTO: Decodable, Sendable {
    public let id: String
    public let modelID: String?
    public let providerID: String
    public let name: String?
    public let enabled: Bool?
    public let status: String?
    public let variants: [V2ModelVariantDTO]
    public let capabilities: V2ModelCapabilitiesDTO?
    public let limit: V2ModelLimitDTO?
    public let family: String?
    /// `time.released` in epoch milliseconds; 0 means no date.
    public let releasedAtEpochMs: Double?
    /// Price tiers; the untiered entry is the base price.
    public let cost: [V2ModelCostDTO]
    public let experimental: ModelExperimentalDTO?

    private enum CodingKeys: String, CodingKey {
        case id
        case modelID
        case providerID
        case name
        case enabled
        case status
        case variants
        case capabilities
        case limit
        case family
        case time
        case cost
        case experimental
    }

    private struct TimeDTO: Decodable {
        let released: Double?
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        id = try container.decode(String.self, forKey: .id)
        modelID = try container.decodeIfPresent(String.self, forKey: .modelID)
        providerID = try container.decode(String.self, forKey: .providerID)
        name = try container.decodeIfPresent(String.self, forKey: .name)
        enabled = try container.decodeIfPresent(Bool.self, forKey: .enabled)
        status = try container.decodeIfPresent(String.self, forKey: .status)
        variants = try container.decodeIfPresent([V2ModelVariantDTO].self, forKey: .variants) ?? []
        capabilities = try container.decodeIfPresent(V2ModelCapabilitiesDTO.self, forKey: .capabilities)
        limit = try container.decodeIfPresent(V2ModelLimitDTO.self, forKey: .limit)
        family = try? container.decodeIfPresent(String.self, forKey: .family)
        releasedAtEpochMs = (try? container.decodeIfPresent(TimeDTO.self, forKey: .time))?.released
        cost = (try? container.decodeIfPresent([V2ModelCostDTO].self, forKey: .cost)) ?? []
        experimental = try? container.decodeIfPresent(ModelExperimentalDTO.self, forKey: .experimental)
    }
}

/// `Model.Cost`: USD per million tokens. `tier` marks a context-size tier.
public nonisolated struct V2ModelCostDTO: Decodable, Sendable, Equatable {
    public let input: Double?
    public let output: Double?
    public let hasTier: Bool

    private enum CodingKeys: String, CodingKey {
        case input, output, tier
    }

    public init(input: Double?, output: Double?, hasTier: Bool = false) {
        self.input = input
        self.output = output
        self.hasTier = hasTier
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        input = try? container.decodeIfPresent(Double.self, forKey: .input)
        output = try? container.decodeIfPresent(Double.self, forKey: .output)
        hasTier = container.contains(.tier) && !((try? container.decodeNil(forKey: .tier)) ?? true)
    }
}

public nonisolated struct V2ModelVariantDTO: Decodable, Sendable {
    public let id: String?

    public init(
        id: String?
    ) {
        self.id = id
    }
}

public nonisolated struct V2ModelCapabilitiesDTO: Decodable, Sendable {
    public let tools: Bool?
    public let input: [String]

    private enum CodingKeys: String, CodingKey {
        case tools
        case input
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        tools = try container.decodeIfPresent(Bool.self, forKey: .tools)
        input = try container.decodeIfPresent([String].self, forKey: .input) ?? []
    }
}

public nonisolated struct V2ModelLimitDTO: Decodable, Sendable {
    public let context: Int64?
    public let output: Int64?

    public init(
        context: Int64?,
        output: Int64?
    ) {
        self.context = context
        self.output = output
    }
}
