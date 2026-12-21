import SwiftUI

/// "Activity" with Copy all, the filter chips, and the feed of what happened in the range.
struct ServerHealthActivitySection: View {
    /// The chip rows component's default: one row while it fits, else two that scroll together.
    static let chipRows = 2

    let state: ServerHealthUiState
    let report: ServerHealthReport
    let onSelectFilter: (ServerHealthActivityFilter) -> Void
    let onOpenEntry: (ServerHealthActivityEntry) -> Void
    let onCopyAll: () -> Void

    var body: some View {
        let visible = state.visibleActivity
        VStack(alignment: .leading, spacing: 8) {
            OpenCodeSectionHeader(
                title: OpenCodeText(LocalizedStringResource("server_health.activity", defaultValue: "Activity")),
                trailing: .action(
                    OpenCodeText(LocalizedStringResource("server_health.copy_all", defaultValue: "Copy all")),
                    onCopyAll
                ),
                inset: .flush
            )
            // The chip rows bring their own 16 pt side inset; the screen column already has one.
            OpenCodeChipRows(rows: Self.chipRows, selectedID: state.filter) {
                ForEach(ServerHealthActivityFilter.allCases, id: \.self) { filter in
                    OpenCodeMenuChip(
                        variant: .choice,
                        title: .verbatim(ServerHealthActivityText.filterTitle(filter, count: state.activityCount(filter))),
                        selected: filter == state.filter,
                        action: { onSelectFilter(filter) }
                    )
                    .id(filter)
                }
            }
            .padding(.horizontal, -16)
            if visible.isEmpty {
                Text("server_health.activity_empty")
                    .font(OpenCodeTypography.caption)
                    .foregroundStyle(OpenCodeColors.textBase)
                    .padding(14)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .openCodeChartCardSurface()
            } else {
                OpenCodeListGroup(visible, id: \.id) { entry in
                    OpenCodeListItem(
                        title: .verbatim(ServerHealthActivityText.title(entry)),
                        subtitle: .verbatim(ServerHealthActivityText.subtitle(entry)),
                        caption: .verbatim(ServerHealthFormat.errorLogTime(ServerHealthActivityText.date(entry.firstAtMs))),
                        titleTag: OpenCodeText.verbatim(ifPresent: ServerHealthActivityText.countTag(entry)),
                        textFlow: .wrapped,
                        startDecorator: .iconCircle(ServerHealthActivityText.icon(entry), tone: ServerHealthActivityText.tone(entry)),
                        action: { onOpenEntry(entry) }
                    )
                }
            }
            if report.activityTotal > report.activity.count {
                Text(openCode: OpenCodeText(LocalizedStringResource(
                    "server_health.error_log_capped",
                    defaultValue: "Latest \(report.activity.count) of \(report.activityTotal)"
                )))
                .font(OpenCodeTypography.caption)
                .foregroundStyle(OpenCodeColors.textWeak)
            }
        }
    }
}

/// The body of the event sheet: every fact recorded for one activity line.
struct ServerHealthEventDetails: View {
    let entry: ServerHealthActivityEntry
    let address: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            row(OpenCodeText(LocalizedStringResource("server_health.detail_time", defaultValue: "Time")), value: time(entry.firstAtMs))
            row(OpenCodeText(LocalizedStringResource("server_health.detail_source", defaultValue: "Source")), value: ServerHealthActivityText.source(entry))
            if let category = entry.category {
                row(OpenCodeText(LocalizedStringResource("server_health.detail_category", defaultValue: "Category")), value: ServerHealthText.category(category).resolved)
            }
            if let request = entry.detail?.request {
                row(OpenCodeText(LocalizedStringResource("server_health.detail_request", defaultValue: "Request")), value: request)
            }
            if let result = entry.result {
                row(OpenCodeText(LocalizedStringResource("server_health.detail_result", defaultValue: "Result")), value: ServerHealthActivityText.result(result))
            }
            if let change = ServerHealthActivityText.stateChange(entry) {
                row(OpenCodeText(LocalizedStringResource("server_health.detail_state", defaultValue: "State")), value: change)
            }
            if entry.count > 1 {
                row(OpenCodeText(LocalizedStringResource("server_health.detail_repeated", defaultValue: "Repeated")), value: repeated)
            }
            if let versions = ServerHealthActivityText.versionChange(entry) {
                row(OpenCodeText(LocalizedStringResource("server_health.version", defaultValue: "Version")), value: versions)
            }
            if let address {
                row(OpenCodeText(LocalizedStringResource("server_health.detail_address", defaultValue: "Address")), value: address)
            }
            if let error = entry.detail?.error {
                OpenCodeCodeSnippet(error, surface: .raised)
                    .padding(.top, 2)
            }
        }
        .openCodeBottomSheetContentInset()
        .padding(.bottom, 12)
    }

    private func row(_ label: OpenCodeText, value: String) -> OpenCodeKeyValueRow {
        OpenCodeKeyValueRow(label: label, value: value)
    }

    private var repeated: String {
        let count = entry.count
        let first = time(entry.firstAtMs)
        let last = time(entry.lastAtMs)
        return String(localized: "server_health.detail_repeated_value", defaultValue: "\(count) in a row, \(first) to \(last)")
    }

    private func time(_ atMs: Int64) -> String {
        ServerHealthFormat.errorLogTime(ServerHealthActivityText.date(atMs), seconds: true)
    }
}
