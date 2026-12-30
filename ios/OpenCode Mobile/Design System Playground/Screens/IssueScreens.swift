import DesignSystemKit
import SwiftUI

/// Follows the layout of the Reviews page in the Linear app.
struct ReviewsScreen: View {
    @State private var notices = ScreenNotices()

    var body: some View {
        IssueScaffold(title: "Checks", notices: notices) {
            DSEdgeToEdge(kind: .scroll) {
                DSTabs(["From me", "To check"].map { DSTabsItem(id: $0, label: $0) }, selection: notices.staying(on: "From me"))
            }
            section("Ready to land", .pullRequest, .success, [
                ("Offline map chip that never scrolls", "9d"), ("Walk Lab: say which watch is paired", "9d"),
                ("Watch: pair again on its own after a restart", "12d"), ("Show the safety notes on every route page", "3w"),
            ])
            section("Sketches", .pullRequestDraft, .muted, [
                ("#218 Route sharing with a live position", "18h"), ("Move the route catalogue to its own service", "3mo"),
            ])
            section("Landed", .pullRequest, .accent, [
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
                }, trailingContent: { DSRowValue(review.age) })
            }
        }
    }
}

/// Follows the layout of the My issues page in the Linear app.
struct IssuesScreen: View {
    @State private var notices = ScreenNotices()

    var body: some View {
        IssueScaffold(title: "My share", notices: notices) {
            DSEdgeToEdge(kind: .scroll) {
                DSTabs([
                    DSTabsItem(id: "My turn", label: "My turn", trailingIcon: .filter), DSTabsItem(id: "From me", label: "From me"),
                    DSTabsItem(id: "Following", label: "Following"),
                ], selection: notices.staying(on: "My turn"))
            }
            section("Next up", .circle, .default, [
                "Route card while it loads and when it is empty", "Pick a map from a preview with filters",
                "Polish the pace and climb numbers on a walk",
            ])
            DSEdgeToEdge { DSDivider() }
            section("Someday", .circleDashed, .muted, ["Count failed syncs by their cause"])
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
        IssueScaffold(title: "Crews", notices: notices) {
            tree("Trail", [
                DSTreeItem(glyph: .send, title: "Journeys"), DSTreeItem(glyph: .grid, title: "Boards"), DSTreeItem(glyph: .target, title: "Ambitions"),
            ])
            tree("Kept close", [
                DSTreeItem(glyph: .send, title: "Autumn launch"),
                DSTreeItem(glyph: .folder, title: "Watch", isOpen: true, items: [
                    DSTreeItem(glyph: .focus, title: "Pairing on its own"), DSTreeItem(glyph: .focus, title: "Pace on the wrist"),
                ]),
            ])
            tree("Your crews", [
                DSTreeItem(glyph: .folder, tone: .accent, title: "Trail app", isOpen: true, items: Self.places + [
                    DSTreeItem(glyph: .folder, title: "Archive", items: [DSTreeItem(glyph: .send, title: "Spring launch")]),
                ]),
                DSTreeItem(glyph: .folder, tone: .success, title: "Maps", items: Self.places),
                DSTreeItem(glyph: .folder, tone: .warning, title: "Trail watch", items: Self.places),
            ])
        }
    }

    private static let places = [("Tasks", DSGlyph.focus), ("Rounds", .refresh), ("Journeys", .send), ("Boards", .grid)].map { DSTreeItem(glyph: $1, title: $0) }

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
        Update(title: "Quieter alerts on group walks", detail: "Trail bot is done: alerts now wait for a stop", age: "1h", initials: "TR"),
        Update(title: "Filter routes by surface and climb", detail: "Robin wrote your name in a reply", age: "3h", initials: "RO", picture: .five),
        Update(title: "Make the start page easier to scan", detail: "Fresh news on this from Robin", age: "1d", initials: "RO", picture: .five),
        Update(title: "Guide pictures on the route page", detail: "Alma says this one is done", age: "2d", initials: "AL", picture: .two),
        Update(title: "Map opens with a jump", detail: "Trail bot has to ask: keep the old zoom?", age: "4d", initials: "TR"),
        Update(title: "Autumn launch plans", detail: "Mika asks: What do you think?", age: "1w", initials: "MK", picture: .four),
        Update(title: "Saved filters", detail: "Jo wants you to look at it", age: "1w", initials: "JO", picture: .six),
    ]

    @State private var opened: String? = Self.updates[1].title
    @State private var isWriting = false
    @State private var railWidth = DSNavigationRailWidth.expanded
    @State private var notices = ScreenNotices()

    var body: some View {
        IssueScaffold(title: "Letters", notices: notices, onNew: { isWriting = true }) {
            DSEdgeToEdge(kind: .scroll) {
                DSTabs(["Pressing", "Can wait"].map { DSTabsItem(id: $0, label: $0) }, selection: notices.staying(on: "Pressing"))
            }
            DSListGroup { ForEach(Self.updates, id: \.title) { row($0) } }
        } side: {
            rail
        }
        .dsModal(isPresented: $isWriting, title: "Trail app", leadingLabel: "Close", barAction: DSBarAction(.send, label: "Add the task", emphasis: .primary) {
            isWriting = false
            notices.show("Task added", tone: .success)
        }) { NewIssueForm(notices: notices) }
        .startsWith("newIssue") { isWriting = true }
    }

    /// The sidebar of the same app in a wide window.
    private var rail: some View {
        DSNavigationRail(Self.places, selection: notices.staying(on: "Letters"), width: $railWidth, toggle: .sample, accessibilityLabel: "Main", header: {
            DSSplitRow {
                DSAvatar("TR", size: .small)
                DSText("Trail app", role: .bodyStrong)
            } end: {
                DSIconButton(.sliders, accessibilityLabel: "Change the sidebar", emphasis: .tertiary, size: .compact) { notices.tap("Change the sidebar") }
            }
        })
    }

    private static let places = [
        DSTabBarItem(id: "Letters", glyph: .inbox, label: "Letters", badge: .count(1, accessibilityLabel: "1 new")),
    ] + [
        ("My share", DSGlyph.focus), ("Checks", .pullRequest), ("Buzz", .bolt), ("Kept close", .star), ("Journeys", .send), ("Launches", .verified),
        ("Ambitions", .target), ("Boards", .grid), ("Crews", .users), ("Settings", .settings), ("Search", .search),
    ].map { DSTabBarItem(id: $0, glyph: $1, label: $0) }

    private func row(_ update: Update) -> some View {
        DSSwipeActions(leading: [
            DSSwipeAction(.inbox, label: "Unread", tone: .accent) { notices.show("\(update.title) is unread") },
        ], fullSwipe: true, revealed: Binding { opened == update.title ? .leading : nil } set: { edge in
            if edge != nil { opened = update.title } else if opened == update.title { opened = nil }
        }) {
            DSListItem(update.title, subtitle: update.detail, lines: .two, leading: .avatar, trailing: .value, action: { notices.tap(update.title) }, leadingContent: {
                DSAvatar(update.initials, size: .large, content: update.picture == nil ? .initials : .image, source: update.picture.map { .sample($0) })
            }, trailingContent: { DSRowValue(update.age) })
        }
    }
}

/// What the Modal of a new issue asks.
private struct NewIssueForm: View {
    let notices: ScreenNotices
    @State private var title = ""
    @State private var text = ""

    private static let properties: [(String, DSGlyph)] = [("Next up", .circle), ("Urgency", .priority), ("Caretaker", .user), ("Journey", .send)]

    var body: some View {
        ScreenColumn {
            DSTextInput(text: $title, placeholder: "Short name", accessibilityLabel: "Short name")
            DSTextArea(text: $text, placeholder: "Describe it", accessibilityLabel: "More about it")
            DSEdgeToEdge(kind: .scroll) {
                DSChips(Self.properties.map { DSInputOption($0.0, icon: $0.1) }, accessibilityLabel: "Details") { notices.tap($0) }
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
                DSBarAction(.compose, label: "New task") { if let onNew { onNew() } else { notices.tap("New task") } },
                DSBarAction(.more, label: "More") { notices.tap("More") },
            ])
        } bottomBar: {
            DSTabBar([
                DSTabBarItem(id: "Letters", glyph: .inbox, label: "Letters", badge: .dot(accessibilityLabel: "New")),
                DSTabBarItem(id: "Checks", glyph: .pullRequest, label: "Checks"),
                DSTabBarItem(id: "My share", glyph: .focus, label: "My share"),
                DSTabBarItem(id: "Crews", glyph: .chevronsUpDown, label: "Crews"),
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
