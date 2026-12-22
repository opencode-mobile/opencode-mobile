import Foundation
import UIKit
import VoiceEngineKit

/// The on-device speech engine as the app sees it, in product terms. The live one runs on iOS 18 and later; tests
/// and the gallery use fakes.
@MainActor
protocol SpeechModelEngine: AnyObject {
    /// Whether this phone can download models at all.
    var supportsDownloads: Bool { get }
    /// Called after any model's phase changed.
    var onChange: (@MainActor () -> Void)? { get set }
    func phase(of model: SpeechModel) -> SpeechModelPhase
    /// Starts or resumes `model`'s download; another download stops.
    func download(_ model: SpeechModel)
    func cancelDownload()
    /// Stops `model`'s download if it runs and forgets a failure. Partial files stay for a resume.
    func forget(_ model: SpeechModel)
    func allowMobileData()
    func remove(_ model: SpeechModel) async
    func removeAll() async
    /// A new take with `model`. The microphone starts at once; the model loads alongside, and a model that can't
    /// load makes `finish()` throw.
    func makeTake(for model: SpeechModel) async throws -> any SpeechModelTake
}

/// One take with a downloaded model: the microphone, text at pauses, the whole text at the end.
@MainActor
protocol SpeechModelTake: AnyObject {
    /// Text shows at pauses while recording; otherwise only after Done.
    var findsPauses: Bool { get }
    func start(onLevel: @escaping @MainActor (Double) -> Void, onText: @escaping @MainActor (String) -> Void) throws
    func finish() async throws -> String
    func cancel()
}

extension SpeechModelPhase {
    init(_ install: SpeechModelInstall, bytes: Int64) {
        switch install {
        case .notInstalled: self = .none
        case let .downloading(download):
            self = .downloading(fraction: download.fraction, done: download.done, total: download.total ?? bytes)
        case let .waitingForWiFi(download):
            self = .waitingForWiFi(fraction: download.fraction, done: download.done, total: download.total ?? bytes)
        case .settingUp: self = .settingUp
        case .installed: self = .installed
        case let .failed(reason): self = .failed(reason)
        }
    }
}

/// VoiceEngineKit's model library.
@available(iOS 18, *)
@MainActor
final class LiveSpeechModelEngine: SpeechModelEngine {
    private let library: any SpeechModelInstalling
    private var releasers: NotificationTokens?

    init(library: (any SpeechModelInstalling)? = nil, notifications: NotificationCenter = .default) {
        let library = library ?? SpeechModelLibrary()
        self.library = library
        library.onChange = { [weak self] in self?.onChange?() }
        // A loaded model holds hundreds of megabytes. Takes end in the background, so it goes then, or when
        // memory runs low; the next take loads it again.
        let names = [UIApplication.didReceiveMemoryWarningNotification, UIApplication.didEnterBackgroundNotification]
        releasers = NotificationTokens(center: notifications, tokens: names.map { name in
            notifications.addObserver(forName: name, object: nil, queue: .main) { [weak self] _ in
                MainActor.assumeIsolated {
                    guard let library = self?.library else { return }
                    Task { await library.unloadModel() }
                }
            }
        })
    }

    var supportsDownloads: Bool { true }
    var onChange: (@MainActor () -> Void)?

    func phase(of model: SpeechModel) -> SpeechModelPhase {
        guard let spec = model.spec else { return .installed }
        return SpeechModelPhase(library.install(of: spec), bytes: model.bytes)
    }

    func download(_ model: SpeechModel) {
        guard let spec = model.spec else { return }
        library.download(spec)
    }

    func cancelDownload() { library.cancelDownload() }

    func forget(_ model: SpeechModel) {
        guard let spec = model.spec else { return }
        library.forget(spec)
    }

    func allowMobileData() { library.allowMobileData() }

    func remove(_ model: SpeechModel) async {
        guard let spec = model.spec else { return }
        await library.remove(spec)
    }

    func removeAll() async { await library.removeAll() }

    func makeTake(for model: SpeechModel) async throws -> any SpeechModelTake {
        guard let spec = model.spec, library.install(of: spec) == .installed else { throw SpeechEngineError.modelNotInstalled }
        let finder = await library.pauseFinder()
        let library = library
        return LiveSpeechModelTake(take: SpeechTake(pauseFinder: finder) { try await library.transcriber(for: spec) })
    }
}

@MainActor
private final class LiveSpeechModelTake: SpeechModelTake {
    private let take: SpeechTake

    init(take: SpeechTake) {
        self.take = take
    }

    var findsPauses: Bool { take.findsPauses }

    func start(onLevel: @escaping @MainActor (Double) -> Void, onText: @escaping @MainActor (String) -> Void) throws {
        try take.start(onLevel: onLevel, onText: onText)
    }

    /// Empty text when nothing was said.
    func finish() async throws -> String {
        do {
            return try await take.finish()
        } catch SpeechEngineError.noSpeech {
            return ""
        }
    }

    func cancel() { take.cancel() }
}

/// Before iOS 18: no downloads. Built-in dictation, where the phone has it, still works.
@MainActor
final class UnsupportedSpeechModelEngine: SpeechModelEngine {
    var supportsDownloads: Bool { false }
    var onChange: (@MainActor () -> Void)?

    func phase(of model: SpeechModel) -> SpeechModelPhase { model.isBuiltIn ? .installed : .none }
    func download(_ model: SpeechModel) {}
    func cancelDownload() {}
    func forget(_ model: SpeechModel) {}
    func allowMobileData() {}
    func remove(_ model: SpeechModel) async {}
    func removeAll() async {}
    func makeTake(for model: SpeechModel) async throws -> any SpeechModelTake { throw SpeechEngineError.modelNotInstalled }
}

/// Observers that stop when their owner goes.
private final class NotificationTokens {
    private let center: NotificationCenter
    private let tokens: [any NSObjectProtocol]

    init(center: NotificationCenter, tokens: [any NSObjectProtocol]) {
        self.center = center
        self.tokens = tokens
    }

    deinit {
        tokens.forEach(center.removeObserver)
    }
}
