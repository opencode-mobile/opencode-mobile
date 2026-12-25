import DesignSystemKit
import SwiftUI

/// Pages of the `navigation` group, by catalogue id.
enum NavigationPages {
    static let pages: [String: SpecimenPage] = [
        "topBar": SpecimenPage { TopBarSpecimens() },
        "tabBar": SpecimenPage { TabBarSpecimens() },
        "tabs": SpecimenPage { TabsSpecimens() },
        "toolbar": SpecimenPage { ToolbarSpecimens() },
        "floatingDock": SpecimenPage { FloatingDockSpecimens() },
    ]

    /// This group's part of the Compare overview.
    static let overview: SpecimenPage? = SpecimenPage { NavigationOverview() }
}

private struct NavigationOverview: View {
    var body: some View {
        DSTopBar("Weekend trip", leading: .back, leadingLabel: "Back", isScrolled: true, actions: [DSBarAction(.more, label: "More") {}])
        LiveTabs(width: .fill)
        LiveTabBar()
        DSFloatingDock(FloatingDockSpecimens.actions)
    }
}

private struct TopBarSpecimens: View {
    @Environment(\.dsTheme) private var theme

    static let actions = [DSBarAction(.search, label: "Search") {}, DSBarAction(.more, label: "More") {}]

    var body: some View {
        SpecimenSection("Size") {
            Specimen("regular") { DSTopBar("Weekend trip", actions: Self.actions) }
            Specimen("large") { DSTopBar("Weekend trip", size: .large, actions: Self.actions) }
        }
        SpecimenSection("Leading") {
            ForEach(DSTopBar.Leading.allCases, id: \.self) { leading in
                Specimen(leading.rawValue) { DSTopBar("Weekend trip", leading: leading, leadingLabel: leading.rawValue.capitalized, actions: Self.actions) }
            }
        }
        SpecimenSection("States") {
            Specimen("resting") { DSTopBar("Weekend trip", leading: .back, leadingLabel: "Back", actions: Self.actions) }
            Specimen("scrolled") { DSTopBar("Weekend trip", leading: .back, leadingLabel: "Back", isScrolled: true, actions: Self.actions) }
            Specimen("scrolled, large") { DSTopBar("Weekend trip", size: .large, isScrolled: true, actions: Self.actions) }
        }
        SpecimenSection("Subtitle and long titles") {
            Specimen("subtitle") { DSTopBar("Weekend trip", subtitle: "Three stops", leading: .back, leadingLabel: "Back", actions: Self.actions) }
            Specimen("a long title") {
                DSTopBar("A very long title that cannot fit on one line of a phone", leading: .close, leadingLabel: "Close", actions: Self.actions)
            }
            Specimen("no title") { DSTopBar(leading: .back, leadingLabel: "Back", actions: Self.actions) }
            Specimen("an action with a badge") {
                DSTopBar("Weekend trip", actions: [DSBarAction(.bell, label: "Alerts, new", hasBadge: true) {}])
            }
            Specimen("own content") {
                DSTopBar("Trip", leadingContent: { DSIcon(.pin, size: .large) }, actionsContent: {
                    DSButton("Save", size: .compact) {}
                })
            }
        }
        SpecimenSection("Every actionFill a style can pick") {
            ForEach(["ghost", "tonal"], id: \.self) { fill in
                Specimen(fill) {
                    DSTopBar("Weekend trip", leading: .back, leadingLabel: "Back", actions: [
                        DSBarAction(.bell, label: "Alerts, new", hasBadge: true) {}, DSBarAction(.plus, label: "Add", emphasis: .primary) {},
                    ])
                    .environment(\.dsTheme, theme.overriding("topBar", ["actionFill": fill]))
                }
            }
        }
        SettingSection("actionSize, with circles", ["controlSm", "controlMd", "touch"]) { bar(["actionSize": $0]) }
        SettingSection("actionGlyph, with circles", ["auto", "iconMd", "iconLg"]) { bar(["actionGlyph": $0]) }
        SettingSection("actionGlyph, without circles", ["auto", "iconMd", "iconLg"]) { bar(["actionFill": "ghost", "actionGlyph": $0]) }
        SettingSection("actionGroup, with circles", ["separate", "joined"]) { bar(["actionGroup": $0]) }
        SpecimenSection("Joined actions") {
            Specimen("pressed") { bar(["actionGroup": "joined"], leading: .none).dsPreviewState(.pressed) }
            Specimen("focused") { bar(["actionGroup": "joined"], leading: .none).dsPreviewState(.focused) }
            Specimen("one action") { bar(["actionGroup": "joined"], actions: [DSBarAction(.more, label: "More") {}]) }
            Specimen("with a badge and a primary action") {
                bar(["actionGroup": "joined"], actions: [
                    DSBarAction(.bell, label: "Alerts, new", hasBadge: true) {}, DSBarAction(.more, label: "More") {},
                    DSBarAction(.plus, label: "Add", emphasis: .primary) {},
                ])
            }
        }
        SettingSection("backGlyph", ["arrow", "chevron"]) { bar(["backGlyph": $0]) }
        SpecimenSection("Scroll it") {
            Specimen("regular") { ScrollingTopBar(size: .regular) }
            Specimen("large") { ScrollingTopBar(size: .large) }
        }
    }

    /// The settings of the buttons show best on circles.
    private func bar(
        _ settings: [String: String], leading: DSTopBar.Leading = .back, actions: [DSBarAction] = Self.actions
    ) -> some View {
        DSTopBar("Weekend trip", leading: leading, leadingLabel: "Back", actions: actions)
            .environment(\.dsTheme, theme.overriding("topBar", ["actionFill": "tonal"].merging(settings) { $1 }))
    }
}

/// One specimen for each word of a setting.
private struct SettingSection<Content: View>: View {
    let setting: String
    let words: [String]
    @ViewBuilder let content: (String) -> Content

    init(_ setting: String, _ words: [String], @ViewBuilder content: @escaping (String) -> Content) {
        self.setting = setting
        self.words = words
        self.content = content
    }

    var body: some View {
        SpecimenSection("Every \(setting)") {
            ForEach(words, id: \.self) { word in Specimen(word) { content(word) } }
        }
    }
}

private struct ScrollingTopBar: View {
    let size: DSTopBar.Size
    @State private var isScrolled = false
    @Environment(\.dsTheme) private var theme

    private static let lines = [
        "Pack the small tent.", "Buy two train tickets.", "Ask about the ferry.", "Charge the lamp.", "Print the map.",
        "Find the good flask.", "Water the plants.", "Leave a spare key.", "Check the tide times.", "Book a table for four.",
    ]

    var body: some View {
        SpecimenFrame(height: 320) {
            VStack(spacing: 0) {
                DSTopBar("Weekend trip", subtitle: "Three stops", size: size, leading: .back, leadingLabel: "Back", isScrolled: isScrolled)
                ScrollView {
                    VStack(alignment: .leading, spacing: theme.space.md) {
                        ForEach(Self.lines, id: \.self) { DSText($0) }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(theme.space.screen)
                }
                .onScrollGeometryChange(for: Bool.self) { $0.contentOffset.y + $0.contentInsets.top > 1 } action: { isScrolled = $1 }
            }
        }
    }
}

private let places = [
    DSTabBarItem(id: "home", glyph: .home, label: "Home"),
    DSTabBarItem(id: "inbox", glyph: .inbox, label: "Inbox", badge: 3),
    DSTabBarItem(id: "plans", glyph: .calendar, label: "Plans"),
    DSTabBarItem(id: "profile", glyph: .user, label: "Profile"),
]

private struct LiveTabBar: View {
    var labels = DSTabBar<String>.Labels.always
    @State var selection = "home"

    var body: some View { DSTabBar(places, selection: $selection, labels: labels) }
}

private struct TabBarSpecimens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenSection("Labels") {
            ForEach(DSTabBarLabels.allCases, id: \.self) { labels in
                Specimen(labels.rawValue) { LiveTabBar(labels: labels) }
            }
        }
        SpecimenSection("States of the second item") {
            Specimen("enabled") { LiveTabBar() }
            Specimen("selected") { LiveTabBar(selection: "inbox") }
            Specimen("pressed") { LiveTabBar().dsPreviewState(.pressed) }
            Specimen("focused") { LiveTabBar().dsPreviewState(.focused) }
        }
        SpecimenSection("Every indicator a style can pick") {
            ForEach(["none", "pill", "bar", "block"], id: \.self) { indicator in
                Specimen(indicator) {
                    LiveTabBar().environment(\.dsTheme, theme.overriding("tabBar", ["indicator": indicator]))
                }
            }
        }
        SpecimenSection("Every container a style can pick") {
            ForEach(["docked", "floating"], id: \.self) { container in
                Specimen(container) {
                    LiveTabBar().environment(\.dsTheme, theme.overriding("tabBar", ["container": container]))
                }
            }
        }
        SpecimenSection("Every fill a style can pick") {
            ForEach(["surface", "bg"], id: \.self) { fill in
                Specimen(fill) {
                    LiveTabBar().environment(\.dsTheme, theme.overriding("tabBar", ["fill": fill]))
                }
            }
        }
    }
}

private struct LiveTabs: View {
    var width = DSTabsWidth.scroll
    var isDisabled = false
    @State var selection = "Overview"

    private static let views = ["Overview", "Route", "Packing", "Budget", "Photos", "Notes"]

    var body: some View {
        let views = width == .fill ? Array(Self.views.prefix(3)) : Self.views
        DSTabs(views.map { DSTabsItem(id: $0, label: $0, isEnabled: !isDisabled || $0 != "Route") }, selection: $selection, width: width)
    }
}

private struct TabsSpecimens: View {
    @State private var view = "Route"
    @Environment(\.dsTheme) private var theme

    private static let panels = [
        "Route": "Harbour, lighthouse, mill.",
        "Packing": "Tent, lamp, two flasks.",
        "Budget": "Forty for food, twenty for the ferry.",
    ]

    var body: some View {
        SpecimenSection("Width") {
            ForEach(DSTabsWidth.allCases, id: \.self) { width in
                Specimen(width.rawValue) { LiveTabs(width: width) }
            }
        }
        SpecimenSection("States of the second tab") {
            Specimen("enabled") { LiveTabs(width: .fill) }
            Specimen("selected") { LiveTabs(width: .fill, selection: "Route") }
            Specimen("pressed") { LiveTabs(width: .fill).dsPreviewState(.pressed) }
            Specimen("focused") { LiveTabs(width: .fill).dsPreviewState(.focused) }
            Specimen("disabled") { LiveTabs(width: .fill, isDisabled: true) }
        }
        SpecimenSection("Switching a view") {
            VStack(alignment: .leading, spacing: theme.space.lg) {
                DSTabs(["Route", "Packing", "Budget"].map { DSTabsItem(id: $0, label: $0) }, selection: $view, width: .fill)
                DSText(Self.panels[view] ?? "")
            }
        }
        SpecimenSection("Every indicator a style can pick") {
            ForEach(["underline", "pill", "block"], id: \.self) { indicator in
                Specimen(indicator) {
                    LiveTabs(width: .fill).environment(\.dsTheme, theme.overriding("tabs", ["indicator": indicator]))
                }
            }
        }
    }
}

private struct ToolbarSpecimens: View {
    private static let actions = [
        DSBarAction(.share, label: "Share") {}, DSBarAction(.edit, label: "Edit") {}, DSBarAction(.copy, label: "Copy") {},
        DSBarAction(.bookmark, label: "Save", isEnabled: false) {}, DSBarAction(.trash, label: "Delete") {},
    ]
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenSection("Placement") {
            ForEach(DSToolbar.Placement.allCases, id: \.self) { placement in
                Specimen(placement.rawValue) { DSToolbar(Self.actions, placement: placement, accessibilityLabel: "Page actions") }
            }
        }
        SpecimenSection("With buttons") {
            Specimen("bottom") {
                DSToolbar(accessibilityLabel: "Page actions") {
                    DSButton("Later", emphasis: .secondary, size: .compact, width: .fill) {}
                    DSButton("Start", size: .compact, width: .fill) {}
                }
            }
        }
        SpecimenSection("Every fill a style can pick") {
            ForEach(["bg", "surface"], id: \.self) { fill in
                Specimen(fill) {
                    DSToolbar(Self.actions, placement: .inline).environment(\.dsTheme, theme.overriding("toolbar", ["fill": fill]))
                }
            }
        }
    }
}

private struct FloatingDockSpecimens: View {
    static let actions = [
        DSBarAction(.list, label: "List") {}, DSBarAction(.search, label: "Search") {},
        DSBarAction(.plus, label: "Add", emphasis: .primary) {}, DSBarAction(.bell, label: "Alerts") {},
    ]
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenSection("States") {
            Specimen("enabled") { DSFloatingDock(Self.actions, accessibilityLabel: "Quick actions") }
        }
        SpecimenSection("Over a screen") {
            SpecimenFrame(height: 280) {
                SpecimenScreen().overlay(alignment: .bottom) {
                    DSFloatingDock(Self.actions, accessibilityLabel: "Quick actions").padding(.bottom, theme.space.xl)
                }
            }
        }
        SpecimenSection("Every fill a style can pick") {
            ForEach(["surface", "inverse"], id: \.self) { fill in
                Specimen(fill) {
                    DSFloatingDock(Self.actions).environment(\.dsTheme, theme.overriding("floatingDock", ["fill": fill]))
                }
            }
        }
    }
}

/// A piece of a phone's screen to show bars and overlays in.
struct SpecimenFrame<Content: View>: View {
    let height: CGFloat
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let radius = theme.component("surface").radius("radius")
        content
            .frame(maxWidth: .infinity)
            .frame(height: height, alignment: .top)
            .background(theme.colors.bg)
            .clipShape(RoundedRectangle(cornerRadius: radius, style: .continuous))
            .dsBox(DSBox(theme.fill(.outline), radius: radius))
    }
}

/// The screen behind an overlay.
struct SpecimenScreen: View {
    @Environment(\.dsTheme) private var theme

    private static let rows = [
        ("Harbour walk", "Two hours, mostly flat"), ("Lighthouse", "Open until six"), ("Market hall", "Closed on Mondays"),
        ("Old mill", "Bring good shoes"), ("Rose garden", "Best in June"), ("Boat shed", "Ask at the kiosk"),
    ]

    var body: some View {
        // The rows run on past the end of a short frame without making the screen taller.
        Color.clear.overlay(alignment: .topLeading) { page }
    }

    private var page: some View {
        VStack(alignment: .leading, spacing: 0) {
            DSTopBar("Places", actions: [DSBarAction(.more, label: "More") {}])
            VStack(alignment: .leading, spacing: theme.space.lg) {
                ForEach(Self.rows, id: \.0) { title, detail in
                    VStack(alignment: .leading, spacing: 0) {
                        DSText(title, role: .bodyStrong)
                        DSText(detail, role: .caption, tone: .muted)
                    }
                }
            }
            .fixedSize(horizontal: false, vertical: true)
            .padding(theme.space.screen)
        }
    }
}
