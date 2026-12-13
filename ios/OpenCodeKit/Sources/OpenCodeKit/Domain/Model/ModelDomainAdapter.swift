import Foundation

public struct ModelDomainAdapter: Sendable {
    /// `configModel` is the config's `model` ("provider/model"), read from `GET /config`; it
    /// outranks the per-provider defaults, as it does on the server.
    public func catalog(from dto: ConfigProvidersResponseDTO, configModel: String? = nil) -> ModelSelectionCatalog {
        let options = dto.providers.flatMap { provider in
            provider.models
                .filter { isUsable($0.value) }
                .map { key, model in
                    ModelSelectionOption(
                        providerID: provider.id,
                        providerName: provider.name ?? provider.id,
                        modelID: model.id ?? key,
                        modelName: model.name ?? model.id ?? key,
                        variants: variantKeys(from: model),
                        contextLimitTokens: model.limit?.context,
                        supportsImageInput: model.capabilities?.input?.image ?? true,
                        supportsPdfInput: model.capabilities?.input?.pdf ?? true,
                        family: model.family.flatMap { $0.isEmpty ? nil : $0 },
                        releasedAtEpochMs: model.releaseDate.flatMap(Self.releaseDateEpochMs),
                        inputCostPerMillion: model.cost?.input,
                        outputCostPerMillion: model.cost?.output,
                        speed: speed(from: model.experimental)
                    )
                }
        }
        let shaped = ModelCatalogShaping.shape(options, now: now())
        let configured = configModel.flatMap { ModelReference(shortForm: $0) }.flatMap { reference in
            shaped.first { $0.providerID == reference.providerID && $0.modelID == reference.modelID }
        }
        let serverDefault = configured ?? defaultOption(from: dto.default, in: shaped)
        return ModelSelectionCatalog(options: shaped, serverDefault: serverDefault)
    }

    public func catalog(
        providers: [V2ProviderInfoDTO],
        models: [V2ModelInfoDTO],
        defaultModel: V2ModelInfoDTO? = nil
    ) -> ModelSelectionCatalog {
        let providerNames = Dictionary(providers.map { ($0.id, $0.name ?? $0.id) }, uniquingKeysWith: { _, latest in latest })
        let disabledProviders = Set(providers.filter { $0.disabled == true }.map(\.id))
        let options: [ModelSelectionOption] = models.compactMap { model in
            guard isUsable(model), !disabledProviders.contains(model.providerID) else { return nil }
            let inputs = (model.capabilities?.input ?? []).map { $0.lowercased() }
            // v2 lists variants in the model's own order (low → medium → high).
            var seenVariants = Set<String>()
            let variants = model.variants.compactMap { variant -> String? in
                guard let id = variant.id, !id.isEmpty, seenVariants.insert(id).inserted else { return nil }
                return id
            }
            let price = model.cost.first { !$0.hasTier } ?? model.cost.first
            return ModelSelectionOption(
                providerID: model.providerID,
                providerName: providerNames[model.providerID] ?? model.providerID,
                modelID: model.id,
                modelName: model.name ?? model.id,
                variants: variants,
                contextLimitTokens: model.limit?.context,
                supportsImageInput: inputs.isEmpty || inputs.contains("image"),
                supportsPdfInput: inputs.isEmpty || inputs.contains("pdf"),
                family: model.family.flatMap { $0.isEmpty ? nil : $0 },
                releasedAtEpochMs: model.releasedAtEpochMs.map { Int64($0) },
                inputCostPerMillion: price?.input,
                outputCostPerMillion: price?.output,
                speed: speed(from: model.experimental)
            )
        }
        let shaped = ModelCatalogShaping.shape(options, now: now())
        return ModelSelectionCatalog(options: shaped, serverDefault: defaultOption(from: defaultModel, in: shaped))
    }

    private func speed(from experimental: ModelExperimentalDTO?) -> ModelSpeed? {
        guard let speed = experimental?.speed,
              let base = speed.base, !base.isEmpty,
              let id = speed.id, !id.isEmpty
        else { return nil }
        return ModelSpeed(baseModelID: base, id: id, faster: speed.faster ?? true)
    }

    /// v1 `release_date` ("2025-05-14", UTC); nil when empty or unreadable.
    static func releaseDateEpochMs(_ value: String) -> Int64? {
        let trimmed = value.trimmingCharacters(in: .whitespaces)
        guard !trimmed.isEmpty else { return nil }
        let parts = trimmed.prefix(10).split(separator: "-").compactMap { Int($0) }
        guard parts.count >= 2 else { return nil }
        var components = DateComponents()
        components.year = parts[0]
        components.month = parts[1]
        components.day = parts.count > 2 ? parts[2] : 1
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "UTC") ?? .current
        guard let date = calendar.date(from: components) else { return nil }
        return Int64(date.timeIntervalSince1970 * 1000)
    }

    public func mapError(_ error: Error) -> ModelSelectionError {
        if let modelError = error as? ModelSelectionError {
            return modelError
        }
        if let apiError = error as? ModelsAPIError {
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

    private func isUsable(_ model: ProviderModelDTO) -> Bool {
        if model.disabled == true {
            return false
        }
        if model.status?.lowercased() == "deprecated" {
            return false
        }
        return true
    }

    private func isUsable(_ model: V2ModelInfoDTO) -> Bool {
        if model.enabled == false {
            return false
        }
        if model.status?.lowercased() == "deprecated" {
            return false
        }
        return true
    }

    private func variantKeys(from model: ProviderModelDTO) -> [String] {
        guard let variants = model.variants else { return [] }
        return ModelVariants.sortedByEffort(variants.keys)
    }

    private func defaultOption(from defaults: [String: String], in options: [ModelSelectionOption]) -> ModelSelectionOption? {
        for providerID in defaults.keys.sorted() {
            guard let modelID = defaults[providerID],
                  let option = options.first(where: { $0.providerID == providerID && $0.modelID == modelID })
            else { continue }
            return option
        }
        return nil
    }

    private func defaultOption(from defaultModel: V2ModelInfoDTO?, in options: [ModelSelectionOption]) -> ModelSelectionOption? {
        guard let defaultModel else { return nil }
        var ids = Set<String>()
        if !defaultModel.id.isEmpty { ids.insert(defaultModel.id) }
        if let modelID = defaultModel.modelID, !modelID.isEmpty { ids.insert(modelID) }
        return options.first { option in
            option.providerID == defaultModel.providerID && ids.contains(option.modelID)
        }
    }

    private let now: @Sendable () -> Date

    public init(now: @escaping @Sendable () -> Date = { Date() }) {
        self.now = now
    }
}

/// A model named as "provider/model" or "provider/model#variant" (config `model`).
public nonisolated struct ModelReference: Equatable, Sendable {
    public let providerID: String
    public let modelID: String
    public let variant: String?

    public init(providerID: String, modelID: String, variant: String? = nil) {
        self.providerID = providerID
        self.modelID = modelID
        self.variant = variant
    }

    public init?(shortForm: String) {
        let trimmed = shortForm.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let slash = trimmed.firstIndex(of: "/"), slash > trimmed.startIndex else { return nil }
        let provider = String(trimmed[..<slash])
        let rest = trimmed[trimmed.index(after: slash)...]
        let parts = rest.split(separator: "#", maxSplits: 1, omittingEmptySubsequences: false)
        guard let model = parts.first, !model.isEmpty, !provider.contains("#") else { return nil }
        providerID = provider
        modelID = String(model)
        variant = parts.count > 1 && !parts[1].isEmpty ? String(parts[1]) : nil
    }

    /// The config's short form, as `PATCH /api/experimental/config` takes it.
    public var shortForm: String {
        "\(providerID)/\(modelID)" + (variant.map { "#\($0)" } ?? "")
    }
}
