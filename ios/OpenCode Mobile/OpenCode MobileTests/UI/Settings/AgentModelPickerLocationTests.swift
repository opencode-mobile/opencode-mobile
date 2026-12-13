import Foundation
import Testing
@testable import OpenCode_Mobile

/// Settings › Agents chooses a model provider by provider (#1278): the filter only narrows the
/// provider drilled into, never searches across providers.
@MainActor
struct AgentModelPickerLocationTests {
    private func option(_ provider: String, _ id: String, speed: ModelSpeed? = nil) -> ModelSelectionOption {
        ModelSelectionOption(providerID: provider, providerName: provider.capitalized, modelID: id, modelName: id, variants: [], speed: speed)
    }

    private var providers: [ModelSelectionProvider] {
        ModelSelectionCatalog(
            options: [
                option("anthropic", "claude-sonnet"),
                option("anthropic", "claude-haiku"),
                option("openai", "gpt-5.5"),
                option("openai", "gpt-5.5-fast", speed: ModelSpeed(baseModelID: "gpt-5.5", id: "fast", faster: true)),
                option("openai", "claude-proxy"),
            ],
            serverDefault: nil
        ).providers
    }

    @Test func providerList_listsNoModels() {
        let location = AgentModelPickerLocation()
        #expect(location.provider(providers) == nil)
        #expect(location.models(providers).isEmpty)
        #expect(!location.showsFilter(providers))
    }

    @Test func drilledProvider_listsItsStandardModelsOnly() {
        let location = AgentModelPickerLocation(providerID: "openai")
        #expect(location.models(providers).map(\.modelID) == ["gpt-5.5", "claude-proxy"])
    }

    @Test func filter_narrowsOnlyTheDrilledProvider() {
        var location = AgentModelPickerLocation(providerID: "anthropic", filter: "haiku")
        #expect(location.models(providers).map(\.modelID) == ["claude-haiku"])

        // "claude" matches an OpenAI model too, but only Anthropic's are listed.
        location.filter = "claude"
        #expect(location.models(providers).map(\.providerID) == ["anthropic", "anthropic"])

        // On the provider list the filter finds nothing: there is no cross-provider search.
        #expect(AgentModelPickerLocation(providerID: nil, filter: "claude").models(providers).isEmpty)
    }

    @Test func filter_showsOnlyForALongProvider() {
        let many = (0 ... SessionChatPickers.modelFilterThreshold).map { option("big", "m\($0)") }
        let bigProviders = ModelSelectionCatalog(options: many, serverDefault: nil).providers
        #expect(AgentModelPickerLocation(providerID: "big").showsFilter(bigProviders))
        #expect(!AgentModelPickerLocation(providerID: "anthropic").showsFilter(providers))
    }
}
