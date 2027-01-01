import Foundation
import Testing
@testable import OpenCode_Mobile

@MainActor
struct SupportPromptPreferencesTests {
    private let day1: Int64 = 1_785_967_200_000
    private let delay = SupportPromptPolicy.delayMs
    private let defaults: UserDefaults = {
        let name = "SupportPromptPreferencesTests-\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: name)!
        defaults.removePersistentDomain(forName: name)
        return defaults
    }()

    /// A new process reading the same defaults, as a cold start does.
    private func launch(_ version: String, existingInstall: Bool = true, at now: Int64) -> SupportPromptPreferences {
        let preferences = SupportPromptPreferences(defaults: defaults, installedVersion: version)
        preferences.resolve(existingInstall: existingInstall, nowMs: now)
        return preferences
    }

    @Test func updateIsOfferedOnceADayHasPassed() {
        let preferences = launch("1.7.0", at: day1)
        #expect(!preferences.shouldShow(listLoaded: true, nowMs: day1))
        #expect(!preferences.shouldShow(listLoaded: true, nowMs: day1 + delay - 1))
        #expect(!preferences.shouldShow(listLoaded: false, nowMs: day1 + delay))
        #expect(preferences.shouldShow(listLoaded: true, nowMs: day1 + delay))
    }

    @Test func waitsForTheNextLaunchHoweverLate() {
        _ = launch("1.7.0", at: day1)
        let later = day1 + 9 * delay
        #expect(launch("1.7.0", at: later).shouldShow(listLoaded: true, nowMs: later))
    }

    @Test func freshInstallIsOfferedOnlyAfterItsFirstUpdate() {
        _ = launch("1.7.0", existingInstall: false, at: day1)
        let second = launch("1.7.0", at: day1 + 5 * delay)
        #expect(!second.shouldShow(listLoaded: true, nowMs: day1 + 9 * delay))

        let updated = day1 + 10 * delay
        let third = launch("1.8.0", at: updated)
        #expect(!third.shouldShow(listLoaded: true, nowMs: updated))
        #expect(third.shouldShow(listLoaded: true, nowMs: updated + delay))
    }

    @Test func onceDoneLaterUpdatesNeverOfferItAgain() {
        launch("1.7.0", at: day1).finish()
        let next = launch("1.8.0", at: day1 + 30 * delay)
        #expect(!next.shouldShow(listLoaded: true, nowMs: day1 + 60 * delay))
    }

    @Test func anotherUpdateDoesNotRestartTheWait() {
        _ = launch("1.7.0", at: day1)
        let next = launch("1.7.1", at: day1 + delay / 2)
        #expect(next.shouldShow(listLoaded: true, nowMs: day1 + delay))
    }

    @Test func anotherOneTimeSheetKeepsItAwayForADay() {
        _ = launch("1.7.0", at: day1)
        let later = day1 + 3 * delay
        let preferences = launch("1.8.0", at: later)
        preferences.noteOtherSheet(nowMs: later)
        #expect(!preferences.shouldShow(listLoaded: true, nowMs: later))
        preferences.noteOtherSheet(nowMs: later + delay)
        #expect(preferences.shouldShow(listLoaded: true, nowMs: later + delay))
    }

    @Test func aClockSetBackDoesNotStretchTheWait() {
        _ = launch("1.7.0", at: day1 + 100 * delay)
        #expect(launch("1.7.0", at: day1).shouldShow(listLoaded: true, nowMs: day1 + delay))
    }

    @Test func clearAllDataStartsOverAsAFreshInstall() {
        let preferences = launch("1.7.0", at: day1)
        preferences.finish()
        preferences.clear()
        preferences.resolve(existingInstall: false, nowMs: day1)
        #expect(preferences.record == SupportPromptRecord(lastVersion: "1.7.0"))
        #expect(!preferences.shouldShow(listLoaded: true, nowMs: day1 + delay))
    }
}
