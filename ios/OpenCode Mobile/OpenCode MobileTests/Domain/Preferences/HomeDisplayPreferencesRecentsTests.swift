import Foundation
import Testing
@testable import OpenCode_Mobile

@MainActor
struct HomeDisplayPreferencesRecentsTests {
    private func freshDefaults() -> UserDefaults {
        let name = "HomeDisplayPreferencesRecentsTests-\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: name)!
        defaults.removePersistentDomain(forName: name)
        return defaults
    }

    @Test func timeLadderIsTheDefaultHomeStyle() {
        #expect(HomeDisplayPreferences(defaults: freshDefaults()).homeStyle == .timeLadder)
    }

    @Test func recentsPersistsAndClearRestoresTheDefault() {
        let defaults = freshDefaults()
        let preferences = HomeDisplayPreferences(defaults: defaults)
        preferences.setHomeStyle(.recents)
        #expect(defaults.string(forKey: "homeStyle") == "recents")
        #expect(HomeDisplayPreferences(defaults: defaults).homeStyle == .recents)

        preferences.clear()
        #expect(preferences.homeStyle == .timeLadder)
        #expect(HomeDisplayPreferences(defaults: defaults).homeStyle == .timeLadder)
    }

    @Test func unknownHomeStyleFallsBackToTheDefault() {
        let defaults = freshDefaults()
        defaults.set("grid", forKey: "homeStyle")
        #expect(HomeDisplayPreferences(defaults: defaults).homeStyle == .timeLadder)
    }

    @Test func recentWindowDefaultsToTwentyFourHours() {
        #expect(HomeDisplayPreferences(defaults: freshDefaults()).recentWindowHours == 24)
    }

    @Test func savedWindowThatIsStillAnOptionIsKept() {
        for hours in [4, 12, 24, 72] {
            let defaults = freshDefaults()
            defaults.set(hours, forKey: "recentWindowHours")
            #expect(HomeDisplayPreferences(defaults: defaults).recentWindowHours == hours)
        }
    }

    @Test func savedWindowThatIsNoLongerAnOptionBecomesTwentyFourHours() {
        for hours in [2, 8, 0, 48] {
            let defaults = freshDefaults()
            defaults.set(hours, forKey: "recentWindowHours")
            #expect(HomeDisplayPreferences(defaults: defaults).recentWindowHours == 24)
            #expect(defaults.integer(forKey: "recentWindowHours") == 24)
        }
    }

    @Test func settingAWindowThatIsNotAnOptionStoresTheDefault() {
        let defaults = freshDefaults()
        let preferences = HomeDisplayPreferences(defaults: defaults)
        preferences.setRecentWindowHours(72)
        #expect(preferences.recentWindowHours == 72)
        preferences.setRecentWindowHours(5)
        #expect(preferences.recentWindowHours == 24)
    }

    @Test func windowOptionsMatchTheIssue() {
        #expect(RecentWindow.optionsHours == [4, 12, 24, 72])
        #expect(HomeSessionLadder.allowedWindowHours == RecentWindow.optionsHours)
        #expect(HomeStyle.allCases.map(\.wireValue) == ["time_ladder", "recents"])
    }
}
