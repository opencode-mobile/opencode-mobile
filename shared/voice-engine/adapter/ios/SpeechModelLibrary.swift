import FluidAudio
import Foundation
import os

/// Where one downloadable model stands on this phone.
public enum SpeechModelInstall: Equatable, Sendable {
    case notInstalled
    /// Files are coming: bytes on the phone, speed, and whether the connection dropped.
    case downloading(ModelDownload)
    /// Held back on a network that charges for data until Wi-Fi is back or `allowMobileData()`.
    case waitingForWiFi(ModelDownload)
    /// Downloaded; the first load is compiling the model (Redux).
    case settingUp
    case installed
    case failed(SpeechModelFailure)
}

/// Why a download or setup stopped, as typed values the app puts in its own words.
public enum SpeechModelFailure: Error, Equatable, Sendable {
    /// No connection, or it kept dropping.
    case network
    /// The repo or a file is gone or gated.
    case notFound
    /// The phone is out of space.
    case storageFull
    /// A file didn't match the hash Hugging Face lists for it.
    case verification
    /// The model downloaded but didn't load.
    case setup
}

/// What a take can fail with, for the app to put in its own words.
public enum SpeechEngineError: Error, Equatable, Sendable {
    /// The model heard nothing it could write down.
    case noSpeech
    case modelNotInstalled
    case microphoneDenied
    case microphoneUnavailable
}

/// Turns 16 kHz mono audio into text with a loaded model.
public protocol SpeechModelTranscribing: Sendable {
    /// Throws `SpeechEngineError.noSpeech` when there's no text.
    func transcribe(samples: [Float]) async throws -> String
}

/// The speech models on this phone, for an app that may fake it in tests.
@MainActor
public protocol SpeechModelInstalling: AnyObject {
    /// Called on the main actor after any model's install state changed.
    var onChange: (@MainActor () -> Void)? { get set }
    func install(of spec: SpeechModelSpec) -> SpeechModelInstall
    /// Starts (or resumes) `spec`'s download; one download runs at a time, so another one stops.
    func download(_ spec: SpeechModelSpec)
    /// Stops the download under way. Its partial files stay, so a later download resumes.
    func cancelDownload()
    /// Lets the download under way use a network that charges for data.
    func allowMobileData()
    /// Stops `spec`'s download if it runs and forgets a failure. Its files stay.
    func forget(_ spec: SpeechModelSpec)
    /// Unloads the model if it's in use and deletes its folder.
    func remove(_ spec: SpeechModelSpec) async
    /// Unloads and deletes every model, finished or not.
    func removeAll() async
    /// The loaded model, loading it first (and unloading another).
    func transcriber(for spec: SpeechModelSpec) async throws -> any SpeechModelTranscribing
    /// The pause detector, loaded once; nil when it can't load, so takes aren't split at pauses.
    func pauseFinder() async -> PauseFinder?
    /// Frees the loaded model's memory; the next `transcriber(for:)` loads it again.
    func unloadModel() async
}

/// Downloads speech models from Hugging Face into Application Support, one folder each, checks every file against
/// its hash, and loads them with FluidAudio's `AsrModels.loadLocal`. A folder is complete once its `.complete`
/// marker is written; a model that compiles slowly also gets `.setup` after its first load.
@MainActor
public final class SpeechModelLibrary: SpeechModelInstalling {
    public var onChange: (@MainActor () -> Void)?

    private let root: URL
    private let network: any NetworkCostWatching
    private let session: URLSession
    private let log: Logger

    private var active: (run: DownloadRun, task: Task<Void, Never>)?
    private var runCount: UInt64 = 0
    /// The last cancelled download, which may still be ending: the next one waits for it, so the two never write
    /// the same partial files and its late end can't touch the next one's state.
    private var ending: Task<Void, Never>?
    private var activeState: SpeechModelInstall?
    private var tracker: DownloadTracker?
    private var mobileDataAllowed = false
    private var networkWait: Task<Void, Never>?
    private var failures: [String: SpeechModelFailure] = [:]
    private var settingUp: String?
    private var loaded: (id: String, model: LoadedSpeechModel)?
    /// A load under way, so a warm-up and a take share it.
    private var loading: (id: String, task: Task<LoadedSpeechModel, Error>)?
    private var vad: VadManager?
    /// The pinned VAD didn't load from its checked folder; not tried again this launch.
    private var vadLoadFailed = false
    private var vadFetch: Task<Void, Never>?

    /// - Parameters:
    ///   - root: The folder models go in; Application Support's `SpeechModels` by default.
    ///   - logSubsystem: The app's logging subsystem.
    public init(
        root: URL? = nil,
        network: any NetworkCostWatching = NetworkCostMonitor(),
        session: URLSession = .shared,
        logSubsystem: String = Bundle.main.bundleIdentifier ?? "VoiceEngineKit"
    ) {
        self.root = root ?? Self.defaultRoot
        self.network = network
        self.session = session
        log = Logger(subsystem: logSubsystem, category: "speech-models")
    }

    public nonisolated static var defaultRoot: URL {
        URL.applicationSupportDirectory.appending(path: "SpeechModels", directoryHint: .isDirectory)
    }

    public func folder(for spec: SpeechModelSpec) -> URL {
        root.appending(path: spec.id.replacingOccurrences(of: "/", with: "--"), directoryHint: .isDirectory)
    }

    public func install(of spec: SpeechModelSpec) -> SpeechModelInstall {
        if active?.run.spec.id == spec.id, let activeState { return activeState }
        if settingUp == spec.id { return .settingUp }
        if let failure = failures[spec.id] { return .failed(failure) }
        return isComplete(spec) ? .installed : .notInstalled
    }

    /// Bytes of `spec` on the phone, partial files included. Walks its folder.
    public func bytesOnPhone(_ spec: SpeechModelSpec) -> Int64 {
        ParakeetTranscriber.folderBytes(folder(for: spec))
    }

    public func download(_ spec: SpeechModelSpec) {
        guard !isComplete(spec) else {
            changed()
            return
        }
        cancelDownload()
        failures[spec.id] = nil
        mobileDataAllowed = false
        let start = DownloadTracker(ModelDownload(done: 0, total: spec.bytes))
        tracker = start
        activeState = .downloading(start.download)
        runCount &+= 1
        let run = DownloadRun(spec: spec, id: runCount)
        let previous = ending
        let task: Task<Void, Never> = Task { [weak self] in
            await previous?.value
            await self?.run(run)
        }
        active = (run, task)
        changed()
    }

    public func cancelDownload() {
        guard let active else { return }
        active.task.cancel()
        ending = active.task
        networkWait?.cancel()
        self.active = nil
        activeState = nil
        tracker = nil
        changed()
    }

    public func allowMobileData() {
        mobileDataAllowed = true
        networkWait?.cancel()
    }

    public func forget(_ spec: SpeechModelSpec) {
        if active?.run.spec.id == spec.id { cancelDownload() }
        guard failures.removeValue(forKey: spec.id) != nil else { return }
        changed()
    }

    public func removeAll() async {
        cancelDownload()
        await ending?.value
        await unload()
        vadFetch?.cancel()
        vadFetch = nil
        vad = nil
        vadLoadFailed = false
        failures = [:]
        let root = root
        await Task.detached(priority: .utility) { () -> Void in _ = try? FileManager.default.removeItem(at: root) }.value
        changed()
    }

    public func remove(_ spec: SpeechModelSpec) async {
        if active?.run.spec.id == spec.id { cancelDownload() }
        await ending?.value
        if loaded?.id == spec.id || loading?.id == spec.id { await unload() }
        failures[spec.id] = nil
        let folder = folder(for: spec)
        await Task.detached(priority: .utility) { () -> Void in _ = try? FileManager.default.removeItem(at: folder) }.value
        changed()
    }

    public func unloadModel() async { await unload() }

    public func transcriber(for spec: SpeechModelSpec) async throws -> any SpeechModelTranscribing {
        if let loaded, loaded.id == spec.id { return loaded.model }
        if let loading, loading.id == spec.id { return try await loading.task.value }
        guard isComplete(spec) else { throw SpeechEngineError.modelNotInstalled }
        await unload()
        // Another caller may have started this load while the old model unloaded.
        if let loading, loading.id == spec.id { return try await loading.task.value }
        let folder = folder(for: spec)
        let task = Task { try await LoadedSpeechModel.load(from: folder, contract: spec.contract) }
        loading = (spec.id, task)
        let model: LoadedSpeechModel
        do {
            model = try await task.value
        } catch {
            if loading?.id == spec.id { loading = nil }
            throw error
        }
        guard loading?.id == spec.id else {
            // Removed, or another model asked for, while this one loaded.
            await model.unload()
            throw CancellationError()
        }
        loading = nil
        loaded = (spec.id, model)
        return model
    }

    /// Never waits on the network, so a take starts at once: until the pinned VAD is on the phone, a take gets none
    /// (its text comes at Done) and the VAD downloads in the background for the next one.
    public func pauseFinder() async -> PauseFinder? {
        if vad == nil, !vadLoadFailed {
            if isPauseDetectorComplete {
                do {
                    vad = try await PauseFinder.load(bundle: pauseDetectorFolder.appending(path: PauseDetectorModel.bundle))
                } catch {
                    vadLoadFailed = true
                    log.error("the pause detector didn't load, so takes aren't split: \(String(describing: error), privacy: .public)")
                }
            } else {
                fetchPauseDetector()
            }
        }
        return vad.map { PauseFinder(vad: $0) }
    }

    // MARK: - The pause detector

    private var pauseDetectorFolder: URL { root.appending(path: "PauseDetector", directoryHint: .isDirectory) }

    private var isPauseDetectorComplete: Bool {
        FileManager.default.fileExists(atPath: pauseDetectorFolder.appending(path: Self.completeMarker).path)
    }

    /// Downloads the pinned VAD in the background, every file checked against the commit's listing. About 1 MB, so
    /// it doesn't wait for Wi-Fi; a failure is tried again on the next take.
    private func fetchPauseDetector() {
        guard vadFetch == nil, !isPauseDetectorComplete else { return }
        let folder = pauseDetectorFolder
        let root = root
        let session = session
        vadFetch = Task { [weak self] in
            do {
                try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
                Self.excludeFromBackup(root)
                let info = try await Self.listing(repo: PauseDetectorModel.repo, revision: PauseDetectorModel.revision, session: session)
                guard let files = PauseDetectorModel.files(in: info) else { throw ModelFetchError.notFound }
                for file in files {
                    try await ModelFileFetch.fetch(
                        file,
                        repo: PauseDetectorModel.repo,
                        revision: PauseDetectorModel.revision,
                        into: folder,
                        allowsExpensiveNetwork: true,
                        protocolClasses: session.configuration.protocolClasses
                    ) { _ in }
                }
                try Data().write(to: folder.appending(path: Self.completeMarker))
            } catch {
                if !(error is CancellationError) {
                    self?.log.error("the pause detector didn't download: \(String(describing: error), privacy: .public)")
                }
            }
            self?.vadFetch = nil
        }
    }

    // MARK: - The download

    private func run(_ run: DownloadRun) async {
        let spec = run.spec
        let folder = folder(for: spec)
        do {
            try Task.checkCancellation()
            try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
            Self.excludeFromBackup(root)
            let files = try await files(of: spec)
            try await fetch(files, of: run, into: folder)
            try Data().write(to: folder.appending(path: Self.completeMarker))
            guard isCurrent(run) else { return }
            active = nil
            activeState = nil
            tracker = nil
            // So the first take finds pauses.
            fetchPauseDetector()
            if spec.slowFirstLoad { await setUp(spec) } else { changed() }
        } catch {
            guard isCurrent(run) else { return }
            active = nil
            activeState = nil
            tracker = nil
            if !(error is CancellationError) {
                log.error("model download stopped: \(String(describing: error), privacy: .public)")
                failures[spec.id] = Self.failure(for: error)
            }
            changed()
        }
    }

    /// The first load compiles the model; once it's done, later loads are quick.
    private func setUp(_ spec: SpeechModelSpec) async {
        settingUp = spec.id
        changed()
        do {
            _ = try await transcriber(for: spec)
            try Data().write(to: folder(for: spec).appending(path: Self.setupMarker))
        } catch {
            log.error("model setup failed: \(String(describing: error), privacy: .public)")
            failures[spec.id] = .setup
        }
        settingUp = nil
        changed()
    }

    private func files(of spec: SpeechModelSpec) async throws -> [SpeechModelFile] {
        if !spec.files.isEmpty { return spec.files }
        let info = try await Self.listing(repo: spec.repo, revision: spec.revision, session: session)
        let needed = Set(spec.contract.requiredFiles(of: info.files.map(\.path)))
        let files = info.files.filter { needed.contains($0.path) }
        guard !files.isEmpty, files.allSatisfy(\.isVerifiable) else { throw ModelFetchError.notFound }
        return files
    }

    /// A repo's files, sizes and hashes at `revision`.
    private nonisolated static func listing(repo: String, revision: String, session: URLSession) async throws -> HuggingFaceModelInfo {
        let (data, response) = try await session.data(from: HuggingFaceAPI.modelURL(repo: repo, revision: revision))
        let status = (response as? HTTPURLResponse)?.statusCode ?? 0
        guard status == 200 else { throw [401, 403, 404].contains(status) ? ModelFetchError.notFound : ModelFetchError.server(status) }
        return try HuggingFaceModelInfo.parse(data)
    }

    /// Every file, through `ResumableDownload` (retries with back-off, a stalled attempt counts as dropped), after
    /// waiting out a network that charges for data.
    private func fetch(_ files: [SpeechModelFile], of run: DownloadRun, into folder: URL) async throws {
        let spec = run.spec
        let total = files.reduce(Int64(0)) { $0 + $1.size }
        let protocolClasses = session.configuration.protocolClasses
        let (updates, sink) = AsyncStream.makeStream(of: DownloadTracker.Update.self)
        let attempts = OSAllocatedUnfairLock(initialState: 0)
        let reader = Task { [weak self] in
            for await update in updates { self?.apply(update, for: run) }
        }
        defer {
            sink.finish()
            reader.cancel()
        }
        sink.yield(.bytes(done: Self.doneBytes(files, in: folder), total: total, attempt: 0))
        while true {
            try await waitForNetwork(run)
            let allowsExpensive = mobileDataAllowed
            let fetch = ResumableDownload(
                isRetryable: Self.isRetryable,
                saved: { Self.doneBytes(files, in: folder) },
                attempt: { alive in
                    let attempt = attempts.withLock { count in
                        count += 1
                        return count
                    }
                    let lastReport = OSAllocatedUnfairLock(initialState: 0.0)
                    for file in files {
                        let before = Self.doneBytes(files, in: folder, excluding: file)
                        try await ModelFileFetch.fetch(
                            file,
                            repo: spec.repo,
                            revision: spec.revision,
                            into: folder,
                            allowsExpensiveNetwork: allowsExpensive,
                            protocolClasses: protocolClasses
                        ) { bytes in
                            alive()
                            let now = ProcessInfo.processInfo.systemUptime
                            let due = lastReport.withLock { last in
                                guard now - last >= 0.25 else { return false }
                                last = now
                                return true
                            }
                            if due { sink.yield(.bytes(done: before + bytes, total: total, attempt: attempt)) }
                        }
                        alive()
                        sink.yield(.bytes(done: Self.doneBytes(files, in: folder), total: total, attempt: attempt))
                    }
                }
            )
            do {
                try await fetch.run { event in sink.yield(.event(event, attempt: attempts.withLock { $0 })) }
                return
            } catch ModelFetchError.expensiveNetwork {
                continue
            }
        }
    }

    private func waitForNetwork(_ run: DownloadRun) async throws {
        while network.isExpensive, !mobileDataAllowed {
            if let tracker { publish(.waitingForWiFi(tracker.download), for: run) }
            let network = network
            let wait = Task { await network.waitUntilNotExpensive() }
            networkWait = wait
            await withTaskCancellationHandler {
                await wait.value
            } onCancel: {
                wait.cancel()
            }
            networkWait = nil
            try Task.checkCancellation()
        }
        if let tracker { publish(.downloading(tracker.download), for: run) }
    }

    private func apply(_ update: DownloadTracker.Update, for run: DownloadRun) {
        guard isCurrent(run), var tracker else { return }
        guard tracker.apply(update, uptime: ProcessInfo.processInfo.systemUptime, date: Date()) else { return }
        self.tracker = tracker
        if case .waitingForWiFi = activeState { return }
        publish(.downloading(tracker.download), for: run)
    }

    private func publish(_ state: SpeechModelInstall, for run: DownloadRun) {
        guard isCurrent(run), activeState != state else { return }
        activeState = state
        changed()
    }

    /// This run is the download under way: not one cancelled before it, even of the same model.
    private func isCurrent(_ run: DownloadRun) -> Bool { active?.run == run }

    private func changed() { onChange?() }

    /// Frees the loaded model. A load under way is abandoned; its caller frees what it loaded.
    private func unload() async {
        loading = nil
        guard let current = loaded else { return }
        loaded = nil
        await current.model.unload()
    }

    private func isComplete(_ spec: SpeechModelSpec) -> Bool {
        let folder = folder(for: spec)
        guard FileManager.default.fileExists(atPath: folder.appending(path: Self.completeMarker).path) else { return false }
        return !spec.slowFirstLoad || FileManager.default.fileExists(atPath: folder.appending(path: Self.setupMarker).path)
    }

    private static let completeMarker = ".complete"
    private static let setupMarker = ".setup"

    /// Bytes of `files` on the phone: whole files and partial ones.
    private nonisolated static func doneBytes(_ files: [SpeechModelFile], in folder: URL, excluding skipped: SpeechModelFile? = nil) -> Int64 {
        files.reduce(Int64(0)) { sum, file in
            guard file != skipped else { return sum }
            let target = folder.appending(path: file.path)
            if FileManager.default.fileExists(atPath: target.path) { return sum + file.size }
            let partial = target.appendingPathExtension("partial")
            let size = (try? FileManager.default.attributesOfItem(atPath: partial.path)[.size] as? NSNumber)?.int64Value ?? 0
            return sum + min(size, file.size)
        }
    }

    nonisolated static func isRetryable(_ error: any Error) -> Bool {
        if error is CancellationError { return false }
        if let error = error as? ModelFetchError {
            switch error {
            case .notFound, .verificationFailed, .expensiveNetwork: return false
            case let .server(status): return status >= 500 || status == 429
            }
        }
        if isOutOfSpace(error) { return false }
        return true
    }

    nonisolated static func failure(for error: any Error) -> SpeechModelFailure {
        if isOutOfSpace(error) { return .storageFull }
        switch error as? ModelFetchError {
        case .notFound: return .notFound
        case .verificationFailed: return .verification
        default: return .network
        }
    }

    private nonisolated static func isOutOfSpace(_ error: any Error) -> Bool {
        if let error = error as? CocoaError, error.code == .fileWriteOutOfSpace { return true }
        let ns = error as NSError
        return ns.domain == NSPOSIXErrorDomain && ns.code == Int(ENOSPC)
    }

    /// Models can always be downloaded again: they stay out of iCloud and device backups.
    private nonisolated static func excludeFromBackup(_ folder: URL) {
        var folder = folder
        var values = URLResourceValues()
        values.isExcludedFromBackup = true
        try? folder.setResourceValues(values)
    }
}

/// One start of a download: a cancelled run and the next one of the same model are different runs.
private struct DownloadRun: Equatable {
    let spec: SpeechModelSpec
    let id: UInt64
}

/// One loaded model on FluidAudio's `AsrManager`.
actor LoadedSpeechModel: SpeechModelTranscribing {
    private let manager: AsrManager

    private init(manager: AsrManager) {
        self.manager = manager
    }

    static func load(from folder: URL, contract: SpeechModelContract) async throws -> LoadedSpeechModel {
        let version = contract.version
        let models = try await Task.detached(priority: .userInitiated) {
            try AsrModels.loadLocal(from: folder, version: version)
        }.value
        let manager = AsrManager(config: .default)
        try await manager.loadModels(models)
        return LoadedSpeechModel(manager: manager)
    }

    func transcribe(samples: [Float]) async throws -> String {
        var audio = samples
        // Parakeet won't read under 0.3 s: short audio is padded with silence to half a second.
        if audio.count < 8_000 { audio.append(contentsOf: [Float](repeating: 0, count: 8_000 - audio.count)) }
        var state = TdtDecoderState.make(decoderLayers: await manager.decoderLayerCount)
        let result = try await manager.transcribe(audio, decoderState: &state)
        let text = result.text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else { throw SpeechEngineError.noSpeech }
        return text
    }

    func unload() async {
        await manager.cleanup()
    }
}
