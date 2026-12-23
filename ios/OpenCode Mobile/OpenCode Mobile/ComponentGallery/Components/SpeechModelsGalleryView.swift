import SwiftUI
import VoiceEngineKit

/// Speech models (#1347) over a fake engine and fake search, so every state shows with no network or download: the
/// dictation card in each phase, the composer's setup card, the pills, and the whole screen.
struct SpeechModelsGalleryView: View {
    @State private var engine = GallerySpeechModelEngine()
    @State private var store: SpeechModelsStore?
    @State private var scenario = GallerySpeechModelScenario.notDownloaded
    @State private var showScreen = false

    var body: some View {
        VStack(alignment: .leading, spacing: 20) {
            Text("Pick a state, then open the screen. The engine and search are fakes; nothing downloads.")
                .font(OpenCodeTypography.bodySecondary)
                .foregroundStyle(OpenCodeColors.textBase)
                .fixedSize(horizontal: false, vertical: true)

            Picker("State", selection: $scenario) {
                ForEach(GallerySpeechModelScenario.allCases, id: \.self) { scenario in
                    Text(verbatim: scenario.title).tag(scenario)
                }
            }
            .pickerStyle(.menu)
            .accessibilityIdentifier("speechModelsGalleryState")

            if let store {
                let card = SpeechModelsViewModel.card(store)
                Text("Settings card")
                    .font(OpenCodeTypography.heading)
                    .foregroundStyle(OpenCodeColors.textStrong)
                SpeechModelCardView(card: card) { _ in }

                Text("Composer setup card")
                    .font(OpenCodeTypography.heading)
                    .foregroundStyle(OpenCodeColors.textStrong)
                SpeechModelCardView(card: card, docked: true) { _ in }
                    .padding(12)
                    .background(OpenCodeColors.surfaceRaisedBase, in: RoundedRectangle(cornerRadius: 24))

                Text("Pills")
                    .font(OpenCodeTypography.heading)
                    .foregroundStyle(OpenCodeColors.textStrong)
                HStack(spacing: 8) {
                    OpenCodeFloatingPill(layout: .progress(label: "Speech model 26%", fraction: 0.26), state: .live)
                    OpenCodeFloatingPill(layout: .progress(label: "Setting up…", fraction: nil), state: .live)
                }
                HStack(spacing: 8) {
                    OpenCodeFloatingPill(layout: .label("Download interrupted"), state: .error)
                    OpenCodeFloatingPill(layout: .iconLabel(icon: .check, label: "Parakeet V2 is ready"), state: .ready)
                }
                OpenCodeFloatingPill(layout: .closable(label: "Try dictation", icon: .mic), state: .ready, action: {}, onClose: {})

                OpenCodeButton(variant: .fullWidthText(title: .verbatim("Open Speech models"))) { showScreen = true }
                    .accessibilityIdentifier("speechModelsGalleryOpen")
            }
        }
        .task(id: scenario) { apply(scenario) }
        .navigationDestination(isPresented: $showScreen) {
            if let store {
                SpeechModelsView(model: SpeechModelsViewModel(store: store, searcher: GallerySpeechModelSearch()))
            }
        }
    }

    private func apply(_ scenario: GallerySpeechModelScenario) {
        store = scenario.makeStore(engine: engine)
    }
}

/// The states the gallery offers, by the chosen (suggested) model's phase.
enum GallerySpeechModelScenario: CaseIterable {
    case notDownloaded
    case downloading
    case waitingForWiFi
    case settingUp
    case failed
    case ready
    case readyWithTwo
    case noModelForLanguage
    case noModelNoBuiltIn

    var title: String {
        switch self {
        case .notDownloaded: "Not downloaded"
        case .downloading: "Downloading"
        case .waitingForWiFi: "Waiting for Wi-Fi"
        case .settingUp: "Setting up (Redux)"
        case .failed: "Download failed"
        case .ready: "Ready"
        case .readyWithTwo: "Two models on the phone"
        case .noModelForLanguage: "No model for the language"
        case .noModelNoBuiltIn: "No model, no built-in (iOS 18–25)"
        }
    }

    var spoken: String {
        switch self {
        case .noModelForLanguage, .noModelNoBuiltIn: "zh"
        default: "en"
        }
    }

    /// Built-in dictation is listed (iOS 26 and later).
    var hasBuiltIn: Bool { self != .noModelNoBuiltIn }

    /// The model picked instead of the suggestion: only Redux sets up after its download.
    var chosen: String? {
        self == .settingUp ? SpeechModelCatalog.parakeetRedux.id : nil
    }

    var phases: [String: SpeechModelPhase] {
        let v2 = SpeechModelCatalog.parakeetV2
        let total = v2.bytes
        switch self {
        case .notDownloaded, .noModelForLanguage, .noModelNoBuiltIn: return [:]
        case .downloading:
            return [v2.id: .downloading(fraction: 0.26, done: total * 26 / 100, total: total)]
        case .waitingForWiFi:
            return [v2.id: .waitingForWiFi(fraction: 0.4, done: total * 4 / 10, total: total)]
        case .settingUp:
            return [SpeechModelCatalog.parakeetRedux.id: .settingUp]
        case .failed: return [v2.id: .failed(.network)]
        case .ready: return [v2.id: .installed]
        case .readyWithTwo: return [v2.id: .installed, SpeechModelCatalog.parakeetUltra.id: .installed]
        }
    }

    /// A store in this state over the fake engine, with its own empty preferences.
    @MainActor
    func makeStore(engine: GallerySpeechModelEngine) -> SpeechModelsStore {
        let defaults = UserDefaults(suiteName: "speech-models-gallery") ?? .standard
        defaults.removePersistentDomain(forName: "speech-models-gallery")
        engine.phases = phases
        let store = SpeechModelsStore(
            engine: engine,
            preferences: SpeechModelPreferences(defaults: defaults),
            hasBuiltIn: hasBuiltIn,
            deviceLanguage: spoken
        )
        if let chosen { store.pick(chosen) }
        return store
    }
}

/// Phases set by the gallery; actions do nothing.
@MainActor
final class GallerySpeechModelEngine: SpeechModelEngine {
    var phases: [String: SpeechModelPhase] = [:]
    var supportsDownloads: Bool { true }
    var onChange: (@MainActor () -> Void)?

    func phase(of model: SpeechModel) -> SpeechModelPhase { phases[model.id] ?? .none }
    func download(_ model: SpeechModel) {}
    func cancelDownload() {}
    func forget(_ model: SpeechModel) {}
    func allowMobileData() {}
    func remove(_ model: SpeechModel) async {
        phases[model.id] = nil
        onChange?()
    }
    func removeAll() async {
        phases = [:]
        onChange?()
    }
    func makeTake(for model: SpeechModel) async throws -> any SpeechModelTake { throw SpeechEngineError.modelNotInstalled }
}

/// Canned results: the catalogue's publisher and one other, with example names.
struct GallerySpeechModelSearch: SpeechModelSearching {
    func search(_ query: String) async throws -> [SpeechModel] {
        let found = SpeechModel(
            id: "example-org/parakeet-tdt-demo-coreml",
            name: "parakeet-tdt-demo-coreml",
            bytes: 480_000_000,
            languages: .only(["en"]),
            spec: SpeechModelSpec(
                id: "example-org-parakeet-tdt-demo-coreml",
                repo: "example-org/parakeet-tdt-demo-coreml",
                revision: "0000000000000000000000000000000000000000",
                contract: .v2,
                bytes: 480_000_000
            ),
            publisher: "example-org",
            isUntested: true
        )
        let german = SpeechModel(
            id: "example-org/parakeet-de-demo-coreml",
            name: "parakeet-de-demo-coreml",
            bytes: 610_000_000,
            languages: .only(["de"]),
            spec: SpeechModelSpec(
                id: "example-org-parakeet-de-demo-coreml",
                repo: "example-org/parakeet-de-demo-coreml",
                revision: "0000000000000000000000000000000000000000",
                contract: .v3,
                bytes: 610_000_000
            ),
            publisher: "example-org",
            isUntested: true
        )
        let all = SpeechModelCatalog.downloads + [found, german]
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
        return trimmed.isEmpty ? SpeechModelCatalog.downloads : all.filter { $0.name.lowercased().contains(trimmed) }
    }
}
