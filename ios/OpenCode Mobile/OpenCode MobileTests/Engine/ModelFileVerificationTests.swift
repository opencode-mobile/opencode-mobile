import Foundation
import Testing
@testable import VoiceEngineKit

/// Which model files can be checked: SHA-256 for LFS files, the git blob SHA-1 only for small files kept in git.
/// Hugging Face lists no SHA-256 for git files, and every Parakeet repo has some (`model.mil`, `metadata.json`).
struct ModelFileVerificationTests {
    private func listing(_ siblings: [[String: Any]]) throws -> HuggingFaceModelInfo {
        let object: [String: Any] = [
            "id": "example-org/parakeet-demo-coreml",
            "sha": String(repeating: "1", count: 40),
            "gated": false,
            "siblings": siblings,
        ]
        return try HuggingFaceModelInfo.parse(JSONSerialization.data(withJSONObject: object))
    }

    /// The v2 layout; `mil` is one bundle's `model.mil`, kept in git.
    private func v2(mil: [String: Any]) -> [[String: Any]] {
        var siblings: [[String: Any]] = [["rfilename": "parakeet_vocab.json", "size": 4_000, "blobId": "bb01"]]
        for bundle in ["Preprocessor", "Encoder", "Decoder", "JointDecision"] {
            siblings.append([
                "rfilename": "\(bundle).mlmodelc/coremldata.bin",
                "size": 300,
                "blobId": "pointer",
                "lfs": ["sha256": String(repeating: "c", count: 64), "size": 300],
            ])
            siblings.append([
                "rfilename": "\(bundle).mlmodelc/weights/weight.bin",
                "size": 50_000_000,
                "blobId": "pointer",
                "lfs": ["sha256": String(repeating: "d", count: 64), "size": 50_000_000],
            ])
        }
        siblings.append(mil)
        return siblings
    }

    @Test func lfsFile_keepsItsSHA256AndDropsThePointersBlobID() throws {
        let info = try listing(v2(mil: ["rfilename": "Encoder.mlmodelc/model.mil", "size": 900_000, "blobId": "e1"]))
        let weight = try #require(info.files.first { $0.path == "Encoder.mlmodelc/weights/weight.bin" })
        #expect(weight.sha256 == String(repeating: "d", count: 64))
        #expect(weight.gitBlobID == nil)
        let mil = try #require(info.files.first { $0.path == "Encoder.mlmodelc/model.mil" })
        #expect(mil.sha256 == nil)
        #expect(mil.gitBlobID == "e1")
    }

    @Test func smallGitFiles_areAccepted_asInEveryParakeetRepo() throws {
        let info = try listing(v2(mil: ["rfilename": "Encoder.mlmodelc/model.mil", "size": 900_000, "blobId": "e1"]))
        #expect(info.speechModel() != nil)
    }

    @Test func gitFileOverTheGitLimit_refusesTheModel() throws {
        let size = SpeechModelFile.largestGitFile + 1
        let info = try listing(v2(mil: ["rfilename": "Encoder.mlmodelc/model.mil", "size": size, "blobId": "e1"]))
        #expect(info.speechModel() == nil)
    }

    @Test func lfsFileWithoutItsSHA256_refusesTheModel() throws {
        let mil: [String: Any] = [
            "rfilename": "Encoder.mlmodelc/model.mil",
            "size": 900_000,
            "blobId": "pointer",
            "lfs": ["size": 900_000],
        ]
        #expect(try listing(v2(mil: mil)).speechModel() == nil)
    }

    @Test func rule() {
        #expect(SpeechModelFile(path: "a", size: 2_000_000_000, sha256: "ab", gitBlobID: nil).isVerifiable)
        #expect(SpeechModelFile(path: "a", size: 1_000, sha256: nil, gitBlobID: "ab").isVerifiable)
        #expect(!SpeechModelFile(path: "a", size: SpeechModelFile.largestGitFile + 1, sha256: nil, gitBlobID: "ab").isVerifiable)
        #expect(!SpeechModelFile(path: "a", size: 1_000, sha256: nil, gitBlobID: nil).isVerifiable)
        #expect(!SpeechModelFile(path: "a", size: 1_000, sha256: nil, gitBlobID: "").isVerifiable)
    }

    @Test func verify_checksTheGitBlobOfASmallFile_andRefusesAnUncheckableOne() throws {
        let body = Data("{\"vocab\": 1}".utf8)
        let url = temporaryFolder().appendingPathExtension("json")
        try FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
        try body.write(to: url)
        let good = SpeechModelFile(path: "v.json", size: Int64(body.count), sha256: nil, gitBlobID: gitBlobID(body))
        let wrong = SpeechModelFile(path: "v.json", size: Int64(body.count), sha256: nil, gitBlobID: String(repeating: "0", count: 40))
        let unchecked = SpeechModelFile(path: "v.json", size: Int64(body.count), sha256: nil, gitBlobID: nil)
        let matches = try ModelFileFetch.verify(url, against: good)
        let wrongMatches = try ModelFileFetch.verify(url, against: wrong)
        let uncheckedMatches = try ModelFileFetch.verify(url, against: unchecked)
        #expect(matches)
        #expect(!wrongMatches)
        #expect(!uncheckedMatches)
    }
}
