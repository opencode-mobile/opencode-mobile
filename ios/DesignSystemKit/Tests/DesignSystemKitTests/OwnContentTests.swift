import SwiftUI
import Testing
@testable import DesignSystemKit

/// Parts that take content of the screen's own: a picture or a mark in a row, a button beside a Tab Bar.
@MainActor
struct OwnContentTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)

    @Test func anIconOnlyTagIsASquareAsHighAsATagWithText() throws {
        let mark = try size(DSTag(icon: .check, accessibilityLabel: "On track"))
        #expect(mark.width == mark.height)
        #expect(try mark.height == size(DSTag("Paid")).height)
    }

    @Test func aLeadingPictureIsAThumbnail() throws {
        let row = DSListItem("Night Ferry", leading: .avatar, leadingContent: { DSImage(.loading, ratio: .square) })
        let height = try size(row.frame(width: 320), theme.overriding("listItem", ["padY": "xl"])).height
        #expect(height == theme.size.controlLg + 2 * theme.space.xl)
    }

    @Test func anExtendedButtonWithoutAGlyphIsNarrower() throws {
        #expect(try size(DSFloatingActionButton("New note") {}).width
            < size(DSFloatingActionButton(.plus, labelContent: "New note", label: .extended) {}).width)
    }

    @Test func aTopBarWithoutATitleHasNoLargeTitleRow() throws {
        #expect(try size(DSTopBar(size: .large)).height == size(DSTopBar("Cards")).height)
    }

    /// The bar's last item must stay clear of the button beside it.
    @Test(arguments: ["floating", "docked"])
    func aTabBarKeepsRoomForTheButtonBesideIt(container: String) throws {
        let theme = theme.overriding("tabBar", ["container": container])
        func width(_ trailing: CGFloat?) throws -> CGFloat {
            let bar = DSTabBar([DSTabBarItem(id: 0, glyph: .home, label: "Home")], selection: .constant(0))
            return try size(bar.environment(\.dsBarPlacement, DSBarPlacement(margin: 0, trailing: trailing)).fixedSize(), theme).width
        }
        #expect(try width(80) - width(0) == 80)
    }

    private func size(_ content: some View, _ theme: DSTheme? = nil) throws -> CGSize {
        let image = try #require(ImageRenderer(content: content.environment(\.dsTheme, theme ?? self.theme)).cgImage)
        return CGSize(width: image.width, height: image.height)
    }
}
