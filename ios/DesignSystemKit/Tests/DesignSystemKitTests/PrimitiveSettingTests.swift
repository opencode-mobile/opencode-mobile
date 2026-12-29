import SwiftUI
import Testing
@testable import DesignSystemKit

/// Avatar, Avatar Group, Divider and Feature Item: the settings that came with the recreated screens.
@MainActor
struct PrimitiveSettingTests {
    private func made(_ components: [String: [String: String]] = [:], _ red: [DSColorRole] = [], looks: [String: Any] = [:]) throws -> DSTheme {
        let theme = try DSTheme(style: testStyle(["components": components, "looks": looks]))
        return theme.with(colors: theme.colors.replacing(Dictionary(uniqueKeysWithValues: red.map { ($0, Color.red) })), wash: nil)
    }

    private func marked(_ view: some View, _ theme: DSTheme, width: CGFloat? = nil) throws -> (red: CGRect, size: CGSize) {
        let image = try picture(view, width: width, theme: theme)
        return try (red(image), CGSize(width: image.width, height: image.height))
    }

    // MARK: Avatar

    @Test func anAvatarHasAFillALineAndALook() throws {
        for (word, background, content) in [("muted", DSColorRole.borderStrong, DSColorRole.text), ("link", .link, .bg)] {
            let theme = try made(), fill = theme.fill(DSFill(rawValue: word)!)
            #expect(fill.background == theme.colors[background] && fill.content == theme.colors[content], "\(word)")
        }
        func line(_ word: String, _ role: DSColorRole, fill: String = "outline") throws -> Bool {
            try !marked(DSAvatar("", size: .large), made(["avatar": ["fill": fill, "outlineColor": word, "stroke": "thick"]], [role])).red.isNull
        }
        #expect(try line("strong", .borderStrong) && !line("strong", .border) && line("faint", .border) && !line("faint", .borderStrong))
        let theme = try made([:], [.borderStrong], looks: ["avatar": ["quiet": ["fill": "muted"]]])
        #expect(try !marked(DSAvatar("", look: .quiet), theme).red.isNull && marked(DSAvatar("", look: .own("test.other")), theme).red.isNull)
        #expect(try !marked(DSAvatarGroup([DSAvatarGroupItem("", name: "Mona", look: .quiet)]), theme).red.isNull, "in a group")
    }

    @Test func aTinyAvatarIsAsWideAsTheStyleSays() throws {
        let theme = try made(["avatar": ["sizeTiny": "iconLg"]])
        #expect(try marked(DSAvatar("MO", size: .tiny), theme).size.width == theme.size.iconLg)
        #expect(try marked(DSAvatar("MO", size: .tiny), made()).size.width == theme.size.iconMd)
        #expect(try marked(DSAvatar("MO"), theme).size.width == theme.size.controlSm)
    }

    // MARK: Avatar Group

    private func group(_ count: Int, _ size: DSAvatarGroup.Size = .small) -> DSAvatarGroup { DSAvatarGroup((0 ..< count).map { DSAvatarGroupItem("MO", name: "Person \($0 + 1)") }, size: size) }

    @Test func avatarsLieUnderTheOneBefore() throws {
        let apart = try made(["avatarGroup": ["gap": "xs"]]), over = try made(["avatarGroup": ["gap": "xs", "overlap": "sm"]])
        let side = apart.size.controlSm
        #expect(try marked(group(3), apart).size.width == side * 3 + apart.space.xs * 2)
        #expect(try marked(group(3), over).size.width == side * 3 - over.space.sm * 2, "the gap counts for nothing")
        #expect(try marked(group(1), over).size.width == side)
    }

    /// Between two round ones is a thin gap, on either side of the first one's edge the avatars themselves.
    @Test func aRoundAvatarIsCutOutRoundTheOneOnTop() throws {
        for direction in [LayoutDirection.leftToRight, .rightToLeft] {
            func row(_ radius: String) throws -> [Bool] {
                let theme = try made(["avatarGroup": ["overlap": "sm"], "avatar": ["radius": radius, "fill": "tonal", "stroke": "none"]], [.surfaceSunken])
                let item = DSAvatarGroupItem("", name: "Mona")
                let image = try picture(DSAvatarGroup([item, item], size: .large).environment(\.layoutDirection, direction).background(.white), theme: theme)
                let line = try #require(image.cropping(to: CGRect(x: 0, y: image.height / 2, width: image.width, height: 1)))
                return try (0 ..< image.width).map { try !red(#require(line.cropping(to: CGRect(x: $0, y: 0, width: 1, height: 1)))).isNull }
            }
            let theme = try made(), side = Int(theme.size.controlLg), round = try row("full"), square = try row("none")
            let edge = direction == .leftToRight ? side : round.count - side
            let near = round.indices.filter { !round[$0] && abs($0 - edge) <= Int(theme.stroke.thin) + 1 }
            #expect(!near.isEmpty && near.count <= Int(theme.stroke.thin) + 2, "\(direction): \(near), \(edge)")
            #expect(round.indices.filter { !round[$0] }.allSatisfy { near.contains($0) || $0 == 0 || $0 == round.count - 1 }, "\(direction): nothing else is cut")
            #expect(!square.contains(false), "\(direction): square ones only lie under each other")
        }
    }

    @Test func aTinyGroupEndsInTheMoreGlyph() throws {
        let theme = try made([:], [.text])
        let four = try picture(group(4, .tiny), theme: theme), five = try picture(group(5, .tiny), theme: theme)
        #expect(four.width == five.width && five.height == Int(theme.size.iconMd))
        #expect(try differ(four, five))
        let nine = try picture(group(9, .tiny), theme: theme)
        #expect(try !differ(five, nine), "it does not count")
        #expect(try differ(picture(group(5), theme: theme), picture(group(9), theme: theme)))
    }

    // MARK: Divider

    @Test func aBandIsASmallStepTall() throws {
        let theme = try made(["divider": ["thickness": "band", "line": "dotted", "color": "borderStrong"]], [.borderStrong])
        let band = try marked(DSDivider(), theme, width: 100)
        #expect(band.size == CGSize(width: 100, height: theme.space.sm) && band.red.size == band.size, "\(band)")
        #expect(try marked(DSDivider(inset: .both), theme, width: 100).red.width == 100 - theme.component("divider").space("inset") * 2)
        #expect(try marked(DSDivider(axis: .vertical).frame(height: 40), theme).size.width < theme.space.sm, "a vertical one stays a line")
    }

    // MARK: Feature Item

    @Test func aFeatureItemTakesTheRolesOfTheStyle() throws {
        func height(_ settings: [String: String]) throws -> CGFloat { try marked(DSFeatureItem(.bell, title: "Harbour", body: "Quiet"), made(["featureItem": settings]), width: 300).size.height }
        let usual = try height([:]), theme = try made()
        #expect(try height(["titleText": "display"]) - usual > 1 && height(["bodyText": "display"]) - usual > 1)
        #expect(try height(["titleText": "heading", "bodyText": "body"]) == usual, "\(theme.type.heading)")
    }

    @Test func aLoneTitleStandsLevelWithTheIcon() throws {
        func title(_ lone: String, _ body: String, _ layout: DSFeatureItem.Layout = .row) throws -> (red: CGRect, size: CGSize) {
            let theme = try made(["featureItem": ["lone": lone, "iconContainer": "none"]], [.text])
            return try marked(DSFeatureItem(.bell, title: "HHH", body: body, layout: layout), theme, width: 300)
        }
        let theme = try made(["featureItem": ["iconContainer": "tonal", "lone": "center"]], [.textStrong])
        let boxed = try marked(DSFeatureItem(.bell, title: "HHH").environment(\.dsContentColor, .red), theme, width: 300)
        #expect(boxed.size.height == theme.size.controlLg && abs(boxed.red.midY - boxed.size.height / 2) <= 2, "\(boxed)")
        let beside = try title("center", "Quiet"), top = try title("top", "Quiet")
        #expect(beside.red == top.red && beside.size == top.size, "beside a body it stays at the top")
    }

    @Test func aFeatureItemsLineMayBeFaint() throws {
        func isRed(_ word: String, _ role: DSColorRole) throws -> Bool {
            try !marked(DSFeatureItem(.bell, title: ""), made(["featureItem": ["iconContainer": "outline", "outlineColor": word]], [role])).red.isNull
        }
        #expect(try isRed("strong", .borderStrong) && !isRed("strong", .border) && isRed("faint", .border) && !isRed("faint", .borderStrong))
    }

    // MARK: Floating Action Button

    /// A light one has an edge of its own, whatever `stroke` says, unless the style takes that one away.
    @Test func aLightFloatingButtonKeepsItsLine() throws {
        func line(_ settings: [String: String]) throws -> Bool {
            let theme = try made(["fab": ["color": "surface", "material": "solid", "elevation": "none"].merging(settings) { $1 }], [.border])
            return try !marked(DSFloatingActionButton(.plus, labelContent: "New") {}, theme).red.isNull
        }
        for stroke in ["none", "hairline", "thick"] {
            #expect(try line(["stroke": stroke]), "\(stroke)")
            #expect(try !line(["stroke": stroke, "surfaceStroke": "none"]), "\(stroke)")
        }
    }

    // MARK: The spinner of a loading button

    @Test func aSpinnerIsAsLargeAsTheGlyph() throws {
        let theme = try made([:], [.text]), size = theme.size
        func width(_ view: some View) throws -> CGFloat { try marked(view, theme).red.width }
        /// Its ends are soft, so it is held against a Spinner of that size.
        func isAsLarge(_ view: some View, as side: CGFloat) throws -> Bool { try abs(width(view) - width(DSSpinner().sized(side))) <= 1 }
        func button(_ size: DSButton.Size, _ icon: DSGlyph? = nil) -> some View { DSButton("Go on", emphasis: .tertiary, size: size, leadingIcon: icon, isLoading: true) {} }
        #expect(try Set([12, size.iconSm, size.iconMd, size.iconLg].map { try width(DSSpinner().sized($0)) }).count == 4)
        for (word, side) in [(DSButton.Size.mini, 12), (.compact, size.iconSm), (.medium, size.iconMd), (.regular, size.iconMd)] {
            for icon in [nil, DSGlyph.plus] { #expect(try isAsLarge(button(word, icon), as: side), "\(word)") }
        }
        for (word, side) in [(DSIconButton.Size.mini, 12), (.compact, size.iconSm), (.regular, size.iconMd), (.match, size.iconMd), (.large, size.iconLg)] {
            #expect(try isAsLarge(DSIconButton(.plus, accessibilityLabel: "Add", emphasis: .tertiary, size: word, isLoading: true) {}, as: side), "\(word)")
        }
        #expect(try isAsLarge(button(.mini).environment(\.dsKeepsGlyphColor, true), as: size.iconSm), "a bar draws it as compact")
        #expect(try isAsLarge(button(.mini).environment(\.dsIconGrowth, 1.5), as: 18), "it grows as the glyph does")
    }
}
