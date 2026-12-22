import Foundation
import Testing
import VoiceEngineKit
@testable import OpenCode_Mobile

/// The compatibility filter and grouping over Hugging Face model JSON in the API's shape, with example repos.
@MainActor
struct SpeechModelSearchFilterTests {
    private static let v2Bundles = ["Preprocessor", "Encoder", "Decoder", "JointDecision"]
    private static let v3Bundles = ["Preprocessor", "Encoder", "Decoder", "JointDecisionv3"]

    /// `GET /api/models/<repo>?blobs=true`, trimmed to what the app reads.
    private static func fixture(
        repo: String,
        bundles: [String],
        tags: [String] = [],
        gated: Any = false,
        weightBytes: Int64 = 100_000_000,
        hashes: Bool = true,
        dataFiles: Bool = true
    ) throws -> HuggingFaceModelInfo {
        var siblings: [[String: Any]] = [
            ["rfilename": "README.md", "size": 120, "blobId": "aaaa"],
            ["rfilename": "parakeet_vocab.json", "size": 4_000, "blobId": "bbbb"],
        ]
        for (index, bundle) in bundles.enumerated() {
            if dataFiles {
                siblings.append(["rfilename": "\(bundle).mlmodelc/coremldata.bin", "size": 300, "blobId": "c\(index)"])
            }
            var weight: [String: Any] = ["rfilename": "\(bundle).mlmodelc/weights/weight.bin", "size": weightBytes]
            if hashes { weight["lfs"] = ["sha256": String(repeating: "\(index)", count: 64), "size": weightBytes] }
            siblings.append(weight)
        }
        let object: [String: Any] = [
            "id": repo,
            "sha": String(repeating: "1", count: 40),
            "gated": gated,
            "tags": tags,
            "siblings": siblings,
        ]
        return try HuggingFaceModelInfo.parse(JSONSerialization.data(withJSONObject: object))
    }

    @Test func englishLayoutFromAnotherPublisher_isOfferedAsNotTested() throws {
        let model = try #require(SpeechModelSearchFilter.model(from: Self.fixture(
            repo: "example-org/parakeet-tdt-demo-coreml",
            bundles: Self.v2Bundles,
            tags: ["en", "coreml"]
        )))
        #expect(model.id == "example-org/parakeet-tdt-demo-coreml")
        #expect(model.name == "Parakeet TDT Demo")
        #expect(model.languages == .only(["en"]))
        #expect(model.publisher == "example-org")
        #expect(model.isUntested)
        #expect(model.spec?.contract == .v2)
        #expect(model.bytes == 4 * 100_000_000 + 4 * 300 + 4_000)
    }

    @Test func trustedPublisher_isNotMarkedUntested() throws {
        let model = try #require(SpeechModelSearchFilter.model(from: Self.fixture(
            repo: "FluidInference/parakeet-demo-coreml",
            bundles: Self.v2Bundles
        )))
        #expect(!model.isUntested)
    }

    @Test func gatedRepos_areLeftOut() throws {
        #expect(SpeechModelSearchFilter.model(from: try Self.fixture(repo: "example-org/a", bundles: Self.v2Bundles, gated: "auto")) == nil)
        #expect(SpeechModelSearchFilter.model(from: try Self.fixture(repo: "example-org/b", bundles: Self.v2Bundles, gated: true)) == nil)
    }

    @Test func aRequiredFileWithoutAHash_isLeftOut() throws {
        #expect(SpeechModelSearchFilter.model(from: try Self.fixture(repo: "example-org/a", bundles: Self.v2Bundles, hashes: false)) == nil)
    }

    @Test func overOneGigabyte_isLeftOut() throws {
        let info = try Self.fixture(repo: "example-org/a", bundles: Self.v2Bundles, weightBytes: 300_000_000)
        #expect(SpeechModelSearchFilter.model(from: info) == nil)
    }

    @Test func bundlesWithoutTheirModelData_areNotALayout() throws {
        #expect(SpeechModelSearchFilter.model(from: try Self.fixture(repo: "example-org/a", bundles: Self.v2Bundles, dataFiles: false)) == nil)
    }

    @Test func englishLayoutTaggedWithAnotherLanguage_isLeftOut() throws {
        #expect(SpeechModelSearchFilter.model(from: try Self.fixture(repo: "example-org/a", bundles: Self.v2Bundles, tags: ["de"])) == nil)
    }

    @Test func multilingualLayout_takesItsTagsOrTheEuropeanSet() throws {
        let untagged = try #require(SpeechModelSearchFilter.model(from: Self.fixture(repo: "example-org/a", bundles: Self.v3Bundles)))
        #expect(untagged.languages == .european)
        #expect(untagged.spec?.contract == .v3)
        let tagged = try #require(SpeechModelSearchFilter.model(from: Self.fixture(repo: "example-org/b", bundles: Self.v3Bundles, tags: ["de", "fr"])))
        #expect(tagged.languages == .only(["de", "fr"]))
    }

    @Test func catalogueRepo_keepsItsCatalogueEntry() throws {
        let repo = try #require(SpeechModelCatalog.parakeetV2.spec?.repo)
        let model = SpeechModelSearchFilter.model(from: try Self.fixture(repo: repo, bundles: Self.v2Bundles))
        #expect(model == SpeechModelCatalog.parakeetV2)
    }

    @Test func beforeTyping_listsTrustedModelsForTheLanguageNotYetInThePicker() {
        let results = SpeechModelCatalog.downloads + [foundSpeechModel()]
        let listed = Set(SpeechModelCatalog.downloads.map(\.id)).subtracting([SpeechModelCatalog.parakeetRedux.id])
        let groups = SpeechModelSearchFilter.groups(results, query: "", spoken: "de", listed: listed)
        #expect(groups == [.init(header: .forLanguage("de"), models: [SpeechModelCatalog.parakeetRedux])])
    }

    @Test func beforeTypingWithEverythingListed_showsThePublishersModels() {
        let listed = Set(SpeechModelCatalog.downloads.map(\.id))
        let groups = SpeechModelSearchFilter.groups(SpeechModelCatalog.downloads, query: " ", spoken: "en", listed: listed)
        #expect(groups.map(\.header) == [.publisher("FluidInference")])
    }

    @Test func typed_trustedPublisherFirstThenOthers() {
        let found = foundSpeechModel()
        let groups = SpeechModelSearchFilter.groups([found, SpeechModelCatalog.parakeetV2], query: "parakeet", spoken: "en", listed: [])
        #expect(groups == [
            .init(header: .publisher("FluidInference"), models: [SpeechModelCatalog.parakeetV2]),
            .init(header: .otherPublishers, models: [found]),
        ])
    }

    @Test func displayName_readsLikeAName() {
        #expect(SpeechModelSearchFilter.displayName(repo: "example-org/parakeet-tdt-0.6b-v3-coreml") == "Parakeet TDT 0.6B v3")
        #expect(SpeechModelSearchFilter.displayName(repo: "example-org/parakeet-tdt_ctc-110m") == "Parakeet TDT CTC 110M")
    }
}
