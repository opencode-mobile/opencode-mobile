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
