import Foundation
import Testing
@testable import OpenCode_Mobile

@MainActor
struct HomeDisplayPreferencesRecentsPromoTests {
    private func freshDefaults() -> UserDefaults {
        let name = "HomeDisplayPreferencesRecentsPromoTests-\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: name)!
        defaults.removePersistentDomain(forName: name)
        return defaults
    }

    private func show(
        _ preferences: HomeDisplayPreferences,
        listLoaded: Bool = true,
        whatsNew: Bool = false
    ) -> Bool {
        guard let state = preferences.recentsPromo else { return false }
        return RecentsPromoPolicy.shouldShow(
            state: state,
            pendingAtLaunch: preferences.recentsPromoPendingAtLaunch,
            homeStyle: preferences.homeStyle,
            listLoaded: listLoaded,
            homeIdle: true,
            whatsNewOfferedThisLaunch: whatsNew
        )
    }

    @Test func updatedInstallIsOfferedOnItsFirstLaunch() {
        let preferences = HomeDisplayPreferences(defaults: freshDefaults())
        preferences.resolveRecentsPromo(existingInstall: true)
        #expect(preferences.recentsPromo == .pending)
        #expect(show(preferences))
    }

    @Test func freshInstallWaitsForALoadedHomeThenTheNextLaunch() {
        let defaults = freshDefaults()
        let first = HomeDisplayPreferences(defaults: defaults)
        first.resolveRecentsPromo(existingInstall: false)
        #expect(first.recentsPromo == .awaitingHome)
        first.noteHomeLoadedForRecentsPromo()
        #expect(first.recentsPromo == .pending)
        // Not in the launch that loaded Home first.
        #expect(!show(first))

        let second = HomeDisplayPreferences(defaults: defaults)
        second.resolveRecentsPromo(existingInstall: true)
        #expect(show(second))
    }

    @Test func showsOnlyOverALoadedListAndNotWithWhatsNew() {
        let preferences = HomeDisplayPreferences(defaults: freshDefaults())
        preferences.resolveRecentsPromo(existingInstall: true)
        #expect(!show(preferences, listLoaded: false))
        #expect(!show(preferences, whatsNew: true))
    }

    @Test func showingItEndsItForGood() {
        let defaults = freshDefaults()
        let preferences = HomeDisplayPreferences(defaults: defaults)
        preferences.resolveRecentsPromo(existingInstall: true)
        preferences.finishRecentsPromo()
        #expect(!show(preferences))

        let next = HomeDisplayPreferences(defaults: defaults)
        next.resolveRecentsPromo(existingInstall: true)
        #expect(next.recentsPromo == .done)
    }

    @Test func choosingAHomeStyleEndsIt() {
        let preferences = HomeDisplayPreferences(defaults: freshDefaults())
        preferences.resolveRecentsPromo(existingInstall: true)
        preferences.setHomeStyle(.timeLadder)
        #expect(preferences.recentsPromo == .done)
    }

    @Test func aHomeStyleChosenBeforeTheUpdateSkipsIt() {
        let defaults = freshDefaults()
        HomeDisplayPreferences(defaults: defaults).setHomeStyle(.recents)
        defaults.removeObject(forKey: "recentsPromo")
        let preferences = HomeDisplayPreferences(defaults: defaults)
        preferences.resolveRecentsPromo(existingInstall: true)
        #expect(preferences.recentsPromo == .done)
    }

    @Test func clearAllDataStartsOverAsAFreshInstall() {
        let preferences = HomeDisplayPreferences(defaults: freshDefaults())
        preferences.resolveRecentsPromo(existingInstall: true)
        preferences.finishRecentsPromo()
        preferences.clear()
        preferences.resolveRecentsPromo(existingInstall: false)
        #expect(preferences.recentsPromo == .awaitingHome)
        #expect(!show(preferences))
    }
}
