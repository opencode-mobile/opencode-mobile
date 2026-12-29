import SwiftUI
import Testing
@testable import DesignSystemKit

/// Sizes, colours and corner badges that the reference apps asked for.
@MainActor
struct PartSizeTests {
    private func made(_ components: [String: [String: String]] = [:]) throws -> DSTheme { try DSTheme(style: testStyle(["components": components])) }

    private func side(_ view: some View, _ theme: DSTheme, growth: CGFloat = 1) throws -> CGSize {
        let image = try picture(view.environment(\.dsTextFit, growth), theme: theme)
        return CGSize(width: image.width, height: image.height)
    }

    // MARK: Avatar

    @Test func avatarsHaveSizesOfTheLibrary() throws {
        let theme = try made()
        for (size, width) in [(DSAvatar.Size.mini, 16.0), (.xl, 64), (.xxl, 88)] {
            #expect(try side(DSAvatar("RO", size: size), theme) == CGSize(width: width, height: width))
            #expect(try side(DSAvatar("RO", size: size), theme, growth: 3) == CGSize(width: width, height: width))
        }
        #expect(try !differ(picture(DSAvatar("RO", size: .mini), theme: theme), picture(DSAvatar("", size: .mini, content: .icon), theme: theme)), "never letters")
        #expect(try !differ(picture(DSAvatar("RO", size: .mini), theme: theme), picture(DSAvatar("RO", size: .mini, badge: DSBadge()), theme: theme)))
    }

    // MARK: Button, Icon Button, Chips

    @Test func buttonsComeInFourHeights() throws {
        let theme = try made(["button": ["height": "controlLg", "heightMedium": "controlMd", "heightCompact": "controlSm", "heightMini": "iconLg"]])
        func height(_ size: DSButton.Size, growth: CGFloat = 1) throws -> CGFloat { try side(DSButton("Go", size: size) {}, theme, growth: growth).height }
        #expect(try height(.regular) == theme.size.controlLg && height(.medium) == theme.size.controlMd && height(.compact) == theme.size.controlSm)
        let label = theme.type.labelSmall.lineHeight + theme.space.xxs * 2
        #expect(try abs(height(.mini) - max(theme.size.iconLg, label)) <= 1)
        #expect(try height(.mini, growth: 3) >= theme.type.labelSmall.lineHeight * 3)
        // As wide as its label with `sm` at both sides.
        let word = try side(Text("Go").dsTextStyle(theme.type.labelSmall), theme).width
        #expect(try abs(side(DSButton("Go", size: .mini) {}, theme).width - word - theme.space.sm * 2) <= 1)
    }

    @Test func aBarDrawsAMiniButtonAsACompactOne() throws {
        let theme = try made()
        func bar(_ size: DSButton.Size) throws -> CGImage { try picture(DSToolbar { DSButton("Go", size: size) {} }, width: 200, theme: theme) }
        #expect(try !differ(bar(.mini), bar(.compact)))
        func top(_ size: DSButton.Size) throws -> CGImage { try picture(DSTopBar(actionsContent: { DSButton("Go", size: size) {} }), width: 200, theme: theme) }
        #expect(try !differ(top(.mini), top(.compact)))
    }

    @Test func iconButtonsHaveThreeMoreSizes() throws {
        let theme = try made(["button": ["height": "row"], "iconButton": ["sizeMini": "controlSm"]])
        func width(_ size: DSIconButton.Size, growth: CGFloat = 1) throws -> CGFloat {
            try side(DSIconButton(.plus, accessibilityLabel: "Add", size: size) {}, theme, growth: growth).width
        }
        #expect(try width(.mini) == theme.size.controlSm && width(.match) == theme.size.row && width(.large) == 64)
        for growth in [1, 3] as [CGFloat] {
            let button = try side(DSButton("Go") {}, theme, growth: growth).height, match = try width(.match, growth: growth)
            // The system rounds the height of large text up.
            #expect(abs(match - button) <= 2, "\(growth): \(match), \(button), as tall as the Button beside it")
        }
        // The label stays under them.
        #expect(try side(DSIconButton(.plus, accessibilityLabel: "Add", size: .large, label: .below) {}, theme).height > 64)
    }

    @Test func miniChipsAreLowerAndStandCloser() throws {
        let theme = try made(["chips": ["gap": "lg"]])
        func chips(_ size: DSChipsSize, _ words: [String]) -> some View {
            DSChips(words.map { DSInputOption($0) }, selection: .constant(String?.none), layout: .wrap, size: size, accessibilityLabel: "")
        }
        let one = try side(chips(.mini, ["Go"]).fixedSize(), theme), two = try side(chips(.mini, ["Go", "Go "]).fixedSize(), theme)
        #expect(try one.height < side(chips(.regular, ["Go"]).fixedSize(), theme).height)
        #expect(abs(one.height - max(theme.size.iconLg, theme.type.labelSmall.lineHeight + theme.space.xxs * 2)) <= 1)
        #expect(two.width >= one.width * 2 + theme.space.xs - 1 && two.width < one.width * 2 + theme.space.lg)
        // Two lines stand `sm` apart.
        let lines = try side(chips(.mini, ["Go", "Went"]).frame(width: one.width + theme.space.lg), theme)
        #expect(abs(lines.height - one.height * 2 - theme.space.sm) <= 1)
    }

    // MARK: Colours

    @Test func buttonsHaveInkOfTheirOwn() throws {
        func image(_ settings: [String: String], _ emphasis: DSButton.Emphasis, on view: (DSButton) -> AnyView = { AnyView($0) }) throws -> CGImage {
            try picture(view(DSButton("Go", emphasis: emphasis, leadingIcon: .plus) {}), theme: made(["button": settings]))
        }
        for fill in ["outline", "tonal", "surface"] {
            let words = try ["text", "textMuted", "accent"].map { try image(["secondaryFill": fill, "secondaryColor": $0], .secondary) }
            #expect(try differ(words[0], words[1]) && differ(words[1], words[2]) && differ(words[0], words[2]), "\(fill)")
        }
        #expect(try !differ(image(["secondaryFill": "soft", "secondaryColor": "textMuted"], .secondary), image(["secondaryFill": "soft"], .secondary)))
        #expect(try differ(image(["tertiaryColor": "accent"], .tertiary), image([:], .tertiary)))
        let glass: (DSButton) -> AnyView = { AnyView($0.dsOnGlass(true)) }, inverse: (DSButton) -> AnyView = { button in AnyView(DSSurface(level: .inverse) { button }) }
        #expect(try !differ(image(["tertiaryColor": "accent"], .tertiary, on: glass), image([:], .tertiary, on: glass)))
        #expect(try !differ(image(["tertiaryColor": "accent"], .tertiary, on: inverse), image([:], .tertiary, on: inverse)))
    }

    @Test func aTagMayLeaveTheWordInItsColour() throws {
        func tag(_ fill: String, _ tone: DSTag.Tone = .success) throws -> CGImage { try picture(DSTag("New", tone: tone), theme: made(["tag": ["fill": fill]])) }
        let pictures = try ["tonal", "outline", "solid", "neutral", "ghost"].map { try tag($0) }
        for (index, one) in pictures.enumerated() { for other in pictures[(index + 1)...] { #expect(try differ(one, other)) } }
        #expect(try differ(tag("neutral", .danger), tag("neutral", .success)))
        let theme = try made(["tag": ["fill": "ghost"]]), word = try side(Text("New").dsTextStyle(theme.component("tag").text("text")), theme)
        #expect(try side(DSTag("New"), theme) == word, "no padding")
    }

    @Test func aSurfaceKeepsItsContentOffItsEdges() throws {
        let theme = try made(["surface": ["pad": "xl"]])
        #expect(try side(DSSurface { Color.red.frame(width: 20, height: 20) }, theme).width == 20 + theme.space.xl * 2)
        #expect(try side(DSSurface {}.frame(width: 40, height: 30), theme) == CGSize(width: 40, height: 30))
    }

    // MARK: A badge on a corner

    @Test func aBadgeStandsOnTheEdgeInsideOrOnTheGlyph() {
        let badge = CGSize(width: 20, height: 20), part = CGSize(width: 100, height: 100)
        let edge = DSBadgeSpot(kind: .edge(radius: 50)).middle(of: badge, on: part)
        // Half way round the quarter circle: as far from the middle as the radius.
        #expect(abs(hypot(edge.x - 50, edge.y - 50) - 50) < 0.01 && edge.x > 50 && edge.y < 50)
        #expect(DSBadgeSpot(kind: .edge(radius: 50), place: .bottom).middle(of: badge, on: part) == CGPoint(x: edge.x, y: 100 - edge.y))
        #expect(DSBadgeSpot(kind: .inside(4)).middle(of: badge, on: part) == CGPoint(x: 86, y: 14))
        #expect(DSBadgeSpot(kind: .glyph(20)).middle(of: badge, on: part) == CGPoint(x: 60, y: 40))
        // A wide count moves in over the glyph, and in a cell the whole badge stays inside.
        let button = CGSize(width: 36, height: 36), count = CGSize(width: 40, height: 20)
        #expect(DSBadgeSpot(kind: .glyph(20), reach: CGSize(width: 4, height: 4)).middle(of: count, on: button) == CGPoint(x: 20, y: 8))
        #expect(DSBadgeSpot(kind: .glyph(20), reach: .zero).middle(of: count, on: button) == CGPoint(x: 16, y: 10))
        #expect(DSBadgeSpot(kind: .glyph(20), place: .bottom, reach: .zero).middle(of: count, on: button) == CGPoint(x: 16, y: 26))
    }

    @Test func aBadgeTakesNoRoomAndIsSeen() throws {
        let theme = try made()
        let badges = [DSBadge(), DSBadge(kind: .count, count: 3), DSBadge(kind: .count, count: 120), DSBadge(kind: .glyph, glyph: .plus)]
        for place in DSBadgePlace.allCases {
            for badge in badges {
                func check(_ draw: (DSBadge?) -> some View) throws {
                    let with = try picture(draw(badge).padding(20), theme: theme), without = try picture(draw(nil).padding(20), theme: theme)
                    #expect(with.width == without.width && with.height == without.height)
                    #expect(try differ(with, without))
                }
                try check { DSAvatar("RO", size: .xxl, badge: $0, badgePlace: place) }
                try check { DSIconButton(.bell, accessibilityLabel: "", badge: $0, badgePlace: place) {} }
                try check { DSIconButton(.bell, accessibilityLabel: "", emphasis: .tertiary, size: .compact, badge: $0, badgePlace: place) {} }
                try check { DSIconButton(.bell, accessibilityLabel: "", label: .below, badge: $0, badgePlace: place) {} }
                let corner = try #require(DSMediaTile.BadgePlace(rawValue: place.rawValue))
                try check { badge in DSMediaTile(.sample(.one), title: "Hills", badge: badge, badgePlace: corner) {}.frame(width: 100) }
            }
        }
        #expect(try differ(
            picture(DSMediaTile(.sample(.one), badge: DSTag("New")) {}, width: 100, theme: theme), picture(DSMediaTile(.sample(.one)) {}, width: 100, theme: theme)
        ))
    }

    /// Never taller than half of its part when it grows, and never smaller than at the usual text size.
    @Test func aCountGrowsUpToHalfOfItsPart() throws {
        let usual = try made(), theme = usual.with(colors: usual.colors.replacing([.danger: .red, .onDanger: .red]), wash: nil)
        func red(_ size: DSAvatar.Size, _ growth: CGFloat) throws -> CGRect {
            let avatar = DSAvatar("", size: size, content: .icon, badge: DSBadge(kind: .count, count: 3)).padding(40).environment(\.dsTextFit, growth)
            return try DesignSystemKitTests.red(picture(avatar, theme: theme))
        }
        for size in [DSAvatar.Size.small, .xxl] {
            let usual = try red(size, 1), large = try red(size, 4), half: CGFloat = size == .xxl ? 44 : theme.size.controlSm / 2
            #expect(large.height >= usual.height - 1 && large.height <= max(half, usual.height) + 1, "\(size)")
        }
        #expect(try red(.xxl, 4).height > red(.xxl, 1).height + 5)
    }

    @Test func aGlyphBadgeKeepsItsSize() throws {
        let theme = try made(["badge": ["radius": "none"]])
        let side = theme.size.iconSm + theme.space.xxs * 2
        #expect(try self.side(DSBadge(kind: .glyph, glyph: .plus), theme, growth: 3) == CGSize(width: side, height: side))
    }
}
