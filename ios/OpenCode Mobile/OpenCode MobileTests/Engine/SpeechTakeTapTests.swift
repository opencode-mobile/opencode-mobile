import AVFAudio
import Foundation
import Testing
@testable import VoiceEngineKit

/// The microphone tap's block runs on the audio engine's own thread. Installed from the main actor with an inline
/// block, Swift 6 makes the block main-actor isolated and it traps on the first buffer. This installs the tap the
/// way `SpeechTake.start` does, from the main actor, on an offline engine (no microphone) rendered from a plain
/// thread: a regression crashes this test.
@MainActor
struct SpeechTakeTapTests {
    private static let format = AVAudioFormat(standardFormatWithSampleRate: 48_000, channels: 1)!

    /// A 440 Hz tone. Made outside the main actor, so its render block isn't isolated either.
    private nonisolated static func tone() -> AVAudioSourceNode {
        nonisolated(unsafe) var frame = 0
        return AVAudioSourceNode(format: format) { _, _, count, list -> OSStatus in
            for buffer in UnsafeMutableAudioBufferListPointer(list) {
                let samples = buffer.mData!.assumingMemoryBound(to: Float.self)
                for index in 0 ..< Int(count) {
                    samples[index] = 0.3 * sin(2 * .pi * 440 * Float(frame + index) / 48_000)
                }
            }
            frame += Int(count)
            return noErr
        }
    }

    @Test func tap_takesAudioOffTheMainThread() async throws {
        let engine = AVAudioEngine()
        let source = Self.tone()
        engine.attach(source)
        engine.connect(source, to: engine.mainMixerNode, format: Self.format)
        try engine.enableManualRenderingMode(.offline, format: Self.format, maximumFrameCount: 4_096)
        let target = try #require(AVAudioFormat(commonFormat: .pcmFormatFloat32, sampleRate: 16_000, channels: 1, interleaved: false))
        let converter = try #require(AVAudioConverter(from: Self.format, to: target))
        let audio = TakeAudio(converter: converter, format: target, blocks: nil) { _ in }
        SpeechTake.installTap(on: source, format: Self.format, into: audio)
        try engine.start()
        defer { engine.stop() }
        nonisolated(unsafe) let rendering = engine
        await withCheckedContinuation { (done: CheckedContinuation<Void, Never>) in
            Thread {
                if let output = AVAudioPCMBuffer(pcmFormat: rendering.manualRenderingFormat, frameCapacity: 4_096) {
                    // Half a second of audio.
                    for _ in 0 ..< 6 { _ = try? rendering.renderOffline(4_096, to: output) }
                }
                done.resume()
            }.start()
        }
        try await expectEventually { audio.count > 1_000 }
    }
}
