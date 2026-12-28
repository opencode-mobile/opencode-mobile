import Foundation
import Testing
@testable import OpenCode_Mobile

@Suite struct SessionChatLinkCardsTests {
    private static func freshDefaults(_ suite: String) -> UserDefaults {
        let defaults = UserDefaults(suiteName: suite)!
        defaults.removePersistentDomain(forName: suite)
        return defaults
    }

    @Test func setting_isOffUntilTurnedOn() {
        let preferences = SessionChatDisplayPreferences(defaults: Self.freshDefaults("SessionChatLinkCardsTests.default"))

        #expect(preferences.linkCards == false)
    }

    @Test func setting_isStoredAndReadOnNextLaunch() {
        let defaults = Self.freshDefaults("SessionChatLinkCardsTests.stored")
        SessionChatDisplayPreferences(defaults: defaults).setLinkCards(true)

        #expect(SessionChatDisplayPreferences(defaults: defaults).linkCards == true)
    }

    @Test func clearAllData_turnsItOff() {
        let defaults = Self.freshDefaults("SessionChatLinkCardsTests.clear")
        let preferences = SessionChatDisplayPreferences(defaults: defaults)
        preferences.setLinkCards(true)

        preferences.clear()

        #expect(preferences.linkCards == false)
        #expect(defaults.object(forKey: "linkCards") == nil)
    }

    @Test func sandbox_restoresTheRealChoice() {
        let defaults = Self.freshDefaults("SessionChatLinkCardsTests.sandbox")
        let preferences = SessionChatDisplayPreferences(defaults: defaults)
        let sandbox = preferences.beginSandbox()
        preferences.setLinkCards(true)

        #expect(defaults.object(forKey: "linkCards") == nil)
        sandbox.end()
        #expect(preferences.linkCards == false)
    }

    @Test func parsedDocument_carriesTheSharedLinks() {
        let document = OpenCodeRenderedMarkdownParser.parse(
            "Read [the docs](https://example.com/docs), [the bug](https://github.com/example/app/issues/12) "
                + "and https://github.com/example/app/pull/34"
        )

        #expect(document.links.map(\.url) == [
            "https://example.com/docs", "https://github.com/example/app/issues/12", "https://github.com/example/app/pull/34",
        ])
        #expect(document.links.map(\.title) == ["the docs", "the bug", "example/app #34"])
        #expect(document.links.map(\.kind) == [.web, .issue, .pullRequest])
        #expect(document.links.first?.place == "example.com › docs")
    }

    @Test func settingOn_showsTheDocumentsLinks_settingOffOrStreamingShowsNone() {
        let document = OpenCodeRenderedMarkdownParser.parse("See https://github.com/example/app/pull/1")

        #expect(SessionChatLinkCards.links(document: document, enabled: true).map(\.url) == ["https://github.com/example/app/pull/1"])
        #expect(SessionChatLinkCards.links(document: document, enabled: false).isEmpty)
        #expect(SessionChatLinkCards.links(document: document, enabled: true, isStreaming: true).isEmpty)
        #expect(SessionChatLinkCards.links(document: nil, enabled: true).isEmpty)
    }

    @Test func threeCardsShowUntilExpanded() {
        let links = OpenCodeRenderedMarkdownParser.parse(
            (1 ... 4).map { "https://github.com/example/app/pull/\($0)" }.joined(separator: " ")
        ).links

        #expect(OpenCodeLinkCards.shown(links, expanded: false).count == 3)
        #expect(OpenCodeLinkCards.shown(links, expanded: true).count == 4)
    }

    @Test func documentWithoutLinksKey_decodesWithNone() throws {
        let json = #"{"renderTreeVersion":1,"sourceHash":1,"blocks":[],"diagnostics":[]}"#

        let document = try JSONDecoder().decode(NativeMarkdownDocument.self, from: Data(json.utf8))

        #expect(document.links.isEmpty)
    }
}
