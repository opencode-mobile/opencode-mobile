import Foundation
import Testing
import VoiceEngineKit

/// The pause detector is fetched from one pinned commit, and only its Core ML bundle, every file with a hash.
struct PauseDetectorModelTests {
    private let bundle = PauseDetectorModel.bundle

    private func listing(_ siblings: [[String: Any]]) throws -> HuggingFaceModelInfo {
        let object: [String: Any] = [
            "id": PauseDetectorModel.repo,
            "sha": PauseDetectorModel.revision,
            "gated": false,
            "siblings": siblings,
        ]
        return try HuggingFaceModelInfo.parse(JSONSerialization.data(withJSONObject: object))
    }

    private var bundleFiles: [[String: Any]] {
        [
            ["rfilename": "\(bundle)/coremldata.bin", "size": 625, "blobId": "c194"],
            ["rfilename": "\(bundle)/model.mil", "size": 176_918, "blobId": "adf9"],
            [
                "rfilename": "\(bundle)/weights/weight.bin",
                "size": 882_304,
                "blobId": "7402",
                "lfs": ["sha256": String(repeating: "5", count: 64), "size": 882_304],
            ],
        ]
    }

    @Test func isPinnedToACommit() {
        #expect(PauseDetectorModel.revision.count == 40)
        let isHex = PauseDetectorModel.revision.allSatisfy(\.isHexDigit)
        #expect(isHex)
        #expect(bundle.hasSuffix(".mlmodelc"))
    }

    @Test func takesOnlyTheBundleTheEngineLoads() throws {
        let other: [[String: Any]] = [
            ["rfilename": "README.md", "size": 100, "blobId": "aaaa"],
            ["rfilename": "silero-vad-unified-v6.0.0.mlmodelc/coremldata.bin", "size": 600, "blobId": "bbbb"],
        ]
        let files = try #require(PauseDetectorModel.files(in: listing(bundleFiles + other)))
        #expect(files.map(\.path) == bundleFiles.compactMap { $0["rfilename"] as? String })
        #expect(files.last?.sha256 == String(repeating: "5", count: 64))
    }

    @Test func aFileWithoutAHash_refusesTheBundle() throws {
        var siblings = bundleFiles
        siblings.append(["rfilename": "\(bundle)/metadata.json", "size": 3_335])
        #expect(PauseDetectorModel.files(in: try listing(siblings)) == nil)
    }

    @Test func aBundleWithoutItsCoreMLData_isRefused() throws {
        #expect(PauseDetectorModel.files(in: try listing(Array(bundleFiles.dropFirst()))) == nil)
    }
}
