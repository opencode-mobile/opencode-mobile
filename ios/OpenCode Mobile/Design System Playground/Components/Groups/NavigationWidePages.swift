import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Navigation Rail, Navigation Drawer and Split Pane.
extension NavigationPages {
    static let wide: [String: SpecimenPage] = [
        "navigationRail": SpecimenPage(extra: [
            ExtraBlock(
                "badge",
                ExtraItem("compact, a count and a dot") { RailSample(width: .compact, hasDot: true) },
                ExtraItem("expanded, a count and a dot") { RailSample(width: .expanded, hasDot: true) }
            ),
            ExtraBlock(
                "header, footer and toggle",
                ExtraItem("compact") { RailSample(width: .compact, hasEnds: true) },
                ExtraItem("expanded") { RailSample(width: .expanded, hasEnds: true) }
            ),
            ExtraBlock(
                "a long label",
                ExtraItem("compact") { RailSample(width: .compact, isLong: true) },
                ExtraItem("expanded") { RailSample(width: .expanded, isLong: true) }
            ),
        ], settings: [
            ExtraBlock("navigationRail", setting: "fill", ["bg", "bgSubtle", "surface"]) { RailSample(width: .expanded) },
            ExtraBlock("navigationRail", setting: "restColor", ["textMuted", "text"]) { RailSample(width: .expanded) },
            ExtraBlock("navigationRail", setting: "badgeTone", ["danger", "accent", "neutral"]) { RailSample(width: .expanded, hasDot: true) },
            ExtraBlock("navigationRail", setting: "selectedGlyph", ["outline", "solid"]) { RailSample(width: .expanded) },
            ExtraBlock("barColor", bar("selected"), bar("accent")),
        ]) { RailSample(width: $0.variant("width"), selection: $0.state == "selected" ? "inbox" : "home") },
        "navigationDrawer": SpecimenPage(isWide: { $0.state != "closed" }, extra: [
            ExtraBlock("open", ExtraItem(isWide: true) { DrawerFrame() }),
            ExtraBlock("header and footer", ExtraItem(isWide: true) { DrawerFrame(hasEnds: true) }),
        ]) { if $0.state == "closed" { DrawerTrigger() } else { DrawerFrame() } },
        "splitPane": .wide(settings: [
            ExtraBlock("splitPane", setting: "handle", ["bar", "none"], isWide: true) { PaneSample() },
            ExtraBlock("splitPane", setting: "activeColor", ["accent", "text"], isWide: true) { PaneSample().dsPreviewState(.pressed) },
        ]) { PaneSample(isCollapsed: $0.state == "collapsed", isStacked: $0.state == "stacked") },
    ]

    private static func bar(_ color: String) -> ExtraItem {
        ExtraItem(color) { RailSample(width: .expanded).specimenSettings("navigationRail", ["indicator": "bar", "barColor": color]) }
    }

    fileprivate static func places(hasDot: Bool = false) -> [DSTabBarItem<String>] {
        [
            DSTabBarItem(id: "home", glyph: .home, label: "Home"),
            DSTabBarItem(id: "inbox", glyph: .inbox, label: "Inbox", badge: .count(3, accessibilityLabel: "3 new")),
            DSTabBarItem(id: "plans", glyph: .calendar, label: "Plans", badge: hasDot ? .dot(accessibilityLabel: "New") : nil),
            DSTabBarItem(id: "profile", glyph: .user, label: "Profile"),
        ]
    }
}

private struct RailSample: View {
    var hasDot = false
    var hasEnds = false
    var isLong = false
    @SpecimenValue private var width: DSNavigationRailWidth
    @SpecimenValue private var selection: String
    @Environment(\.dsTheme) private var theme

    init(width: DSNavigationRailWidth, hasDot: Bool = false, hasEnds: Bool = false, isLong: Bool = false, selection: String = "home") {
        self.hasDot = hasDot
        self.hasEnds = hasEnds
        self.isLong = isLong
        _width = SpecimenValue(wrappedValue: width)
        _selection = SpecimenValue(wrappedValue: selection)
    }

    var body: some View {
        Group {
            if hasEnds {
                DSNavigationRail(items, selection: $selection, width: $width, toggle: .sample, accessibilityLabel: "Main", header: {
                    DSIconButton(.menu, accessibilityLabel: "Open menu", emphasis: .tertiary) {}
                }, footer: {
                    DSIconButton(.settings, accessibilityLabel: "Settings", emphasis: .tertiary) {}
                })
            } else {
                DSNavigationRail(items, selection: $selection, width: $width, accessibilityLabel: "Main")
            }
        }
        .frame(height: theme.size.row * 8)
    }

    private var items: [DSTabBarItem<String>] {
        let places = NavigationPages.places(hasDot: hasDot)
        return isLong ? [places[0], DSTabBarItem(id: "saved", glyph: .bookmark, label: "Everything saved for the summer holidays")] : places
    }
}

extension DSNavigationRailToggle {
    static let sample = DSNavigationRailToggle(
        expandLabel: "Show all of the sidebar", collapseLabel: "Show less of the sidebar", expandedValue: "Expanded", collapsedValue: "Collapsed"
    )
}

// MARK: Navigation Drawer

private enum DrawerSample {
    static let sections = [
        DSNavigationDrawerSection(items: NavigationPages.places()),
        DSNavigationDrawerSection("Collections", items: ["Weekend trips", "With the children", "Rainy days"].map {
            DSTabBarItem(id: $0, glyph: .folder, label: $0)
        }),
    ]
}

private struct DrawerFrame: View {
    var hasEnds = false
    @SpecimenValue private var selection = "home"

    var body: some View {
        OverlayFrame(height: 560) {
            if hasEnds {
                DSNavigationDrawer(DrawerSample.sections, selection: $selection, accessibilityLabel: "Menu", header: {
                    DSListItem("Sam Rivera", subtitle: "sam@example.com", lines: .two, leading: .avatar, leadingContent: { DSAvatar("SR", size: .medium) })
                }, footer: {
                    DSButton("Settings", emphasis: .secondary, size: .compact, leadingIcon: .settings) {}
                })
            } else {
                DSNavigationDrawer(DrawerSample.sections, selection: $selection, accessibilityLabel: "Menu")
            }
        }
    }
}

private struct DrawerTrigger: View {
    @SpecimenValue private var isOpen = false
    @SpecimenValue private var selection = "home"

    var body: some View {
        DSButton("Open menu", emphasis: .secondary) { isOpen = true }
            .dsNavigationDrawer(
                isPresented: $isOpen, sections: DrawerSample.sections, selection: $selection, accessibilityLabel: "Menu", dismissLabel: "Close"
            )
    }
}

// MARK: Split Pane

/// Two panes do not fit on a phone, so there they are drawn smaller.
private struct PaneSample: View {
    var isStacked = false
    @SpecimenValue private var isCollapsed: Bool
    @SpecimenValue private var showsPlace = false
    @SpecimenValue private var place = "Harbour walk"
    @Environment(\.dsTheme) private var theme

    init(isCollapsed: Bool = false, isStacked: Bool = false) {
        self.isStacked = isStacked
        _isCollapsed = SpecimenValue(wrappedValue: isCollapsed)
    }

    private static let places = [
        ("Harbour walk", "Two hours, mostly flat"), ("Lighthouse", "Open until six"), ("Market hall", "Closed on Mondays"), ("Old mill", "Bring good shoes"),
    ]

    var body: some View {
        let shape = dsShape(theme.shape.md), size = CGSize(width: theme.size.touch * (isStacked ? 7 : 15), height: theme.size.touch * 7)
        ShrinkToFit {
            DSSplitPane(label: "Width of the list", closedLabel: "Closed", showsSecondary: $showsPlace, isCollapsed: $isCollapsed) {
                ScrollView {
                    VStack(spacing: theme.space.sm) {
                        ForEach(Self.places, id: \.0) { title, detail in
                            DSListItem(title, subtitle: detail, lines: .two, isSelected: title == place, action: {
                                place = title
                                showsPlace = true
                            })
                        }
                    }
                    .padding(theme.space.lg)
                }
                .background(theme.colors.bg)
            } secondary: {
                VStack(alignment: .leading, spacing: theme.space.sm) {
                    if isStacked { DSTopBar(leading: .back, leadingLabel: "Back").padding(.horizontal, -theme.space.lg) }
                    DSText(place, role: .title)
                    DSText("The path follows the shore for an hour, then climbs to a flat rock where the whole bay opens up.")
                }
                .padding(theme.space.lg)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
                .background(theme.colors.bg)
            }
            .frame(width: size.width, height: size.height)
            .clipShape(shape)
            .overlay { shape.strokeBorder(theme.colors.borderStrong, lineWidth: theme.stroke.thin).allowsHitTesting(false) }
        }
    }
}

/// Draws something of a fixed size smaller when its place is narrower.
private struct ShrinkToFit<Content: View>: View {
    @ViewBuilder let content: Content
    @State private var room: CGFloat = 0
    @State private var size = CGSize.zero

    var body: some View {
        let scale = size.width > 0 && room > 0 ? min(1, room / size.width) : 1
        Color.clear
            .frame(maxWidth: .infinity)
            .frame(height: size.height * scale)
            .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { room = $0 }
            .overlay(alignment: .topLeading) {
                content.fixedSize()
                    .onGeometryChange(for: CGSize.self) { $0.size } action: { size = $0 }
                    .scaleEffect(scale, anchor: .topLeading)
            }
    }
}
