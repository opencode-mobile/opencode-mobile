package dev.opencode.mobile.ui.serverhealth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.serverhealth.ServerHealthActivityEntry
import dev.opencode.mobile.domain.serverhealth.ServerHealthActivityFilter
import dev.opencode.mobile.domain.serverhealth.ServerHealthReport
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.components.OpenCodeBottomSheet
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetHeight
import dev.opencode.mobile.ui.components.OpenCodeButton
import dev.opencode.mobile.ui.components.OpenCodeButtonVariant
import dev.opencode.mobile.ui.components.OpenCodeChartSurface
import dev.opencode.mobile.ui.components.OpenCodeChipRows
import dev.opencode.mobile.ui.components.OpenCodeCodeSnippet
import dev.opencode.mobile.ui.components.OpenCodeCodeSnippetSurface
import dev.opencode.mobile.ui.components.OpenCodeKeyValueRow
import dev.opencode.mobile.ui.components.OpenCodeListGroup
import dev.opencode.mobile.ui.components.OpenCodeListItem
import dev.opencode.mobile.ui.components.OpenCodeListItemTextFlow
import dev.opencode.mobile.ui.components.OpenCodeMenuChip
import dev.opencode.mobile.ui.components.OpenCodeMenuChipVariant
import dev.opencode.mobile.ui.components.OpenCodeSectionHeader
import dev.opencode.mobile.ui.components.OpenCodeSectionHeaderTrailing
import dev.opencode.mobile.ui.components.StartDecorator
import dev.opencode.mobile.ui.text.currentLocale
import dev.opencode.mobile.ui.text.resolve

/** The chip rows component's default: one row while it fits, else two that scroll together. */
private const val ACTIVITY_CHIP_ROWS = 2

/** "Activity" with Copy all, the filter chips, and the feed of what happened in the range. */
@Composable
internal fun ServerHealthActivitySection(
    uiState: ServerHealthUiState,
    report: ServerHealthReport,
    onSelectFilter: (ServerHealthActivityFilter) -> Unit,
    onOpenEntry: (ServerHealthActivityEntry) -> Unit,
    onCopyAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visible = uiState.visibleActivity
    val context = LocalContext.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OpenCodeSectionHeader(
            title = stringResource(R.string.server_health_activity),
            trailing = OpenCodeSectionHeaderTrailing.Action(stringResource(R.string.server_health_copy_all), onCopyAll),
        )
        OpenCodeChipRows(selectedIndex = ServerHealthActivityFilter.entries.indexOf(uiState.filter), rows = ACTIVITY_CHIP_ROWS) {
            ServerHealthActivityFilter.entries.forEach { filter ->
                OpenCodeMenuChip(
                    title = ServerHealthActivityText.filterTitle(filter, uiState.activityCount(filter)),
                    onClick = { onSelectFilter(filter) },
                    selected = filter == uiState.filter,
                    variant = OpenCodeMenuChipVariant.Choice,
                )
            }
        }
        Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (visible.isEmpty()) {
                OpenCodeChartSurface(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.server_health_activity_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = openCodeColor("text-base"),
                    )
                }
            } else {
                OpenCodeListGroup(itemCount = visible.size) { index ->
                    val entry = visible[index]
                    OpenCodeListItem(
                        title = stringResource(ServerHealthActivityText.titleRes(entry)),
                        subtitle = ServerHealthActivityText.subtitle(entry),
                        caption = ServerHealthActivityText.time(context, entry.firstAtMs),
                        titleTag = ServerHealthActivityText.countTag(entry),
                        startDecorator =
                            StartDecorator.IconCircle(
                                imageVector = ServerHealthActivityText.icon(entry),
                                contentDescription = null,
                                tone = ServerHealthActivityText.tone(entry),
                            ),
                        onClick = { onOpenEntry(entry) },
                        textFlow = OpenCodeListItemTextFlow.Wrapped,
                    )
                }
            }
            if (report.activityTotal > report.activity.size) {
                Text(
                    text = stringResource(R.string.server_health_error_log_capped, report.activity.size, report.activityTotal),
                    style = MaterialTheme.typography.labelSmall,
                    color = openCodeColor("text-weaker"),
                )
            }
        }
    }
}

/** Every fact recorded for one activity line, with Copy. [entry] stays while the sheet slides away. */
@Composable
internal fun ServerHealthEventSheet(
    entry: ServerHealthActivityEntry?,
    visible: Boolean,
    address: String?,
    onDismiss: () -> Unit,
    onCopy: (ServerHealthActivityEntry) -> Unit,
) {
    OpenCodeBottomSheet(
        visible = visible && entry != null,
        title = entry?.let { stringResource(ServerHealthActivityText.titleRes(it)) }.orEmpty(),
        onDismissRequest = onDismiss,
        height = OpenCodeBottomSheetHeight.FitContent,
        pinnedBottom = {
            if (entry != null) {
                OpenCodeButton(
                    variant = OpenCodeButtonVariant.FullWidthText(stringResource(R.string.session_chat_sheet_copy)),
                    onClick = { onCopy(entry) },
                )
            }
        },
    ) {
        if (entry != null) ServerHealthEventDetails(entry, address)
    }
}

@Composable
private fun ServerHealthEventDetails(
    entry: ServerHealthActivityEntry,
    address: String?,
) {
    val locale = currentLocale()
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OpenCodeKeyValueRow(
            label = stringResource(R.string.server_health_detail_time),
            value = ServerHealthActivityText.timeWithSeconds(entry.firstAtMs, locale),
        )
        OpenCodeKeyValueRow(label = stringResource(R.string.server_health_detail_source), value = ServerHealthActivityText.source(entry))
        entry.category?.let {
            OpenCodeKeyValueRow(
                label = stringResource(R.string.server_health_detail_category),
                value = stringResource(ServerHealthFormat.categoryLabel(it)),
            )
        }
        entry.detail?.request?.let {
            OpenCodeKeyValueRow(label = stringResource(R.string.server_health_detail_request), value = it)
        }
        entry.result?.let {
            OpenCodeKeyValueRow(label = stringResource(R.string.server_health_detail_result), value = ServerHealthActivityText.result(it))
        }
        ServerHealthActivityText.stateChange(entry)?.let {
            OpenCodeKeyValueRow(label = stringResource(R.string.server_health_detail_state), value = it)
        }
        if (entry.count > 1) {
            OpenCodeKeyValueRow(
                label = stringResource(R.string.server_health_detail_repeated),
                value =
                    stringResource(
                        R.string.server_health_detail_repeated_value,
                        entry.count,
                        ServerHealthActivityText.timeWithSeconds(entry.firstAtMs, locale),
                        ServerHealthActivityText.timeWithSeconds(entry.lastAtMs, locale),
                    ),
            )
        }
        ServerHealthActivityText.versionChange(entry)?.resolve()?.let {
            OpenCodeKeyValueRow(label = stringResource(R.string.server_health_version), value = it)
        }
        address?.let {
            OpenCodeKeyValueRow(label = stringResource(R.string.server_health_detail_address), value = it)
        }
        entry.detail?.error?.let {
            OpenCodeCodeSnippet(code = it, modifier = Modifier.padding(top = 2.dp), surface = OpenCodeCodeSnippetSurface.Raised)
        }
    }
}
