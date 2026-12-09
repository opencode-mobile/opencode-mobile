import SwiftUI

@main
struct HexCodeApp: App {
    @State private var app = HexAppModel()
    @AppStorage(HexAppearance.key) private var appearance: HexAppearance = .auto

    init() {
        StartupClock.mark("app init")
    }

    var body: some Scene {
        WindowGroup {
            Group {
                if Self.runsSpeechLab {
                    DictationScreen()
                } else if Self.showsGallery {
                    HexGallery().hexTheme(appearance.colorScheme)
                } else {
                    HexRootView(app: app, appearance: $appearance)
                        .hexTheme(appearance.colorScheme)
                }
            }
            .externalOpener(.hex)
        }
    }

    /// `-HexCodeGallery YES` opens the design system gallery on its own. Developer settings open it in
    /// debug builds too.
    private static var showsGallery: Bool {
        #if DEBUG
        return UserDefaults.standard.bool(forKey: "HexCodeGallery")
        #else
        return false
        #endif
    }

    /// `-HexCodeLab <folder>` and `-HexCodeSample <file>` open the dictation lab screen, which runs
    /// the speech model lab clip sets on the phone. Developer settings open it in debug builds as the
    /// Speech lab.
    private static var runsSpeechLab: Bool {
        #if DEBUG
        let defaults = UserDefaults.standard
        return defaults.string(forKey: "HexCodeLab") != nil || defaults.string(forKey: "HexCodeSample") != nil
        #else
        return false
        #endif
    }
}

struct HexRootView: View {
    let app: HexAppModel
    @Binding var appearance: HexAppearance

    var body: some View {
        Group {
            switch app.phase {
            case .launching:
                // The launch screen's look while the setup loads.
                HexColor.background.ignoresSafeArea().overlay { LaunchLogo() }
            case .firstRun:
                if let firstRun = app.firstRun {
                    FirstRunView(model: firstRun, onSample: { app.startSample() })
                }
            case .main:
                if let main = app.main {
                    HexMainView(main: main, voice: app.voice, appearance: $appearance, onForgetServer: {
                        Task { await app.startOver() }
                    })
                }
            }
        }
        .hexScreenBackground()
        .onAppear {
            NextFrame.after {
                StartupClock.mark("first frame")
                app.firstFrameDrawn()
            }
        }
        .task { await app.launch() }
    }
}
