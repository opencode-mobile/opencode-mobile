import Foundation
import Observation

/// A user override of a model's place in the picker. Without one the catalog's default decides.
enum ModelVisibilityOverride: String, Codable, Equatable, Sendable {
    case show
    case hide
}

/// Manage models' bulk actions for one provider. Raw values are the log tokens.
enum ProviderVisibilityAction: String, CaseIterable, Sendable {
    case showAll = "show-all"
    case hideAll = "hide-all"
    case reset

    /// Whether the action shows or hides every model; nil drops their overrides.
    var visible: Bool? {
        switch self {
        case .showAll: true
        case .hideAll: false
        case .reset: nil
        }
    }
}

/// What the user chose about models on one Connection Profile. Keys are
/// `ModelSelectionOption.preferenceKey` (`provider:model`) of standard models.
struct ModelPreferences: Codable, Equatable, Sendable {
    /// Starred models, in the order they were starred.
    var favorites: [String] = []
    var visibility: [String: ModelVisibilityOverride] = [:]
    /// The speed last chosen per model ("fast"); no entry is standard speed.
    var speeds: [String: String] = [:]

    func isFavorite(_ key: String) -> Bool { favorites.contains(key) }

    /// `visible = override ?? !hiddenByDefault`.
    func isVisible(_ option: ModelSelectionOption) -> Bool {
        switch visibility[option.preferenceKey] {
        case .show: true
        case .hide: false
        case nil: !option.hiddenByDefault
        }
    }

    func hasOverride(_ key: String) -> Bool { visibility[key] != nil }

    /// Sets a model's visibility. Matching its default clears the override, so a model the user
    /// shows again follows the automatic rule once more.
    mutating func setVisible(_ visible: Bool, for option: ModelSelectionOption) {
        let matchesDefault = visible != option.hiddenByDefault
        visibility[option.preferenceKey] = matchesDefault ? nil : (visible ? .show : .hide)
    }
}

/// Favorites, visibility overrides and remembered speeds, kept on the device per Connection
/// Profile. Only the agent default model is written to the server; these never are.
@MainActor
@Observable
final class ModelPreferencesStore {
    private var loaded: [String: ModelPreferences] = [:]
    /// nil keeps everything in memory (previews, an unbound composer).
    @ObservationIgnored private let defaults: UserDefaults?

    init(defaults: UserDefaults? = .standard) {
        self.defaults = defaults
    }

    /// Nothing is written to disk.
    static func inMemory() -> ModelPreferencesStore {
        ModelPreferencesStore(defaults: nil)
    }

    func preferences(for identity: ModelSelectionConnectionIdentity) -> ModelPreferences {
        let key = storageKey(identity)
        if let cached = loaded[key] { return cached }
        let stored = defaults?.data(forKey: key)
            .flatMap { try? JSONDecoder().decode(ModelPreferences.self, from: $0) } ?? ModelPreferences()
        // Reads during a view update must not mutate observed state; the cache fills on write.
        return stored
    }

    /// Stars or unstars `key`; returns whether it is now a favorite.
    @discardableResult
    func toggleFavorite(_ key: String, identity: ModelSelectionConnectionIdentity) -> Bool {
        var preferences = preferences(for: identity)
        let starred: Bool
        if let index = preferences.favorites.firstIndex(of: key) {
            preferences.favorites.remove(at: index)
            starred = false
        } else {
            preferences.favorites.append(key)
            starred = true
        }
        save(preferences, identity: identity)
        return starred
    }

    /// Shows or hides every model in `options`; see `ModelPreferences.setVisible`.
    func setVisible(_ visible: Bool, options: [ModelSelectionOption], identity: ModelSelectionConnectionIdentity) {
        var preferences = preferences(for: identity)
        for option in options {
            preferences.setVisible(visible, for: option)
        }
        save(preferences, identity: identity)
    }

    /// Sets (or with nil removes) the override of every key in `keys`.
    func setVisibility(_ value: ModelVisibilityOverride?, keys: [String], identity: ModelSelectionConnectionIdentity) {
        var preferences = preferences(for: identity)
        for key in keys {
            preferences.visibility[key] = value
        }
        save(preferences, identity: identity)
    }

    func setSpeed(_ speedID: String?, key: String, identity: ModelSelectionConnectionIdentity) {
        var preferences = preferences(for: identity)
        guard preferences.speeds[key] != speedID else { return }
        preferences.speeds[key] = speedID
        save(preferences, identity: identity)
    }

    /// Profile removal: its preferences go with it.
    func clear(identity: ModelSelectionConnectionIdentity) {
        let key = storageKey(identity)
        loaded[key] = nil
        defaults?.removeObject(forKey: key)
    }

    /// Clear all data.
    func clearAll() {
        loaded = [:]
        guard let defaults else { return }
        defaults.dictionaryRepresentation().keys
            .filter { $0.hasPrefix(Self.prefix) }
            .forEach(defaults.removeObject)
    }

    private func save(_ preferences: ModelPreferences, identity: ModelSelectionConnectionIdentity) {
        let key = storageKey(identity)
        loaded[key] = preferences
        guard let defaults else { return }
        do {
            defaults.set(try JSONEncoder().encode(preferences), forKey: key)
        } catch {
            DiagnosticLog.warning(.chat, "model.preferences save failed", error: error)
        }
    }

    private func storageKey(_ identity: ModelSelectionConnectionIdentity) -> String {
        Self.prefix + ConnectionIdentityKeys.current(identity)
    }

    private static let prefix = "modelPreferences.v1|"
}
