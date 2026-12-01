import Foundation
import Testing
@testable import OpenCode_Mobile

private final class FakeAppLanguageStore: AppLanguageStore {
    var shippedLocalizations = ["en", "de", "es", "pt-BR", "zh-Hans"]
    var devicePreferredLanguages = ["de-DE"]
    var runningLocalization = "en"
    var chosenLanguage: String?
    private(set) var writes: [String?] = []

    func setChosenLanguage(_ language: String?) {
        chosenLanguage = language
        writes.append(language)
    }
}

@MainActor
struct LanguageSettingsTests {
    private func makeModel(_ configure: (FakeAppLanguageStore) -> Void = { _ in })
        -> (LanguageSettingsViewModel, FakeAppLanguageStore, AppLanguagePreferences)
    {
        let store = FakeAppLanguageStore()
        configure(store)
        let preferences = AppLanguagePreferences(store: store)
        return (LanguageSettingsViewModel(preferences: preferences), store, preferences)
    }

    @Test func followsDeviceByDefault_withNoLanguageRowSelected() {
        let (model, _, preferences) = makeModel()

        #expect(model.state.followsDevice)
        #expect(model.state.rows.allSatisfy { !$0.selected })
        #expect(preferences.effectiveLanguage == "de")
        #expect(model.state.deviceSubtitle.resolved == "Device: Deutsch")
    }

    @Test func deviceLanguageNotShipped_fallsBackToEnglish() {
        let (model, _, preferences) = makeModel { $0.devicePreferredLanguages = ["pl-PL"] }

        #expect(preferences.effectiveLanguage == "en")
        #expect(model.state.deviceSubtitle.resolved == "Polski isn't available yet, so the app uses English")
        #expect(model.state.relaunchNotice == nil)
    }

    @Test func laterDevicePreferenceThatShips_isUsed() {
        let (model, _, preferences) = makeModel { $0.devicePreferredLanguages = ["pl-PL", "es-ES"] }

        #expect(preferences.effectiveLanguage == "es")
        #expect(model.state.deviceSubtitle.resolved == "Device: Español")
    }

    @Test func rows_nameEachLanguageInItsOwnAndTheRunningLanguage_sortedByTheirOwnName() {
        let (model, _, _) = makeModel()

        #expect(model.state.rows.map(\.id) == ["de", "en", "es", "pt-BR", "zh-Hans"])
        let german = model.state.rows.first { $0.id == "de" }
        #expect(german?.title == "Deutsch")
        #expect(german?.subtitle == "German")
        // Locale data names some languages in lower case; the first letter is raised.
        #expect(model.state.rows.first { $0.id == "es" }?.title == "Español")
    }

    @Test func rows_keepTheirOrderInEveryAppLanguage() {
        let (english, _, _) = makeModel()
        let (german, _, _) = makeModel { $0.runningLocalization = "de" }

        #expect(german.state.rows.map(\.id) == english.state.rows.map(\.id))
        #expect(german.state.rows.first { $0.id == "es" }?.subtitle == "Spanisch")
    }

    @Test func select_choosesTheDeviceLanguageToo() {
        let (model, store, _) = makeModel()

        model.select("de")

        #expect(store.writes == ["de"])
        #expect(!model.state.followsDevice)
        #expect(model.state.rows.filter(\.selected).map(\.id) == ["de"])
        #expect(model.state.relaunchNotice?.resolved == "Close and reopen the app to switch to Deutsch.")
    }

    @Test func select_storesTheChoice_andAsksToReopenWhenItDiffersFromThisLaunch() {
        let (model, store, preferences) = makeModel { $0.runningLocalization = "de" }

        model.select("en")

        #expect(store.chosenLanguage == "en")
        #expect(model.state.rows.filter(\.selected).map(\.id) == ["en"])
        #expect(model.state.relaunchNotice?.resolved == "Close and reopen the app to switch to English.")
        #expect(preferences.summary.resolved == "English")
    }

    @Test func select_ignoresTheChosenLanguageAndUnshippedOnes() {
        let (model, store, _) = makeModel { $0.chosenLanguage = "es" }

        model.select("es")
        model.select("pl")

        #expect(store.writes.isEmpty)
    }

    @Test func useDeviceLanguage_clearsTheChoice() {
        let (model, store, preferences) = makeModel { $0.chosenLanguage = "es" }

        model.useDeviceLanguage()
        model.useDeviceLanguage()

        #expect(store.writes == [nil])
        #expect(model.state.followsDevice)
        #expect(preferences.summary.resolved == "Device language · Deutsch")
    }

    @Test func search_matchesOwnRunningAndEnglishNamesAndTheIdentifier_ignoringCaseAndAccents() {
        let (model, _, _) = makeModel { $0.runningLocalization = "de" }

        model.query = "ESPANOL"
        #expect(model.state.searching)
        #expect(model.state.visibleRows.map(\.id) == ["es"])

        model.query = "spanisch"
        #expect(model.state.visibleRows.map(\.id) == ["es"])

        model.query = "german"
        #expect(model.state.visibleRows.map(\.id) == ["de"])

        model.query = " pt-br "
        #expect(model.state.visibleRows.map(\.id) == ["pt-BR"])

        model.query = "klingon"
        #expect(model.state.visibleRows.isEmpty)

        model.query = "  "
        #expect(!model.state.searching)
        #expect(model.state.visibleRows.count == 5)
    }

    @Test func search_survivesAChoice() {
        let (model, _, _) = makeModel()

        model.query = "span"
        model.select("es")

        #expect(model.state.query == "span")
        #expect(model.state.visibleRows.map(\.id) == ["es"])
        #expect(model.state.visibleRows.first?.selected == true)
    }

    @Test func regionalChoiceFromTheSystemScreen_mapsToTheShippedLocalization() {
        let (model, _, preferences) = makeModel { $0.chosenLanguage = "es-MX" }

        #expect(!model.state.followsDevice)
        #expect(model.state.rows.filter(\.selected).map(\.id) == ["es"])
        #expect(preferences.summary.resolved == "Español")
    }

    @Test func choiceThatNoLongerShips_followsTheDevice() {
        let (model, _, _) = makeModel { $0.chosenLanguage = "pl" }

        #expect(model.state.followsDevice)
    }
}

struct UserDefaultsAppLanguageStoreTests {
    private func withSuite(_ body: (UserDefaults, CFString) throws -> Void) throws {
        let domain = "test.app-language.\(UUID().uuidString)"
        let defaults = try #require(UserDefaults(suiteName: domain))
        defer { defaults.removePersistentDomain(forName: domain) }
        try body(defaults, domain as CFString)
    }

    @Test func choiceRoundTripsThroughTheAppDomainOnly() throws {
        try withSuite { defaults, domain in
            let store = UserDefaultsAppLanguageStore(defaults: defaults, applicationID: domain, launchPreferredLanguages: ["de-DE"])
            #expect(store.chosenLanguage == nil)

            store.setChosenLanguage("en")
            #expect(store.chosenLanguage == "en")

            store.setChosenLanguage(nil)
            #expect(store.chosenLanguage == nil)
        }
    }

    @Test func deviceLanguages_areRememberedForLaunchesWithAChoice() throws {
        try withSuite { defaults, domain in
            // A launch that follows the device sees the device's languages and saves them.
            let following = UserDefaultsAppLanguageStore(defaults: defaults, applicationID: domain, launchPreferredLanguages: ["de-DE", "en-US"])
            following.setChosenLanguage("en")

            // The next launch runs in English; iOS reports only "en" as preferred.
            let chosen = UserDefaultsAppLanguageStore(defaults: defaults, applicationID: domain, launchPreferredLanguages: ["en"])
            #expect(chosen.devicePreferredLanguages == ["de-DE", "en-US"])
        }
    }
}
