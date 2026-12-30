import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Follows the layout of a project page in the Linear app.
struct ProjectScreen: View {
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model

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
                DSPageHeader("Open the harbour routes", eyebrow: "P-18", glyph: .globe, icon: .beside)
                DSEdgeToEdge(kind: .scroll) {
                    DSTabs(
                        ["About", "Lately", "Journeys", "Most urgent"].map { DSTabsItem(id: $0, label: $0) }, selection: notices.staying(on: "Journeys")
                    )
                }
                section("Under way", [
                    Project(glyph: .bolt, tone: .warning, title: "Low-battery route saving"),
                    Project(glyph: .phone, tone: .default, title: "Offline maps - Coast pilot"),
                    Project(glyph: .pin, tone: .accent, title: "Live Walk Sharing with Friends"),
                    Project(glyph: .card, tone: .info, title: "Regional ticket prices", mark: .offTrack),
                    Project(glyph: .send, tone: .accent, title: "Island launch"),
                    Project(glyph: .calendar, tone: .danger, title: "Planned Group Walks", mark: .atRisk),
                ])
                section("Finding out", [Project(glyph: .globe, tone: .success, title: "Clearer turn-by-turn view")])
                section("Hunch", [Project(glyph: .chart, tone: .muted, title: "Yearly summary for guides and their groups")])
            }
        } topBar: {
            DSTopBar(leading: .back, leadingLabel: "Back", actions: [
                DSBarAction(.plus, label: "Add") { notices.tap("Add") },
                DSBarAction(.more, label: "More") { notices.tap("More") },
            ]) { model.open(page: nil) }
        } bottomBar: {
            DSTabBar([
                DSTabBarItem(id: "Letters", glyph: .inbox, label: "Letters"),
                DSTabBarItem(id: "Search", glyph: .search, label: "Search"),
                DSTabBarItem(id: "Buzz", glyph: .bolt, label: "Buzz"),
                DSTabBarItem(id: "Journeys", glyph: .send, label: "Journeys"),
            ], selection: notices.staying(on: "Journeys"), labels: .none)
        } besideTabBar: {
            DSFloatingActionButton(.edit, labelContent: "New task") { notices.tap("New task") }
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
        case .onTrack: DSTag(icon: .check, tone: .success, accessibilityLabel: "Going well")
        case .atRisk: DSTag(icon: .clock, tone: .warning, accessibilityLabel: "Running late")
        case .offTrack: DSTag(icon: .chevronDown, tone: .danger, accessibilityLabel: "Stalled")
        }
    }
}
