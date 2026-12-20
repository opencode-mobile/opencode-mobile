// swift-tools-version: 6.2
import PackageDescription

// Hex Code's on-device speech engine on iOS: Parakeet V2 through FluidAudio (CoreML), and the 16 kHz recorder.
// adapter/ios/VoiceEngine.swift is the public surface the app uses, with ModelDownload.swift for the speech model's
// download progress (bytes, speed, retry countdown).
let package = Package(
    name: "VoiceEngineKit",
    platforms: [.iOS(.v18)],
    products: [
        .library(name: "VoiceEngineKit", targets: ["VoiceEngineKit"]),
    ],
    dependencies: [
        // ASR only: no traits leaves out FluidAudio's text-to-speech (and its G2P bundle), speaker diarization and
        // the NeMo text-normalisation library, which the engine never uses. Traits need swift-tools-version 6.2.
        .package(url: "https://github.com/FluidInference/FluidAudio.git", exact: "0.18.5", traits: []),
    ],
    targets: [
        .target(
            name: "VoiceEngineKit",
            dependencies: [.product(name: "FluidAudio", package: "FluidAudio")],
            path: "adapter/ios"
        ),
    ],
    swiftLanguageModes: [.v6]
)
