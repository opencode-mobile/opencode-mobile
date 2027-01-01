@testable import DesignSystemKit
import SwiftUI
import Testing

/// What List Item took on: the part a search found, a caption and a status, a row that is a card, a long press, and a footer.
@MainActor
struct ListItemPartTests {
    private func theme() throws -> DSTheme { try DSTheme(style: #require(DSLibrary.shared.style("opencode"))) }

    private func row(_ look: String, title: String = "Harbour", status: DSListItemStatus? = nil, caption: String? = nil, highlight: Range<String.Index>? = nil, state: DSPreviewState? = nil, footer: AnyView? = nil, on: Bool = true) throws -> CGImage {
        try picture(
            DSListItem(title, subtitle: "Two hours", lines: .two, look: .own(look), titleMaxLines: 1, subtitleMaxLines: 1, highlight: highlight, caption: caption, status: status, footer: footer, action: {})
                .frame(width: 320).disabled(!on).dsPreviewState(state), theme: theme()
        )
    }

    @Test func theFoundPartIsMarkedAndNothingElseChanges() throws {
        let title = "Harbour walk"
        let range = try #require(title.range(of: "walk"))
        let words = try #require(DSFoundTitle.words(title, range: range, ground: .red))
        #expect(String(words.characters) == title)
        #expect(words.runs.compactMap { $0.backgroundColor == nil ? nil : String(words[$0.range].characters) } == ["walk"])
    }

    @Test func aRangeOutsideTheTitleMarksNothing() throws {
        let title = "Walk", longer = "Walk along the river"
        #expect(DSFoundTitle.words(title, range: title.startIndex ..< title.startIndex, ground: .red) == nil)
        #expect(try DSFoundTitle.words(title, range: #require(longer.range(of: "river")), ground: .red) == nil)
    }

    @Test func aCompactRowIsAsHighWithAStatusAndACaption() throws {
        let bare = try row("opencode.compact").height
        #expect(bare >= 52, "the least height of every row")
        #expect(try row("opencode.compact", status: DSListItemStatus("Running", tone: .accent), caption: "2m").height == bare)
    }

    @Test func whatStandsAtTheEndShows() throws {
        for look in ["opencode.row", "opencode.card", "opencode.compact"] {
            let bare = try row(look)
            #expect(try differ(bare, row(look, caption: "2m")), "\(look)")
            #expect(try differ(bare, row(look, status: DSListItemStatus("Running", tone: .accent))), "\(look)")
            #expect(try differ(bare, row(look, on: false)), "\(look)")
            #expect(try differ(bare, row(look, state: .pressed)), "\(look)")
        }
    }

    @Test func aFooterStandsUnderTheRow() throws {
        let bare = try row("opencode.card"), whole = try row("opencode.card", footer: AnyView(Color.clear.frame(height: 20)))
        // The line, and the room above and below.
        #expect(whole.height == bare.height + 1 + 12 + 20 + 12)
    }

    /// Everything in the row, only what leads it, or the card as well.
    @Test func aDisabledRowIsWeakWhereTheStyleSaysSo() throws {
        func card(_ part: String) throws -> CGImage {
            let theme = try theme().overriding("listItem", ["press": "ground", "container": "card", "disabledLook": "faint", "disabledPart": part]).sizing("listItem", ["disabled": 0.3])
            return try picture(
                DSListItem("Harbour", subtitle: "Two hours", lines: .two, leading: .avatar, action: {}, leadingContent: { Color.red.frame(width: 24, height: 24) }).disabled(true), width: 320, theme: theme
            )
        }
        let words = try card("words"), leading = try card("leading"), row = try card("row")
        #expect(try differ(words, leading) && differ(leading, row) && differ(words, row))
        #expect(try red(words).isNull && red(leading).isNull)
    }

    @Test func theRoomInARowGrowsWhereTheStyleSaysSo() throws {
        func height(_ measures: String) throws -> Int {
            let theme = try theme().overriding("listItem", ["press": "ground", "measures": measures]).sizing("listItem", ["minHeight": 80]).drawing(textSize: .given(1.5))
            return try picture(DSListItem("Harbour", action: {}), width: 320, theme: theme).height
        }
        #expect(try height("fixed") == 80)
        #expect(try height("text") == 120)
    }

    /// With one limit the other words have one line, and `wrap` changes nothing.
    @Test func aLimitGoesBeforeWrap() throws {
        let long = "Along the river and back over the old bridge, before the shops open"
        func height(_ words: String) throws -> Int {
            try picture(DSListItem(words, subtitle: words, lines: .two, wrap: true, titleMaxLines: 1, action: {}), width: 320, theme: theme()).height
        }
        #expect(try height(long) == height("Along"))
    }

    /// The finger that held a row gives no tap when it goes up, and the next one does.
    @Test func aHeldRowIsNotPressed() {
        let held = DSHeld()
        var taps = 0
        held.isHeld = true
        held.tap { taps += 1 }
        #expect(taps == 0)
        held.tap { taps += 1 }
        #expect(taps == 1)
    }
}
