import Foundation

/// The spoken language, the model choice and the models found by search, kept across launches. Cleared by Clear
/// All Data. Holds no audio or text.
struct SpeechModelPreferences {
    struct Saved: Codable, Equatable {
        var spoken: String?
        var chosen: String?
        var picked = false
        var active: String?
        /// Models added from search, pinned to their revision.
        var found: [SpeechModel] = []
        /// Languages whose no-model card got Not now in the composer. Optional, so state saved before it decodes.
        var declinedSetup: [String]?
        /// The "Try dictation" pill was closed or used. Optional, so state saved before it decodes.
        var inviteDismissed: Bool?
    }

    let defaults: UserDefaults

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
    }

    func load() -> Saved {
        guard let data = defaults.data(forKey: Self.key),
              let saved = try? JSONDecoder().decode(Saved.self, from: data)
        else { return Saved() }
        return saved
    }

    func save(_ saved: Saved) {
        guard let data = try? JSONEncoder().encode(saved) else { return }
        defaults.set(data, forKey: Self.key)
    }

    func clear() {
        defaults.removeObject(forKey: Self.key)
    }

    static let key = "speechModels.state"

    /// The device's language, as a two-letter code where it has one.
    static func deviceLanguage(_ preferred: [String] = Locale.preferredLanguages) -> String {
        guard let first = preferred.first else { return "en" }
        return Locale(identifier: first).language.languageCode?.identifier ?? "en"
    }
}
