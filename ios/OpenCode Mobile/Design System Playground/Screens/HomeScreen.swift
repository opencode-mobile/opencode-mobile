import DesignSystemKit
import SwiftUI

struct HomeScreen: View {
    @State private var search = ""
    @State private var filter: String? = "All"
    @Environment(\.dsTheme) private var theme

    private static let filters = ["All", "Nearby", "Under 1 hour", "Dog friendly", "Step free"]

    var body: some View {
        DSScreenScaffold {
            ScreenColumn {
                DSSearchField(text: $search, placeholder: "Search routes", clearLabel: "Clear")
                DSChips(Self.filters.map { DSInputOption($0, label: $0) }, selection: $filter, accessibilityLabel: "Filters")
                    .dsScreenBleed()
                ScreenGroup {
                    DSSectionHeader("This week", action: .link, actionContent: "See all") {}
                    VStack(spacing: theme.space.lg) {
                        morningWalk
                        oldTown
                    }
                }
                ScreenGroup {
                    DSSectionHeader("Saved")
                    DSListGroup {
                        walk("Harbour and back", "2.9 km, 35 min")
                        walk("Hill path", "5.1 km, 1 h 20 min")
                        walk("Canal at dusk", "3.6 km, 45 min")
                    }
                }
            }
        } topBar: {
            DSTopBar("Routes", size: .large, actions: [DSBarAction(.bell, label: "Alerts, new", hasBadge: true) {}])
        } bottomBar: {
            TrailTabBar(selection: "routes")
        } floating: {
            DSFloatingActionButton(.plus, labelContent: "New route", label: .extended) {}
        }
    }

    private var morningWalk: some View {
        DSCard(
            "Morning walk",
            body: "Three stops along the river, about forty minutes at an easy pace.",
            media: .top,
            mediaContent: { SamplePicture.wide }
        ) {
            TagRow([("Easy", .success), ("4.2 km", .neutral), ("New", .accent)])
        } actions: {
            DSButton("Save", emphasis: .secondary, size: .compact) {}
            DSButton("Start", size: .compact) {}
        }
    }

    private var oldTown: some View {
        DSCard("Old town loop", body: "Cobbled lanes and two viewpoints.", emphasis: .raised, content: {
            VStack(alignment: .leading, spacing: theme.space.md) {
                TagRow([("Steady", .warning), ("6.8 km", .neutral)])
                HStack(spacing: theme.space.sm) {
                    HStack(spacing: theme.space.xs) {
                        ForEach(["AL", "MK", "JO"], id: \.self) { DSAvatar($0, size: .small, accessibilityLabel: $0) }
                    }
                    DSText("3 friends walked this", role: .caption, tone: .muted)
                }
            }
        })
    }

    private func walk(_ title: String, _ subtitle: String) -> some View {
        DSListItem(title, subtitle: subtitle, lines: .two, leading: .icon, trailing: .chevron, action: {}, leadingContent: { DSIcon(.pin) })
    }
}
