import DesignSystemKit
import PlaygroundCore
import SwiftUI
import UIKit

@main
struct DesignSystemPlaygroundApp: App {
    @State private var model = PlaygroundModel(drawnScreens: DrawnScreen.appIDs, isBuilt: { PageRegistry.pages[$0] != nil })

    init() { PlaygroundGlyphs.register() }

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(model)
                .dsTheme(style: model.style, themeID: model.themeID, dark: model.isDark)
                .dsWithoutGlass(model.hidesGlass)
                .task {
                    if model.wantsLandscape { await Landscape.turn() }
                    await CaptureSignal.sendWhenDrawn()
                }
        }
    }
}

/// `capture-ios.sh --size wide` starts the app with `-dsSize wide`, since `simctl` cannot turn a simulator.
@MainActor private enum Landscape {
    /// Asks for it, and waits until the window is wider than it is tall.
    static func turn() async {
        guard let scene = UIApplication.shared.connectedScenes.lazy.compactMap({ $0 as? UIWindowScene }).first else { return }
        scene.requestGeometryUpdate(.iOS(interfaceOrientations: .landscapeRight)) { print("landscape refused: \($0)") }
        for _ in 0 ..< 50 {
            if let size = scene.windows.first?.bounds.size, size.width > size.height { break }
            try? await Task.sleep(for: .milliseconds(100))
        }
        // Until the system has stopped turning it.
        try? await Task.sleep(for: .seconds(1))
    }
}

/// Tells `capture-ios.sh` that the page is on screen: it passes `-dsCaptureToken` and waits for a
/// file with that token.
private enum CaptureSignal {
    static func sendWhenDrawn() async {
        guard let token = UserDefaults.standard.string(forKey: "dsCaptureToken") else { return }
        try? await Task.sleep(for: .milliseconds(500))
        let file = URL.documentsDirectory.appending(path: "capture-ready")
        do { try Data(token.utf8).write(to: file) } catch { print("capture signal failed: \(error)") }
    }
}
