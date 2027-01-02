import SwiftUI
import Testing
@testable import DesignSystemKit

/// The roles with drawing rules of their own: "Strong titles" and "The faintest words" in the spec, `link` and `selection`.
@MainActor
struct RoleTests {
    private static let mark = "#FF0000"

    private func theme(_ roles: String..., components: [String: [String: String]] = [:]) throws -> DSTheme {
        try DSTheme(style: testStyle(["components": components], colors: Dictionary(uniqueKeysWithValues: roles.map { ($0, Self.mark) })))
    }

    private func isRed(_ view: some View, _ theme: DSTheme) throws -> Bool { try !red(picture(view, width: 300, theme: theme)).isNull }

    /// Not `primary`, which is a colour of its own in some themes.
    @Test func aProgressBarCanFillWithTheTextColour() throws {
        func isMarked(_ color: String, tone: DSProgressBar.Tone = .accent) throws -> Bool {
            let theme = try theme("text", components: ["progressBar": ["color": color]])
            return try isRed(DSProgressBar(value: 0.5, tone: tone, accessibilityLabel: ""), theme)
        }
        #expect(try isMarked("text"))
        #expect(try !isMarked("primary"))
        #expect(try !isMarked("text", tone: .danger), "another tone keeps its own colour")
    }

    @Test func aRoleTheThemeLeavesOutIsTheOneItComesFrom() throws {
        let colors = try DSTheme(style: testStyle([:])).colors
        #expect(colors.textStrong == colors.text && colors.textFaint == colors.textMuted && colors.link == colors.accentText)
        #expect(colors.selection == colors.accent && colors.onSelection == colors.onAccent)
    }

    @Test func aTitleTakesTheStrongColourByItself() throws {
        let theme = try theme("textStrong")
        for role in DSTextRole.allCases {
            let isTitle = [.displayLarge, .display, .figure, .title, .heading].contains(role)
            #expect(try isRed(DSText("Harbour", role: role), theme) == isTitle, "\(role)")
            #expect(try isRed(DSText("Harbour", role: role, tone: .muted), theme) == false, "\(role) in another tone")
            #expect(try isRed(DSText("HARBOUR", role: role, tone: .strong), theme) == true, "\(role), strong")
        }
    }

    @Test func theTitlesOfComponentsAreStrongToo() throws {
        let titled = ["topBar", "bottomSheet", "dialog", "emptyState"].reduce(into: [:]) { $0[$1] = ["titleText": "title"] }
        let theme = try theme("textStrong", components: titled.merging(["pageHeader": ["titleText": "title"], "statTile": ["valueText": "title"], "sectionHeader": ["text": "heading", "color": "text"]]) { $1 })
        #expect(try isRed(DSTopBar("Harbour"), theme) && isRed(DSPageHeader("Harbour"), theme) && isRed(DSSectionHeader("Harbour"), theme))
        #expect(try isRed(DSEmptyState(kind: .noResults, title: "Harbour", body: ""), theme) && isRed(DSStatTile(value: "214", label: "Walks"), theme))
        #expect(try isRed(DSFeatureItem(.bell, title: "Harbour", body: ""), theme))
        #expect(try !isRed(DSListItem("Harbour"), theme), "a title in the size of the text")
    }

    /// On a fill, on glass and in a button it keeps the colour of what it stands on.
    @Test func aTitleOnAColourKeepsItsColour() throws {
        let theme = try theme("textStrong", components: ["button": ["text": "title"]])
        #expect(try !isRed(DSButton("Harbour") {}, theme) && !isRed(DSButton("Harbour", emphasis: .tertiary) {}, theme))
        let title = DSText("Harbour", role: .title), strong = DSText("Harbour", tone: .strong)
        #expect(try !isRed(title.dsOnGlass(true), theme) && !isRed(strong.dsOnGlass(true), theme))
        #expect(try !isRed(title.dsBox(DSBox(theme.fill(.inverse), radius: 0)), theme))
        #expect(try isRed(title.dsBox(DSBox(theme.fill(.surface), radius: 0)), theme), "a card is no colour")
    }

    @Test func aPlaceholderIsMutedByItself() throws {
        let theme = try theme("textMuted")
        func input(_ text: String) -> some View { DSTextInput(text: .constant(text), placeholder: "Harbour", isReadOnly: true) }
        #expect(try isRed(input(""), theme) && !isRed(input("Harbour"), theme))
        func select(_ value: String?, _ shape: DSSelectShape) -> some View { DSSelect([DSInputOption("Harbour")], selection: .constant(value), placeholder: "Harbour", shape: shape) }
        #expect(try isRed(select(nil, .field), theme) && !isRed(select("Harbour", .field), theme))
        #expect(try !isRed(select(nil, .chip), theme), "a chip keeps its own")
    }

    @Test func tonesOfTextAndIconsAreTheirRoles() throws {
        for (tone, role) in [(DSText.Tone.soft, "textSoft"), (.faint, "textFaint"), (.link, "link")] {
            #expect(try isRed(DSText("HARBOUR", role: .title, tone: tone), theme(role)), "\(tone)")
            #expect(try !isRed(DSText("HARBOUR", role: .title, tone: tone).dsOnGlass(true), theme(role)), "\(tone) on glass")
        }
        for (tone, role) in [(DSIcon.Tone.faint, "textFaint"), (.link, "link")] {
            #expect(try isRed(DSIcon(.stop, size: .large, tone: tone), theme(role)), "\(tone)")
        }
    }

    /// Only the solid fill: the others stay in the accent.
    @Test func aChosenChipIsInTheSelectionColour() throws {
        for (fill, isSelection) in [("solid", true), ("tonal", false), ("outline", false), ("neutral", false)] {
            let theme = try theme("selection", components: ["chips": ["selectedFill": fill]])
            let box = theme.chipBox(theme.component("chips"), isSelected: true).fill
            #expect((box.background == theme.colors.selection) == isSelection, "\(fill)")
            #expect((box.content == theme.colors.onSelection) == isSelection || theme.colors.onSelection == theme.colors.onAccentSoft, "\(fill)")
        }
        let theme = try theme("selection")
        #expect(try !isRed(DSChips([DSInputOption("Quiet")], selection: .constant(String?.none), layout: .wrap, accessibilityLabel: ""), theme))
    }
}
