import FluidAudio
import Foundation

/// The file layout of a speech model's Core ML bundles, which says how FluidAudio reads them. A repo is only usable
/// when its files match one of these exactly: FluidAudio does not detect an architecture by itself.
public enum SpeechModelContract: String, Codable, Sendable, CaseIterable {
    /// Parakeet TDT 0.6B v2: Encoder and JointDecision, an English vocabulary.
    case v2
    /// The v3 family (Parakeet Ultra and weights trained on its contract): Encoder and JointDecisionv3.
    case v3
    /// Parakeet Redux: the v3 layout with an encoder that needs iOS 18 Core ML ops. Its first load compiles for
    /// minutes on the Neural Engine.
    case redux
    /// Parakeet TDT-CTC 110M: the preprocessor holds the encoder.
    case fused
    /// Parakeet 0.6B Japanese.
    case japanese

    /// The bundles and vocabulary file a model folder must hold, relative to it.
    public var requiredEntries: [String] {
        switch self {
        case .v2:
            ["Preprocessor.mlmodelc", "Encoder.mlmodelc", "Decoder.mlmodelc", "JointDecision.mlmodelc", "parakeet_vocab.json"]
        case .v3, .redux:
            ["Preprocessor.mlmodelc", "Encoder.mlmodelc", "Decoder.mlmodelc", "JointDecisionv3.mlmodelc", "parakeet_vocab.json"]
        case .fused:
            ["Preprocessor.mlmodelc", "Decoder.mlmodelc", "JointDecision.mlmodelc", "parakeet_vocab.json"]
        case .japanese:
            ["Preprocessor.mlmodelc", "Encoder.mlmodelc", "Decoderv2.mlmodelc", "Jointerv2.mlmodelc", "vocab.json"]
        }
    }

    /// The FluidAudio contract `AsrModels.loadLocal` reads the folder with.
    var version: AsrModelVersion {
        switch self {
        case .v2: .v2
        case .v3: .ultra
        case .redux: .redux
        case .fused: .tdtCtc110m
        case .japanese: .tdtJa
        }
    }

    /// Redux's encoder uses Core ML ops that only iOS 18 has.
    public var needsIOS18: Bool { self == .redux }

    /// The contract a repo's files fit, or nil when none fits safely. `paths` are the repo's file paths
    /// (`Encoder.mlmodelc/weights/weight.bin`). A bundle counts only with its `coremldata.bin`. Redux is never
    /// detected: a repo in its layout reads as v3, which loads the same files.
    public static func detect(paths: [String]) -> SpeechModelContract? {
        let present = presentEntries(paths)
        for contract in [SpeechModelContract.japanese, .v3, .v2, .fused] where contract.fits(present) {
            return contract
        }
        return nil
    }

    private func fits(_ present: Set<String>) -> Bool {
        guard requiredEntries.allSatisfy(present.contains) else { return false }
        // A fused model has no separate encoder; one with an encoder is the v2 layout.
        if self == .fused { return !present.contains("Encoder.mlmodelc") }
        return true
    }

    /// Top-level files, and bundles that hold their `coremldata.bin`.
    private static func presentEntries(_ paths: [String]) -> Set<String> {
        var entries = Set<String>()
        for path in paths {
            let parts = path.split(separator: "/", maxSplits: 1).map(String.init)
            if parts.count == 1 {
                entries.insert(parts[0])
            } else if parts[0].hasSuffix(".mlmodelc"), parts[1] == "coremldata.bin" {
                entries.insert(parts[0])
            }
        }
        return entries
    }

    /// The repo files a model in this layout needs: its bundles' files and the vocabulary.
    public func requiredFiles(of paths: [String]) -> [String] {
        let entries = Set(requiredEntries)
        return paths.filter { path in
            let top = path.split(separator: "/", maxSplits: 1).first.map(String.init) ?? path
            return entries.contains(top)
        }
    }
}

/// One downloadable speech model: a Hugging Face repo at a pinned revision and the layout it follows.
public struct SpeechModelSpec: Codable, Hashable, Sendable, Identifiable {
    /// Stable across launches: the catalogue's own ids, or the repo for a model found by search.
    public let id: String
    /// `publisher/name` on Hugging Face.
    public let repo: String
    /// The commit every file is fetched from.
    public let revision: String
    public let contract: SpeechModelContract
    /// The files the model needs, with their sizes and hashes. Empty for a catalogue entry: its list comes from
    /// Hugging Face for `revision` when the download starts, so every file is still checked.
    public let files: [SpeechModelFile]
    /// The download's size in bytes.
    public let bytes: Int64
    /// The first load after the download compiles the model for minutes ("Setting up…").
    public let slowFirstLoad: Bool

    public init(
        id: String,
        repo: String,
        revision: String,
        contract: SpeechModelContract,
        files: [SpeechModelFile] = [],
        bytes: Int64,
        slowFirstLoad: Bool = false
    ) {
        self.id = id
        self.repo = repo
        self.revision = revision
        self.contract = contract
        self.files = files
        self.bytes = bytes
        self.slowFirstLoad = slowFirstLoad
    }
}

/// A file of a model, as Hugging Face lists it for one revision.
public struct SpeechModelFile: Codable, Hashable, Sendable {
    /// Relative to the repo and to the model folder.
    public let path: String
    public let size: Int64
    /// Large files: their SHA-256.
    public let sha256: String?
    /// Small files stored in git: the git blob id (SHA-1 of `blob <size>\0` and the content).
    public let gitBlobID: String?

    public init(path: String, size: Int64, sha256: String?, gitBlobID: String?) {
        self.path = path
        self.size = size
        self.sha256 = sha256
        self.gitBlobID = gitBlobID
    }
    /// Hugging Face keeps files up to 10 MB in git; larger ones must go through LFS.
    public static let largestGitFile: Int64 = 10 * 1024 * 1024

    /// Whether the file can be checked well enough to install, at the pinned revision every spec carries:
    /// - an LFS file (weights, and some small files) must have its SHA-256;
    /// - a file kept in git (`model.mil`, `metadata.json`, the vocabulary, up to about 1 MB in the catalogue
    ///   models) only has a git blob id, a SHA-1 of its content, so that is accepted, but only up to
    ///   `largestGitFile`. Requiring SHA-256 for every file would refuse every Parakeet repo: Hugging Face lists
    ///   none for git files.
    public var isVerifiable: Bool {
        if sha256 != nil { return true }
        guard let gitBlobID, !gitBlobID.isEmpty else { return false }
        return size <= Self.largestGitFile
    }
}

public extension SpeechModelSpec {
    /// English. Revisions and sizes are Hugging Face's for these commits (the four bundles and the vocabulary).
    static let parakeetV2 = SpeechModelSpec(
        id: "parakeet-v2",
        repo: "FluidInference/parakeet-tdt-0.6b-v2-coreml",
        revision: "ee09c569f73759e6d44c9bd16766f477b2b36d39",
        contract: .v2,
        bytes: 464_413_247
    )

    /// 25 European languages.
    static let parakeetUltra = SpeechModelSpec(
        id: "parakeet-ultra",
        repo: "FluidInference/parakeet-ultra-coreml",
        revision: "95eaa59a39d4394f047a4dc5cce480388a60d1b6",
        contract: .v3,
        bytes: 632_162_964
    )

    /// 25 European languages, smaller; iOS 18 and a first setup of a few minutes.
    static let parakeetRedux = SpeechModelSpec(
        id: "parakeet-redux",
        repo: "FluidInference/parakeet-redux-coreml",
        revision: "8c5ef97a29cd120dc76b354b3f22b7fec3b486f9",
        contract: .redux,
        bytes: 220_304_193,
        slowFirstLoad: true
    )
}
