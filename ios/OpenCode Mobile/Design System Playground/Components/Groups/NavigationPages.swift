import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Pages of the `navigation` group, by catalogue id.
enum NavigationPages {
    static let pages: [String: SpecimenPage] = [
        "topBar": topBar,
        "mediaHeader": mediaHeader,
        "tabBar": .wide(extra: [ExtraBlock("badge", ExtraItem("a count and a dot", isWide: true) { TabBarSample(labels: .always, hasDot: true, selection: "home") })], settings: [
            ExtraBlock(glass: "tabBar", needs: ["container": "floating", "fill": "surface"], isWide: true) { TabBarSample(labels: .always, selection: "home") },
            ExtraBlock("tabBar", setting: "restWeight", ["same", "regular"], isWide: true) { TabBarSample(labels: .always, selection: "home") },
            ExtraBlock("tabBar", setting: "height", ["touch", "controlLg", "row"], isWide: true) { TabBarSample(labels: .always, selection: "home") },
            ExtraBlock("tabBar", setting: "itemPlace", ["center", "low"], isWide: true) { TabBarSample(labels: .always, selection: "home") },
            ExtraBlock("tabBar", setting: "restText", ["same", "labelSmall", "caption", "micro"], isWide: true) { TabBarSample(labels: .always, selection: "home") },
            ExtraBlock("tabBar", setting: "selectedGlyphColor", ["same", "accent", "primary"], isWide: true) { TabBarSample(labels: .always, selection: "home") },
            ExtraBlock("tabBar", setting: "badgeTone", ["danger", "accent", "neutral", "info"], isWide: true) { TabBarSample(labels: .always, selection: "home") },
        ]) {
            TabBarSample(labels: $0.variant("labels"), selection: $0.state == "selected" ? "inbox" : "home")
        },
        "tabs": .wide(ownStates: ["disabled"], extra: [
            ExtraBlock("trailingIcon", ExtraItem(isWide: true) { FilterTabs() }),
            ExtraBlock("with panels", ExtraItem(isWide: true) { PanelTabs() }),
        ], settings: [
            ExtraBlock("padX: md, gap: sm", ExtraItem(isWide: true) {
                FilterTabs().specimenSettings("tabs", ["indicator": "pill", "padX": "md", "gap": "sm"])
            }),
            ExtraBlock("tabs", setting: "indicator", ["underline", "pill", "block", "none"], isWide: true) { FilterTabs() },
            ExtraBlock("tabs", setting: "itemHeight", ["auto", "controlSm", "controlMd"], isWide: true) { FilterTabs() },
            ExtraBlock(
                "indicator: underline",
                ExtraItem("indicatorWidth: label", isWide: true) { FilterTabs().specimenSettings("tabs", ["indicator": "underline", "indicatorWidth": "label"]) },
                ExtraItem("edge: label", isWide: true) { FilterTabs().specimenSettings("tabs", ["indicator": "underline", "indicatorWidth": "label", "edge": "label"]) }
            ),
            ExtraBlock(
                "indicator: pill",
                ExtraItem("pillFill: subtle", isWide: true) { FilterTabs().specimenSettings("tabs", ["indicator": "pill", "selectedColor": "text", "pillFill": "subtle"]) },
                ExtraItem("pillRadius: sm", isWide: true) { FilterTabs().specimenSettings("tabs", ["indicator": "pill", "pillRadius": "sm"]) }
            ),
        ]) { props in
            TabsSample(width: props.variant("width"), isSecondDisabled: props.state == "disabled", selection: props.state == "selected" ? "Route" : "Overview")
        },
        "miniPlayer": miniPlayer,
        "breadcrumbs": .wide(extra: [
            ExtraBlock(
                "items",
                ExtraItem("two", isWide: true) { crumbs(["Trips", "Old harbour"]) },
                ExtraItem("a long current place", isWide: true) {
                    crumbs(["Trips", "Everything we saw on the way from the harbour to the lighthouse"])
                }
            ),
        ]) { crumbs(["Trips", "Northern coast", "Harbour towns", "Old harbour"], isCollapsed: $0.state == "collapsed") },
        "pageHeader": pageHeader,
        "toolbar": SpecimenPage(isWide: { $0["placement"] != "inline" }, settings: [
            ExtraBlock(glass: "toolbar", isWide: true) { toolbar(.bottom) },
        ]) { toolbar($0.variant("placement")) },
        "floatingDock": SpecimenPage(extra: [ExtraBlock("over a screen", ExtraItem(isWide: true) { DockFrame() })], settings: [
            ExtraBlock(glass: "floatingDock", needs: ["fill": "surface"]) { dock.overBackdrop("floatingDock") },
            ExtraBlock("floatingDock", setting: "labels", ["none", "below"]) { dock },
            ExtraBlock("floatingDock", setting: "width", ["hug", "fill"], isWide: true) { dock },
            ExtraBlock("floatingDock", setting: "fill", ["surface", "inverse", "primary"]) { dock },
        ]) { _ in dock.overBackdrop("floatingDock") },
    ].merging(wide) { first, _ in first }

    /// One in the page is never glass.
    @ViewBuilder private static func toolbar(_ placement: DSToolbar.Placement) -> some View {
        let bar = DSToolbar([
            DSBarAction(.share, label: "Share") {}, DSBarAction(.edit, label: "Edit") {}, DSBarAction(.copy, label: "Copy") {},
            DSBarAction(.bookmark, label: "Save", isEnabled: false) {}, DSBarAction(.trash, label: "Delete") {},
        ], placement: placement, accessibilityLabel: "Page actions")
        if placement == .bottom { bar.overBackdrop("toolbar", isWide: true) } else { bar }
    }

    private static func crumbs(_ places: [String], isCollapsed: Bool = false) -> some View {
        DSBreadcrumbs(
            places.map { DSBreadcrumb($0) }, isCollapsed: isCollapsed, accessibilityLabel: "Where you are",
            moreLabel: "Show the places between", dismissLabel: "Close"
        )
    }

    private static let pageHeader = SpecimenPage.wide(extra: [
        ExtraBlock("title only", ExtraItem(isWide: true) { DSPageHeader("Harbour and back") }),
        ExtraBlock("long title", longHeader(.above), longHeader(.beside)),
        ExtraBlock("content", ExtraItem(isWide: true) { DSPageHeader("Harbour and back") { DSStatusLabel("Open now", tone: .success) } }),
    ], settings: [
        ExtraBlock("pageHeader", setting: "eyebrowColor", ["textSubtle", "textMuted", "accent"], isWide: true) { header() },
        ExtraBlock("pageHeader", setting: "iconSize", ["iconMd", "iconLg"], isWide: true) { header() },
        ExtraBlock("pageHeader", setting: "gap", ["xs", "sm", "md"], isWide: true) { header() },
    ]) { header(size: $0.variant("size"), icon: $0.variant("icon")) }

    private static func header(
        _ title: String = "Harbour and back", size: DSPageHeaderSize = .regular, icon: DSPageHeaderIcon = .above
    ) -> some View {
        DSPageHeader(title, eyebrow: "R-12", glyph: .pin, subtitle: "Three stops along the river.", size: size, icon: icon)
    }

    private static func longHeader(_ icon: DSPageHeaderIcon) -> ExtraItem {
        ExtraItem(icon.rawValue, isWide: true) { header("The long way round the lighthouse and home by the canal", icon: icon) }
    }

    private static let miniPlayer = SpecimenPage.wide(extra: [
        ExtraBlock(
            "progress",
            ExtraItem("0", isWide: true) { PlayerSample(progress: 0) },
            ExtraItem("1", isWide: true) { PlayerSample(progress: 1) },
            ExtraItem("none", isWide: true) { PlayerSample(progress: nil) }
        ),
        ExtraBlock(
            "actions",
            ExtraItem("one", isWide: true) { PlayerSample(others: []) },
            ExtraItem("two", isWide: true) { PlayerSample(others: ["Add"]) }
        ),
        ExtraBlock("tint", ExtraItem(isWide: true) { PlayerSample(tint: DSColorValue(hex: "#C7D8E8")) }),
        ExtraBlock("tone: accent", ExtraItem("the first action is on", isWide: true) { PlayerSample(others: ["Saved"]) }),
        ExtraBlock("long words", ExtraItem(isWide: true) {
            PlayerSample(title: "The long way round the lighthouse", subtitle: "Slow Radio from the Northern Islands")
        }),
    ], settings: [
        ExtraBlock(glass: "miniPlayer", needs: ["fill": "raised"], isWide: true) { PlayerSample() },
        ExtraBlock("miniPlayer", setting: "fill", ["raised", "surface", "sunken", "inverse"], isWide: true) { PlayerSample() },
        ExtraBlock("miniPlayer", setting: "pictureSize", ["controlSm", "controlMd", "controlLg"], isWide: true) { PlayerSample() },
        ExtraBlock("miniPlayer", setting: "progress", ["inset", "bottom", "top"], isWide: true) { PlayerSample() },
        ExtraBlock("miniPlayer", setting: "progressTrack", ["bar", "line"], isWide: true) { PlayerSample() },
        ExtraBlock("miniPlayer", setting: "progressColor", ["accent", "primary"], isWide: true) { PlayerSample() },
    ]) { _ in PlayerSample() }

    fileprivate static var dock: DSFloatingDock {
        DSFloatingDock([
            DSBarAction(.list, label: "List") {}, DSBarAction(.search, label: "Search") {},
            DSBarAction(.plus, label: "Add", emphasis: .primary) {}, DSBarAction(.bell, label: "Alerts") {},
        ], accessibilityLabel: "Quick actions")
    }

    private static let topBar = SpecimenPage.wide(extra: [
        ExtraBlock(
            "subtitle",
            ExtraItem("with a back button", isWide: true) { bar("Weekend trip", subtitle: "Three stops", leading: .back) },
            ExtraItem("a long title", isWide: true) { bar("A very long title that cannot fit on one line of a phone", leading: .close) }
        ),
        ExtraBlock(
            "titleAction",
            ExtraItem("titleOpen turns the mark: tap it", isWide: true) { TitleMenuBar() },
            ExtraItem("a long title", isWide: true) {
                DSTopBar("A very long title that cannot fit on one line of a phone", titleAction: {}, leading: .back, leadingLabel: "Back", actions: [DSBarAction(.more, label: "More") {}])
            }
        ),
        ExtraBlock(
            "titleContent",
            ExtraItem("a picture beside a name", isWide: true) {
                DSTopBar(leading: .back, leadingLabel: "Back", actions: [DSBarAction(.more, label: "More") {}], titleContent: {
                    HStack(spacing: 8) {
                        DSAvatar("WT", size: .small, accessibilityLabel: "")
                        DSText("Weekend trip", role: .label)
                    }
                })
            }
        ),
        ExtraBlock("one action with a look", ExtraItem("among tonal ones", isWide: true) {
            DSTopBar("Harbour walk", leading: .back, leadingLabel: "Back", actions: [
                DSBarAction(.search, label: "Search") {}, DSBarAction(.share, label: "Share") {}, DSBarAction(.plus, label: "Add", emphasis: .secondary, look: .strong) {},
            ])
            .specimenSettings("topBar", ["actionFill": "tonal"])
        }),
        ExtraBlock(
            "status",
            ExtraItem("neutral", isWide: true) { bar("Paused", status: .neutral) },
            ExtraItem("success", isWide: true) { bar("Ready", status: .success) },
            ExtraItem("warning", isWide: true) { bar("Needs input", status: .warning) },
            ExtraItem("danger", isWide: true) { bar("Failed", status: .danger) },
            ExtraItem("working", isWide: true) { bar("Working", status: .working) },
            ExtraItem("a long title", isWide: true) { bar("Needs an answer before the walk can start", status: .warning) }
        ),
        ExtraBlock(
            "labelled Buttons",
            ExtraItem("both ends", isWide: true) {
                DSTopBar(actions: [DSBarAction(.more, label: "More") {}], leadingContent: {
                    DSButton("Give", emphasis: .secondary, size: .compact, leadingIcon: .gift) {}
                }, actionsContent: { DSButton("New", size: .compact, leadingIcon: .plus) {} })
            },
            ExtraItem("large", isWide: true) {
                DSTopBar("People", size: .large, leadingContent: {
                    DSAvatar("MO", size: .medium, accessibilityLabel: "Sample person", badge: DSBadge())
                }, actionsContent: { DSButton("Say hello", size: .compact) {} })
            },
            ExtraItem("labels give way", isWide: true) {
                DSTopBar(leadingContent: { DSButton("Give a walk", emphasis: .secondary, size: .compact, leadingIcon: .gift) {} }, actionsContent: {
                    DSButton("Add a place", size: .compact, leadingIcon: .plus) {}
                    DSButton("Scan a map", emphasis: .secondary, size: .compact, leadingIcon: .focus) {}
                })
            },
            ExtraItem("a long title", isWide: true) {
                DSTopBar("Walks along the northern coast", leading: .back, leadingLabel: "Back", actionsContent: {
                    DSButton("New", size: .compact, leadingIcon: .plus) {}
                    DSButton("Share", emphasis: .secondary, size: .compact, leadingIcon: .share) {}
                })
            },
            ExtraItem("more than fits", isWide: true) {
                DSTopBar("Trip", leadingContent: { DSButton("Give a walk", emphasis: .secondary, size: .compact) {} }, actionsContent: {
                    DSButton("Add a place", size: .compact) {}
                    DSButton("Scan a map", emphasis: .secondary, size: .compact) {}
                })
            }
        ),
        ExtraBlock(
            "collapsed",
            ExtraItem("large, scrolled, no room for the title", isWide: true) {
                DSTopBar("Neighbourhood walks", size: .large, isScrolled: true, leadingContent: {
                    DSButton("Give", emphasis: .secondary, size: .compact, leadingIcon: .gift) {}
                }, actionsContent: {
                    DSButton("New", size: .compact, leadingIcon: .plus) {}
                    DSButton("Scan", emphasis: .secondary, size: .compact) {}
                })
            }
        ),
        ExtraBlock(
            "search",
            ExtraItem("search", isWide: true) {
                InputDemo("") { DSTopBar(search: search($0), leading: .back, leadingLabel: "Back") }
            },
            ExtraItem("search, quiet, no icon, with a value", isWide: true) {
                InputDemo("harbour") { DSTopBar(search: search($0, tone: .quiet, icon: .none), leading: .back, leadingLabel: "Back") }
            },
            ExtraItem("search with an action", isWide: true) {
                InputDemo("") {
                    DSTopBar(search: search($0), leading: .back, leadingLabel: "Back", actionsContent: {
                        DSButton("Filter", emphasis: .secondary, size: .compact, leadingIcon: .filter) {}
                    })
                }
            }
        ),
        ExtraBlock(
            "below",
            ExtraItem("under a search", isWide: true) {
                InputDemo("harbour") { DSTopBar(search: search($0), leading: .back, leadingLabel: "Back", below: { kinds }) }
            },
            ExtraItem("under a title", isWide: true) { DSTopBar("Places", leading: .back, leadingLabel: "Back", below: { kinds }) }
        ),
        ExtraBlock(
            "scroll it",
            ExtraItem("regular", isWide: true) { ScrollingTopBar(size: .regular, leading: .back) },
            ExtraItem("large", isWide: true) { ScrollingTopBar(size: .large, subtitle: "Three stops") }
        ),
    ], settings: [
        ExtraBlock(glass: "topBar", key: "actionMaterial", needs: ["actionFill": "tonal"], isWide: true) { bar("Weekend trip", leading: .back) },
        ExtraBlock("topBar", setting: "searchFill", ["same", "raised"], isWide: true) {
            InputDemo("harbour") { DSTopBar(search: search($0), leading: .back, leadingLabel: "Back", below: { kinds }) }
        },
        ExtraBlock("topBar", setting: "actionGlyph", ["auto", "iconMd", "iconLg", "iconXl"], isWide: true) { bar("Weekend trip", leading: .back) },
        ExtraBlock("topBar", setting: "actionGap", ["auto", "sm", "md", "lg", "xl"], isWide: true) { bar("Weekend trip", leading: .back) },
        ExtraBlock("topBar", setting: "leadingGap", ["auto", "md", "lg"], isWide: true) { bar("Weekend trip", leading: .back) },
        ExtraBlock("topBar", setting: "topGap", ["none", "sm", "lg"], isWide: true) { bar("Weekend trip", leading: .back) },
        ExtraBlock("topBar", setting: "textGap", ["none", "xxs", "xs"], isWide: true) { bar("Harbour walk", subtitle: "Playing next") },
        ExtraBlock("topBar", setting: "subtitleColor", ["textMuted", "text"], isWide: true) { bar("Harbour walk", subtitle: "Playing next") },
        ExtraBlock("topBar", setting: "titleTarget", ["words", "row"], isWide: true) { TitleMenuBar() },
        ExtraBlock("topBar", setting: "titlePress", ["auto", "system"], isWide: true) { TitleMenuBar() },
        ExtraBlock("topBar", setting: "belowFoot", ["none", "sm", "lg"], isWide: true) {
            DSTopBar("Places", leading: .back, leadingLabel: "Back", below: { DSEdgeToEdge(kind: .scroll) { FilterTabs() } })
        },
        ExtraBlock("topBar", setting: "subtitlePlace", ["below", "above"], isWide: true) { bar("Harbour walk", subtitle: "Playing next") },
        ExtraBlock("topBar", setting: "subtitleText", ["caption", "labelSmall", "body"], isWide: true) { bar("Harbour walk", subtitle: "Playing next") },
        ExtraBlock("ruleAbove, with a rule", ExtraItem(isWide: true) {
            bar("Harbour walk").specimenSettings("topBar", ["rule": "thin", "ruleAlways": "true", "ruleAbove": "true"])
        }),
    ]) { bar("Weekend trip", size: $0.variant("size"), leading: $0.variant("leading"), isScrolled: $0.state == "scrolled") }

    private static var kinds: some View {
        DSEdgeToEdge(kind: .scroll) {
            DSChips(["Places", "Walks", "People", "Photos", "Timetables"].map { DSInputOption($0, label: $0) }, accessibilityLabel: "Kinds of result") { _ in }
        }
    }

    private static func search(_ text: Binding<String>, tone: DSSearchField.Tone = .default, icon: DSSearchField.Icon = .search) -> DSSearchField {
        DSSearchField(text: text, placeholder: "Search places", clearLabel: "Clear", tone: tone, icon: icon)
    }

    fileprivate static func bar(
        _ title: String, subtitle: String? = nil, status: DSStatusLabel.Tone? = nil, size: DSTopBar.Size = .regular,
        leading: DSTopBar.Leading = .none, isScrolled: Bool = false
    ) -> some View {
        DSTopBar(
            title, subtitle: subtitle, status: status, size: size, leading: leading, leadingLabel: leading.rawValue.capitalized,
            isScrolled: isScrolled,
            actions: [DSBarAction(.search, label: "Search") {}, DSBarAction(.more, label: "More") {}]
        )
    }
}

private struct TitleMenuBar: View {
    @State private var isOpen = false

    var body: some View {
        DSTopBar(
            "Weekend trip", subtitle: "Three stops", titleAction: { isOpen.toggle() }, titleOpen: isOpen, titleOpenValue: "Expanded", titleClosedValue: "Collapsed",
            leading: .back, leadingLabel: "Back", actions: [DSBarAction(.more, label: "More") {}]
        )
    }
}

private struct ScrollingTopBar: View {
    let size: DSTopBar.Size
    var subtitle: String?
    var leading = DSTopBar.Leading.none
    @State private var isScrolled = false
    @Environment(\.dsTheme) private var theme

    private static let lines = [
        "Pack the small tent.", "Buy two train tickets.", "Ask about the ferry.", "Charge the lamp.", "Print the map.",
        "Find the good flask.", "Water the plants.", "Leave a spare key.", "Check the tide times.", "Book a table for four.",
    ]

    var body: some View {
        SpecimenFrame(height: 320) {
            VStack(spacing: 0) {
                NavigationPages.bar("Weekend trip", subtitle: subtitle, size: size, leading: leading, isScrolled: isScrolled)
                ScrollView {
                    VStack(alignment: .leading, spacing: theme.space.md) { ForEach(Self.lines, id: \.self) { DSText($0) } }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(theme.space.screen)
                }
                .onScrollGeometryChange(for: Bool.self) { $0.contentOffset.y + $0.contentInsets.top > 1 } action: { isScrolled = $1 }
            }
        }
    }
}

private struct PlayerSample: View {
    var title = "Night Ferry"
    var subtitle = "Low Tide Club"
    var progress: Double? = 0.3
    var others = ["Devices", "Add"]
    var tint: DSColorValue?
    @SpecimenValue private var isPlaying = false

    var body: some View {
        DSMiniPlayer(
            title, subtitle: subtitle, source: .sample(.six), progress: progress,
            actions: others.map { DSMiniPlayerAction($0 == "Add" ? .plusCircle : $0 == "Saved" ? .check : .devices, label: $0, tone: $0 == "Saved" ? .accent : .default) {} }
                + [DSMiniPlayerAction(isPlaying ? .pause : .play, glyphFill: .solid, label: isPlaying ? "Pause" : "Play") { isPlaying.toggle() }],
            tint: tint
        ) {}
            .overBackdrop("miniPlayer", isWide: true)
    }
}

private struct TabBarSample: View {
    let labels: DSTabBar<String>.Labels
    var hasDot = false
    @SpecimenValue var selection: String
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let style = theme.component("tabBar"), fades = style.option("fill") == "fade" && style.option("container") == "docked"
        DSTabBar([
            DSTabBarItem(id: "home", glyph: .home, label: "Home"),
            DSTabBarItem(id: "inbox", glyph: .inbox, label: "Inbox", badge: 3),
            DSTabBarItem(id: "plans", glyph: .calendar, label: "Plans", badge: hasDot ? .dot(accessibilityLabel: "New") : nil),
            DSTabBarItem(id: "profile", glyph: .user, label: "Profile"),
        ], selection: $selection, labels: labels)
            .overBackdrop("tabBar", isWide: true)
            // The fade reaches this far up over a page. Here it would cover the caption above.
            .padding(.top, fades ? theme.size.touch * 2 : 0)
            .clipShape(Rectangle().inset(by: fades ? 0 : -100))
    }
}

private struct TabsSample: View {
    let width: DSTabsWidth
    let isSecondDisabled: Bool
    @SpecimenValue var selection: String

    var body: some View {
        let views = ["Overview", "Route", "Packing", "Budget", "Photos", "Notes"].prefix(width == .fill ? 3 : 6)
        DSTabs(views.map { DSTabsItem(id: $0, label: $0, isEnabled: !isSecondDisabled || $0 != "Route") }, selection: $selection, width: width)
    }
}

private struct FilterTabs: View {
    @SpecimenValue private var view = "Planned"

    var body: some View {
        DSTabs([
            DSTabsItem(id: "Planned", label: "Planned", trailingIcon: .filter), DSTabsItem(id: "Walked", label: "Walked"),
            DSTabsItem(id: "Wished for", label: "Wished for"),
        ], selection: $view)
    }
}

private struct PanelTabs: View {
    @SpecimenValue private var view = "Route"
    @Environment(\.dsTheme) private var theme

    private static let panels = [
        "Route": "Harbour, lighthouse, mill.", "Packing": "Tent, lamp, two flasks.", "Budget": "Forty for food, twenty for the ferry.",
    ]

    var body: some View {
        VStack(alignment: .leading, spacing: theme.space.lg) {
            DSTabs(["Route", "Packing", "Budget"].map { DSTabsItem(id: $0, label: $0) }, selection: $view, width: .fill)
            DSText(Self.panels[view] ?? "")
        }
    }
}

private struct DockFrame: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenFrame(height: 280) {
            SpecimenScreen().overlay(alignment: .bottom) { NavigationPages.dock.padding(.bottom, theme.space.xl) }
        }
    }
}
