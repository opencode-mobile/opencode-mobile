package dev.opencode.mobile.ui.serverhealth

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.serverhealth.ServerHealthActivityEntry
import dev.opencode.mobile.domain.serverhealth.ServerHealthActivityFilter
import dev.opencode.mobile.domain.serverhealth.ServerHealthBucketCondition
import dev.opencode.mobile.domain.serverhealth.ServerHealthConnectionState
import dev.opencode.mobile.domain.serverhealth.ServerHealthRange
import dev.opencode.mobile.domain.serverhealth.ServerHealthReport
import dev.opencode.mobile.platform.AppClipboard
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.OpenCodeBandChart
import dev.opencode.mobile.ui.components.OpenCodeBandChartBackground
import dev.opencode.mobile.ui.components.OpenCodeBandChartPoint
import dev.opencode.mobile.ui.components.OpenCodeBarChart
import dev.opencode.mobile.ui.components.OpenCodeButton
import dev.opencode.mobile.ui.components.OpenCodeButtonVariant
import dev.opencode.mobile.ui.components.OpenCodeChartAxisLabels
import dev.opencode.mobile.ui.components.OpenCodeChartCard
import dev.opencode.mobile.ui.components.OpenCodeChartLegendItem
import dev.opencode.mobile.ui.components.OpenCodeChartLegendSwatch
import dev.opencode.mobile.ui.components.OpenCodeChartSurface
import dev.opencode.mobile.ui.components.OpenCodeChartTone
import dev.opencode.mobile.ui.components.OpenCodeEmptyState
import dev.opencode.mobile.ui.components.OpenCodeKeyValueRow
import dev.opencode.mobile.ui.components.OpenCodeReadableColumn
import dev.opencode.mobile.ui.components.OpenCodeSegmentedControl
import dev.opencode.mobile.ui.components.OpenCodeSegmentedControlOption
import dev.opencode.mobile.ui.components.OpenCodeSnackbarHost
import dev.opencode.mobile.ui.components.OpenCodeSnackbarMessage
import dev.opencode.mobile.ui.components.OpenCodeStatTile
import dev.opencode.mobile.ui.components.OpenCodeStatusStrip
import dev.opencode.mobile.ui.components.OpenCodeStatusStripSegment
import dev.opencode.mobile.ui.components.OpenCodeTopBar
import dev.opencode.mobile.ui.components.OpenCodeTopBarAction
import dev.opencode.mobile.ui.components.OpenCodeTopBarLeading
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.text.currentLocale
import dev.opencode.mobile.ui.text.resolve

@Composable
fun ServerHealthScreen(
    profileId: String,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ServerHealthViewModel = hiltViewModel(),
) {
    LaunchedEffect(profileId) { viewModel.bind(profileId) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    var snackbar by remember { mutableStateOf<OpenCodeSnackbarMessage?>(null) }
    var openEntry by remember { mutableStateOf<ServerHealthActivityEntry?>(null) }
    var showsEntry by remember { mutableStateOf(false) }

    // Android 13 and later confirm a copy themselves.
    fun copied(messageRes: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            snackbar = OpenCodeSnackbarMessage(resources.getString(messageRes))
        }
    }
    val copyReport: () -> Unit = {
        val text = viewModel.reportText()
        if (text != null && AppClipboard.copyText(context, text)) copied(R.string.server_health_report_copied)
    }
    Box(modifier = modifier.fillMaxSize()) {
        ServerHealthContent(
            uiState = uiState,
            onNavigateBack = onNavigateBack,
            onSelectRange = viewModel::selectRange,
            onSelectFilter = viewModel::selectFilter,
            onOpenEntry = { entry ->
                openEntry = entry
                showsEntry = true
            },
            onCopyReport = copyReport,
        )
        OpenCodeSnackbarHost(
            message = snackbar,
            onDismissed = { snackbar = null },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
    ServerHealthEventSheet(
        entry = openEntry,
        visible = showsEntry,
        address = uiState.address,
        onDismiss = { showsEntry = false },
        onCopy = { entry ->
            showsEntry = false
            if (AppClipboard.copyText(context, viewModel.eventText(entry))) copied(R.string.push_settings_copied)
        },
    )
}

@Composable
fun ServerHealthContent(
    uiState: ServerHealthUiState,
    onNavigateBack: () -> Unit,
    onSelectRange: (ServerHealthRange) -> Unit,
    modifier: Modifier = Modifier,
    onSelectFilter: (ServerHealthActivityFilter) -> Unit = {},
    onOpenEntry: (ServerHealthActivityEntry) -> Unit = {},
    onCopyReport: () -> Unit = {},
) {
    // Charts sit behind a link so the activity feed comes first.
    var showsCharts by rememberSaveable { mutableStateOf(false) }
    val report = uiState.report
    Column(modifier = modifier.fillMaxSize()) {
        OpenCodeTopBar(
            title = uiState.profileName,
            subtitle = stringResource(R.string.server_health_title),
            leading = OpenCodeTopBarLeading.Back(onClick = onNavigateBack),
            actions =
                listOf(
                    OpenCodeTopBarAction.Icon(
                        imageVector = OpenCodeIcons.ContentCopy,
                        contentDescription = stringResource(R.string.server_health_copy_report),
                        enabled = report != null && !report.isEmpty,
                        onClick = onCopyReport,
                    ),
                ),
            showDivider = true,
        )
        OpenCodeReadableColumn(modifier = Modifier.weight(1f)) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // The chip rows run edge to edge with their own inset; everything else is inset here.
                val inset = Modifier.padding(horizontal = 16.dp)
                ServerHealthSummaryCard(uiState, modifier = inset)
                if (report != null && report.isEmpty) {
                    OpenCodeEmptyState(
                        title = stringResource(R.string.server_health_empty_title),
                        message = stringResource(R.string.server_health_empty_message),
                        modifier = inset.padding(vertical = 24.dp),
                    )
                } else if (report != null) {
                    OpenCodeSegmentedControl(
                        options =
                            ServerHealthRange.entries.map {
                                OpenCodeSegmentedControlOption(
                                    it,
                                    stringResource(ServerHealthFormat.rangeLabel(it)),
                                )
                            },
                        selection = uiState.range,
                        onSelect = onSelectRange,
                        modifier = inset,
                    )
                    Column(modifier = inset) { ServerHealthTiles(report) }
                    ServerHealthActivitySection(
                        uiState = uiState,
                        report = report,
                        onSelectFilter = onSelectFilter,
                        onOpenEntry = onOpenEntry,
                        onCopyAll = onCopyReport,
                    )
                    Column(modifier = inset, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OpenCodeButton(
                            variant =
                                OpenCodeButtonVariant.Link(
                                    stringResource(if (showsCharts) R.string.server_health_hide_charts else R.string.server_health_show_charts),
                                ),
                            onClick = { showsCharts = !showsCharts },
                        )
                        if (showsCharts) ServerHealthCharts(report)
                        ServerHealthServerCard(uiState, report)
                    }
                }
                Text(
                    text = stringResource(R.string.server_health_footnote),
                    style = MaterialTheme.typography.labelSmall,
                    color = openCodeColor("text-weaker"),
                    textAlign = TextAlign.Center,
                    modifier = inset.fillMaxWidth().padding(vertical = 8.dp),
                )
            }
        }
    }
}

/** Status, since when, one or two sentences on what is going on, and the connection strip. */
@Composable
private fun ServerHealthSummaryCard(
    uiState: ServerHealthUiState,
    modifier: Modifier = Modifier,
) {
    val report = uiState.report
    OpenCodeChartSurface(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ServerHealthStatusChip(state = uiState.status)
            Spacer(modifier = Modifier.weight(1f))
            ServerHealthActivityText.since(uiState)?.let { since ->
                Text(text = since, style = MaterialTheme.typography.labelSmall, color = openCodeColor("text-weaker"))
            }
        }
        // An empty record already says the same in the empty state below.
        if (report?.isEmpty != true || uiState.status != ServerHealthConnectionState.Stopped) {
            Text(
                text = ServerHealthActivityText.summary(uiState),
                style = MaterialTheme.typography.bodyMedium,
                color = openCodeColor("text-strong"),
            )
        }
        if (report != null && report.openBuckets.isNotEmpty()) {
            OpenCodeStatusStrip(segments = report.openBuckets.map { it.condition.stripSegment() })
            val axis = openAxisLabels(report)
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = axis.start,
                    style = MaterialTheme.typography.labelSmall,
                    color = openCodeColor("text-weaker"),
                    modifier = Modifier.weight(1f),
                )
                Text(text = axis.end, style = MaterialTheme.typography.labelSmall, color = openCodeColor("text-weaker"))
            }
        }
    }
}

private fun ServerHealthBucketCondition.stripSegment(): OpenCodeStatusStripSegment =
    when (this) {
        ServerHealthBucketCondition.Live -> OpenCodeStatusStripSegment.Success
        ServerHealthBucketCondition.Degraded -> OpenCodeStatusStripSegment.Warning
        ServerHealthBucketCondition.Down -> OpenCodeStatusStripSegment.Error
        ServerHealthBucketCondition.Unobserved -> OpenCodeStatusStripSegment.Unobserved
    }

@Composable
private fun ServerHealthTiles(report: ServerHealthReport) {
    val unknown = stringResource(R.string.server_health_unknown_value)
    val noDrops = stringResource(R.string.server_health_no_drops)
    val locale = currentLocale()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OpenCodeStatTile(
                label = stringResource(R.string.server_health_uptime),
                value = report.uptimePercent?.let { ServerHealthFormat.percent(it).resolve() } ?: unknown,
                detail =
                    ServerHealthFormat.measuredDuration(report.observedMs, locale)?.let {
                        stringResource(R.string.server_health_uptime_detail, it)
                    },
                modifier = Modifier.weight(1f),
            )
            OpenCodeStatTile(
                label = stringResource(R.string.server_health_reconnects),
                value = report.drops.toString(),
                detail =
                    when {
                        report.drops == 0 -> noDrops
                        report.medianRecoveryMs != null ->
                            stringResource(R.string.server_health_reconnects_detail, ServerHealthFormat.duration(report.medianRecoveryMs, locale))
                        else -> null
                    },
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OpenCodeStatTile(
                label = stringResource(R.string.server_health_error_rate),
                value = report.errorRatePercent?.let { ServerHealthFormat.percent(it).resolve() } ?: unknown,
                detail = stringResource(R.string.server_health_error_rate_detail, report.failedChecks, report.checks),
                modifier = Modifier.weight(1f),
            )
            OpenCodeStatTile(
                label = stringResource(R.string.server_health_between_drops),
                value = report.meanTimeBetweenDropsMs?.let { ServerHealthFormat.duration(it, locale) } ?: unknown,
                detail = if (report.drops == 0) noDrops else stringResource(R.string.server_health_between_drops_detail),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** When the first and last shown stretch of open-app time happened. */
@Composable
internal fun openAxisLabels(report: ServerHealthReport): OpenCodeChartAxisLabels {
    val first = report.openBuckets.firstOrNull()?.startMs ?: report.rangeStartMs
    val last = report.openBuckets.lastOrNull()?.endMs ?: report.nowMs
    return OpenCodeChartAxisLabels(
        start = stringResource(R.string.server_health_axis_ago, ServerHealthFormat.axisDuration(report.nowMs - first, currentLocale())),
        end =
            if (last >= report.nowMs) {
                stringResource(R.string.server_health_now)
            } else {
                stringResource(R.string.server_health_axis_ago, ServerHealthFormat.axisDuration(report.nowMs - last, currentLocale()))
            },
    )
}

/** The closed-app legend entry, only when a chart actually shows a gap. */
@Composable
private fun closedLegend(report: ServerHealthReport): List<OpenCodeChartLegendItem> =
    if (report.openBuckets.any { it.condition == ServerHealthBucketCondition.Unobserved }) {
        listOf(OpenCodeChartLegendItem(stringResource(R.string.server_health_legend_app_closed), OpenCodeChartLegendSwatch.Unobserved))
    } else {
        emptyList()
    }

@Composable
private fun ServerHealthCharts(report: ServerHealthReport) {
    if (report.openBuckets.isEmpty()) {
        OpenCodeChartCard(title = stringResource(R.string.server_health_connection)) {
            Text(
                text = stringResource(R.string.server_health_no_open_time),
                style = MaterialTheme.typography.bodySmall,
                color = openCodeColor("text-base"),
            )
        }
        return
    }
    val axis = openAxisLabels(report)
    val closed = closedLegend(report)
    val latencySummary =
        if (report.p50LatencyMs != null && report.p95LatencyMs != null) {
            stringResource(
                R.string.server_health_latency_summary,
                ServerHealthFormat.milliseconds(report.p50LatencyMs),
                ServerHealthFormat.milliseconds(report.p95LatencyMs),
            )
        } else {
            null
        }
    OpenCodeChartCard(
        title = stringResource(R.string.server_health_latency),
        summary = latencySummary,
        axisLabels = axis,
        legend =
            listOf(
                OpenCodeChartLegendItem(stringResource(R.string.server_health_legend_median), OpenCodeChartLegendSwatch.Interactive),
                OpenCodeChartLegendItem(stringResource(R.string.server_health_legend_p95), OpenCodeChartLegendSwatch.InteractiveWeak),
                OpenCodeChartLegendItem(stringResource(R.string.server_health_legend_offline), OpenCodeChartLegendSwatch.Error),
            ) + closed,
    ) {
        OpenCodeBandChart(
            points =
                report.openBuckets.map { bucket ->
                    OpenCodeBandChartPoint(
                        median = bucket.medianMs?.toDouble(),
                        upper = bucket.p95Ms?.toDouble(),
                        background =
                            when (bucket.condition) {
                                ServerHealthBucketCondition.Live -> OpenCodeBandChartBackground.None
                                ServerHealthBucketCondition.Degraded -> OpenCodeBandChartBackground.Warning
                                ServerHealthBucketCondition.Down -> OpenCodeBandChartBackground.Error
                                ServerHealthBucketCondition.Unobserved -> OpenCodeBandChartBackground.Unobserved
                            },
                    )
                },
            valueLabel = { ServerHealthFormat.milliseconds(it.toInt()) },
            contentDescription = latencySummary,
            modifier = Modifier.fillMaxWidth().height(120.dp),
        )
    }
    val connectionSummary =
        report.uptimePercent?.let {
            stringResource(R.string.server_health_connection_summary, ServerHealthFormat.percent(it).resolve())
        }
    OpenCodeChartCard(
        title = stringResource(R.string.server_health_connection),
        summary = connectionSummary,
        axisLabels = axis,
        legend =
            listOf(
                OpenCodeChartLegendItem(stringResource(R.string.server_health_legend_live), OpenCodeChartLegendSwatch.Success),
                OpenCodeChartLegendItem(stringResource(R.string.server_health_legend_unsteady), OpenCodeChartLegendSwatch.Warning),
                OpenCodeChartLegendItem(stringResource(R.string.server_health_legend_down), OpenCodeChartLegendSwatch.Error),
            ) + closed,
    ) {
        OpenCodeStatusStrip(
            segments = report.openBuckets.map { it.condition.stripSegment() },
            contentDescription = connectionSummary,
        )
    }
    val reconnectsSummary = pluralStringResource(R.plurals.server_health_reconnects_summary, report.drops, report.drops)
    OpenCodeChartCard(
        title = stringResource(R.string.server_health_reconnects),
        summary = reconnectsSummary,
        axisLabels = axis,
    ) {
        OpenCodeBarChart(
            values = report.openBuckets.map { it.drops.toDouble() },
            unobservedSlots =
                report.openBuckets.indices
                    .filter { report.openBuckets[it].condition == ServerHealthBucketCondition.Unobserved }
                    .toSet(),
            tone = OpenCodeChartTone.Warning,
            contentDescription = reconnectsSummary,
            modifier = Modifier.fillMaxWidth().height(56.dp),
        )
    }
}

@Composable
private fun ServerHealthServerCard(
    uiState: ServerHealthUiState,
    report: ServerHealthReport,
) {
    val unknown = stringResource(R.string.server_health_unknown_value)
    OpenCodeChartCard(title = stringResource(R.string.server_health_server)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OpenCodeKeyValueRow(label = stringResource(R.string.server_health_version), value = uiState.serverVersion ?: unknown)
            OpenCodeKeyValueRow(
                label = stringResource(R.string.server_health_protocol),
                value = uiState.protocolLabel?.resolve() ?: unknown,
            )
            OpenCodeKeyValueRow(
                label = stringResource(R.string.server_health_last_restart),
                value =
                    report.lastRestartAtMs?.let {
                        stringResource(R.string.server_health_last_restart_ago, ServerHealthFormat.duration(report.nowMs - it, currentLocale()))
                    } ?: stringResource(R.string.server_health_last_restart_none),
            )
            OpenCodeKeyValueRow(
                label = stringResource(R.string.server_health_restarts_seen),
                value = stringResource(R.string.server_health_restarts_seen_value, report.restarts.size),
            )
            if (uiState.isActiveProfile) {
                OpenCodeKeyValueRow(
                    label = stringResource(R.string.server_health_event_streams),
                    value = stringResource(R.string.server_health_event_streams_value, uiState.liveTargets, uiState.requiredTargets),
                )
            }
        }
    }
}
