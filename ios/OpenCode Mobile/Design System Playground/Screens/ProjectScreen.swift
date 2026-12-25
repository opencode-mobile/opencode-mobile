import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Follows the layout of a project page in the Linear app.
struct ProjectScreen: View {
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    private enum Mark { case onTrack, atRisk, offTrack }

    private struct Project: Identifiable {
        let glyph: DSGlyph
        let tone: DSIcon.Tone
        let title: String
        var mark = Mark.onTrack
        var id: String { title }
    }

    var body: some View {
        DSScreenScaffold {
            ScreenColumn {
                ScreenGroup {
                    DSText("P-18", role: .caption, tone: .subtle)
                    HStack(spacing: theme.space.sm) {
                        DSIcon(.globe, size: .large, tone: .accent)
                        DSText("Open the harbour routes", role: .title)
                    }
                }
                DSTabs(["Overview", "Activity", "Projects", "Top Priority"].map { DSTabsItem(id: $0, label: $0) }, selection: notices.staying(on: "Projects"))
                    .dsScreenBleed()
                section("In Progress", [
                    Project(glyph: .bolt, tone: .warning, title: "Low-battery route saving"),
                    Project(glyph: .phone, tone: .default, title: "Offline maps - Coast pilot"),
                    Project(glyph: .pin, tone: .accent, title: "Live Walk Sharing with Friends"),
                    Project(glyph: .card, tone: .info, title: "Regional ticket prices", mark: .offTrack),
                    Project(glyph: .send, tone: .accent, title: "Island launch"),
                    Project(glyph: .calendar, tone: .danger, title: "Planned Group Walks", mark: .atRisk),
                ])
                section("Discovery", [Project(glyph: .globe, tone: .success, title: "Clearer turn-by-turn view")])
                section("Idea", [Project(glyph: .chart, tone: .muted, title: "Yearly summary for guides and their groups")])
            }
        } topBar: {
            DSTopBar(leading: .back, leadingLabel: "Back", actions: [
                DSBarAction(.plus, label: "Add") { notices.tap("Add") },
                DSBarAction(.more, label: "More") { notices.tap("More") },
            ]) { model.open(page: nil) }
        } bottomBar: {
            DSTabBar([
                DSTabBarItem(id: "Inbox", glyph: .inbox, label: "Inbox"),
                DSTabBarItem(id: "Search", glyph: .search, label: "Search"),
                DSTabBarItem(id: "Pulse", glyph: .bolt, label: "Pulse"),
                DSTabBarItem(id: "Projects", glyph: .send, label: "Projects"),
            ], selection: notices.staying(on: "Projects"), labels: .none)
        } besideTabBar: {
            DSFloatingActionButton(.edit, labelContent: "New issue") { notices.tap("New issue") }
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }

    /// Dense: the header sits right on its rows.
    private func section(_ title: String, _ projects: [Project]) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            DSSectionHeader(title)
            DSListGroup {
                ForEach(projects) { project in
                    DSListItem(project.title, leading: .avatar, trailing: .badge, action: { notices.tap(project.title) }, leadingContent: {
                        DSIcon(project.glyph, tone: project.tone, fill: .solid)
                    }, trailingContent: {
                        tag(project.mark)
                    })
                }
            }
        }
    }

    private func tag(_ mark: Mark) -> DSTag {
        switch mark {
        case .onTrack: DSTag(icon: .check, tone: .success, accessibilityLabel: "On track")
        case .atRisk: DSTag(icon: .clock, tone: .warning, accessibilityLabel: "At risk")
        case .offTrack: DSTag(icon: .chevronDown, tone: .danger, accessibilityLabel: "Off track")
        }
    }
}
