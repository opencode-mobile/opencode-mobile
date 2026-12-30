import DesignSystemKit
import PlaygroundCore
import SwiftUI

struct GuideScreen: View {
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        DSScreenScaffold {
            switch MarkdownSamples.named("guide") {
            case let .success(guide):
                DSRenderedMarkdown(guide, imageLabel: "Image", words: .sample) { notices.tap(MarkdownSamples.label(of: $0, in: guide)) }
            case let .failure(missing): DSText(missing.reason, tone: .danger)
            }
        } topBar: {
            DSTopBar("Guide", leading: .back, leadingLabel: "Back", actions: [
                DSBarAction(.share, label: "Share") { notices.tap("Share") },
            ]) { model.open(page: nil) }
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }
}

struct WalksScreen: View {
    @State private var sort = DSTableSort(column: 1, .descending)
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        DSScreenScaffold {
            ScreenColumn {
                DSText(WalkLog.total, role: .caption, tone: .muted)
                DSTable(
                    columns: WalkLog.columns.enumerated().map { DSTableColumn($1, align: $0 < 2 ? .text : .number, isSortable: true) },
                    rows: WalkLog.sorted(by: sort.column, isDescending: sort.direction == .descending).map(\.cells), sort: sort, accessibilityLabel: "Walks",
                    ascendingLabel: "Sorted, lowest first", descendingLabel: "Sorted, highest first", unsortedLabel: "Not sorted"
                ) { sort = $0 }
            }
        } topBar: {
            DSTopBar("Walk log", leading: .back, leadingLabel: "Back", actions: [
                DSBarAction(.filter, label: "Filter") { notices.tap("Filter") },
            ]) { model.open(page: nil) }
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }
}

struct PlanScreen: View {
    private struct Stop: Identifiable {
        let title, detail: String
        var id: String { title }
    }

    @State private var day = DSDay(year: 2025, month: 6, day: 14)
    @State private var time = DSTime(hour: 9, minute: 30)
    @State private var stops = [
        ("Ferry steps", "Meet by the ticket office"), ("Harbour light", "Ring the bell"), ("Fish market", "Closed on Mondays"),
        ("Corner bakery", "Coffee, 20 minutes"), ("Old bridge", "Best view of the river"), ("Boathouse", "Benches in the shade"),
        ("Rose garden", "Open until six"), ("Tram stop", "Line 4 goes back to town"),
    ].map { Stop(title: $0.0, detail: $0.1) }
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        DSScreenScaffold {
            ScreenColumn {
                DSListGroup {
                    DSKeyValueRow("Start", value: PlanWords.start(day, time))
                    DSKeyValueRow("From", value: stops.first?.title ?? "")
                    DSKeyValueRow("To", value: stops.last?.title ?? "")
                }
                ScreenGroup {
                    DSSectionHeader("When")
                    DSDateAndTimePicker(
                        value: $day, time: $time, kind: .dateTime, min: DSDay(year: 2025, month: 6, day: 12), max: DSDay(year: 2025, month: 9, day: 30),
                        minuteStep: 5, locale: Locale(identifier: "en-GB"), accessibilityLabel: "Day of the walk", words: .sample
                    )
                }
                ScreenGroup {
                    DSSectionHeader("Stops")
                    DSReorderableList(rows: stops, accessibilityLabel: "Stops", words: .sample, name: \.title) { from, to in
                        stops.insert(stops.remove(at: from), at: to)
                    } row: { DSListItem($0.title, subtitle: $0.detail, lines: .two) }
                }
            }
        } topBar: {
            DSTopBar("Plan a walk", leading: .back, leadingLabel: "Back") { model.open(page: nil) }
        } bottomBar: {
            DSToolbar(accessibilityLabel: "Plan") {
                DSButtonGroup([DSButtonGroupItem("Save plan") { notices.show("Plan saved", tone: .success) }], distribution: .fill)
            }
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }
}
