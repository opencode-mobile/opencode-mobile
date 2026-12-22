import Foundation

public protocol ModelRepository: Sendable {
    func listModelOptions(directory: String?) async throws -> ModelSelectionCatalog
}

public struct DefaultModelRepository: ModelRepository, Sendable {
    private let api: ModelsAPIClient
    private let adapter: ModelDomainAdapter
    private let activeConnectionManager: (any ServerProtocolResolving)?

    public init(
        api: ModelsAPIClient,
        adapter: ModelDomainAdapter,
        activeConnectionManager: (any ServerProtocolResolving)? = nil
    ) {
        self.api = api
        self.adapter = adapter
        self.activeConnectionManager = activeConnectionManager
    }

    public func listModelOptions(directory: String?) async throws -> ModelSelectionCatalog {
        do {
            return try await retryingOnceOnTimeout { try await fetchCatalog(directory: directory) }
        } catch {
            // Cancelled work reports cancellation, not a transport failure (URLError.cancelled).
            if error is CancellationError || Task.isCancelled { throw CancellationError() }
            throw adapter.mapError(error)
        }
    }

    private func fetchCatalog(directory: String?) async throws -> ModelSelectionCatalog {
        if await activeConnectionManager?.currentProtocolOrProbe() == .v2 {
            // Three independent reads: one round trip instead of three over slow links.
            async let providers = api.listProvidersV2(directory: directory)
            async let models = api.listModelsV2(directory: directory)
            async let defaultModel = optionalDefaultModel(directory: directory)
            return try await adapter.catalog(providers: providers, models: models, defaultModel: defaultModel)
        }
        async let providers = api.listProviders(directory: directory)
        async let configModel = optionalConfigModel(directory: directory)
        return try await adapter.catalog(from: providers, configModel: configModel)
    }

    /// The config's `model` is optional; without it the per-provider defaults decide.
    private func optionalConfigModel(directory: String?) async -> String? {
        try? await api.getConfigModel(directory: directory)
    }

    /// The default is optional; the catalog falls back to the first usable model.
    private func optionalDefaultModel(directory: String?) async -> V2ModelInfoDTO? {
        try? await api.getDefaultModelV2(directory: directory)
    }

    /// A stalled request (dropped mobile link, busy server) gets one fresh attempt.
    private func retryingOnceOnTimeout<T>(_ operation: () async throws -> T) async throws -> T {
        do {
            return try await operation()
        } catch let error as URLError where error.code == .timedOut {
            try Task.checkCancellation()
            return try await operation()
        }
    }
}
