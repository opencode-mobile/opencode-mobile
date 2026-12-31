import PictureComparison
import SwiftUI
import Testing
@testable import DesignSystemKit

/// Soft and solid looks, the settings that came with them, and what gives way when a bar or a notice is short of room.
@MainActor
struct EmphasisAndRoomTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)

    private func image(_ view: some View, width: CGFloat? = nil, theme: DSTheme? = nil) throws -> CGImage {
        try #require(ImageRenderer(content: view.frame(width: width).drawnStill(in: theme ?? self.theme)).cgImage)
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

    @Test(arguments: [DSButton.Size.regular, .compact])
    func aButtonAtItsOwnWidthKeepsItsWordsWhole(size: DSButton.Size) throws {
        let button = DSButton("Continue", size: size, trailingIcon: .arrowRight) {}
        let hugging = try image(button)
        #expect(try !picturesDiffer(picture(button), picture(button, width: CGFloat(hugging.width))))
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
        // The default style keeps the action beside the words and lets a word break.
        let theme = theme.overriding("inlineNotice", ["accent": "icon", "actionOverflow": "under"])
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

    private func titledBar(_ title: String?, _ width: CGFloat, glyph: DSGlyph?, size: DSTopBar.Size = .regular) throws -> CGImage {
        let bar = DSTopBar(title, size: size, leading: .back, isScrolled: true, actionsContent: {
            DSButton("Add", size: .compact, leadingIcon: glyph) {}
            DSButton("Share", emphasis: .secondary, size: .compact, leadingIcon: glyph) {}
        })
        return try image(bar, width: width)
    }

    @Test func aRegularTitleNeedsRoomBeforeALabel() throws {
        let long = "Walks along the northern coast", height = try titledBar(long, 800, glyph: nil).height
        // Without a title these labels fit.
        #expect(try titledBar(nil, 300, glyph: nil).height == height)
        #expect(try titledBar(long, 300, glyph: nil).height > height, "labels stay, so the Buttons wrap")
        #expect(try titledBar(long, 300, glyph: .plus).height == height, "labels go, so they do not")
        #expect(try titledBar(long, 200, glyph: .plus).height == height, "the title takes what is left")
        #expect(try titledBar(long, 300, glyph: nil, size: .large).height == height, "a large title does not count")
    }

    // MARK: List Item

    private func rowHeight(_ width: CGFloat, _ label: String?) throws -> CGFloat {
        let row = DSListItem("Harbour choir", subtitle: "Sings on Thursdays", lines: .two, trailing: .control, controlIsSeparate: true, action: {}, trailingContent: {
            if let label { DSButton(label, emphasis: .secondary, size: .compact) {} } else { DSIconButton(.more, accessibilityLabel: "More") {} }
        })
        return try CGFloat(image(row, width: width).height)
    }

    @Test func aLabelledButtonGoesBelowATextShortOfRoom() throws {
        let one = try rowHeight(600, "Ask for the programme"), button = theme.component("button").size("heightCompact")
        #expect(try rowHeight(280, "Join") == rowHeight(600, "Join"))
        #expect(try rowHeight(240, "Ask for the programme") >= one + button / 2)
        #expect(try rowHeight(130, nil) == rowHeight(600, nil), "an Icon Button stays at the end")
    }
}
