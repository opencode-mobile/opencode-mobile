import SwiftUI
import Testing
@testable import DesignSystemKit

/// The parts of a page that screens used to build by hand: Page Header, Avatar Group, Edge to Edge, the placement and
/// foot of a Screen Scaffold, what leads the Chips and the leading action of a sheet or dialog.
@MainActor
struct PageComponentTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)

    private func box(_ color: Color, _ width: CGFloat, _ height: CGFloat = 10) -> some View { color.frame(width: width, height: height) }

    // MARK: Page Header

    @Test func whatIsLeftOutOfAHeaderTakesNoGap() throws {
        let theme = theme.overriding("pageHeader", ["gap": "lg", "iconSize": "iconMd"])
        let title = try picture(Text("Harbour").dsTextStyle(theme.type.title), theme: theme).height
        #expect(try picture(DSPageHeader("Harbour"), theme: theme).height == title)
        #expect(try picture(DSPageHeader("Harbour", glyph: .pin), theme: theme).height == title + Int(theme.space.lg + theme.size.iconMd))
        #expect(try picture(DSPageHeader("Harbour") { box(.red, 10) }, theme: theme).height == title + Int(theme.space.lg) + 10)
        // Beside the title the icon takes no height of its own.
        #expect(try picture(DSPageHeader("Harbour", glyph: .pin, icon: .beside), theme: theme).height == title)
    }

    @Test func aLongTitleWrapsBesideItsIconAndTheRestStartsUnderIt() throws {
        let theme = theme.overriding("pageHeader", ["gap": "lg"])
        func header(_ icon: DSPageHeaderIcon) -> some View {
            DSPageHeader("Everyone walks home round the lighthouse", glyph: .pin, icon: icon) { box(.red, 10) }.frame(maxWidth: .infinity, alignment: .leading)
        }
        let beside = try picture(header(.beside), width: 200, theme: theme), alone = try picture(
            DSPageHeader("Everyone walks home round the lighthouse") { box(.red, 10) },
            width: 200 - theme.size.iconLg - theme.space.lg, theme: theme
        )
        #expect(beside.height == alone.height)
        #expect(try red(beside).minX == 0)
    }

    @Test(arguments: ["titleText", "largeTitleText", "eyebrowText", "eyebrowColor", "subtitleText", "iconSize", "gap"])
    func everySettingOfAHeaderDraws(key: String) throws {
        let values = ["eyebrowColor": ["textMuted", "accent"], "iconSize": ["iconMd", "iconLg"], "gap": ["xs", "lg"]][key] ?? ["caption", "heading"]
        let pictures = try values.map {
            try picture(
                DSPageHeader("Harbour", eyebrow: "R-12", glyph: .pin, subtitle: "Three stops", size: key == "largeTitleText" ? .large : .regular),
                width: 300, theme: theme.overriding("pageHeader", [key: $0])
            )
        }
        #expect(try differ(pictures[0], pictures[1]))
    }

    // MARK: Avatar Group

    private func people(_ count: Int) -> [DSAvatarGroupItem] { (0 ..< count).map { DSAvatarGroupItem("AB", name: "P\($0 + 1)") } }

    @Test func aGroupDrawsFourPlacesAtMost() throws {
        let theme = theme.overriding("avatarGroup", ["gap": "md"]), side = theme.size.controlSm, gap = theme.space.md
        for (count, places) in [(1, 1), (4, 4), (5, 4), (200, 4)] {
            #expect(try picture(DSAvatarGroup(people(count)), theme: theme).width == Int(side * CGFloat(places) + gap * CGFloat(places - 1)))
        }
        func counted(_ words: String) -> some View {
            HStack(spacing: gap) {
                ForEach(0 ..< 3, id: \.self) { _ in DSAvatar("AB") }
                DSAvatar(words)
            }
        }
        #expect(try !differ(picture(DSAvatarGroup(people(5)), theme: theme), picture(counted("+2"), theme: theme)))
        #expect(try !differ(picture(DSAvatarGroup(people(200)), theme: theme), picture(counted("+99"), theme: theme)))
    }

    @Test func aGroupIsReadByItsLabelOrEveryName() {
        #expect(DSAvatarGroup(people(5)).spoken == "P1, P2, P3, P4, P5")
        #expect(DSAvatarGroup(people(5), accessibilityLabel: "Five friends").spoken == "Five friends")
    }

    // MARK: Edge to Edge

    /// A page with a margin of 20 and room of `md` over its first part.
    private func page(_ part: some View) throws -> CGRect {
        try red(picture(part.padding(.horizontal, 20).padding(.top, theme.space.md).environment(\.dsScreenMargin, 20), width: 200))
    }

    @Test func aPartReachesBothEdges() throws {
        let bar = Color.red.frame(height: 10)
        #expect(try page(bar) == CGRect(x: 20, y: theme.space.md, width: 160, height: 10))
        #expect(try page(DSEdgeToEdge { bar }) == CGRect(x: 0, y: theme.space.md, width: 200, height: 10))
        #expect(try page(DSEdgeToEdge(flush: .top) { bar }) == CGRect(x: 0, y: 0, width: 200, height: 10))
        // One inside another cannot go further.
        #expect(try page(DSEdgeToEdge { DSEdgeToEdge { bar } }).width == 200)
    }

    @Test func aRowThatScrollsKeepsThePageMarginInside() throws {
        struct Row: View {
            @Environment(\.dsBleed) private var bleed
            var body: some View { Color.red.frame(height: 10).padding(.horizontal, bleed) }
        }
        #expect(try page(DSEdgeToEdge(kind: .scroll) { Row() }) == CGRect(x: 20, y: theme.space.md, width: 160, height: 10))
        #expect(try page(DSEdgeToEdge { Row() }).width == 200)
    }

    // MARK: Screen Scaffold

    private func column(_ placement: DSScreenScaffoldPlacement, room: CGFloat, foot: CGFloat? = nil, isFootRed: Bool = false) throws -> (rows: CGRect, height: Int) {
        let image = try picture(DSPlacedColumn(placement: placement, room: room, gap: 16) {
            box(isFootRed ? .blue : .red, 50, 100)
            VStack(spacing: 0) { if let foot { box(isFootRed ? .red : .blue, 50, foot) } }
        }, width: 50)
        return try (red(image), image.height)
    }

    @Test func aShortPageStandsWhereItsPlacementSays() throws {
        #expect(try column(.top, room: 300) == (CGRect(x: 0, y: 0, width: 50, height: 100), 100))
        #expect(try column(.center, room: 300) == (CGRect(x: 0, y: 100, width: 50, height: 100), 300))
        #expect(try column(.spread, room: 300) == (CGRect(x: 0, y: 0, width: 50, height: 100), 300))
    }

    @Test func aFootStandsAtTheBottomEdgeOrAfterTheContent() throws {
        #expect(try column(.spread, room: 300, foot: 40, isFootRed: true).rows.minY == 260)
        #expect(try column(.top, room: 300, foot: 40, isFootRed: true).rows.minY == 116)
        // Centred with what it follows.
        #expect(try column(.center, room: 300, foot: 40).rows.minY == 72)
        // Taller than the room: all three are the same.
        for placement in DSScreenScaffoldPlacement.allCases {
            #expect(try column(placement, room: 120, foot: 40, isFootRed: true) == (CGRect(x: 0, y: 116, width: 50, height: 40), 156))
        }
    }

    // MARK: Chips

    @Test func whatLeadsTheChipsIsFirstOnTheirFirstLine() throws {
        let theme = theme.overriding("chips", ["leadingGap": "xl", "gap": "xs", "height": "controlMd"])
        let items = [DSInputOption("One"), DSInputOption("Two")]
        func chips(_ width: CGFloat, isLed: Bool) throws -> CGImage {
            let chips = DSChips(items, layout: .wrap, accessibilityLabel: "Chips", action: { _ in }, leading: { if isLed { box(.red, 20, 20) } })
            return try picture(chips.frame(maxWidth: .infinity, alignment: .leading), width: width, theme: theme)
        }
        let led = try chips(300, isLed: true)
        // In the middle of the line.
        #expect(try red(led) == CGRect(x: 0, y: (theme.size.controlMd - 20) / 2, width: 20, height: 20))
        #expect(led.height == Int(theme.size.controlMd))
        let plain = try picture(DSChips(items, layout: .wrap, accessibilityLabel: "Chips") { _ in }, theme: theme).width
        // It takes its own width and `leadingGap` of the line.
        #expect(try chips(CGFloat(plain) + 20 + theme.space.xl, isLed: true).height == led.height)
        #expect(try chips(CGFloat(plain) + 19 + theme.space.xl, isLed: true).height > led.height)
    }

    @Test func whatLeadsTheChipsStartsOnTheRightFromRightToLeft() throws {
        let theme = theme.overriding("chips", ["height": "controlMd"])
        let chips = DSChips([DSInputOption("One"), DSInputOption("Two")], layout: .wrap, accessibilityLabel: "Chips", action: { _ in }, leading: { box(.red, 20, 20) })
            .frame(maxWidth: .infinity, alignment: .leading).environment(\.layoutDirection, .rightToLeft)
        #expect(try red(picture(chips, width: 300, theme: theme)) == CGRect(x: 280, y: (theme.size.controlMd - 20) / 2, width: 20, height: 20))
    }

    // MARK: Leading action

    @Test func aLeadingActionIsLastInAStack() {
        let dialog = DSDialog(
            "Leave?", message: "Not saved yet.", kind: .destructive, leadingAction: DSOverlayAction("Discard"),
            actions: [DSOverlayAction("Stay"), DSOverlayAction("Save")]
        )
        #expect(dialog.stacked.map(\.label) == ["Save", "Stay", "Discard"])
        #expect(dialog.stacked.map(\.emphasis) == [.danger, .secondary, nil])
    }

    @Test func aLeadingActionStartsARowOfCompactButtons() throws {
        let theme = theme.overriding("splitRow", ["gap": "xs", "between": "md", "lineGap": "lg"]), height = Int(theme.component("button").size("heightCompact"))
        func row(_ leading: String, _ actions: [String]) -> DSLeadingActions {
            DSLeadingActions(leading: DSOverlayAction(leading), actions: actions.map { DSOverlayAction($0, emphasis: .primary) }) {}
        }
        func split(_ leading: String, _ actions: [String]) -> some View {
            DSSplitRow { DSButton(leading, emphasis: .secondary, size: .compact) {} } end: { ForEach(actions, id: \.self) { DSButton($0, size: .compact) {} } }
        }
        let one = try picture(row("Reset", ["Stay", "Save"]), width: 320, theme: theme)
        #expect(try one.height == height && !differ(one, picture(split("Reset", ["Stay", "Save"]), width: 320, theme: theme)))
        #expect(try picture(row("Throw all of the changes away", ["Stay", "Save"]), width: 320, theme: theme).height == 2 * height + Int(theme.space.lg))
        #expect(try picture(row("Reset", []), width: 320, theme: theme).height == height)
    }
}
