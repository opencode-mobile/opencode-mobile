import Foundation
import Testing
@testable import OpenCode_Mobile

@MainActor
struct SettingsStructureTests {
    @Test func root_holdsAppWideOptionsInOrder() {
        #expect(SettingsRootLayout.rows(pinDeveloperTools: false) == [
            .servers, .notifications, .agents,
            .appearance, .language, .home, .sessionChat, .privacySecurity,
            .storage,
            .sendFeedback, .gitHubIssue, .diagnosticLogs, .whatsNew, .about,
        ])
        #expect(SettingsRootLayout.sections(pinDeveloperTools: false).map(\.header) == [
            "settings.section.server", "settings.section.app", "settings.section.data", "settings.section.help",
        ])
    }

    @Test func root_speechModelsFollowsSessionChatWhereThePhoneCanDictate() {
        #expect(SettingsRootLayout.rows(pinDeveloperTools: false, speechModels: true) == [
            .servers, .notifications, .agents,
            .appearance, .language, .home, .sessionChat, .speechModels, .privacySecurity,
            .storage,
            .sendFeedback, .gitHubIssue, .diagnosticLogs, .whatsNew, .about,
        ])
        #expect(OpenCodeText("speech_models.title").resolved == "Speech models")
    }

    @Test func root_pinnedDeveloperToolsComesFirstWithoutHeader() {
        let sections = SettingsRootLayout.sections(pinDeveloperTools: true)
        #expect(sections.first == SettingsRootSection(header: nil, rows: [.pinnedDeveloperTools]))
        #expect(SettingsRootLayout.rows(pinDeveloperTools: true)
            == [.pinnedDeveloperTools] + SettingsRootLayout.rows(pinDeveloperTools: false))
    }

    @Test func sectionHeaders_haveCatalogText() {
        #expect(OpenCodeText("settings.section.app").resolved == "App")
        #expect(OpenCodeText("settings.section.data").resolved == "Data")
        #expect(OpenCodeText("settings.section.help").resolved == "Help")
        #expect(OpenCodeText("settings.privacy_security.title").resolved == "Privacy & security")
    }

    @Test func homeViewOptions_rowsInOrder() {
        #expect(HomeViewOptionsRow.rows == [.homeStyle, .recentWindow, .sessionRows, .worktrees, .shortPaths, .textSize])
    }

    @Test func sessionChatViewOptions_hideSendWhileWorkingOnV1() {
        #expect(SessionChatViewOptionsRow.rows(supportsFollowUpDelivery: true)
            == [.timeline, .groupTools, .linkCards, .textSize, .sendWhileWorking])
        #expect(SessionChatViewOptionsRow.rows(supportsFollowUpDelivery: false)
            == [.timeline, .groupTools, .linkCards, .textSize])
    }

    @Test func viewOptionsText_joinsTitles() {
        #expect(ViewOptionsText.homeSummary(style: .recents, rows: .compact).resolved == "Recents · Compact")
        #expect(ViewOptionsText.followUpSubtitle(.steer).resolved == "Steer · Long-press Send to switch for one message")
        #expect(ViewOptionsText.followUpSubtitle(.queue).resolved == "Queue · Long-press Send to switch for one message")
    }

    @Test func about_versionAndBuildShareOneRow() {
        #expect(AboutSettingsView.versionLabel(version: "1.2.3", build: "45") == "1.2.3 (45)")
    }

    @Test func manageInSettings_landsOnServers() {
        let compact = SettingsOpening.route(initialDetail: .servers, isSplit: false)
        #expect(compact.selected == .servers)
        #expect(compact.push == .servers)
        let split = SettingsOpening.route(initialDetail: .servers, isSplit: true)
        #expect(split.selected == .servers)
        #expect(split.push == nil)
    }

    @Test func plainSettings_opensOnTheRoot() {
        let compact = SettingsOpening.route(initialDetail: nil, isSplit: false)
        #expect(compact.push == nil)
        #expect(SettingsOpening.route(initialDetail: nil, isSplit: true).selected == .servers)
    }
}

struct DeveloperToolsPreferencesTests {
    @Test func pinIsOffByDefaultAndPersists() {
        let suite = "DeveloperToolsPreferencesTests.\(UUID().uuidString)"
        let defaults = UserDefaults(suiteName: suite)!
        defer { defaults.removePersistentDomain(forName: suite) }

        let preferences = DeveloperToolsPreferences(defaults: defaults)
        #expect(preferences.pinInSettings == false)
        preferences.setPinInSettings(true)
        #expect(DeveloperToolsPreferences(defaults: defaults).pinInSettings == true)
        preferences.clear()
        #expect(DeveloperToolsPreferences(defaults: defaults).pinInSettings == false)
    }
}
