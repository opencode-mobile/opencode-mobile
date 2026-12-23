import Foundation

/// What the model sheet lists for one catalog and one profile's preferences. Speed variants
/// fold into their standard model; hidden models leave every list, Favorites included, but
/// keep their star.
struct ModelPickerContent: Equatable {
    enum Tab: Hashable {
        case favorites
        case providers
    }

    /// Visible starred models, in starred order.
    let favorites: [ModelSelectionOption]
    /// The model in use, when it is visible and not starred; listed apart on Favorites.
    let current: ModelSelectionOption?
    /// Providers with at least one visible model, each with its visible models.
    let providers: [ModelSelectionProvider]
    /// Favorites has something to edit: a favorite to remove, or a Current model to add.
    /// Removing the last favorite with no Current row left ends edit mode.
    var canEditFavorites: Bool { !favorites.isEmpty || current != nil }

    /// The tab the sheet opens on: Favorites while it has a visible model.
    var initialTab: Tab { favorites.isEmpty ? .providers : .favorites }

    /// Where the sheet opens: Favorites when a starred model is visible, otherwise the Providers
    /// list. Never inside a provider, not even the current model's (#1278).
    var opening: ModelPickerLocation { ModelPickerLocation(tab: initialTab, providerID: nil) }

    init(options: [ModelSelectionOption], preferences: ModelPreferences, selected: ModelSelectionOption?) {
        let catalog = ModelSelectionCatalog(options: options, serverDefault: nil)
        let standard = catalog.standardOptions
        let visible = standard.filter { preferences.isVisible($0) }
        let byKey = Dictionary(visible.map { ($0.preferenceKey, $0) }, uniquingKeysWith: { first, _ in first })
        favorites = preferences.favorites.compactMap { byKey[$0] }
        let selectedStandard = selected.map { catalog.standardOption(for: $0) }
        current = selectedStandard.flatMap { option in
            preferences.isVisible(option) && !preferences.isFavorite(option.preferenceKey) ? option : nil
        }
        providers = ModelSelectionCatalog.providers(of: visible)
    }
}

/// Where the model sheet is: a tab, and the provider drilled into on Providers.
struct ModelPickerLocation: Equatable {
    var tab: ModelPickerContent.Tab
    var providerID: String?
}

/// One row of Manage models.
struct ManagedModel: Equatable, Identifiable {
    let option: ModelSelectionOption
    let isVisible: Bool
    /// The user set this model's visibility; otherwise the catalog default decides.
    let isOverridden: Bool

    var id: String { option.id }
}

struct ManagedModelProvider: Equatable, Identifiable {
    let id: String
    let label: String
    let models: [ManagedModel]

    var hasOverrides: Bool { models.contains(where: \.isOverridden) }
    var allVisible: Bool { models.allSatisfy(\.isVisible) }
    var noneVisible: Bool { !models.contains(where: \.isVisible) }
    /// How many of the provider's models are shown, for the "5 of 7" beside its name.
    var shownCount: Int { models.filter(\.isVisible).count }

    /// False for a bulk action that would leave every model as it is.
    func allows(_ action: ProviderVisibilityAction) -> Bool {
        switch action {
        case .showAll: !allVisible
        case .hideAll: !noneVisible
        case .reset: hasOverrides
        }
    }
}

extension ManagedModelProvider {
    static let shortListSize = 3

    /// The rows Manage models lists before the user opens the full list: the first few models
    /// that were shown when the screen opened. Reading the preferences from that moment keeps a
    /// row in place when its switch goes off. Every model when a footer would stand in for a
    /// single row or none.
    func shortList(preferencesAtOpen: ModelPreferences) -> [ManagedModel] {
        guard models.count > Self.shortListSize + 1 else { return models }
        return Array(models.lazy.filter { preferencesAtOpen.isVisible($0.option) }.prefix(Self.shortListSize))
    }
}

/// Every standard model, hidden ones included, grouped by provider in picker order.
enum ManagedModels {
    static func providers(
        options: [ModelSelectionOption],
        preferences: ModelPreferences,
        filter: String = ""
    ) -> [ManagedModelProvider] {
        let standard = ModelSelectionCatalog(options: options, serverDefault: nil).standardOptions
            .filter { $0.matchesFilter(filter) }
        return ModelSelectionCatalog.providers(of: standard).map { provider in
            ManagedModelProvider(
                id: provider.id,
                label: provider.label,
                models: provider.models.map { option in
                    ManagedModel(
                        option: option,
                        isVisible: preferences.isVisible(option),
                        isOverridden: preferences.hasOverride(option.preferenceKey)
                    )
                }
            )
        }
    }
}
