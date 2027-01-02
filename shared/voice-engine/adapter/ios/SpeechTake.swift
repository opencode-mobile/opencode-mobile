@preconcurrency import AVFAudio
import Foundation
import os

/// One take with a downloaded model: the microphone at 16 kHz mono, held in memory only (nothing is written to disk
/// and nothing leaves the phone). With a pause detector, each span that ends at a pause is transcribed while the
/// person keeps talking and `onText` gets the text so far; without one, the whole take is transcribed at `finish()`.
/// The microphone starts before the model has loaded, so nothing said while it loads is lost.
@MainActor
public final class SpeechTake {
    private let load: @MainActor () async throws -> any SpeechModelTranscribing
    private var model: Task<any SpeechModelTranscribing, Error>?
    private let finder: PauseFinder?
    private let engine = AVAudioEngine()
    private var audio: TakeAudio?
    private var cutter: Task<Range<Int>?, Never>?
    private var spans: AsyncStream<Range<Int>>.Continuation?
    private var transcription: Task<Void, Never>?
    private var text: [String] = []
    private var spanFailure: Error?
    private var onText: (@MainActor (String) -> Void)?
    private var running = false

    public convenience init(transcriber: any SpeechModelTranscribing, pauseFinder: PauseFinder?) {
        self.init(pauseFinder: pauseFinder) { transcriber }
    }

    /// `transcriber` loads the model; it starts with the microphone, and a failure ends the take at `finish()`.
    public init(pauseFinder: PauseFinder?, transcriber: @escaping @MainActor () async throws -> any SpeechModelTranscribing) {
        load = transcriber
        finder = pauseFinder
    }

    /// Whether this take shows text at pauses.
    public var findsPauses: Bool { finder != nil }

    /// Starts the microphone. `onLevel` gets the loudness, 0 to 1, for each buffer the microphone delivers.
    public func start(
        onLevel: @escaping @MainActor (Double) -> Void,
        onText: @escaping @MainActor (String) -> Void
    ) throws {
        guard !running else { return }
        self.onText = onText
        let session = AVAudioSession.sharedInstance()
        do {
            try session.setCategory(.record, mode: .measurement)
            try session.setActive(true)
        } catch {
            throw SpeechEngineError.microphoneUnavailable
        }
        let input = engine.inputNode
        let format = input.outputFormat(forBus: 0)
        guard format.sampleRate > 0, format.channelCount > 0,
              let target = AVAudioFormat(commonFormat: .pcmFormatFloat32, sampleRate: 16_000, channels: 1, interleaved: false),
              let converter = AVAudioConverter(from: format, to: target)
        else {
            Self.release(session)
            throw SpeechEngineError.microphoneUnavailable
        }
        let (blocks, feed) = AsyncStream.makeStream(of: [Float].self, bufferingPolicy: .unbounded)
        let audio = TakeAudio(converter: converter, format: target, blocks: finder == nil ? nil : feed) { level in
            Task { @MainActor in onLevel(level) }
        }
        self.audio = audio
        Self.installTap(on: input, format: format, into: audio)
        engine.prepare()
        do {
            try engine.start()
        } catch {
            input.removeTap(onBus: 0)
            self.audio = nil
            Self.release(session)
            throw SpeechEngineError.microphoneUnavailable
        }
        running = true
        let load = self.load
        model = Task { try await load() }
        guard let finder else { return }
        let (closed, spanFeed) = AsyncStream.makeStream(of: Range<Int>.self, bufferingPolicy: .unbounded)
        spans = spanFeed
        cutter = Task.detached(priority: .userInitiated) {
            await Self.cut(blocks, finder: finder, into: spanFeed)
        }
        transcription = Task { [weak self] in
            for await span in closed {
                guard let self, let samples = self.audio?.samples(span) else { continue }
                await self.add(samples)
            }
        }
    }

    /// Stops the microphone and returns the take's whole text, possibly empty. Throws `CancellationError` when
    /// `cancel()` ended it first.
    public func finish() async throws -> String {
        guard running, let audio else { throw CancellationError() }
        stopMicrophone()
        audio.flush()
        if let cutter {
            let tail = await cutter.value
            await transcription?.value
            if let tail { await add(audio.samples(tail)) }
        } else {
            await add(audio.samples(0 ..< audio.count))
        }
        guard running else { throw CancellationError() }
        let result = text.joined(separator: " ")
        let failure: (any Error)? = if case let .failure(error) = await model?.result { error } else { spanFailure }
        end()
        if let failure { throw failure }
        return result
    }

    /// Feeds the take's blocks to the pause detector and sends each span that ends at a pause; returns the audio
    /// after the last cut. If the detector fails, the rest of the take, from the last cut on, becomes that tail and
    /// is transcribed at the end: the failed block and those after it still count.
    nonisolated static func cut(
        _ blocks: AsyncStream<[Float]>,
        finder: some PauseFinding,
        into spans: AsyncStream<Range<Int>>.Continuation
    ) async -> Range<Int>? {
        var cut = SpanCutter()
        var working = true
        for await block in blocks {
            guard working else {
                cut.pass(count: block.count)
                continue
            }
            do {
                let result = try await finder.add(block)
                if let span = cut.add(count: block.count, probability: result.probability, pauseStart: result.pauseStart) {
                    spans.yield(span)
                }
            } catch {
                working = false
                cut.pass(count: block.count)
            }
        }
        spans.finish()
        return cut.tail
    }

    /// Drops the take.
    public func cancel() {
        guard running else { return }
        stopMicrophone()
        audio?.endBlocks()
        end()
    }

    private func add(_ samples: [Float]) async {
        // Under a quarter second holds no word.
        guard running, samples.count >= 4_000, let model else { return }
        // The model didn't load: `finish()` reports it.
        guard let transcriber = try? await model.value, running else { return }
        do {
            let words = try await transcriber.transcribe(samples: samples)
            guard running else { return }
            text.append(words)
            onText?(text.joined(separator: " "))
        } catch SpeechEngineError.noSpeech {
            return
        } catch {
            // Keep reporting later words for review, but never certify a take with a missing span.
            if running { spanFailure = error }
        }
    }

    private func stopMicrophone() {
        engine.inputNode.removeTap(onBus: 0)
        if engine.isRunning { engine.stop() }
        Self.release(AVAudioSession.sharedInstance())
    }

    private func end() {
        running = false
        cutter?.cancel()
        transcription?.cancel()
        spans?.finish()
        cutter = nil
        transcription = nil
        spans = nil
        audio = nil
        model = nil
        onText = nil
        text = []
        spanFailure = nil
    }

    /// Taps `node` into `audio`. The block runs on the audio thread: installed here, outside the main actor, it
    /// carries no isolation; installed inline in `start`, Swift 6 would make it main-actor isolated and trap on the
    /// first buffer.
    nonisolated static func installTap(on node: AVAudioNode, format: AVAudioFormat, into audio: TakeAudio) {
        node.installTap(onBus: 0, bufferSize: 2048, format: format) { buffer, _ in audio.add(buffer) }
    }

    /// Gives the audio session back, so other apps' sound resumes.
    private static func release(_ session: AVAudioSession) {
        try? session.setActive(false, options: .notifyOthersOnDeactivation)
    }
}

/// Where a take is cut: at the middle of each pause the detector finds, or every 15 s of talk without one, so no
/// span grows past what Parakeet reads well. A span with no block that sounded like speech isn't sent.
struct SpanCutter: Equatable, Sendable {
    static let sampleRate = 16_000
    static let longest = 15 * sampleRate
    static let speech: Float = 0.5

    private(set) var lastCut = 0
    private(set) var position = 0
    private var heard = false

    mutating func add(count: Int, probability: Float, pauseStart: Int?) -> Range<Int>? {
        position += count
        if probability >= Self.speech { heard = true }
        let cut: Int
        if let pauseStart {
            cut = (pauseStart + position) / 2
        } else if position - lastCut >= Self.longest {
            cut = position - count / 2
        } else {
            return nil
        }
        guard cut > lastCut, heard else { return nil }
        let span = lastCut ..< cut
        lastCut = cut
        heard = false
        return span
    }

    /// A block the pause detector couldn't read: it counts toward the tail, with no cut.
    mutating func pass(count: Int) {
        position += count
    }

    /// The audio after the last cut, when there is any.
    var tail: Range<Int>? {
        position > lastCut ? lastCut ..< position : nil
    }
}

/// The take's audio, written on the audio thread: converted to 16 kHz, kept whole, and cut into the pause
/// detector's blocks.
final class TakeAudio: @unchecked Sendable {
    private let converter: AVAudioConverter
    private let format: AVAudioFormat
    private let blocks: AsyncStream<[Float]>.Continuation?
    private let level: @Sendable (Double) -> Void
    private let lock = NSLock()
    private var all: [Float] = []
    private var sent = 0
    private var lastLevel = 0.0

    init(
        converter: AVAudioConverter,
        format: AVAudioFormat,
        blocks: AsyncStream<[Float]>.Continuation?,
        level: @escaping @Sendable (Double) -> Void
    ) {
        self.converter = converter
        self.format = format
        self.blocks = blocks
        self.level = level
    }

    var count: Int { lock.withLock { all.count } }

    func samples(_ range: Range<Int>) -> [Float] {
        lock.withLock {
            let upper = min(range.upperBound, all.count)
            guard range.lowerBound < upper else { return [] }
            return Array(all[range.lowerBound ..< upper])
        }
    }

    func add(_ buffer: AVAudioPCMBuffer) {
        let ratio = format.sampleRate / buffer.format.sampleRate
        let capacity = AVAudioFrameCount((Double(buffer.frameLength) * ratio).rounded(.up)) + 32
        guard let output = AVAudioPCMBuffer(pcmFormat: format, frameCapacity: capacity) else { return }
        var given = false
        var error: NSError?
        converter.convert(to: output, error: &error) { _, status in
            if given {
                status.pointee = .noDataNow
                return nil
            }
            given = true
            status.pointee = .haveData
            return buffer
        }
        guard error == nil, output.frameLength > 0, let channel = output.floatChannelData?[0] else { return }
        let samples = Array(UnsafeBufferPointer(start: channel, count: Int(output.frameLength)))
        var sum: Float = 0
        for sample in samples { sum += sample * sample }
        let rms = Double((sum / Float(samples.count)).squareRoot())
        // Loudness is logarithmic: about -50 dB (a room) to -20 dB (close speech) maps onto 0 to 1.
        let loudness = rms > 0 ? min(1, max(0, (20 * log10(rms) + 50) / 30)) : 0
        let ready: [[Float]] = lock.withLock {
            all.append(contentsOf: samples)
            var out: [[Float]] = []
            while blocks != nil, all.count - sent >= PauseFinder.blockSize {
                out.append(Array(all[sent ..< sent + PauseFinder.blockSize]))
                sent += PauseFinder.blockSize
            }
            return out
        }
        ready.forEach { blocks?.yield($0) }
        level(loudness)
    }

    /// The take ended: the last, shorter block goes to the pause detector.
    func flush() {
        let rest: [Float]? = lock.withLock {
            guard blocks != nil, all.count > sent else { return nil }
            defer { sent = all.count }
            return Array(all[sent...])
        }
        if let rest { blocks?.yield(rest) }
        blocks?.finish()
    }

    /// The take was dropped: no more blocks.
    func endBlocks() {
        blocks?.finish()
    }
}
