// swift-tools-version: 6.2
import PackageDescription

// The design system library: style files in, SwiftUI components out. It depends on nothing else in
// this repository. macOS is listed only so `swift test` runs without a simulator.
let package = Package(
    name: "DesignSystemKit",
    platforms: [.iOS("17.5"), .macOS("14.0")],
    products: [
        .library(name: "DesignSystemKit", targets: ["DesignSystemKit"]),
        // What the playground app decides without drawing, here so `swift test` covers it.
        .library(name: "PlaygroundCore", targets: ["PlaygroundCore"]),
    ],
    targets: [
        .target(
            name: "DesignSystemKit",
            path: "Sources/DesignSystemKit",
            resources: [.copy("Resources/design-system")],
            swiftSettings: [.enableUpcomingFeature("MemberImportVisibility")]
        ),
        .target(
            name: "PlaygroundCore",
            dependencies: ["DesignSystemKit"],
            path: "Sources/PlaygroundCore",
            swiftSettings: [.enableUpcomingFeature("MemberImportVisibility")]
        ),
        // For the tests only: whether two drawings are the same.
        .target(name: "PictureComparison", path: "Tests/PictureComparison"),
        .testTarget(
            name: "PlaygroundCoreTests",
            dependencies: ["PlaygroundCore", "DesignSystemKit", "PictureComparison"],
            path: "Tests/PlaygroundCoreTests"
        ),
        .testTarget(
            name: "DesignSystemKitTests",
            dependencies: ["DesignSystemKit", "PictureComparison"],
            path: "Tests/DesignSystemKitTests"
        ),
    ],
    swiftLanguageModes: [.v6]
)
