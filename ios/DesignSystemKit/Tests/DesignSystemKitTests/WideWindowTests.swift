import SwiftUI
import Testing
@testable import DesignSystemKit

/// Navigation Rail, Navigation Drawer, Split Pane and the scaffold's side.
@MainActor
struct WideWindowTests {
    private let theme = DSTheme(style: DSLibrary.shared.defaultStyle)
    private let items = [
        DSTabBarItem(id: "home", glyph: .home, label: "Home"), DSTabBarItem(id: "inbox", glyph: .inbox, label: "Inbox", badge: .count(3, accessibilityLabel: "3 new")),
    ]

    // MARK: Settings

    @Test(arguments: [
        ("navigationRail", "indicator"), ("navigationRail", "barColor"), ("navigationRail", "radius"), ("navigationRail", "itemHeight"),
        ("navigationRail", "text"), ("navigationRail", "restColor"), ("navigationRail", "selectedColor"), ("navigationRail", "selectedGlyph"),
        ("navigationRail", "fill"), ("navigationRail", "badgeTone"), ("navigationRail", "stroke"),
        ("navigationDrawer", "radius"), ("navigationDrawer", "stroke"), ("navigationDrawer", "elevation"),
        ("splitPane", "stroke"), ("splitPane", "handle"), ("splitPane", "activeColor"),
    ])
    func aSettingDraws(id: String, key: String) throws {
        var theme = try DSTheme(style: testStyle([:]))
        if key == "barColor" { theme = theme.overriding(id, ["indicator": "bar", "selectedColor": "text"]) }
        let tokens = [
            "radius": ["none", "lg"], "itemHeight": ["touch", "row"], "text": ["caption", "heading"], "stroke": ["none", "thick"],
            "elevation": ["none", "high"],
        ]
        let words = try #require(DSLibrary.shared.catalog.component(id)?.settings[key]?.options ?? tokens[key], "\(id).\(key)")
        let first = try #require(words.first), last = try #require(words.last)
        let pictures = try [first, last].map { try picture(sample(id, key), width: id == "splitPane" ? 700 : 340, theme: theme.overriding(id, [key: $0])) }
        #expect(try differ(pictures[0], pictures[1]), "\(id).\(key): \(first), \(last)")
    }

    @ViewBuilder private func sample(_ id: String, _ key: String) -> some View {
        switch id {
        // A picture leaves out what is in a scroll view, so the items are drawn on their own.
        case "navigationRail" where key != "fill" && key != "stroke":
            VStack { ForEach(items) { DSNavigationItem(item: $0, isSelected: $0.id == "home", isCompact: false, side: 12) {} } }.padding(20)
        case "navigationRail": DSNavigationRail(items, selection: .constant("home"), width: .constant(.expanded), accessibilityLabel: "Main").frame(height: 300)
        case "navigationDrawer":
            DSNavigationDrawer([DSNavigationDrawerSection("Places", items: items)], selection: .constant("home"), accessibilityLabel: "Menu")
                .environment(\.dsOverlayPhase, .still).frame(height: 300)
        default: pane().dsPreviewState(key == "activeColor" ? .pressed : nil)
        }
    }

    private func pane(_ first: Color = .red, _ second: Color = .blue, isCollapsed: Bool = false, showsSecondary: Bool = false) -> some View {
        DSSplitPane(label: "Width", closedLabel: "Closed", showsSecondary: .constant(showsSecondary), isCollapsed: .constant(isCollapsed)) {
            first
        } secondary: {
            second
        }
        .frame(height: 200)
    }

    private func redWidth(_ view: some View, in width: CGFloat) throws -> CGFloat {
        let bounds = try red(picture(view, width: width, theme: theme))
        return bounds.isNull ? 0 : bounds.width
    }

    // MARK: Window

    @Test func aWindowIsWideFrom600AndExpandedFrom840() {
        #expect([320, 599, 600, 839, 840, 1194].map { DSWindowWidth($0) } == [.compact, .compact, .medium, .medium, .expanded, .expanded])
    }

    @Test func aScaffoldDrawsItsSideOrItsTabBar() throws {
        func screen(tabBar: Color, side: Color) -> some View {
            DSScreenScaffold(placement: .fill) { Color.clear } bottomBar: {
                DSTabBar([items[0]], selection: .constant("home")).overlay { tabBar }
            } side: {
                side.frame(width: 80)
            }
            .frame(height: 300)
        }
        #expect(try redWidth(screen(tabBar: .red, side: .blue), in: 500) > 0)
        #expect(try redWidth(screen(tabBar: .blue, side: .red), in: 500) == 0)
        #expect(try redWidth(screen(tabBar: .red, side: .blue), in: 700) == 0)
        #expect(try redWidth(screen(tabBar: .blue, side: .red), in: 700) == 80)
    }

    // MARK: Split Pane

    @Test func bothPanesKeepTheirLeastWidth() {
        #expect(DSPaneRoom(total: 599).isStacked)
        #expect(!DSPaneRoom(total: 600).isStacked)
        let room = DSPaneRoom(total: 760)
        #expect(room.held(DSPaneRoom.start) == 360)
        #expect(room.held(100) == 280)
        #expect(room.held(900) == 440)
        // What the person chose comes back with the room for it.
        #expect(DSPaneRoom(total: 640).held(400) == 320)
        #expect(DSPaneRoom(total: 1000).held(400) == 400)
        #expect(room.share(380) == 0.5)
    }

    @Test func aNarrowSplitPaneShowsOnePane() throws {
        #expect(try redWidth(pane(), in: 402) == 402)
        #expect(try redWidth(pane(.blue, .red), in: 402) == 0)
        #expect(try redWidth(pane(showsSecondary: true), in: 402) == 0)
        #expect(try redWidth(pane(.blue, .red, showsSecondary: true), in: 402) == 402)
    }

    @Test func aClosedPaneLeavesItsRoomToTheOther() throws {
        #expect(try abs(redWidth(pane(), in: 760) - 360) < 2)
        #expect(try redWidth(pane(isCollapsed: true), in: 760) == 0)
        #expect(try redWidth(pane(.blue, .red, isCollapsed: true), in: 760) > 750)
    }

    // MARK: Badge

    @Test func aBadgeIsReadWithItsWords() {
        #expect(DSTabBarBadge.count(3, accessibilityLabel: "3 new").spoken == "3 new")
        #expect(DSTabBarBadge.count(3).spoken == "3")
        #expect(DSTabBarBadge.dot(accessibilityLabel: "New").spoken == "New")
    }
}
