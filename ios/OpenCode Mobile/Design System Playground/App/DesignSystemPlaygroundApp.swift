import DesignSystemKit
import PlaygroundCore
import SwiftUI

@main
struct DesignSystemPlaygroundApp: App {
    @State private var model = PlaygroundModel()

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(model)
                .dsTheme(style: model.style, themeID: model.themeID, dark: model.isDark)
                .task { await CaptureSignal.sendWhenDrawn() }
        }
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
