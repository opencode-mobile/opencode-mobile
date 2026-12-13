import Foundation

public struct ConfigProvidersResponseDTO: Codable, Sendable {
    public let providers: [ProviderDTO]
    public let `default`: [String: String]

    public init(
        providers: [ProviderDTO],
        `default`: [String: String]
    ) {
        self.providers = providers
        self.default = `default`
    }
}

public struct ProviderDTO: Codable, Sendable {
    public let id: String
    public let name: String?
    public let models: [String: ProviderModelDTO]

    public init(
        id: String,
        name: String?,
        models: [String: ProviderModelDTO]
    ) {
        self.id = id
        self.name = name
        self.models = models
    }
}

public struct ProviderModelDTO: Codable, Sendable {
    public let id: String?
    public let name: String?
    public let status: String?
    public let disabled: Bool?
    public let variants: [String: JSONValueDTO]?
    public let limit: ProviderModelLimitDTO?
    public let capabilities: ProviderModelCapabilitiesDTO?
    /// Groups versions of one model ("claude-opus"); drives the default visible list.
    public let family: String?
    /// `YYYY-MM-DD`; empty or missing when the server has no date.
    public let releaseDate: String?
    public let cost: ProviderModelCostDTO?
    /// `experimental.speed`: this model is another model served at a different speed.
    public let experimental: ModelExperimentalDTO?

    private enum CodingKeys: String, CodingKey {
        case id, name, status, disabled, variants, limit, capabilities, family, cost, experimental
        case releaseDate = "release_date"
    }

    public init(
        id: String?,
        name: String?,
        status: String?,
        disabled: Bool?,
        variants: [String: JSONValueDTO]?,
        limit: ProviderModelLimitDTO?,
        capabilities: ProviderModelCapabilitiesDTO?,
        family: String? = nil,
        releaseDate: String? = nil,
        cost: ProviderModelCostDTO? = nil,
        experimental: ModelExperimentalDTO? = nil
    ) {
        self.id = id
        self.name = name
        self.status = status
        self.disabled = disabled
        self.variants = variants
        self.limit = limit
        self.capabilities = capabilities
        self.family = family
        self.releaseDate = releaseDate
        self.cost = cost
        self.experimental = experimental
    }

    /// The display fields added for the picker are optional: a shape the app does not know
    /// leaves them out instead of failing the whole catalog.
    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        id = try container.decodeIfPresent(String.self, forKey: .id)
        name = try container.decodeIfPresent(String.self, forKey: .name)
        status = try container.decodeIfPresent(String.self, forKey: .status)
        disabled = try container.decodeIfPresent(Bool.self, forKey: .disabled)
        variants = try container.decodeIfPresent([String: JSONValueDTO].self, forKey: .variants)
        limit = try container.decodeIfPresent(ProviderModelLimitDTO.self, forKey: .limit)
        capabilities = try container.decodeIfPresent(ProviderModelCapabilitiesDTO.self, forKey: .capabilities)
        family = try? container.decodeIfPresent(String.self, forKey: .family)
        releaseDate = try? container.decodeIfPresent(String.self, forKey: .releaseDate)
        cost = try? container.decodeIfPresent(ProviderModelCostDTO.self, forKey: .cost)
        experimental = try? container.decodeIfPresent(ModelExperimentalDTO.self, forKey: .experimental)
    }
}

/// v1 prices in USD per million tokens.
public struct ProviderModelCostDTO: Codable, Sendable, Equatable {
    public let input: Double?
    public let output: Double?

    public init(input: Double?, output: Double?) {
        self.input = input
        self.output = output
    }
}

public nonisolated struct ModelExperimentalDTO: Codable, Sendable, Equatable {
    public let speed: ModelSpeedDTO?

    public init(speed: ModelSpeedDTO?) {
        self.speed = speed
    }

    public init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        speed = try? container.decodeIfPresent(ModelSpeedDTO.self, forKey: .speed)
    }

    private enum CodingKeys: String, CodingKey {
        case speed
    }
}

/// `Model.Speed`: `base` is the same provider's model at standard speed, `id` the speed's
/// name ("fast", "flex"), `faster` whether it is faster than standard.
public nonisolated struct ModelSpeedDTO: Codable, Sendable, Equatable {
    public let base: String?
    public let id: String?
    public let faster: Bool?

    public init(base: String?, id: String?, faster: Bool?) {
        self.base = base
        self.id = id
        self.faster = faster
    }
}

public struct ProviderModelCapabilitiesDTO: Codable, Sendable {
    public let attachment: Bool?
    public let input: ProviderModelInputCapabilitiesDTO?

    public init(
        attachment: Bool?,
        input: ProviderModelInputCapabilitiesDTO?
    ) {
        self.attachment = attachment
        self.input = input
    }
}

public struct ProviderModelInputCapabilitiesDTO: Codable, Sendable {
    public let text: Bool?
    public let audio: Bool?
    public let image: Bool?
    public let video: Bool?
    public let pdf: Bool?

    public init(
        text: Bool?,
        audio: Bool?,
        image: Bool?,
        video: Bool?,
        pdf: Bool?
    ) {
        self.text = text
        self.audio = audio
        self.image = image
        self.video = video
        self.pdf = pdf
    }
}

public struct ProviderModelLimitDTO: Codable, Sendable {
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

public enum JSONValueDTO: Codable, Sendable, Equatable {
    case string(String)
    case number(Double)
    case bool(Bool)
    case object([String: JSONValueDTO])
    case array([JSONValueDTO])
    case null

    public init(from decoder: Decoder) throws {
        let container = try decoder.singleValueContainer()
        if container.decodeNil() {
            self = .null
        } else if let value = try? container.decode(Bool.self) {
            self = .bool(value)
        } else if let value = try? container.decode(Double.self) {
            self = .number(value)
        } else if let value = try? container.decode(String.self) {
            self = .string(value)
        } else if let value = try? container.decode([JSONValueDTO].self) {
            self = .array(value)
        } else {
            self = .object(try container.decode([String: JSONValueDTO].self))
        }
    }

    public func encode(to encoder: Encoder) throws {
        var container = encoder.singleValueContainer()
        switch self {
        case let .string(value):
            try container.encode(value)
        case let .number(value):
            try container.encode(value)
        case let .bool(value):
            try container.encode(value)
        case let .object(value):
            try container.encode(value)
        case let .array(value):
            try container.encode(value)
        case .null:
            try container.encodeNil()
        }
    }
}
