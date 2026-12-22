import Foundation
import Testing
@testable import VoiceEngineKit

/// The model library's downloads and Clear All Data, against a stubbed Hugging Face.
@MainActor
struct SpeechModelLibraryTests {
    private let revision = String(repeating: "a", count: 40)
    private let body = Data("parakeet weights for a test".utf8)

    /// One small file kept in git, so the spec needs no listing request.
    private func spec(_ repo: String, slowFirstLoad: Bool = false) -> SpeechModelSpec {
        let file = SpeechModelFile(path: "model.bin", size: Int64(body.count), sha256: nil, gitBlobID: gitBlobID(body))
        return SpeechModelSpec(
            id: repo,
            repo: repo,
            revision: revision,
            contract: .v2,
            files: [file],
            bytes: Int64(body.count),
            slowFirstLoad: slowFirstLoad
        )
    }

    private func library(root: URL) -> SpeechModelLibrary {
        SpeechModelLibrary(root: root, network: FreeNetwork(), session: HuggingFaceStub.session(), logSubsystem: "test")
    }

    private func isDownloading(_ install: SpeechModelInstall) -> Bool {
        if case .downloading = install { return true }
        return false
    }

    @Test func cancelThenDownloadAgain_theCancelledRunLeavesTheNewOneAlone() async throws {
        let repo = "example-org/cancel-\(UUID().uuidString)"
        let spec = spec(repo, slowFirstLoad: true)
        let path = HuggingFaceStub.path(repo: repo, revision: revision, file: "model.bin")
        HuggingFaceStub.serve(body, at: path, hold: true)
        let library = library(root: temporaryFolder())

        library.download(spec)
        try await expectEventually { HuggingFaceStub.started(path) == 1 }
        library.cancelDownload()
        library.download(spec)
        try await expectEventually { HuggingFaceStub.stopped(path) == 1 && HuggingFaceStub.started(path) == 2 }

        // The cancelled run has ended: the new one only asks for the file after it.
        #expect(isDownloading(library.install(of: spec)))
        HuggingFaceStub.release(path)
        // The new run stays the current one to the end, so its first load runs (and fails on these fake bytes).
        try await expectEventually { library.install(of: spec) == .failed(.setup) }
    }

    @Test func partialLargerThanTheFile_isStartedOverAndDownloaded() async throws {
        let repo = "example-org/partial-\(UUID().uuidString)"
        let file = SpeechModelFile(path: "model.bin", size: Int64(body.count), sha256: nil, gitBlobID: gitBlobID(body))
        let path = HuggingFaceStub.path(repo: repo, revision: revision, file: file.path)
        HuggingFaceStub.serve(body, at: path)
        let folder = temporaryFolder()
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        try Data(repeating: 7, count: body.count + 100).write(to: folder.appending(path: "model.bin.partial"))

        try await ModelFileFetch.fetch(
            file,
            repo: repo,
            revision: revision,
            into: folder,
            allowsExpensiveNetwork: true,
            protocolClasses: [HuggingFaceStub.self]
        ) { _ in }

        #expect(HuggingFaceStub.started(path) == 1)
        #expect(try Data(contentsOf: folder.appending(path: "model.bin")) == body)
    }

    @Test func removeAll_deletesEveryModelPartialFileAndThePauseDetector() async throws {
        let root = temporaryFolder()
        let manager = FileManager.default
        for folder in ["parakeet-v2", "example-org--found-coreml/Encoder.mlmodelc", "PauseDetector"] {
            try manager.createDirectory(at: root.appending(path: folder), withIntermediateDirectories: true)
        }
        try Data().write(to: root.appending(path: "parakeet-v2/.complete"))
        try Data([1, 2, 3]).write(to: root.appending(path: "example-org--found-coreml/Encoder.mlmodelc/coremldata.bin.partial"))
        try Data().write(to: root.appending(path: "PauseDetector/.complete"))
        // A download under way, held mid-file.
        let repo = "example-org/clear-\(UUID().uuidString)"
        let running = spec(repo)
        let path = HuggingFaceStub.path(repo: repo, revision: revision, file: "model.bin")
        HuggingFaceStub.serve(body, at: path, hold: true)
        let library = library(root: root)
        library.download(running)
        try await expectEventually { HuggingFaceStub.started(path) == 1 }

        await library.removeAll()

        #expect(!manager.fileExists(atPath: root.path))
        #expect(library.install(of: running) == .notInstalled)
        #expect(library.install(of: .parakeetV2) == .notInstalled)
        HuggingFaceStub.release(path)
    }
}

/// The take's spans when the pause detector fails partway.
struct SpeechTakeCutTests {
    /// Speech in every block; a pause where the test says; an error from block `failAt` (1-based) on.
    private final class Finder: PauseFinding, @unchecked Sendable {
        private let lock = NSLock()
        private var count = 0
        let failAt: Int?
        let pauses: [Int: Int]

        init(failAt: Int?, pauses: [Int: Int] = [:]) {
            self.failAt = failAt
            self.pauses = pauses
        }

        struct Broken: Error {}

        func add(_ samples: [Float]) async throws -> PauseFinder.Block {
            let block = lock.withLock {
                count += 1
                return count
            }
            if let failAt, block >= failAt { throw Broken() }
            return PauseFinder.Block(probability: 0.9, pauseStart: pauses[block])
        }
    }

    private let size = PauseFinder.blockSize

    private func run(blocks: Int, finder: Finder) async -> (spans: [Range<Int>], tail: Range<Int>?) {
        let (stream, feed) = AsyncStream.makeStream(of: [Float].self)
        for _ in 0 ..< blocks { feed.yield([Float](repeating: 0.1, count: size)) }
        feed.finish()
        let (spans, spanFeed) = AsyncStream.makeStream(of: Range<Int>.self)
        let tail = await SpeechTake.cut(stream, finder: finder, into: spanFeed)
        var cut: [Range<Int>] = []
        for await span in spans { cut.append(span) }
        return (cut, tail)
    }

    @Test func detectorFails_theRestOfTheTakeIsTheTail() async {
        let result = await run(blocks: 6, finder: Finder(failAt: 3))
        #expect(result.spans.isEmpty)
        #expect(result.tail == 0 ..< 6 * size)
    }

    @Test func detectorFailsAfterAPause_theTailStartsAtTheCut() async {
        // Block 2 completes a pause that started at the end of block 1.
        let result = await run(blocks: 6, finder: Finder(failAt: 4, pauses: [2: size]))
        let cut = (size + 2 * size) / 2
        #expect(result.spans == [0 ..< cut])
        #expect(result.tail == cut ..< 6 * size)
    }

    @Test func detectorWorks_theTailIsAfterTheLastCut() async {
        let result = await run(blocks: 4, finder: Finder(failAt: nil, pauses: [2: size]))
        let cut = (size + 2 * size) / 2
        #expect(result.spans == [0 ..< cut])
        #expect(result.tail == cut ..< 4 * size)
    }
}
