import DesignSystemKit
import PlaygroundCore
import SwiftUI

struct OfflineScreen: View {
    private struct Map {
        let name, updated, size: String
    }

    private static let maps = [
        Map(name: "Harbour towns", updated: "Updated today", size: "84 MB"), Map(name: "Old town", updated: "Updated last week", size: "31 MB"),
        Map(name: "Hill country", updated: "Updated in May", size: "212 MB"), Map(name: "Lake shore", updated: "Updated in April", size: "96 MB"),
        Map(name: "River valley", updated: "Updated in March", size: "58 MB"), Map(name: "Forest edge", updated: "Updated in March", size: "47 MB"),
    ]

    @State private var maps = Self.maps
    @State private var isChecked = false
    @State private var dismissed: Set<String> = []
    /// The map whose menu is open.
    @State private var held: String?
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model
    @AccessibilityFocusState private var focus: String?

    var body: some View {
        DSScreenScaffold {
            DSPullToRefresh(refreshLabel: "Refresh", refreshingLabel: "Refreshing") {
                do { try await Task.sleep(for: .seconds(1.5)) } catch { return } // The screen is gone.
                isChecked = true
            } content: {
                ScreenColumn {
                    DSBreadcrumbs(
                        ["Routes", "Northern coast", "Day trips", "Offline maps"].map { place in DSBreadcrumb(place) { notices.tap(place) } },
                        accessibilityLabel: "Where you are", moreLabel: "Show the places between", dismissLabel: "Close"
                    )
                    DSStatusStack(
                        notices: messages.filter { !dismissed.contains($0.id) }, visible: 2, accessibilityLabel: "Notices",
                        moreLabel: { "\($0) more" }, lessLabel: "Show less"
                    )
                    ScreenGroup {
                        DSSectionHeader("Downloaded")
                        DSListGroup { ForEach(maps, id: \.name) { row($0) } }
                    }
                    DSText(isChecked ? "Checked just now" : "Checked this morning", role: .caption, tone: .muted)
                }
            }
        } topBar: {
            DSTopBar("Offline maps", leading: .back, leadingLabel: "Back", onLeading: { model.open(page: nil) })
        } floating: {
            DSSnackbarHost(notices.host)
        }
        .startsWith("map", at: Self.maps[0].name) { held = Self.maps[0].name }
    }

    private var messages: [DSStatusStackNotice] {
        [
            notice("wifi", "Maps update on Wi-Fi only", "You can change this in Settings.", .info),
            notice("failed", "Old town did not download", "Check the connection.", .danger, action: "Try again"),
            notice("storage", "Storage is almost full", "Remove maps you no longer need.", .warning),
        ]
    }

    private func notice(_ id: String, _ title: String, _ text: String, _ tone: DSMessageTone, action: String? = nil) -> DSStatusStackNotice {
        DSStatusStackNotice(id: id, DSInlineNotice(
            title: title, body: text, tone: tone, action: action == nil ? .none : .link, actionLabel: action ?? "", isDismissible: true,
            dismissLabel: "Dismiss", onAction: { notices.tap(action ?? "") }, onDismiss: { dismissed.insert(id) }
        ))
    }

    private func row(_ map: Map) -> some View {
        DSSwipeActions(
            leading: [DSSwipeAction(.refresh, label: "Update", tone: .accent) { update(map) }],
            trailing: [
                DSSwipeAction(.share, label: "Share") { notices.tap("Share") }, DSSwipeAction(.trash, label: "Remove", tone: .danger) { remove(map) },
            ],
            fullSwipe: true
        ) {
            DSListItem(map.name, subtitle: map.updated, lines: .two, leading: .icon, trailing: .value, action: { notices.tap(map.name) }, leadingContent: {
                DSIcon(.map)
            }, trailingContent: { DSRowValue(map.size) })
                .accessibilityFocused($focus, equals: map.name)
                .dsContextMenu([
                    [
                        .icon("Open", .map) { notices.tap("Open") }, .icon("Update", .refresh) { update(map) },
                        .icon("Share", .share) { notices.tap("Share") },
                    ],
                    [.danger("Remove", glyph: .trash) { remove(map) }],
                ], isPresented: $held.shows(map.name), accessibilityHint: "Has more actions", dismissLabel: "Close")
        }
        .id(map.name)
    }

    private func update(_ map: Map) { notices.show("Updating \(map.name)") }

    private func remove(_ map: Map) {
        guard let place = maps.firstIndex(where: { $0.name == map.name }) else { return }
        maps.remove(at: place)
        focus = maps.isEmpty ? nil : maps[min(place, maps.count - 1)].name
        notices.show("\(map.name) removed", actionLabel: "Undo")
    }
}
