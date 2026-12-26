import SwiftUI
import Testing
@testable import DesignSystemKit

/// Soft and solid looks, the settings that came with them, and what gives way when a bar or a notice is short of room.
@MainActor
struct EmphasisAndRoomTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)

    private func image(_ view: some View, width: CGFloat? = nil, theme: DSTheme? = nil) throws -> CGImage {
        try #require(ImageRenderer(content: view.frame(width: width).environment(\.dsTheme, theme ?? self.theme)).cgImage)
    }

    private func picture(_ view: some View, width: CGFloat? = nil, theme: DSTheme? = nil) throws -> Data {
        try #require(image(view, width: width, theme: theme).dataProvider?.data) as Data
    }

    // MARK: Soft buttons

    @Test func softIsTheAccentWhateverTheTone() {
        for tone in DSTone.allCases {
            let fill = theme.fill(.soft, tone: tone, stroke: 1)
            #expect(fill.background == theme.colors.accentSoft)
            #expect(fill.content == theme.colors.onAccentSoft)
            #expect(fill.border == theme.colors.border)
        }
        #expect(theme.fill(.soft).border == nil)
    }

    @Test func aButtonOnAMessageIsTonalInsteadOfSoft() throws {
        let soft = theme.overriding("button", ["secondaryFill": "soft"]), tonal = theme.overriding("button", ["secondaryFill": "tonal"])
        let onPage = DSButton("Go", emphasis: .secondary, size: .compact) {}, onMessage = DSButton.onMessage("Go") {}
        #expect(try picturesDiffer(picture(onPage, theme: soft), picture(onPage, theme: tonal)))
        #expect(try !picturesDiffer(picture(onMessage, theme: soft), picture(onMessage, theme: tonal)))
    }

    // MARK: Inline Notice

    @Test func aClosureAfterANoticeIsItsAction() {
        var events: [String] = []
        let notice = DSInlineNotice(body: "Body", action: .button, actionLabel: "Go", isDismissible: true) {
            events.append("action")
        } onDismiss: {
            events.append("dismiss")
        }
        notice.onAction()
        notice.onDismiss()
        DSInlineNotice(body: "Body", action: .link, actionLabel: "Go") { events.append("only") }.onAction()
        #expect(events == ["action", "dismiss", "only"])
    }

    @Test(arguments: DSInlineNotice.Tone.allCases)
    func aSolidNoticeIgnoresTheFillOfTheStyle(tone: DSInlineNotice.Tone) throws {
        func notice(_ emphasis: DSInlineNotice.Emphasis, _ fill: String) throws -> Data {
            try picture(
                DSInlineNotice(title: "Title", body: "Body", tone: tone, emphasis: emphasis, action: .button, actionLabel: "Go"),
                width: 300, theme: theme.overriding("inlineNotice", ["fill": fill, "stroke": "none"])
            )
        }
        #expect(try picturesDiffer(notice(.soft, "tonal"), notice(.solid, "tonal")))
        #expect(try !picturesDiffer(notice(.solid, "surface"), notice(.solid, "tonal")))
    }

    @Test func aNoticeHasRoomForItsCloseButton() throws {
        let short = DSInlineNotice(body: "Body", isDismissible: true, dismissLabel: "Close")
        #expect(try CGFloat(image(short, width: 300).height) >= theme.component("iconButton").size("sizeCompact") + theme.space.sm * 2)
    }

    @Test func theIconMovesAboveTheTextBeforeAWordOfTheActionBreaks() throws {
        let theme = theme.overriding("inlineNotice", ["accent": "icon"])
        func height(_ label: String) throws -> Int {
            try image(DSInlineNotice(title: "Title", action: .button, actionLabel: label), width: 170, theme: theme).height
        }
        #expect(try height("Go") < height("Reconnecting"))
        #expect(try height("Reconnecting") == height("Synchronise"), "one line under the icon")
    }

    // MARK: Search Field and Tabs

    @Test func aQuietSearchFieldHasItsOwnRadius() {
        let theme = theme.overriding("searchField", ["radius": "sm", "quietRadius": "lg"])
        #expect(DSFieldLook(search: theme).radius == theme.shape.sm)
        #expect(DSFieldLook(search: theme, isQuiet: true).radius == theme.shape.lg)
    }

    // MARK: Top Bar

    private func barHeight(_ width: CGFloat, glyph: DSGlyph?) throws -> Int {
        let bar = DSTopBar(leadingContent: {
            DSButton("Invite friends", emphasis: .secondary, size: .compact, leadingIcon: glyph) {}
        }, actionsContent: {
            DSButton("Add a place", size: .compact, leadingIcon: glyph) {}
            DSButton("Upload a map", emphasis: .secondary, size: .compact, trailingIcon: glyph) {}
        })
        return try image(bar, width: width).height
    }

    @Test func labelsWithAGlyphGiveWayBeforeABarWraps() throws {
        #expect(try barHeight(300, glyph: .plus) == barHeight(800, glyph: .plus))
        #expect(try barHeight(200, glyph: .plus) == barHeight(800, glyph: .plus))
        #expect(try barHeight(300, glyph: nil) > barHeight(800, glyph: nil))
    }
}
