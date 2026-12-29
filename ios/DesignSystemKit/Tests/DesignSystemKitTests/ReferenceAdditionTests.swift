import PictureComparison
import SwiftUI
import Testing
@testable import DesignSystemKit

/// Variants and contents that came with the six reference screens of music, planning and money apps.
@MainActor
struct ReferenceAdditionTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)

    private func image(_ view: some View, width: CGFloat? = nil, theme: DSTheme? = nil) throws -> CGImage {
        try #require(ImageRenderer(content: view.frame(width: width).drawnStill(in: theme ?? self.theme)).cgImage)
    }

    private func picture(_ view: some View, width: CGFloat? = nil, theme: DSTheme? = nil) throws -> Data {
        try #require(image(view, width: width, theme: theme).dataProvider?.data) as Data
    }

    // MARK: Carousel

    @Test(arguments: [(0, 0), (40, 0), (90, 1), (205, 2), (248, 2), (250, 3), (-30, 0)])
    func theFirstItemFollowsTheRow(offset: Int, first: Int) {
        // Four items of 100 with their gap, in a window that ends 250 along.
        #expect(DSCarouselPlace.first(offset: CGFloat(offset), end: 250, stride: 100, count: 4) == first)
    }

    @Test func aRowThatFitsStartsWithItsFirstItem() {
        #expect(DSCarouselPlace.first(offset: 0, end: -40, stride: 100, count: 2) == 0)
        #expect(DSCarouselPlace.first(offset: 0, end: 250, stride: 0, count: 0) == 0)
    }

    // MARK: Fields and tiles

    @Test func aQuietSearchFieldIsFilledInEveryStyle() {
        for style in DSLibrary.shared.styles {
            let theme = DSTheme(style: style), usual = DSFieldLook(search: theme), quiet = DSFieldLook(search: theme, isQuiet: true)
            #expect(quiet.field == .filled)
            #expect(quiet.height == theme.component("searchField").size("quietHeight"))
            #expect(quiet.stroke == usual.stroke)
        }
    }

    @Test func aTileWithAPictureIsAsTallAsATouch() throws {
        let tile = DSActionTile(source: .sample(.one), label: "Walk", layout: .inline) {}
        #expect(try image(tile, width: 180).height == Int(theme.size.touch))
        let glyph = try picture(DSActionTile(.heart, label: "Walk") {}, width: 180)
        #expect(try !picturesDiffer(glyph, picture(DSActionTile(.heart, source: .sample(.one), label: "Walk") {}, width: 180)), "stacked keeps its glyph")
    }

    // MARK: Rows

    /// A long title is cut short before its icon.
    @Test func aTitleIconAlwaysShows() throws {
        let title = "Everything the harbour choir sang between spring and autumn"
        let plain = try image(DSListItem(title), width: 200), marked = try image(DSListItem(title, titleIcon: .star), width: 200)
        #expect(plain.height == marked.height)
        #expect(try picturesDiffer(#require(plain.dataProvider?.data) as Data, #require(marked.dataProvider?.data) as Data))
    }

    // MARK: Avatar

    @Test func anAvatarKeepsItsSizeWithABadge() throws {
        #expect(try image(DSAvatar("AB", size: .large, badge: DSBadge())).width == Int(theme.size.controlLg))
    }

    /// Half way to the corner the edge of the circle is about 0.15 of its width in from the top and the end.
    @Test func theBadgeIsCentredOnTheEdge() throws {
        let side = theme.size.controlLg, room: CGFloat = 20
        func avatar(_ badge: DSBadge?) -> some View {
            DSAvatar("AB", size: .large, badge: badge).padding(room).background(theme.colors.bg)
        }
        let without = try image(avatar(nil)), with = try image(avatar(DSBadge()))
        let first = try #require(without.dataProvider?.data) as Data, second = try #require(with.dataProvider?.data) as Data
        var bounds = CGRect.null
        let length = with.bitsPerPixel / 8
        for y in 0 ..< with.height {
            for x in 0 ..< with.width {
                let start = y * with.bytesPerRow + x * length
                if picturesDiffer(first[start ..< start + length], second[start ..< start + length]) {
                    bounds = bounds.union(CGRect(x: x, y: y, width: 1, height: 1))
                }
            }
        }
        let inset = side / 2 * (1 - 0.5.squareRoot())
        #expect(abs(bounds.midX - (room + side - inset)) <= 1)
        #expect(abs(bounds.midY - (room + inset)) <= 1)
    }

    // MARK: Top Bar

    @Test func labelledButtonsAreAsTallAsTheCircles() throws {
        let theme = theme.overriding("topBar", ["actionFill": "tonal", "actionSize": "touch"])
        let button = DSButton("Add", size: .compact) {}
        #expect(try image(button.environment(\.dsBarButtonHeight, 44), theme: theme).height == 44)
        #expect(try image(button, theme: theme).height == Int(theme.component("button").size("heightCompact")))
    }

    @Test func buttonsThatDoNotFitGetALineOfTheirOwn() throws {
        let bar = DSTopBar(leadingContent: { DSButton("Give a walk", size: .compact) {} }, actionsContent: {
            DSButton("Add a place", size: .compact) {}
            DSButton("Scan a map", size: .compact) {}
        })
        let one = try image(bar, width: 600).height, two = try image(bar, width: 300).height, three = try image(bar, width: 200).height
        #expect(one < two)
        #expect(two < three, "and wrap among themselves")
    }

    // MARK: Inline Notice

    @Test func aNoticeCanHaveAnActionAndACloseButton() throws {
        func notice(_ action: DSInlineNotice.Action, _ isDismissible: Bool) -> DSInlineNotice {
            DSInlineNotice(title: "Title", body: "Body", action: action, actionLabel: "Go", isDismissible: isDismissible)
        }
        #expect(try picturesDiffer(picture(notice(.link, false), width: 300), picture(notice(.link, true), width: 300)))
        #expect(try !picturesDiffer(picture(notice(.dismiss, false), width: 300), picture(notice(.none, true), width: 300)))
        #expect(try image(notice(.button, false), width: 300).height > image(notice(.none, false), width: 300).height)
    }

    @Test func aNoticeShowsItsPictureWhateverTheAccent() throws {
        let theme = theme.overriding("inlineNotice", ["accent": "none"])
        let plain = try picture(DSInlineNotice(body: "Body"), width: 300, theme: theme)
        #expect(try picturesDiffer(plain, picture(DSInlineNotice(body: "Body", media: .sample(.one)), width: 300, theme: theme)))
    }
}
