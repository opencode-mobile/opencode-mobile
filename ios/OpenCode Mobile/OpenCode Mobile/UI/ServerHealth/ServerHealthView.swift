import FactoryKit
import SwiftUI

/// Server Health for one Connection Profile: how the connection stands, the numbers for 1 h,
/// 24 h, or 7 d, and a feed of what happened that can be opened and copied.
struct ServerHealthView: View {
    @Environment(\.dismiss) private var dismiss
    @State private var viewModel: ServerHealthViewModel
    /// The line the event sheet shows; kept while the sheet slides away.
    @State private var openEntry: ServerHealthActivityEntry?
    @State private var showsEntry = false
    @State private var snackbar: OpenCodeSnackbarMessage?

    init(route: ServerHealthRoute) {
        _viewModel = State(initialValue: Container.makeServerHealthViewModel(route: route))
    }

    init(viewModel: ServerHealthViewModel) {
        _viewModel = State(initialValue: viewModel)
    }

    var body: some View {
        let state = viewModel.state
        VStack(spacing: 0) {
            OpenCodeTopBar(
                title: .verbatim(state.profileName),
                subtitle: OpenCodeText(LocalizedStringResource("server_health.title", defaultValue: "Server health")),
                leading: .back(action: { dismiss() }),
                actions: [
                    .icon(
                        .contentCopy,
                        accessibilityLabel: OpenCodeText(LocalizedStringResource("server_health.copy_report", defaultValue: "Copy report")),
                        enabled: state.report?.isEmpty == false,
                        action: copyReport
                    )
                ],
                showDivider: true
            )
            ScrollView {
                ServerHealthContent(
                    state: state,
                    onSelectRange: { range in Task { await viewModel.selectRange(range) } },
                    onSelectFilter: { viewModel.selectFilter($0) },
                    onOpenEntry: { entry in
                        openEntry = entry
                        showsEntry = true
                    },
                    onCopyAll: copyReport
                )
                .padding(.horizontal, 16)
                .padding(.top, 16)
                .padding(.bottom, 32)
                .openCodeReadableColumn()
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(OpenCodeColors.backgroundBase)
        .overlay {
            OpenCodeSnackbarHost(message: snackbar, onDismissed: { snackbar = nil })
        }
        .toolbar(.hidden, for: .navigationBar)
        .openCodeBottomSheet(
            isPresented: $showsEntry,
            title: .verbatim(openEntry.map(ServerHealthActivityText.title) ?? ""),
            content: {
                if let openEntry {
                    ServerHealthEventDetails(entry: openEntry, address: state.address)
                }
            },
            pinnedBottom: {
                OpenCodeButton(variant: .fullWidthText(title: "session_chat_sheet.copy")) {
                    guard let openEntry else { return }
                    UIPasteboard.general.string = viewModel.eventText(openEntry)
                    showsEntry = false
                    snackbar = OpenCodeSnackbarMessage(text: String(localized: "push_settings.copied", defaultValue: "Copied"))
                }
            }
        )
        .task {
            await viewModel.reload()
            await viewModel.observe()
        }
    }

    private func copyReport() {
        guard let text = viewModel.reportText() else { return }
        UIPasteboard.general.string = text
        snackbar = OpenCodeSnackbarMessage(text: String(localized: "server_health.report_copied", defaultValue: "Report copied"))
    }
}

/// The screen body, apart from the view model so snapshots and previews can render a state.
struct ServerHealthContent: View {
    let state: ServerHealthUiState
    let onSelectRange: (ServerHealthRange) -> Void
    var onSelectFilter: (ServerHealthActivityFilter) -> Void = { _ in }
    var onOpenEntry: (ServerHealthActivityEntry) -> Void = { _ in }
    var onCopyAll: () -> Void = {}
    /// Charts sit behind a link so the activity feed comes first.
    @State private var showsCharts = false

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            ServerHealthSummaryCard(state: state)
            if let report = state.report, !report.isEmpty {
                OpenCodeSegmentedControl(
                    options: ServerHealthRange.allCases.map { OpenCodeSegmentedControlOption(id: $0, title: Self.rangeTitle($0)) },
                    selection: state.range,
                    onSelect: onSelectRange
                )
                ServerHealthTiles(report: report)
                ServerHealthActivitySection(
                    state: state,
                    report: report,
                    onSelectFilter: onSelectFilter,
                    onOpenEntry: onOpenEntry,
                    onCopyAll: onCopyAll
                )
                OpenCodeButton(variant: .link(title: showsCharts
                    ? OpenCodeText(LocalizedStringResource("server_health.hide_charts", defaultValue: "Hide charts"))
                    : OpenCodeText(LocalizedStringResource("server_health.show_charts", defaultValue: "Show charts")))) {
                    showsCharts.toggle()
                }
                if showsCharts {
                    ServerHealthCharts(report: report)
                }
                ServerHealthServerCard(state: state, report: report)
                footnote
            } else if state.report != nil {
                OpenCodeEmptyState(
                    title: OpenCodeText(LocalizedStringResource("server_health.empty_title", defaultValue: "No measurements yet")),
                    message: OpenCodeText(LocalizedStringResource(
                        "server_health.empty_message",
                        defaultValue: "Health is measured while the app is open and connected to this server."
                    )),
                    fillsAvailableSpace: false
                )
                .padding(.vertical, 24)
                footnote
            }
        }
    }

    private var footnote: some View {
        Text("server_health.footnote")
            .font(OpenCodeTypography.caption)
            .foregroundStyle(OpenCodeColors.textWeak)
            .multilineTextAlignment(.center)
            .frame(maxWidth: .infinity)
            .padding(.top, 4)
    }

    static func rangeTitle(_ range: ServerHealthRange) -> OpenCodeText {
        switch range {
        case .hour: OpenCodeText(LocalizedStringResource("server_health.range_hour", defaultValue: "1 h"))
        case .day: OpenCodeText(LocalizedStringResource("server_health.range_day", defaultValue: "24 h"))
        case .week: OpenCodeText(LocalizedStringResource("server_health.range_week", defaultValue: "7 d"))
        }
    }
}

/// Status, since when, one or two sentences on what is going on, and the connection strip.
private struct ServerHealthSummaryCard: View {
    let state: ServerHealthUiState

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .firstTextBaseline) {
                ServerHealthStatusChip(state: state.status)
                Spacer(minLength: 8)
                if let since = ServerHealthActivityText.since(state.summary) {
                    Text(verbatim: since)
                        .font(OpenCodeTypography.caption.monospacedDigit())
                        .foregroundStyle(OpenCodeColors.textWeak)
                }
            }
            // An empty record already says the same in the empty state below.
            if state.report?.isEmpty != true || state.status != .stopped {
                Text(verbatim: ServerHealthActivityText.summary(state))
                    .font(OpenCodeTypography.bodySecondary)
                    .foregroundStyle(OpenCodeColors.textStrong)
                    .fixedSize(horizontal: false, vertical: true)
            }
            if let report = state.report, !report.openBuckets.isEmpty {
                OpenCodeStatusStrip(segments: report.openBuckets.map { ServerHealthCharts.segment($0.condition) })
                OpenCodeChartAxis(labels: ServerHealthCharts.axisLabels(report))
            }
        }
        .padding(14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .openCodeChartCardSurface()
    }
}

private struct ServerHealthTiles: View {
    let report: ServerHealthReport

    var body: some View {
        VStack(spacing: 10) {
            HStack(spacing: 10) {
                OpenCodeStatTile(
                    label: OpenCodeText(LocalizedStringResource("server_health.uptime", defaultValue: "Uptime")),
                    value: ServerHealthText.percent(report.uptimePercent),
                    detail: report.observedMs > 0
                        ? OpenCodeText(LocalizedStringResource(
                            "server_health.uptime_detail",
                            defaultValue: "of \(ServerHealthFormat.duration(report.observedMs)) measured"
                        ))
                        : nil
                )
                OpenCodeStatTile(
                    label: OpenCodeText(LocalizedStringResource("server_health.reconnects", defaultValue: "Reconnects")),
                    value: "\(report.drops)",
                    detail: reconnectsDetail
                )
            }
            .fixedSize(horizontal: false, vertical: true)
            HStack(spacing: 10) {
                OpenCodeStatTile(
                    label: OpenCodeText(LocalizedStringResource("server_health.error_rate", defaultValue: "Error rate")),
                    value: ServerHealthText.percent(report.errorRatePercent),
                    detail: report.checks > 0
                        ? OpenCodeText(LocalizedStringResource(
                            "server_health.error_rate_detail",
                            defaultValue: "\(report.failedChecks) of \(report.checks) checks failed"
                        ))
                        : nil
                )
                OpenCodeStatTile(
                    label: OpenCodeText(LocalizedStringResource("server_health.between_drops", defaultValue: "Between drops")),
                    value: report.meanTimeBetweenDropsMs.map { ServerHealthFormat.duration($0) } ?? ServerHealthText.placeholder,
                    detail: report.drops > 0
                        ? OpenCodeText(LocalizedStringResource(
                            "server_health.between_drops_detail",
                            defaultValue: "average live stretch"
                        ))
                        : Self.noDrops
                )
            }
            .fixedSize(horizontal: false, vertical: true)
        }
    }

    private static let noDrops = OpenCodeText(LocalizedStringResource("server_health.no_drops", defaultValue: "no drops"))

    private var reconnectsDetail: OpenCodeText? {
        if let recovery = report.medianRecoveryMs {
            return OpenCodeText(LocalizedStringResource(
                "server_health.reconnects_detail",
                defaultValue: "back in \(ServerHealthFormat.duration(recovery)) median"
            ))
        }
        return report.drops == 0 ? Self.noDrops : nil
    }
}

struct ServerHealthCharts: View {
    let report: ServerHealthReport

    var body: some View {
        if report.openBuckets.isEmpty {
            OpenCodeChartCard(title: OpenCodeText(LocalizedStringResource("server_health.connection", defaultValue: "Connection"))) {
                Text("server_health.no_open_time")
                    .font(OpenCodeTypography.caption)
                    .foregroundStyle(OpenCodeColors.textBase)
            }
        } else {
            charts
        }
    }

    @ViewBuilder
    private var charts: some View {
        let axis = Self.axisLabels(report)
        let closed = closedLegend
        OpenCodeChartCard(
            title: OpenCodeText(LocalizedStringResource("server_health.latency", defaultValue: "Latency")),
            summary: latencySummary,
            axisLabels: axis,
            legend: [
                OpenCodeChartLegendItem(label: OpenCodeText(LocalizedStringResource("server_health.legend_median", defaultValue: "Median")), swatch: .interactive),
                OpenCodeChartLegendItem(label: OpenCodeText(LocalizedStringResource("server_health.legend_p95", defaultValue: "p95")), swatch: .interactiveWeak),
                OpenCodeChartLegendItem(label: OpenCodeText(LocalizedStringResource("server_health.legend_offline", defaultValue: "Offline")), swatch: .error)
            ] + closed
        ) {
            OpenCodeBandChart(
                points: report.openBuckets.map { bucket in
                    OpenCodeBandChartPoint(
                        median: bucket.medianMs.map(Double.init),
                        upper: bucket.p95Ms.map(Double.init),
                        background: Self.background(bucket.condition)
                    )
                },
                valueLabel: { ServerHealthFormat.milliseconds(Int($0.rounded())) },
                accessibilityLabel: latencySummary
            )
            .frame(height: 120)
        }

        OpenCodeChartCard(
            title: OpenCodeText(LocalizedStringResource("server_health.connection", defaultValue: "Connection")),
            summary: OpenCodeText(LocalizedStringResource(
                "server_health.connection_summary",
                defaultValue: "\(ServerHealthText.percent(report.uptimePercent)) live"
            )),
            axisLabels: axis,
            legend: [
                OpenCodeChartLegendItem(label: OpenCodeText(LocalizedStringResource("server_health.legend_live", defaultValue: "Live")), swatch: .success),
                OpenCodeChartLegendItem(label: OpenCodeText(LocalizedStringResource("server_health.legend_unsteady", defaultValue: "Unsteady")), swatch: .warning),
                OpenCodeChartLegendItem(label: OpenCodeText(LocalizedStringResource("server_health.legend_down", defaultValue: "Down")), swatch: .error)
            ] + closed
        ) {
            OpenCodeStatusStrip(segments: report.openBuckets.map { Self.segment($0.condition) })
        }

        OpenCodeChartCard(
            title: OpenCodeText(LocalizedStringResource("server_health.reconnects", defaultValue: "Reconnects")),
            summary: OpenCodeText(LocalizedStringResource(
                "server_health.reconnects_summary",
                defaultValue: "\(report.drops) reconnects"
            )),
            axisLabels: axis
        ) {
            OpenCodeBarChart(
                values: report.openBuckets.map { Double($0.drops) },
                unobservedSlots: Set(report.openBuckets.indices.filter { report.openBuckets[$0].condition == .unobserved }),
                tone: .warning
            )
            .frame(height: 56)
        }
    }

    /// The closed-app legend entry, only when a chart actually shows a gap.
    private var closedLegend: [OpenCodeChartLegendItem] {
        guard report.openBuckets.contains(where: { $0.condition == .unobserved }) else { return [] }
        return [OpenCodeChartLegendItem(
            label: OpenCodeText(LocalizedStringResource("server_health.legend_app_closed", defaultValue: "App closed")),
            swatch: .unobserved
        )]
    }

    private var latencySummary: OpenCodeText {
        OpenCodeText(LocalizedStringResource(
            "server_health.latency_summary",
            defaultValue: "median \(ServerHealthText.milliseconds(report.p50LatencyMs)) · p95 \(ServerHealthText.milliseconds(report.p95LatencyMs))"
        ))
    }

    /// When the first and last shown stretch of open-app time happened.
    static func axisLabels(_ report: ServerHealthReport) -> OpenCodeChartAxisLabels {
        let first = report.openBuckets.first?.startMs ?? report.rangeStartMs
        let last = report.openBuckets.last?.endMs ?? report.nowMs
        return OpenCodeChartAxisLabels(
            start: Self.ago(report.nowMs - first),
            end: last >= report.nowMs
                ? OpenCodeText(LocalizedStringResource("server_health.now", defaultValue: "now"))
                : Self.ago(report.nowMs - last)
        )
    }

    private static func ago(_ ms: Int64) -> OpenCodeText {
        let span = ServerHealthFormat.axisDuration(max(0, ms))
        return OpenCodeText(LocalizedStringResource("server_health.axis_ago", defaultValue: "\(span) ago"))
    }

    static func background(_ condition: ServerHealthBucketCondition) -> OpenCodeBandChartBackground {
        switch condition {
        case .live: .none
        case .degraded: .warning
        case .down: .error
        case .unobserved: .unobserved
        }
    }

    static func segment(_ condition: ServerHealthBucketCondition) -> OpenCodeStatusStripSegment {
        switch condition {
        case .live: .success
        case .degraded: .warning
        case .down: .error
        case .unobserved: .unobserved
        }
    }
}

struct ServerHealthServerCard: View {
    let state: ServerHealthUiState
    let report: ServerHealthReport

    var body: some View {
        OpenCodeChartCard(title: OpenCodeText(LocalizedStringResource("server_health.server", defaultValue: "Server"))) {
            VStack(spacing: 10) {
                OpenCodeKeyValueRow(
                    label: OpenCodeText(LocalizedStringResource("server_health.version", defaultValue: "Version")),
                    value: state.serverVersion ?? ServerHealthText.placeholder
                )
                OpenCodeKeyValueRow(
                    label: OpenCodeText(LocalizedStringResource("server_health.protocol", defaultValue: "Protocol")),
                    value: state.protocolLabel ?? ServerHealthText.placeholder
                )
                OpenCodeKeyValueRow(
                    label: OpenCodeText(LocalizedStringResource("server_health.last_restart", defaultValue: "Last restart")),
                    value: lastRestart
                )
                OpenCodeKeyValueRow(
                    label: OpenCodeText(LocalizedStringResource("server_health.restarts_seen", defaultValue: "Restarts seen")),
                    value: String(localized: "server_health.restarts_seen_value", defaultValue: "\(report.restarts.count)")
                )
                if state.isActiveProfile {
                    OpenCodeKeyValueRow(
                        label: OpenCodeText(LocalizedStringResource("server_health.event_streams", defaultValue: "Event streams")),
                        value: Self.eventStreamsValue(state)
                    )
                }
            }
        }
    }

    private var lastRestart: String {
        guard let at = report.lastRestartAtMs else {
            return String(localized: "server_health.last_restart_none", defaultValue: "None seen")
        }
        let ago = ServerHealthFormat.duration(max(0, report.nowMs - at))
        return String(localized: "server_health.last_restart_ago", defaultValue: "\(ago) ago")
    }

    static func eventStreamsValue(_ state: ServerHealthUiState) -> String {
        String(
            localized: "server_health.event_streams_value",
            defaultValue: "\(state.liveTargets) of \(state.requiredTargets) live"
        )
    }
}
