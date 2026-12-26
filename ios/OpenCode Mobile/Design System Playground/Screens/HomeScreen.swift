import DesignSystemKit
import SwiftUI

struct HomeScreen: View {
    @State private var search = ""
    @State private var filter: String? = "All"
    @State private var isSaved = false
    @State private var isPlanning = false
    /// The saved walk whose menu is open.
    @State private var held: String?
    @State private var notices = ScreenNotices()
    @Environment(\.dsTheme) private var theme

    private static let filters = ["All", "Nearby", "Under 1 hour", "Dog friendly", "Step free"]

    var body: some View {
        DSScreenScaffold {
            ScreenColumn {
                DSSearchField(text: $search, placeholder: "Search routes", clearLabel: "Clear")
                DSEdgeToEdge(kind: .scroll) {
                    DSChips(Self.filters.map { DSInputOption($0, label: $0) }, selection: $filter, accessibilityLabel: "Filters")
                }
                ScreenGroup {
                    DSSectionHeader("This week", action: .link, actionContent: "See all") { notices.tap("See all") }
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
            DSTopBar("Routes", size: .large, actions: [DSBarAction(.bell, label: "Alerts, new", hasBadge: true) { notices.tap("Alerts, new") }])
        } bottomBar: {
            TrailTabBar(place: "Routes", notices: notices)
        } floating: {
            VStack(alignment: .trailing, spacing: theme.space.md) {
                DSSnackbarHost(notices.host)
                DSFloatingActionButton(.plus, labelContent: "New route", label: .extended) { isPlanning = true }
            }
        }
        .dsModal(isPresented: $isPlanning, title: "New route", leadingLabel: "Close", actions: [
            DSOverlayAction("Create route") { notices.show("Route created", tone: .success) },
        ]) { NewRouteForm() }
        .startsWith("newRoute") { isPlanning = true }
        .startsWith("saved", at: "Harbour and back") { held = "Harbour and back" }
    }

    private var morningWalk: some View {
        DSCard(
            "Morning walk",
            body: "Three stops along the river, about forty minutes at an easy pace.",
            media: .top,
            mediaContent: { DSImage(.sample(.one), ratio: .wide, accessibilityLabel: "Hills under a low sun") }
        ) {
            TagRow([("Easy", .success), ("4.2 km", .neutral), ("New", .accent)])
        } actions: {
            DSButton(isSaved ? "Saved" : "Save", emphasis: .secondary, size: .compact, leadingIcon: isSaved ? .check : nil) { isSaved.toggle() }
            DSButton("Start", size: .compact) { notices.tap("Start") }
        }
    }

    private var oldTown: some View {
        DSCard("Old town loop", body: "Cobbled lanes and two viewpoints.", emphasis: .raised, content: {
            VStack(alignment: .leading, spacing: theme.space.md) {
                TagRow([("Steady", .warning), ("6.8 km", .neutral)])
                HStack(spacing: theme.space.sm) {
                    DSAvatarGroup([DSAvatarGroupItem("AL", name: "Alma"), DSAvatarGroupItem("MK", name: "Mika"), DSAvatarGroupItem("JO", name: "Jo")])
                    DSText("3 friends walked this", role: .caption, tone: .muted)
                }
            }
        })
    }

    private func walk(_ title: String, _ subtitle: String) -> some View {
        DSListItem(title, subtitle: subtitle, lines: .two, leading: .icon, trailing: .chevron, action: { notices.tap(title) }, leadingContent: {
            DSIcon(.pin)
        })
        .dsContextMenu([
            [("Start walk", DSGlyph.play), ("Share", .share)].map { label, glyph in .icon(label, glyph) { notices.tap(label) } },
            [.danger("Remove", glyph: .trash) { notices.tap("Remove") }],
        ], isPresented: $held.shows(title), accessibilityHint: "Has more actions", dismissLabel: "Close")
        .id(title)
    }
}

/// What the Modal of a new route asks.
private struct NewRouteForm: View {
    @State private var name = ""
    @State private var friends = [DSInputToken("Alma"), DSInputToken("Mika")]
    @State private var pace: String? = "Steady"
    @State private var length: String? = "1 hour"

    var body: some View {
        ScreenColumn {
            DSFormField("Name") { DSTextInput(text: $name, placeholder: "Sunday loop") }
            DSFormField("Friends", requirement: .optional, requirementLabel: "Optional") {
                DSInputChips(tokens: $friends, placeholder: "Add a friend", removeLabel: { "Remove \($0)" })
            }
            ScreenGroup {
                DSSectionHeader("Pace")
                DSPicker(options: [
                    DSPickerOption("Easy", detail: "Plenty of stops"), DSPickerOption("Steady", detail: "About four kilometres an hour"),
                    DSPickerOption("Brisk", detail: "Few stops"),
                ], selection: $pace, accessibilityLabel: "Pace")
            }
            ScreenGroup {
                DSSectionHeader("Length")
                DSPicker(
                    options: ["30 min", "45 min", "1 hour", "1 h 30 min", "2 hours", "3 hours", "Half a day"].map { DSPickerOption($0) },
                    selection: $length, kind: .wheel, accessibilityLabel: "Length"
                )
            }
        }
    }
}
