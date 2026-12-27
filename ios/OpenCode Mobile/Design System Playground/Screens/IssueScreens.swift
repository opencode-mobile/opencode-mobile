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

/// Follows the layout of the sidebar page in the Linear app.
struct TeamsScreen: View {
    @State private var notices = ScreenNotices()

    var body: some View {
        IssueScaffold(title: "Teams", notices: notices) {
            tree("Trail", [
                DSTreeItem(glyph: .send, title: "Projects"), DSTreeItem(glyph: .grid, title: "Views"), DSTreeItem(glyph: .target, title: "Initiatives"),
            ])
            tree("Favourites", [
                DSTreeItem(glyph: .send, title: "Autumn launch"),
                DSTreeItem(glyph: .folder, title: "Watch", isOpen: true, items: [
                    DSTreeItem(glyph: .focus, title: "Pairing on its own"), DSTreeItem(glyph: .focus, title: "Pace on the wrist"),
                ]),
            ])
            tree("Your teams", [
                DSTreeItem(glyph: .folder, tone: .accent, title: "Trail app", isOpen: true, items: Self.places + [
                    DSTreeItem(glyph: .folder, title: "Archive", items: [DSTreeItem(glyph: .send, title: "Spring launch")]),
                ]),
                DSTreeItem(glyph: .folder, tone: .success, title: "Maps", items: Self.places),
                DSTreeItem(glyph: .folder, tone: .warning, title: "Trail watch", items: Self.places),
            ])
        }
    }

    private static let places = [("Issues", DSGlyph.focus), ("Cycles", .refresh), ("Projects", .send), ("Views", .grid)].map { DSTreeItem(glyph: $1, title: $0) }

    /// Dense: the header sits right on its rows.
    private func tree(_ title: String, _ items: [DSTreeItem]) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            DSSectionHeader(title)
            DSTreeRow(items: items, accessibilityLabel: title, words: .sample) { notices.tap($0.title) }
        }
    }
}

/// Follows the layout of the Inbox in the Linear app, with one row swiped open.
struct InboxScreen: View {
    private struct Update {
        let title, detail, age, initials: String
        var picture: DSSamplePicture?
    }

    private static let updates = [
        Update(title: "Quieter alerts on group walks", detail: "Trail bot finished: alerts now wait for a stop", age: "1h", initials: "TR"),
        Update(title: "Filter routes by surface and climb", detail: "Robin mentioned you in a comment", age: "3h", initials: "RO", picture: .five),
        Update(title: "Make the start page easier to scan", detail: "New project update by Robin", age: "1d", initials: "RO", picture: .five),
        Update(title: "Guide pictures on the route page", detail: "Marked as completed by Alma", age: "2d", initials: "AL", picture: .two),
        Update(title: "Map opens with a jump", detail: "Trail bot needs input: keep the old zoom?", age: "4d", initials: "TR"),
        Update(title: "Autumn launch plans", detail: "Mika replied: What do you think?", age: "1w", initials: "MK", picture: .four),
        Update(title: "Saved filters", detail: "Jo requested your review", age: "1w", initials: "JO", picture: .six),
    ]

    @State private var opened: String? = Self.updates[1].title
    @State private var isWriting = false
    @State private var railWidth = DSNavigationRailWidth.expanded
    @State private var notices = ScreenNotices()

    var body: some View {
        IssueScaffold(title: "Inbox", notices: notices, onNew: { isWriting = true }) {
            DSEdgeToEdge(kind: .scroll) {
                DSTabs(["Priority", "Other"].map { DSTabsItem(id: $0, label: $0) }, selection: notices.staying(on: "Priority"))
            }
            DSListGroup { ForEach(Self.updates, id: \.title) { row($0) } }
        } side: {
            rail
        }
        .dsModal(isPresented: $isWriting, title: "Trail app", leadingLabel: "Close", barAction: DSBarAction(.send, label: "Create issue", emphasis: .primary) {
            isWriting = false
            notices.show("Issue created", tone: .success)
        }) { NewIssueForm(notices: notices) }
        .startsWith("newIssue") { isWriting = true }
    }

    /// The sidebar of the same app in a wide window.
    private var rail: some View {
        DSNavigationRail(Self.places, selection: notices.staying(on: "Inbox"), width: $railWidth, toggle: .sample, accessibilityLabel: "Main", header: {
            DSSplitRow {
                DSAvatar("TR", size: .small)
                DSText("Trail app", role: .bodyStrong)
            } end: {
                DSIconButton(.sliders, accessibilityLabel: "Change the sidebar", emphasis: .tertiary, size: .compact) { notices.tap("Change the sidebar") }
            }
        })
    }

    private static let places = [
        DSTabBarItem(id: "Inbox", glyph: .inbox, label: "Inbox", badge: .count(1, accessibilityLabel: "1 new")),
    ] + [
        ("My issues", DSGlyph.focus), ("Reviews", .pullRequest), ("Pulse", .bolt), ("Favourites", .star), ("Projects", .send), ("Releases", .verified),
        ("Initiatives", .target), ("Views", .grid), ("Teams", .users), ("Settings", .settings), ("Search", .search),
    ].map { DSTabBarItem(id: $0, glyph: $1, label: $0) }

    private func row(_ update: Update) -> some View {
        DSSwipeActions(leading: [
            DSSwipeAction(.inbox, label: "Unread", tone: .accent) { notices.show("\(update.title) is unread") },
        ], fullSwipe: true, revealed: Binding { opened == update.title ? .leading : nil } set: { edge in
            if edge != nil { opened = update.title } else if opened == update.title { opened = nil }
        }) {
            DSListItem(update.title, subtitle: update.detail, lines: .two, leading: .avatar, trailing: .value, action: { notices.tap(update.title) }, leadingContent: {
                DSAvatar(update.initials, size: .large, content: update.picture == nil ? .initials : .image, source: update.picture.map { .sample($0) })
            }, trailingContent: { Text(update.age) })
        }
    }
}

/// What the Modal of a new issue asks.
private struct NewIssueForm: View {
    let notices: ScreenNotices
    @State private var title = ""
    @State private var text = ""

    private static let properties: [(String, DSGlyph)] = [("Todo", .circle), ("Priority", .priority), ("Assignee", .user), ("Project", .send)]

    var body: some View {
        ScreenColumn {
            DSTextInput(text: $title, placeholder: "Issue title", accessibilityLabel: "Issue title")
            DSTextArea(text: $text, placeholder: "Describe it", accessibilityLabel: "Description")
            DSEdgeToEdge(kind: .scroll) {
                DSChips(Self.properties.map { DSInputOption($0.0, icon: $0.1) }, accessibilityLabel: "Properties") { notices.tap($0) }
            }
        }
    }
}

/// The bars the screens share. The title is also the selected place of the Tab Bar.
private struct IssueScaffold<Content: View, Side: View>: View {
    let title: String
    let notices: ScreenNotices
    /// Nil only says what was tapped.
    let onNew: (() -> Void)?
    let content: Content
    let side: Side

    init(
        title: String, notices: ScreenNotices, onNew: (() -> Void)? = nil, @ViewBuilder content: () -> Content,
        @ViewBuilder side: () -> Side = { EmptyView() }
    ) {
        self.title = title
        self.notices = notices
        self.onNew = onNew
        self.content = content()
        self.side = side()
    }

    var body: some View {
        DSScreenScaffold {
            ScreenColumn { content }
        } topBar: {
            DSTopBar(title, actions: [
                DSBarAction(.compose, label: "New issue") { if let onNew { onNew() } else { notices.tap("New issue") } },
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
        } side: {
            side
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
