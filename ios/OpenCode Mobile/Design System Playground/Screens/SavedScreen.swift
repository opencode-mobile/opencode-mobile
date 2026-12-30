import DesignSystemKit
import SwiftUI

/// A list of routes and the page of the chosen one: side by side beside a rail, or one at a time over a tab bar.
struct SavedScreen: View {
    @State private var place = SavedPlace.all[0]
    @State private var showsPlace = false
    @State private var isMenuOpen = false
    @State private var open: SampleOverlay?
    @State private var search = ""
    @State private var notices = ScreenNotices()

    private static let collections = ["Weekend walks", "With the dog", "Rainy days"]

    var body: some View {
        DSScreenScaffold(placement: .fill) {
            DSSplitPane(label: "Width of the list", closedLabel: "Closed", showsSecondary: $showsPlace) {
                list
            } secondary: {
                // Another place starts at the top of its page.
                SavedPlacePage(place: place, open: $open, notices: notices).id(place.title)
            }
        } bottomBar: {
            TrailTabBar(place: "Saved", notices: notices)
        } floating: {
            DSSnackbarHost(notices.host)
        } side: {
            DSNavigationRail(TrailTabBar.items, selection: notices.staying(on: "Saved"), accessibilityLabel: "Main", header: {
                DSIconButton(.menu, accessibilityLabel: "Open menu", emphasis: .tertiary) { isMenuOpen = true }
            }, footer: {
                DSIconButton(.settings, accessibilityLabel: "Settings", emphasis: .tertiary) { notices.tap("Settings") }
            })
        }
        .routeOverlays(open: $open, notices: notices)
        .dsNavigationDrawer(isPresented: $isMenuOpen, sections: [
            DSNavigationDrawerSection(items: TrailTabBar.items),
            DSNavigationDrawerSection("Collections", items: Self.collections.map { DSTabBarItem(id: $0, glyph: .folder, label: $0) }),
        ], selection: notices.staying(on: "Saved"), accessibilityLabel: "Menu", dismissLabel: "Close", header: {
            DSListItem("Sam Rivera", subtitle: "sam@example.com", lines: .two, leading: .avatar, leadingContent: { DSAvatar("SR", size: .large) })
        }, footer: {
            DSButton("Settings", emphasis: .secondary, size: .compact, leadingIcon: .settings) {
                isMenuOpen = false
                notices.tap("Settings")
            }
        })
        .startsWith("menu") { isMenuOpen = true }
    }

    private var list: some View {
        DSScreenScaffold {
            ScreenColumn {
                DSSearchField(text: $search, placeholder: "Search saved routes", clearLabel: "Clear")
                DSListGroup {
                    ForEach(SavedPlace.all, id: \.title) { item in
                        DSListItem(item.title, subtitle: item.subtitle, lines: .two, leading: .icon, isSelected: item.title == place.title, action: {
                            place = item
                            showsPlace = true
                        }, leadingContent: { DSIcon(.pin) })
                    }
                }
            }
        } topBar: {
            DSTopBar("Saved", leading: .menu, leadingLabel: "Menu", actions: [DSBarAction(.filter, label: "Filter") { notices.tap("Filter") }]) {
                isMenuOpen = true
            }
        }
    }
}

private struct SavedPlacePage: View {
    let place: SavedPlace
    @Binding var open: SampleOverlay?
    let notices: ScreenNotices
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSScreenScaffold {
            DSReadableColumn(width: .narrow) {
                ScreenColumn {
                    DSImage(.sample(place.picture), ratio: .wide, accessibilityLabel: place.title)
                    DSPageHeader(place.title, subtitle: place.subtitle)
                    TagRow(place.tags)
                    DSText(place.text)
                    HStack(spacing: theme.space.sm) {
                        DSButton("Start walk", leadingIcon: .play) { notices.tap("Start walk") }
                        DSButton("Edit", emphasis: .secondary) { notices.tap("Edit") }
                    }
                    DSGrid { ForEach(Array(zip(SavedPlace.stats, place.stats)), id: \.0) { DSStatTile(value: $1, label: $0) } }
                    ScreenGroup {
                        DSSectionHeader("Stops")
                        DSListGroup {
                            ForEach(place.stops, id: \.self) { stop in
                                DSListItem(stop, leading: .icon, action: { notices.tap(stop) }, leadingContent: { DSIcon(.target) })
                            }
                        }
                    }
                }
            }
        } topBar: {
            DSTopBar(leading: .back, leadingLabel: "Back", actions: [RouteOverlays.share(open: $open), RouteOverlays.more(open: $open, notices: notices)])
        }
    }
}

private struct SavedPlace {
    let title, subtitle: String
    let picture: DSSamplePicture
    let tags: [(label: String, tone: DSTag.Tone)]
    let text: String
    let stats, stops: [String]

    static let stats = ["Distance", "Walking time", "Climb", "Times walked"]

    static let all = [
        SavedPlace(
            title: "Harbour and back", subtitle: "2.9 km, 35 min", picture: .one, tags: [("Easy", .success), ("Step free", .neutral)],
            text: "Out along the harbour wall to the light, and back past the fish market. Flat all the way.",
            stats: ["2.9 km", "35 min", "12 m", "4"], stops: ["Ferry steps", "Harbour light", "Fish market"]
        ),
        SavedPlace(
            title: "Hill path", subtitle: "5.1 km, 1 h 20 min", picture: .three, tags: [("Steady", .warning)],
            text: "Up through the pines to the flat rock where the whole bay opens up. Good shoes, and water.",
            stats: ["5.1 km", "1 h 20", "240 m", "2"], stops: ["Mill gate", "Pine steps", "Flat rock"]
        ),
        SavedPlace(
            title: "Canal at dusk", subtitle: "3.6 km, 45 min", picture: .five, tags: [("Easy", .success), ("Dog friendly", .neutral)],
            text: "The towpath as the lamps come on, under six bridges to the old lock.",
            stats: ["3.6 km", "45 min", "5 m", "7"], stops: ["Boat yard", "Six bridges", "Old lock"]
        ),
        SavedPlace(
            title: "Old town loop", subtitle: "6.8 km, 1 h 50 min", picture: .two, tags: [("Steady", .warning)],
            text: "Cobbled lanes, two viewpoints and a bakery halfway round.",
            stats: ["6.8 km", "1 h 50", "95 m", "1"], stops: ["Clock gate", "Upper terrace", "Corner bakery"]
        ),
        SavedPlace(
            title: "Lake shore", subtitle: "4.4 km, 55 min", picture: .four, tags: [("Easy", .success)],
            text: "Reeds on one side and orchards on the other, with a bench wherever you want one.",
            stats: ["4.4 km", "55 min", "18 m", "3"], stops: ["Reed pier", "Orchard bench", "Boat house"]
        ),
        SavedPlace(
            title: "Lighthouse road", subtitle: "7.2 km, 2 h", picture: .six, tags: [("Long", .danger)],
            text: "The long way out over the headland. The wind is part of it.",
            stats: ["7.2 km", "2 h", "130 m", "0"], stops: ["Last bus stop", "Headland", "Lighthouse"]
        ),
    ]
}
