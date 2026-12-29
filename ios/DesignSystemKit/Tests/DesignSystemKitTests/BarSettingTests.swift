import AppKit
import SwiftUI
import Testing
@testable import DesignSystemKit

/// Settings of the bars that change more than a colour.
@MainActor
struct BarSettingTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)
        .overriding("topBar", ["fill": "bg", "actionFill": "tonal", "actionMaterial": "solid"])
        .overriding("iconButton", ["tertiaryColor": "textMuted"])

    @Test func aQuietGlyphKeepsTheColourOfItsBar() throws {
        let button = DSIconButton(.more, accessibilityLabel: "More", emphasis: .tertiary) {}
        let plain = theme.overriding("iconButton", ["tertiaryColor": "text"])
        func changes(_ view: some View) throws -> Bool { try differ(picture(view, width: 320, theme: theme), picture(view, width: 320, theme: plain)) }
        #expect(try changes(button))
        #expect(try !changes(DSTopBar(actionsContent: { button })))
        #expect(try !changes(DSToolbar { button }))
        #expect(try !changes(DSToolbar([DSBarAction(.more, label: "More") {}])))
        #expect(try !changes(DSFloatingDock([DSBarAction(.more, label: "More") {}])))
    }

    @Test func aPartUnderTheRowMakesTheBarTaller() throws {
        func height(_ bar: some View) throws -> CGFloat { try CGFloat(picture(bar, width: 320, theme: theme).height) }
        let part = Color.red.frame(height: 30)
        // `sm` on both sides of the part, in place of the row's own space.
        #expect(try height(DSTopBar("Trip", below: { part })) - height(DSTopBar("Trip")) == 30 + 2 * theme.space.sm - theme.space.xs)
        let extent = try red(picture(DSTopBar("Trip", below: { part }), width: 320, theme: theme))
        #expect(extent.minX == theme.component("screenScaffold").space("padX"))
        #expect(try red(picture(DSTopBar("Trip", below: { DSEdgeToEdge(kind: .plain) { part } }), width: 320, theme: theme)).width == 320)
    }

    /// The button of `leading` with an emphasis, a look or a badge of its own.
    @Test func theLeadingButtonTakesWhatAnActionDoes() throws {
        let theme = theme.overriding("topBar", ["actionFill": "ghost"])
        func bar(_ action: DSTopBarLeadingAction) throws -> CGImage {
            try picture(DSTopBar("Trip", leading: .back, leadingLabel: "Back", leadingAction: action), width: 320, theme: theme)
        }
        let plain = try bar(DSTopBarLeadingAction())
        #expect(try differ(plain, bar(DSTopBarLeadingAction(badge: DSBadge(accessibilityLabel: "New")))))
        #expect(try differ(plain, bar(DSTopBarLeadingAction(emphasis: .primary))))
        #expect(try !differ(plain, bar(DSTopBarLeadingAction(look: .own("nobody.has.this")))))
        // A bare glyph stands on the text edge, and so does the shape of a button that has one.
        let page = theme.component("screenScaffold").space("padX")
        let red = theme.overriding("iconButton", ["radius": "none"])
        let shape = try picture(DSTopBar(leading: .back, leadingLabel: "Back", leadingAction: DSTopBarLeadingAction(emphasis: .primary)), width: 320, theme: red)
        #expect(try firstDrawnColumn(shape) == Int(page))
        #expect(try abs(firstDrawnColumn(plain) - Int(page)) <= 4)
    }

    @Test func onAPictureTheLeadingButtonStandsOnTheTextEdge() throws {
        let header = DSMediaHeader("Isle", leading: .back, leadingLabel: "Back") { Color.clear }
        let still = DSMediaHeader("Isle") { Color.clear }
        let one = try picture(header, width: 320, theme: theme), two = try picture(still, width: 320, theme: theme)
        let first = try #require(one.dataProvider?.data) as Data, second = try #require(two.dataProvider?.data) as Data, length = one.bitsPerPixel / 8
        // One colour level is rounding, as in `picturesDiffer`.
        let columns = (0 ..< min(first.count, second.count)).filter { abs(Int(first[$0]) - Int(second[$0])) > 1 }.map { $0 % one.bytesPerRow / length }
        // A disc fades out over its last unit.
        #expect(try abs(CGFloat(#require(columns.min())) - theme.component("screenScaffold").space("padX")) <= 1)
    }

    private func firstDrawnColumn(_ image: CGImage) throws -> Int {
        let data = try #require(image.dataProvider?.data) as Data, length = image.bitsPerPixel / 8, y = image.height / 2
        func pixel(_ x: Int) -> [UInt8] { let at = y * image.bytesPerRow + x * length; return Array(data[at ..< at + length]) }
        return try #require((0 ..< image.width).first { pixel($0) != pixel(0) })
    }

    /// Buttons line up with the page. A field, as bare icons, keeps the narrower margin of the bar.
    @Test func aToolbarWithAFieldKeepsItsOwnMargin() async throws {
        func size(hasField: Bool) async throws -> CGRect {
            let part = Color.red.frame(height: 48).preference(key: DSHasField.self, value: hasField)
            let host = NSHostingView(rootView: DSToolbar { part }.frame(width: 320).drawnStill(in: theme))
            host.frame = CGRect(origin: .zero, size: CGSize(width: 320, height: 200))
            for _ in 0 ..< 20 { host.layoutSubtreeIfNeeded(); await Task.yield() }
            return CGRect(origin: .zero, size: host.fittingSize)
        }
        let stroke = theme.component("toolbar").stroke("stroke")
        #expect(try await size(hasField: true).height == 48 + 2 * theme.space.xs + stroke)
        #expect(try await size(hasField: false).height == 48 + 2 * theme.space.sm + stroke)
    }

    /// The bar and its round button keep `inset` from the sides whatever the page's margin is.
    @Test func aFloatingBarHasItsOwnInsetAndGap() throws {
        let theme = theme.overriding("tabBar", ["container": "floating", "inset": "xxl", "besideGap": "lg"]).overriding("screenScaffold", ["padX": "xs"])
        let screen = DSScreenScaffold {} bottomBar: { Bar() } besideTabBar: { Color.red.frame(width: 50, height: 50) }
        let image = try picture(screen.frame(height: 400), width: 320, theme: theme), extent = try red(image)
        #expect(extent.minX == theme.space.xxl && 320 - extent.maxX == theme.space.xxl)
    }

    private struct Bar: View {
        @Environment(\.dsBarPlacement) private var placement
        var body: some View { Color.red.frame(height: 40).padding(.leading, placement.margin) }
    }

    @Test func onlyADockedBarFades() {
        #expect(theme.overriding("tabBar", ["container": "docked", "fill": "fade"]).tabBarFades)
        #expect(!theme.overriding("tabBar", ["container": "floating", "fill": "fade"]).tabBarFades)
    }

    @Test func thePageFadesOnlyBehindAFloatingBar() {
        #expect(theme.overriding("tabBar", ["container": "floating", "behind": "fade"]).pageFadesBehindTabBar)
        #expect(!theme.overriding("tabBar", ["container": "docked", "behind": "fade"]).pageFadesBehindTabBar)
        #expect(!theme.overriding("tabBar", ["container": "floating"]).pageFadesBehindTabBar)
        #expect(DSLibrary.shared.styles.filter { DSTheme(style: $0).pageFadesBehindTabBar }.map(\.id) == ["linear"])
    }

    @Test func nothingShowsThroughABarThatFadesThePageAboveIt() throws {
        let fading = theme.overriding("tabBar", ["container": "docked", "fill": "fade"])
        let bar = DSTabBar([DSTabBarItem(id: 1, glyph: .home, label: "Home"), DSTabBarItem(id: 2, glyph: .user, label: "Me")], selection: .constant(1))
        func over(_ page: Color, room: CGFloat = 0) throws -> CGImage { try picture(bar.padding(.top, room).background(page).clipped(), width: 320, theme: fading) }
        #expect(try !differ(over(.red), over(.green)))
        #expect(try differ(over(.red, room: 20), over(.green, room: 20)))
    }

    /// Selecting an item changes its weight and not its width.
    @Test func aLighterLabelKeepsItsRoom() throws {
        func width(_ weight: String, selected: Int) throws -> Int {
            let bar = DSTabBar([DSTabBarItem(id: 0, glyph: .home, label: "Everything"), DSTabBarItem(id: 1, glyph: .user, label: "Recipients")], selection: .constant(selected))
            return try picture(bar.fixedSize(), theme: theme.overriding("tabBar", ["restWeight": weight])).width
        }
        #expect(try width("regular", selected: 0) == width("same", selected: 0))
        #expect(try width("regular", selected: 1) == width("regular", selected: 0))
    }

    @Test func aTinyAvatarIsAsWideAsAnIconAndHasNoBadge() throws {
        let avatar = try picture(DSAvatar("RO", size: .tiny), theme: theme)
        #expect(CGFloat(avatar.width) == theme.size.iconMd)
        #expect(try !differ(avatar, picture(DSAvatar("R", size: .tiny, badge: DSBadge()), theme: theme)))
    }
}
