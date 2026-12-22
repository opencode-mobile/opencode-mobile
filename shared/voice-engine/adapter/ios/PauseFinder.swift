import CoreML
import FluidAudio
import Foundation

/// Finds the pauses in one take as it records: FluidAudio's Silero VAD (v6.2.1, CoreML) fed 4096 samples (256 ms
/// at 16 kHz) at a time through `VadManager.processStreamingChunk`. A pause is four silent blocks in a row
/// (`minSilenceDuration` 0.75 s, about 1.0 s of silence); the thresholds stay FluidAudio's defaults (speech from
/// 0.85, silence below 0.70). No padding, so a pause's start is the start of its first silent block.
/// One finder per take; make it with `VoiceEngine.makePauseFinder()`.
public actor PauseFinder: PauseFinding {
    /// One block's result.
    public struct Block: Sendable, Equatable {
        /// How likely the block is speech, 0 to 1.
        public let probability: Float
        /// When this block completes a pause: the sample (from the take's start) where the speech before it ended.
        public let pauseStart: Int?

        public init(probability: Float, pauseStart: Int?) {
            self.probability = probability
            self.pauseStart = pauseStart
        }
    }

    /// Samples per block: 256 ms at 16 kHz.
    public static let blockSize = VadManager.chunkSize

    static let segmentation = VadSegmentationConfig(minSilenceDuration: 0.75, speechPadding: 0)

    private let vad: VadManager
    private var state = VadStreamState.initial()

    init(vad: VadManager) {
        self.vad = vad
    }

    /// The next block of the take: `blockSize` samples, or fewer for the last one.
    public func add(_ samples: [Float]) async throws -> Block {
        let result = try await vad.processStreamingChunk(samples, state: state, config: Self.segmentation)
        state = result.state
        let end = result.event.flatMap { $0.isEnd ? $0.sampleIndex : nil }
        return Block(probability: result.probability, pauseStart: end)
    }

    /// Downloads (once) and loads the VAD model. It runs on the CPU, leaving the Neural Engine to Parakeet, which
    /// transcribes parts while the VAD keeps listening.
    static func load(progress: @escaping @Sendable (DownloadProgress) -> Void) async throws -> VadManager {
        excludeModelFromBackup()
        let vad = try await VadManager(config: VadConfig(computeUnits: .cpuOnly), progressHandler: progress)
        excludeModelFromBackup()
        // The first block compiles and places the model; one of silence keeps that out of the first take.
        _ = try? await PauseFinder(vad: vad).add([Float](repeating: 0, count: blockSize))
        return vad
    }

    /// Loads the VAD bundle at `bundle` (a `.mlmodelc` the caller downloaded and checked) on the CPU.
    static func load(bundle: URL) async throws -> VadManager {
        let configuration = MLModelConfiguration()
        configuration.computeUnits = .cpuOnly
        let model = try await MLModel.load(contentsOf: bundle, configuration: configuration)
        let vad = VadManager(config: VadConfig(computeUnits: .cpuOnly), vadModel: model)
        _ = try? await PauseFinder(vad: vad).add([Float](repeating: 0, count: blockSize))
        return vad
    }

    /// Like the speech model, the VAD can always be downloaded again: it stays out of backups.
    nonisolated static func excludeModelFromBackup() {
        var folder = MLModelConfigurationUtils.defaultModelsDirectory(for: .vad)
        guard FileManager.default.fileExists(atPath: folder.path) else { return }
        var values = URLResourceValues()
        values.isExcludedFromBackup = true
        try? folder.setResourceValues(values)
    }
}

/// Something that reads a take's blocks for pauses: `PauseFinder`, or a fake in tests.
protocol PauseFinding: Sendable {
    func add(_ samples: [Float]) async throws -> PauseFinder.Block
}

/// The VAD bundle FluidAudio 0.18.5 loads (`ModelNames.VAD.sileroVadFile`), pinned to one commit of its repo.
/// FluidAudio's own loader fetches it from `main` without checking hashes; the speech-model library fetches this
/// commit itself, checks every file like a speech model's, and hands FluidAudio the loaded model.
public enum PauseDetectorModel {
    public static let repo = "FluidInference/silero-vad-coreml"
    public static let revision = "b419383c55c110e2c9271fa6ee0ea83d03c70d96"
    /// The bundle's folder in the repo and on the phone.
    public static let bundle = ModelNames.VAD.sileroVadFile

    /// The bundle's files in a listing of `revision`; nil when one is missing a hash or the bundle isn't whole.
    public static func files(in info: HuggingFaceModelInfo) -> [SpeechModelFile]? {
        let files = info.files.filter { $0.path.hasPrefix(bundle + "/") }
        guard files.contains(where: { $0.path == bundle + "/coremldata.bin" }),
              files.allSatisfy(\.isVerifiable)
        else { return nil }
        return files
    }
}
