import Foundation

public struct ModelSelectionCatalog: Equatable, Sendable {
    /// Every usable model the server lists, speed variants included, in picker order.
    public let options: [ModelSelectionOption]
    public let serverDefault: ModelSelectionOption?

    public var isEmpty: Bool { options.isEmpty }

    /// The models the picker lists: speed variants fold into their base model.
    public var standardOptions: [ModelSelectionOption] {
        options.filter { $0.speed == nil }
    }

    /// Providers in picker order, each with its standard models newest first.
    public var providers: [ModelSelectionProvider] {
        ModelSelectionCatalog.providers(of: standardOptions)
    }

    public static func providers(of options: [ModelSelectionOption]) -> [ModelSelectionProvider] {
        options.reduce(into: []) { providers, option in
            if let index = providers.firstIndex(where: { $0.id == option.providerID }) {
                providers[index].models.append(option)
            } else {
                providers.append(
                    ModelSelectionProvider(
                        id: option.providerID,
                        label: option.providerLabel,
                        models: [option]
                    )
                )
            }
        }
    }

    public func option(providerID: String, modelID: String) -> ModelSelectionOption? {
        options.first { $0.providerID == providerID && $0.modelID == modelID }
    }

    /// The model `option` is a speed of, or `option` itself.
    public func standardOption(for option: ModelSelectionOption) -> ModelSelectionOption {
        guard let speed = option.speed else { return option }
        return self.option(providerID: option.providerID, modelID: speed.baseModelID) ?? option
    }

    /// The speeds offered for `option`'s standard model, faster ones first.
    public func speedOptions(for option: ModelSelectionOption) -> [ModelSelectionOption] {
        let base = standardOption(for: option)
        return options
            .filter { $0.providerID == base.providerID && $0.speed?.baseModelID == base.modelID }
            .sorted { ($0.speed?.faster == true ? 0 : 1) < ($1.speed?.faster == true ? 0 : 1) }
    }

    /// The faster speed the Fast switch runs, preferring one named "fast".
    public func fastOption(for option: ModelSelectionOption) -> ModelSelectionOption? {
        let faster = speedOptions(for: option).filter { $0.speed?.faster == true }
        return faster.first { $0.speed?.id.lowercased() == ModelSpeed.fastID } ?? faster.first
    }

    /// `option`'s standard model at `speedID` (nil for standard speed), if the server offers it.
    public func option(for option: ModelSelectionOption, speedID: String?) -> ModelSelectionOption? {
        let base = standardOption(for: option)
        guard let speedID else { return base }
        return speedOptions(for: base).first { $0.speed?.id == speedID }
    }

    public init(
        options: [ModelSelectionOption],
        serverDefault: ModelSelectionOption?
    ) {
        self.options = options
        self.serverDefault = serverDefault
    }
}

/// `Model.Speed` (experimental): a model served faster or slower than its base model.
public nonisolated struct ModelSpeed: Equatable, Sendable {
    public static let fastID = "fast"

    /// The same provider's model at standard speed.
    public let baseModelID: String
    /// The speed's name, such as "fast" or "flex".
    public let id: String
    /// Faster than standard; a slower speed trades latency for a lower price.
    public let faster: Bool

    public init(baseModelID: String, id: String, faster: Bool) {
        self.baseModelID = baseModelID
        self.id = id
        self.faster = faster
    }
}

public struct ModelSelectionProvider: Equatable, Sendable, Identifiable {
    public let id: String
    public let label: String
    public var models: [ModelSelectionOption]

    public init(
        id: String,
        label: String,
        models: [ModelSelectionOption]
    ) {
        self.id = id
        self.label = label
        self.models = models
    }
}

/// Variant naming rules shared by the catalog adapters and the composer.
public nonisolated enum ModelVariants {
    /// The v2 server records `"default"` on messages and sessions when no variant was chosen.
    public static let serverDefault = "default"

    private static let effortRank = ["none", "minimal", "low", "medium", "high", "xhigh", "max"]

    /// A recorded variant that means "no variant": empty, or the server's `"default"` when the
    /// model has no variant literally named that.
    public static func isDefault(_ variant: String?, available: [String]) -> Bool {
        guard let variant, !variant.isEmpty else { return true }
        return variant == serverDefault && !available.contains(variant)
    }

    /// Orders variants by reasoning effort (low → medium → high), then by name. Used when the
    /// server gives no order (v1 returns variants as an object).
    public static func sortedByEffort<S: Sequence>(_ variants: S) -> [String] where S.Element == String {
        func rank(_ name: String) -> Int {
            effortRank.firstIndex(of: name.lowercased()) ?? effortRank.count
        }
        return variants.sorted { left, right in
            let leftRank = rank(left)
            let rightRank = rank(right)
            if leftRank != rightRank { return leftRank < rightRank }
            return left.localizedCaseInsensitiveCompare(right) == .orderedAscending
        }
    }
}

public struct ModelSelectionOption: Equatable, Sendable, Identifiable {
    public var id: String { "\(providerID):\(modelID)" }

    public let providerID: String
    public let providerName: String
    /// The wire id the server runs; a speed variant keeps its own id ("gpt-5.5-fast").
    public let modelID: String
    public let modelName: String
    public let variants: [String]
    public let contextLimitTokens: Int64?
    public let supportsImageInput: Bool
    public let supportsPdfInput: Bool
    /// Groups versions of one model ("claude-sonnet"), when the server names it.
    public let family: String?
    /// Release date in epoch milliseconds; nil when the server gives none.
    public let releasedAtEpochMs: Int64?
    /// USD per million input tokens, when the server gives prices.
    public let inputCostPerMillion: Double?
    public let outputCostPerMillion: Double?
    /// Set when this model is another model of the same provider served at another speed. The
    /// picker folds it into that model; `ModelSelectionCatalog` keeps it only while the base is listed.
    public internal(set) var speed: ModelSpeed?
    /// Not in the picker unless the user shows it in Manage models (`ModelCatalogShaping`).
    public internal(set) var hiddenByDefault: Bool

    public init(
        providerID: String,
        providerName: String,
        modelID: String,
        modelName: String,
        variants: [String],
        contextLimitTokens: Int64? = nil,
        supportsImageInput: Bool = true,
        supportsPdfInput: Bool = true,
        family: String? = nil,
        releasedAtEpochMs: Int64? = nil,
        inputCostPerMillion: Double? = nil,
        outputCostPerMillion: Double? = nil,
        speed: ModelSpeed? = nil,
        hiddenByDefault: Bool = false
    ) {
        self.providerID = providerID
        self.providerName = providerName
        self.modelID = modelID
        self.modelName = modelName
        self.variants = variants
        self.contextLimitTokens = contextLimitTokens
        self.supportsImageInput = supportsImageInput
        self.supportsPdfInput = supportsPdfInput
        self.family = family
        self.releasedAtEpochMs = releasedAtEpochMs.flatMap { $0 > 0 ? $0 : nil }
        self.inputCostPerMillion = inputCostPerMillion
        self.outputCostPerMillion = outputCostPerMillion
        self.speed = speed
        self.hiddenByDefault = hiddenByDefault
    }

    /// The server's name without its "(latest)" marker, which `isLatest` reports instead.
    public var modelLabel: String {
        let base = modelName.isEmpty ? modelID : modelName
        let stripped = isLatest
            ? base.replacingOccurrences(of: Self.latestMarker, with: "").trimmingCharacters(in: .whitespaces)
            : base
        return TitleCaseIdentifier.displayName(for: stripped.isEmpty ? modelID : stripped)
    }

    public var providerLabel: String { providerName.isEmpty ? providerID : providerName }
    public var displayLabel: String { "\(modelLabel) · \(providerLabel)" }
    public var supportsVariants: Bool { !variants.isEmpty }
    public var canAttach: Bool { supportsImageInput || supportsPdfInput }
    public var canAttachPhotos: Bool { supportsImageInput }
    public var canAttachFiles: Bool { canAttach }

    /// The server's name says "(latest)": an alias that follows the newest release.
    public var isLatest: Bool { modelName.contains(Self.latestMarker) }

    /// OpenCode's own models that cost nothing to run. Needs the server's price.
    public var isFree: Bool { providerID == Self.openCodeProviderID && inputCostPerMillion == 0 }

    /// The model key favorites, visibility overrides and speeds are stored under.
    public var preferenceKey: String { id }

    static let latestMarker = "(latest)"
    public static let openCodeProviderID = "opencode"

    /// Whether the model reads this mime itself, as an image or PDF.
    public func readsNatively(mime: String) -> Bool {
        switch mime.lowercased() {
        case "image/png", "image/jpeg", "image/gif", "image/webp": supportsImageInput
        case "application/pdf": supportsPdfInput
        default: false
        }
    }

    public func matchesFilter(_ query: String) -> Bool {
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return true }

        let haystacks = [displayLabel, modelID, providerID, modelName, providerName]
        return haystacks.contains { $0.localizedCaseInsensitiveContains(trimmed) }
    }
}

public struct ModelSelection: Equatable, Sendable {
    public static let defaultVariantLabel = "Default"

    public let option: ModelSelectionOption
    public var selectedVariant: String?

    public var modelLabel: String { option.modelLabel }
    public var modelDisplayLabel: String { option.displayLabel }
    public var variantLabel: String { TitleCaseIdentifier.displayName(for: selectedVariant ?? Self.defaultVariantLabel) }

    public init(
        option: ModelSelectionOption,
        selectedVariant: String? = nil
    ) {
        self.option = option
        self.selectedVariant = selectedVariant
    }
}

public enum ModelSelectionError: Error, Equatable {
    case transport(String)
    case http(statusCode: Int, message: String?)
    case decoding(String)

    /// Diagnostic text for logs. The kit has no app text: an app maps `.http(_, nil)` to its
    /// own localised fallback (OpenCode Mobile's `MessageError.displayMessage`).
    public var localizedDescription: String {
        switch self {
        case let .transport(message):
            message
        case let .http(statusCode, message):
            message ?? "HTTP \(statusCode)"
        case let .decoding(message):
            message
        }
    }
}
