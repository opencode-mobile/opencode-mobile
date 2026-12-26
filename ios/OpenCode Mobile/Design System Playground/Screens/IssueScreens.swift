import DesignSystemKit
import SwiftUI

/// Follows the layout of the Reviews page in the Linear app.
struct ReviewsScreen: View {
    @State private var notices = ScreenNotices()

    var body: some View {
        IssueScaffold(title: "Reviews", notices: notices) {
            DSEdgeToEdge(kind: .scroll) {
                DSTabs(["Created", "To review"].map { DSTabsItem(id: $0, label: $0) }, selection: notices.staying(on: "Created"))
            }
            section("Ready to merge", .pullRequest, .success, [
                ("Offline map chip that never scrolls", "9d"), ("Walk Lab: say which watch is paired", "9d"),
                ("Watch: pair again on its own after a restart", "12d"), ("Show the safety notes on every route page", "3w"),
            ])
            section("Draft", .pullRequestDraft, .muted, [
                ("#218 Route sharing with a live position", "18h"), ("Move the route catalogue to its own service", "3mo"),
            ])
            section("Merged", .pullRequest, .accent, [
                ("Stop the route timeline jumping to its end", "20h"), ("#204 Keep the newest spoken words in view", "20h"),
                ("Log route ids only, never place names", "1d"), ("Open the last walk from the lock screen", "1d"),
                ("Keep the map centred when it is turned", "2d"), ("Let a saved walk finish uploading on its own", "2d"),
            ])
        }
    }

    private func section(_ title: String, _ glyph: DSGlyph, _ tone: DSIcon.Tone, _ reviews: [(title: String, age: String)]) -> some View {
        IssueSection(title: title) {
            ForEach(reviews, id: \.title) { review in
                DSListItem(review.title, leading: .avatar, trailing: .value, action: { notices.tap(review.title) }, leadingContent: {
                    DSIcon(glyph, tone: tone)
                }, trailingContent: { Text(review.age) })
            }
        }
    }
}

/// Follows the layout of the My issues page in the Linear app.
struct IssuesScreen: View {
    @State private var notices = ScreenNotices()

    var body: some View {
        IssueScaffold(title: "My issues", notices: notices) {
            DSEdgeToEdge(kind: .scroll) {
                DSTabs([
                    DSTabsItem(id: "Assigned", label: "Assigned", trailingIcon: .filter), DSTabsItem(id: "Created", label: "Created"),
                    DSTabsItem(id: "Subscribed", label: "Subscribed"),
                ], selection: notices.staying(on: "Assigned"))
            }
            section("Todo", .circle, .default, [
                "Route card while it loads and when it is empty", "Pick a map from a preview with filters",
                "Polish the pace and climb numbers on a walk",
            ])
            DSEdgeToEdge { DSDivider() }
            section("Backlog", .circleDashed, .muted, ["Count failed syncs by their cause"])
        }
    }

    private func section(_ title: String, _ glyph: DSGlyph, _ tone: DSIcon.Tone, _ issues: [String]) -> some View {
        IssueSection(title: title) {
            ForEach(issues, id: \.self) { issue in
                DSListItem(issue, leading: .avatar, action: { notices.tap(issue) }, leadingContent: {
                    DSIcon(.priority, tone: .muted)
                    DSIcon(glyph, tone: tone)
                })
            }
        }
    }
}

/// The bars both screens share. The title is also the selected place of the Tab Bar.
private struct IssueScaffold<Content: View>: View {
    let title: String
    let notices: ScreenNotices
    @ViewBuilder let content: Content

    var body: some View {
        DSScreenScaffold {
            ScreenColumn { content }
        } topBar: {
            DSTopBar(title, actions: [
                DSBarAction(.compose, label: "New issue") { notices.tap("New issue") },
                DSBarAction(.more, label: "More") { notices.tap("More") },
            ])
        } bottomBar: {
            DSTabBar([
                DSTabBarItem(id: "Inbox", glyph: .inbox, label: "Inbox", badge: .dot(accessibilityLabel: "New")),
                DSTabBarItem(id: "Reviews", glyph: .pullRequest, label: "Reviews"),
                DSTabBarItem(id: "My issues", glyph: .focus, label: "My issues"),
                DSTabBarItem(id: "Teams", glyph: .chevronsUpDown, label: "Teams"),
            ], selection: notices.staying(on: title), labels: .none)
        } besideTabBar: {
            DSFloatingActionButton(.note, labelContent: "New note") { notices.tap("New note") }
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }
}

/// Dense: the header sits right on its rows.
private struct IssueSection: View {
    let title: String
    @DSListRowBuilder let rows: () -> [DSListRow]

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            DSSectionHeader(title)
            DSListGroup(rows: rows)
        }
    }
}
