import Foundation
import Testing
@testable import OpenCode_Mobile

/// Catalog shaping for the model picker (#1278): details, speed folding, default visibility
/// and order, on both protocols.
struct ModelPickerCatalogTests {
    /// 2026-12-01T00:00:00Z.
    private static let now = Date(timeIntervalSince1970: 1_796_083_200)
    private static let day: Int64 = 86_400_000
    private static let nowMs = Int64(now.timeIntervalSince1970 * 1000)

    private let adapter = ModelDomainAdapter(now: { ModelPickerCatalogTests.now })
    private let decoder = JSONDecoder()

    private func v2Model(_ json: String) throws -> V2ModelInfoDTO {
        try decoder.decode(V2ModelInfoDTO.self, from: Data(json.utf8))
    }

    // MARK: Details

    @Test func v2_decodesFamilyReleaseCostAndFoldsSpeed() throws {
        let released = Self.nowMs - 10 * Self.day
        let base = try v2Model("""
        {"id":"gpt-5.5","providerID":"openai","name":"GPT-5.5","family":"gpt","time":{"released":\(released)},
         "cost":[{"input":1.25,"output":10,"cache":{"read":0,"write":0}},
                 {"tier":{"type":"context","size":272000},"input":2.5,"output":20,"cache":{"read":0,"write":0}}],
         "variants":[{"id":"low"},{"id":"high"}]}
        """)
        let fast = try v2Model("""
        {"id":"gpt-5.5-fast","providerID":"openai","name":"GPT-5.5 Fast","family":"gpt","time":{"released":\(released)},
         "cost":[{"input":2.5,"output":20,"cache":{"read":0,"write":0}}],
         "experimental":{"speed":{"base":"gpt-5.5","id":"fast","faster":true}},
         "variants":[{"id":"low"},{"id":"high"}]}
        """)

        let catalog = adapter.catalog(providers: [], models: [base, fast])

        let standard = try #require(catalog.option(providerID: "openai", modelID: "gpt-5.5"))
        #expect(standard.family == "gpt")
        #expect(standard.releasedAtEpochMs == released)
        #expect(standard.inputCostPerMillion == 1.25)
        #expect(standard.outputCostPerMillion == 10)
        // The speed folds into its base for the picker; its own wire id stays reachable.
        #expect(catalog.standardOptions.map(\.modelID) == ["gpt-5.5"])
        let fastOption = try #require(catalog.fastOption(for: standard))
        #expect(fastOption.modelID == "gpt-5.5-fast")
        #expect(catalog.standardOption(for: fastOption) == standard)
        #expect(catalog.option(for: standard, speedID: "fast") == fastOption)
        #expect(catalog.option(for: fastOption, speedID: nil) == standard)
    }

    @Test func speedWithoutItsBase_staysAModelOfItsOwn() throws {
        let orphan = try v2Model("""
        {"id":"gpt-5.5-fast","providerID":"openai","name":"GPT-5.5 Fast",
         "experimental":{"speed":{"base":"gpt-5.5","id":"fast","faster":true}}}
        """)

        let catalog = adapter.catalog(providers: [], models: [orphan])

        #expect(catalog.standardOptions.map(\.modelID) == ["gpt-5.5-fast"])
        #expect(catalog.options[0].speed == nil)
    }

    @Test func v1_decodesReleaseDateCostAndFamily() throws {
        let data = Data("""
        {"providers":[{"id":"anthropic","name":"Anthropic","models":{
          "claude-sonnet-4-5":{"id":"claude-sonnet-4-5","name":"Claude Sonnet 4.5","family":"claude-sonnet",
            "release_date":"2026-11-20","cost":{"input":3,"output":15,"cache":{"read":0.3,"write":3.75}}}
        }}],"default":{}}
        """.utf8)

        let catalog = adapter.catalog(from: try decoder.decode(ConfigProvidersResponseDTO.self, from: data))

        let option = try #require(catalog.options.first)
        #expect(option.family == "claude-sonnet")
        #expect(option.releasedAtEpochMs == 1_795_132_800_000)
        #expect(option.inputCostPerMillion == 3)
        #expect(option.outputCostPerMillion == 15)
        #expect(!option.hiddenByDefault)
    }

    @Test func unknownDetailShapes_dropTheDetailNotTheModel() throws {
        let data = Data("""
        {"providers":[{"id":"p","models":{"m":{"id":"m","cost":"free","release_date":7,"family":["x"]}}}],"default":{}}
        """.utf8)

        let catalog = adapter.catalog(from: try decoder.decode(ConfigProvidersResponseDTO.self, from: data))

        #expect(catalog.options.map(\.modelID) == ["m"])
        #expect(catalog.options[0].inputCostPerMillion == nil)
        #expect(catalog.options[0].releasedAtEpochMs == nil)
    }

    @Test func latestMarker_isABadgeNotPartOfTheLabel() {
        let option = ModelSelectionOption(
            providerID: "anthropic",
            providerName: "Anthropic",
            modelID: "claude-sonnet-latest",
            modelName: "Claude Sonnet (latest)",
            variants: []
        )
        #expect(option.isLatest)
        #expect(option.modelLabel == "Claude Sonnet")
    }

    @Test func free_needsOpenCodeAndAZeroPrice() {
        func option(_ provider: String, _ input: Double?) -> ModelSelectionOption {
            ModelSelectionOption(
                providerID: provider,
                providerName: provider,
                modelID: "m",
                modelName: "M",
                variants: [],
                inputCostPerMillion: input
            )
        }
        #expect(option("opencode", 0).isFree)
        #expect(!option("opencode", nil).isFree)
        #expect(!option("opencode", 1).isFree)
        #expect(!option("openrouter", 0).isFree)
    }

    // MARK: Default visibility

    private func option(
        _ provider: String,
        _ id: String,
        family: String? = nil,
        daysAgo: Int64? = nil,
        input: Double? = nil,
        speed: ModelSpeed? = nil
    ) -> ModelSelectionOption {
        ModelSelectionOption(
            providerID: provider,
            providerName: provider,
            modelID: id,
            modelName: id,
            variants: [],
            family: family,
            releasedAtEpochMs: daysAgo.map { Self.nowMs - $0 * Self.day },
            inputCostPerMillion: input,
            speed: speed
        )
    }

    private func hidden(_ options: [ModelSelectionOption]) -> [String: Bool] {
        Dictionary(uniqueKeysWithValues: ModelCatalogShaping.shape(options, now: Self.now).map { ($0.modelID, $0.hiddenByDefault) })
    }

    @Test func defaultVisibility_showsNewestRecentPerFamilyFreeAndUndated() {
        let result = hidden([
            option("anthropic", "sonnet-4-5", family: "sonnet", daysAgo: 10),
            option("anthropic", "sonnet-4", family: "sonnet", daysAgo: 60),
            option("anthropic", "opus-4", family: "opus", daysAgo: 400),
            option("anthropic", "custom"),
            option("opencode", "big-free", family: "big", daysAgo: 500, input: 0),
        ])
        #expect(result["sonnet-4-5"] == false)
        #expect(result["sonnet-4"] == true)
        #expect(result["opus-4"] == true)
        #expect(result["custom"] == false)
        #expect(result["big-free"] == false)
    }

    @Test func defaultVisibility_keepsSpeedTiersApart() {
        let result = hidden([
            option("openai", "gpt-5", family: "gpt", daysAgo: 20),
            option("openai", "gpt-5-fast", family: "gpt", daysAgo: 5),
            option("openai", "gpt-5.5", family: "gpt", daysAgo: 3),
            option("openai", "gpt-5.5-fast", family: "gpt", daysAgo: 3, speed: ModelSpeed(baseModelID: "gpt-5.5", id: "fast", faster: true)),
        ])
        // The standalone "-fast" model has its own tier; the folded speed never evicts its base.
        #expect(result["gpt-5-fast"] == false)
        #expect(result["gpt-5.5"] == false)
        #expect(result["gpt-5"] == true)
    }

    @Test func speedTier_readsSuffixesPastSnapshots() {
        #expect(ModelCatalogShaping.speedTier(ofModelID: "gpt-5-fast") == "fast")
        #expect(ModelCatalogShaping.speedTier(ofModelID: "gpt-5-fast-2026-12-01") == "fast")
        #expect(ModelCatalogShaping.speedTier(ofModelID: "model-flex-latest") == "flex")
        #expect(ModelCatalogShaping.speedTier(ofModelID: "claude-opus-4-1") == "")
        #expect(ModelCatalogShaping.speedTier(ofModelID: "fast") == "")
    }

    // MARK: Order

    @Test func order_popularProvidersFirstThenAToZ() {
        let shaped = ModelCatalogShaping.shape([
            option("zeta", "z"),
            option("anthropic", "a"),
            option("alpha", "x"),
            option("opencode", "o"),
            option("openai", "g"),
        ], now: Self.now)
        #expect(shaped.map(\.providerID) == ["opencode", "openai", "anthropic", "alpha", "zeta"])
    }

    @Test func order_newestFirstThenNameVersions() {
        let shaped = ModelCatalogShaping.shape([
            option("anthropic", "Opus 4.8", daysAgo: 30),
            option("anthropic", "Opus 5", daysAgo: 10),
            option("anthropic", "Haiku 4"),
            option("anthropic", "Opus 5.5", daysAgo: 10),
            option("anthropic", "Opus 4"),
        ], now: Self.now)
        #expect(shaped.map(\.modelID) == ["Opus 5.5", "Opus 5", "Opus 4.8", "Haiku 4", "Opus 4"])
    }

    // MARK: Config model

    @Test func modelReference_parsesTheConfigShortForm() {
        #expect(ModelReference(shortForm: "anthropic/claude-sonnet") == ModelReference(providerID: "anthropic", modelID: "claude-sonnet"))
        #expect(ModelReference(shortForm: "openrouter/a/b#high") == ModelReference(providerID: "openrouter", modelID: "a/b", variant: "high"))
        #expect(ModelReference(shortForm: "no-slash") == nil)
        #expect(ModelReference(shortForm: "/m") == nil)
        #expect(ModelReference(providerID: "p", modelID: "m", variant: "low").shortForm == "p/m#low")
    }
}
