import DesignSystemKit
import SwiftUI

struct StatsScreen: View {
    @State private var period = StatsPeriod.week
    @State private var isExplaining = false
    @State private var notices = ScreenNotices()
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSScreenScaffold {
            ScreenColumn {
                DSEdgeToEdge(flush: .top) {
                    DSBanner("You are 3 walks from your monthly goal.", tone: .info, action: .button, actionLabel: "View goal") {
                        notices.tap("View goal")
                    }
                }
                DSSegmentedControl(
                    StatsPeriod.allCases.map { DSInputOption($0, label: $0.rawValue) },
                    selection: $period, width: .fill, accessibilityLabel: "Period"
                )
                StatsCharts(numbers: period.numbers)
                goals
                ScreenGroup {
                    DSSectionHeader("Recent")
                    DSListGroup {
                        walk("Morning walk", "Today", "4.2 km")
                        walk("Hill path", "Monday", "5.1 km")
                        walk("Canal at dusk", "Last week", "3.6 km")
                    }
                }
                DSEmptyState(
                    title: "No shared walks yet", body: "Invite a friend to see their walks here.", glyph: .inbox, actionLabel: "Invite"
                ) { notices.tap("Invite") }
            }
        } topBar: {
            DSTopBar("Stats")
        } bottomBar: {
            TrailTabBar(place: "Stats", notices: notices)
        } floating: {
            DSSnackbarHost(notices.host)
        }
        .startsWith("streak", at: Self.about) { isExplaining = true }
    }

    private static let about = "About the streak"

    @ViewBuilder private var goals: some View {
        DSCard("Monthly goal", content: {
            ScreenGroup {
                DSProgressBar(value: 0.75, accessibilityLabel: "Monthly goal")
                DSText("9 of 12 walks", role: .caption, tone: .muted)
            }
        })
        DSCard(content: {
            DSSplitRow {
                HStack(spacing: theme.space.lg) {
                    DSProgressRing(value: 0.4, label: "40%")
                    VStack(alignment: .leading, spacing: theme.space.xxs) {
                        DSText("Weekly streak", role: .heading)
                        DSText("2 of 5 days", role: .caption, tone: .muted)
                    }
                }
            } end: {
                DSIconButton(.info, accessibilityLabel: Self.about, emphasis: .tertiary, size: .compact) { isExplaining = true }
                    .dsPopover(isPresented: $isExplaining, label: Self.about, edge: .below, align: .end, dismissLabel: "Close") { streak }
                    .id(Self.about)
            }
        })
    }

    private var streak: some View {
        ScreenGroup {
            DSText("Weekly streak", role: .bodyStrong)
            DSText("Walk on five days of a week to keep it going. A day counts from one kilometre.", role: .caption, tone: .muted)
            DSLink("Change the goal") {
                isExplaining = false
                notices.tap("Change the goal")
            }
        }
    }

    private func walk(_ title: String, _ day: String, _ distance: String) -> some View {
        DSListItem(title, subtitle: day, lines: .two, trailing: .value, action: { notices.tap(title) }, trailingContent: { DSRowValue(distance) })
    }
}
