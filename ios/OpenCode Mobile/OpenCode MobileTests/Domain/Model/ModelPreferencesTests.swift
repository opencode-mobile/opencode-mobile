import Foundation
import Testing
@testable import OpenCode_Mobile

/// Favorites, visibility overrides and speeds kept per Connection Profile (#1278), and what the
/// model sheet and Manage models list from them.
@MainActor
struct ModelPreferencesTests {
    private func defaults() -> UserDefaults {
        let name = "ModelPreferencesTests.\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: name)!
        defaults.removePersistentDomain(forName: name)
        return defaults
    }

    private func identity(_ id: String) -> ModelSelectionConnectionIdentity {
        var identity = ModelSelectionConnectionIdentity(serverBaseURL: "https://example.com", username: "opencode")
        identity.profileID = id
        return identity
    }

    private func option(_ provider: String, _ id: String, hidden: Bool = false, speed: ModelSpeed? = nil) -> ModelSelectionOption {
        ModelSelectionOption(
            providerID: provider,
            providerName: provider.capitalized,
            modelID: id,
            modelName: id,
            variants: [],
            speed: speed,
            hiddenByDefault: hidden
        )
    }

    @Test func favoritesAndOverrides_surviveARestartAndStayPerProfile() {
        let storage = defaults()
        let store = ModelPreferencesStore(defaults: storage)
        #expect(store.toggleFavorite("anthropic:sonnet", identity: identity("a")))
        store.setVisibility(.hide, keys: ["openai:gpt-4"], identity: identity("a"))
        store.setSpeed("fast", key: "openai:gpt-5", identity: identity("a"))

        let restarted = ModelPreferencesStore(defaults: storage)
        let saved = restarted.preferences(for: identity("a"))
        #expect(saved.favorites == ["anthropic:sonnet"])
        #expect(saved.visibility == ["openai:gpt-4": .hide])
        #expect(saved.speeds == ["openai:gpt-5": "fast"])
        #expect(restarted.preferences(for: identity("b")) == ModelPreferences())

        #expect(!restarted.toggleFavorite("anthropic:sonnet", identity: identity("a")))
        restarted.setVisibility(nil, keys: ["openai:gpt-4"], identity: identity("a"))
        #expect(restarted.preferences(for: identity("a")).favorites.isEmpty)
        #expect(restarted.preferences(for: identity("a")).visibility.isEmpty)
    }

    @Test func clear_dropsOnlyThatProfile() {
        let store = ModelPreferencesStore(defaults: defaults())
        store.toggleFavorite("p:m", identity: identity("a"))
        store.toggleFavorite("p:m", identity: identity("b"))

        store.clear(identity: identity("a"))

        #expect(store.preferences(for: identity("a")).favorites.isEmpty)
        #expect(store.preferences(for: identity("b")).favorites == ["p:m"])
    }

    @Test func override_alwaysWinsOverTheDefault() {
        var preferences = ModelPreferences()
        let old = option("anthropic", "opus-3", hidden: true)
        let new = option("anthropic", "opus-5")
        #expect(!preferences.isVisible(old))
        #expect(preferences.isVisible(new))
        preferences.visibility = [old.preferenceKey: .show, new.preferenceKey: .hide]
        #expect(preferences.isVisible(old))
        #expect(!preferences.isVisible(new))
    }

    @Test func setVisible_storesAnOverrideOnlyAgainstTheDefault() {
        var preferences = ModelPreferences()
        let old = option("anthropic", "opus-3", hidden: true)
        let new = option("anthropic", "opus-5")

        preferences.setVisible(true, for: new)
        preferences.setVisible(false, for: old)
        #expect(preferences.visibility.isEmpty)

        preferences.setVisible(false, for: new)
        preferences.setVisible(true, for: old)
        #expect(preferences.visibility == [new.preferenceKey: .hide, old.preferenceKey: .show])

        // Back at the default, the override goes and the automatic rule decides again.
        preferences.setVisible(true, for: new)
        preferences.setVisible(false, for: old)
        #expect(preferences.visibility.isEmpty)
    }

    @Test func pickerContent_listsVisibleFavoritesAndTheCurrentModelApart() {
        let sonnet = option("anthropic", "sonnet")
        let opus = option("anthropic", "opus")
        let old = option("anthropic", "old", hidden: true)
        let gpt = option("openai", "gpt")
        let gptFast = option("openai", "gpt-fast", speed: ModelSpeed(baseModelID: "gpt", id: "fast", faster: true))
        var preferences = ModelPreferences()
        preferences.favorites = ["openai:gpt", "anthropic:old", "anthropic:sonnet"]

        let content = ModelPickerContent(
            options: [sonnet, opus, old, gpt, gptFast],
            preferences: preferences,
            selected: opus
        )

        // A hidden favorite keeps its star but leaves the list.
        #expect(content.favorites.map(\.modelID) == ["gpt", "sonnet"])
        #expect(content.current?.modelID == "opus")
        #expect(content.initialTab == .favorites)
        #expect(content.providers.map { $0.models.map(\.modelID) } == [["sonnet", "opus"], ["gpt"]])
    }

    @Test func pickerContent_currentSpeedVariantShowsAsItsStarredBase() {
        let gpt = option("openai", "gpt")
        let gptFast = option("openai", "gpt-fast", speed: ModelSpeed(baseModelID: "gpt", id: "fast", faster: true))
        var preferences = ModelPreferences()
        preferences.favorites = ["openai:gpt"]

        let content = ModelPickerContent(options: [gpt, gptFast], preferences: preferences, selected: gptFast)

        #expect(content.favorites.map(\.modelID) == ["gpt"])
        #expect(content.current == nil)
    }

    @Test func opening_withoutVisibleFavorites_landsOnTheProviderListNotTheCurrentProvider() {
        let sonnet = option("anthropic", "sonnet")
        let gpt = option("openai", "gpt")

        let content = ModelPickerContent(options: [sonnet, gpt], preferences: ModelPreferences(), selected: sonnet)

        // The current model's provider is never drilled into by itself (#1278).
        #expect(content.opening == ModelPickerLocation(tab: .providers, providerID: nil))
    }

    @Test func opening_withAVisibleFavorite_landsOnFavorites() {
        let sonnet = option("anthropic", "sonnet")
        var preferences = ModelPreferences()
        preferences.favorites = ["anthropic:sonnet"]

        let content = ModelPickerContent(options: [sonnet], preferences: preferences, selected: sonnet)

        #expect(content.opening == ModelPickerLocation(tab: .favorites, providerID: nil))
    }

    @Test func favoritesEditing_endsWithTheLastFavoriteUnlessACurrentModelCanBeAdded() {
        let sonnet = option("anthropic", "sonnet")
        let gpt = option("openai", "gpt")
        var preferences = ModelPreferences()
        preferences.favorites = ["openai:gpt"]

        // The active model is a favorite: nothing else to edit once it is removed.
        #expect(ModelPickerContent(options: [sonnet, gpt], preferences: preferences, selected: gpt).canEditFavorites)
        #expect(!ModelPickerContent(options: [sonnet, gpt], preferences: ModelPreferences(), selected: nil).canEditFavorites)

        // Removing the last favorite while another model is active leaves Current to add back.
        let removedLast = ModelPickerContent(options: [sonnet, gpt], preferences: ModelPreferences(), selected: sonnet)
        #expect(removedLast.favorites.isEmpty)
        #expect(removedLast.current == sonnet)
        #expect(removedLast.canEditFavorites)
    }

    @Test func pickerContent_withoutVisibleFavorites_opensOnProviders() {
        let old = option("anthropic", "old", hidden: true)
        var preferences = ModelPreferences()
        preferences.favorites = ["anthropic:old"]

        let content = ModelPickerContent(options: [old], preferences: preferences, selected: nil)

        #expect(content.initialTab == .providers)
        #expect(content.providers.isEmpty)
    }

    @Test func manageModels_listsEveryStandardModelWithItsSource() {
        let shown = option("anthropic", "sonnet")
        let hidden = option("anthropic", "old", hidden: true)
        let fast = option("anthropic", "sonnet-fast", speed: ModelSpeed(baseModelID: "sonnet", id: "fast", faster: true))
        var preferences = ModelPreferences()
        preferences.visibility = ["anthropic:sonnet": .hide]

        let providers = ManagedModels.providers(options: [shown, hidden, fast], preferences: preferences)

        #expect(providers.count == 1)
        #expect(providers[0].models.map(\.option.modelID) == ["sonnet", "old"])
        #expect(providers[0].models.map(\.isVisible) == [false, false])
        #expect(providers[0].models.map(\.isOverridden) == [true, false])
        #expect(providers[0].hasOverrides)
        #expect(providers[0].noneVisible)
        #expect(ManagedModels.providers(options: [shown, hidden], preferences: preferences, filter: "old")[0].models.count == 1)
    }

    @Test func manageModels_providerCountsShownModelsAndGatesBulkActions() {
        let shown = option("anthropic", "sonnet")
        let hidden = option("anthropic", "old", hidden: true)

        // Defaults: one shown, one hidden automatically, nothing set by the user.
        let defaults = ManagedModels.providers(options: [shown, hidden], preferences: ModelPreferences())[0]
        #expect(defaults.shownCount == 1)
        #expect(defaults.allows(.showAll))
        #expect(defaults.allows(.hideAll))
        #expect(!defaults.allows(.reset))

        var preferences = ModelPreferences()
        preferences.visibility = ["anthropic:old": .show]
        let allShown = ManagedModels.providers(options: [shown, hidden], preferences: preferences)[0]
        #expect(allShown.shownCount == 2)
        #expect(!allShown.allows(.showAll))
        #expect(allShown.allows(.reset))

        preferences.visibility = ["anthropic:sonnet": .hide]
        let noneShown = ManagedModels.providers(options: [shown, hidden], preferences: preferences)[0]
        #expect(noneShown.shownCount == 0)
        #expect(!noneShown.allows(.hideAll))
    }

    @Test func manageModels_shortListTakesTheFirstModelsShownAtOpen() {
        let options = (1 ... 6).map { option("anthropic", "m\($0)", hidden: $0 == 2) }
        let atOpen = ModelPreferences()
        var edited = atOpen
        edited.setVisible(false, for: options[0])

        let provider = ManagedModels.providers(options: options, preferences: edited)[0]
        let short = provider.shortList(preferencesAtOpen: atOpen)

        #expect(short.count == 3)
        #expect(!short.contains { $0.option.modelID == "m2" })
        // Switched off after opening: the row stays, with its switch off.
        #expect(short.contains { $0.option.modelID == "m1" && !$0.isVisible })
    }

    @Test func manageModels_shortListListsASmallProviderWhole() {
        let options = (1 ... 4).map { option("anthropic", "m\($0)", hidden: $0 == 2) }
        let provider = ManagedModels.providers(options: options, preferences: ModelPreferences())[0]

        #expect(provider.shortList(preferencesAtOpen: ModelPreferences()) == provider.models)
    }

    @Test func manageModels_rowNamesItsSourceOnlyWhenNotTheDefault() {
        let option = option("anthropic", "sonnet")

        #expect(ManageModelsView.visibilitySource(ManagedModel(option: option, isVisible: true, isOverridden: false)) == nil)
        #expect(
            ManageModelsView.visibilitySource(ManagedModel(option: option, isVisible: false, isOverridden: false))
                == "session_chat.manage_models.auto_hidden"
        )
        #expect(
            ManageModelsView.visibilitySource(ManagedModel(option: option, isVisible: true, isOverridden: true))
                == "session_chat.manage_models.shown_by_you"
        )
        #expect(
            ManageModelsView.visibilitySource(ManagedModel(option: option, isVisible: false, isOverridden: true))
                == "session_chat.manage_models.hidden_by_you"
        )
    }
}
