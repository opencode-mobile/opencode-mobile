package dev.opencode.mobile.ui.serverhealth

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.serverhealth.ServerHealthActivityEntry
import dev.opencode.mobile.domain.serverhealth.ServerHealthActivityFilter
import dev.opencode.mobile.domain.serverhealth.ServerHealthActivityKind
import dev.opencode.mobile.domain.serverhealth.ServerHealthActivityResult
import dev.opencode.mobile.domain.serverhealth.ServerHealthConnectionState
import dev.opencode.mobile.domain.serverhealth.ServerHealthFailureCategory
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.ui.components.OpenCodeListItemStatusTone
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.text.currentLocale
import dev.opencode.mobile.ui.text.resolve
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** App text, icons and tones for the Server Health activity feed, its event sheet and the summary card. */
internal object ServerHealthActivityText {
    fun titleRes(entry: ServerHealthActivityEntry): Int =
        when (entry.kind) {
            ServerHealthActivityKind.Live ->
                if (entry.recoveryMs == null) R.string.server_health_status_live else R.string.server_health_event_live_again
            ServerHealthActivityKind.Restart -> R.string.server_health_event_restart
            ServerHealthActivityKind.Check ->
                when (entry.category) {
                    ServerHealthFailureCategory.Timeout -> R.string.server_health_event_check_timeout
                    ServerHealthFailureCategory.Network -> R.string.server_health_event_check_network
                    ServerHealthFailureCategory.Auth -> R.string.server_health_event_check_auth
                    ServerHealthFailureCategory.Server -> R.string.server_health_category_server
                    ServerHealthFailureCategory.Heartbeat, ServerHealthFailureCategory.Other, null -> R.string.server_health_event_check_other
                }
            ServerHealthActivityKind.Stream ->
                when (entry.category) {
                    ServerHealthFailureCategory.Heartbeat -> R.string.server_health_event_stream_stalled
                    ServerHealthFailureCategory.Timeout -> R.string.server_health_event_stream_timeout
                    ServerHealthFailureCategory.Auth -> R.string.server_health_event_stream_rejected
                    ServerHealthFailureCategory.Server ->
                        if (entry.result == ServerHealthActivityResult.StreamEnded) {
                            R.string.server_health_event_stream_closed
                        } else {
                            R.string.server_health_event_stream_failed
                        }
                    ServerHealthFailureCategory.Other -> R.string.server_health_event_stream_failed
                    ServerHealthFailureCategory.Network, null -> R.string.server_health_event_stream_dropped
                }
        }

    /** The line under the title: the request and what came back, or what the line means. */
    @Composable
    fun subtitle(entry: ServerHealthActivityEntry): String =
        when (entry.kind) {
            ServerHealthActivityKind.Live ->
                entry.recoveryMs?.let {
                    stringResource(R.string.server_health_event_back_in, ServerHealthFormat.duration(it, currentLocale()))
                } ?: stringResource(R.string.server_health_event_live_detail)
            ServerHealthActivityKind.Restart -> versionChange(entry)?.resolve() ?: stringResource(R.string.server_health_error_log_check)
            ServerHealthActivityKind.Check, ServerHealthActivityKind.Stream -> {
                val result = entry.result
                val request = entry.detail?.request
                when {
                    // A drop no failed attempt explains: say where the connection went.
                    result == null -> entry.toState?.let { stringResource(ServerHealthFormat.statusLabel(it)) } ?: source(entry)
                    result == ServerHealthActivityResult.HeartbeatStall || result == ServerHealthActivityResult.StreamEnded -> result(result)
                    else -> stringResource(R.string.server_health_request_result, request ?: source(entry), result(result))
                }
            }
        }

    @Composable
    fun result(result: ServerHealthActivityResult): String =
        when (result) {
            is ServerHealthActivityResult.Http -> stringResource(R.string.server_health_result_http, result.status)
            ServerHealthActivityResult.NoResponse -> stringResource(R.string.server_health_result_no_response)
            ServerHealthActivityResult.NoConnection -> stringResource(R.string.server_health_result_no_connection)
            ServerHealthActivityResult.Unhealthy -> stringResource(R.string.server_health_result_unhealthy)
            ServerHealthActivityResult.UnexpectedResponse -> stringResource(R.string.server_health_result_unexpected)
            ServerHealthActivityResult.HeartbeatStall -> stringResource(R.string.server_health_result_heartbeat)
            ServerHealthActivityResult.StreamEnded -> stringResource(R.string.server_health_result_stream_ended)
        }

    @Composable
    fun source(entry: ServerHealthActivityEntry): String =
        stringResource(
            when (entry.kind) {
                ServerHealthActivityKind.Check, ServerHealthActivityKind.Restart -> R.string.server_health_error_log_check
                ServerHealthActivityKind.Stream -> R.string.server_health_error_log_stream
                ServerHealthActivityKind.Live -> R.string.server_health_detail_source_state
            },
        )

    /** "Live → Reconnecting". */
    @Composable
    fun stateChange(entry: ServerHealthActivityEntry): String? {
        val from = entry.fromState ?: return null
        val to = entry.toState ?: return null
        return stringResource(
            R.string.server_health_state_change,
            stringResource(ServerHealthFormat.statusLabel(from)),
            stringResource(ServerHealthFormat.statusLabel(to)),
        )
    }

    /** "2.2.4 → 2.2.5", or "2.2.5" when the restart kept the version; null when neither version is known. */
    fun versionChange(entry: ServerHealthActivityEntry): UiText? {
        if (entry.kind != ServerHealthActivityKind.Restart || (entry.version == null && entry.previousVersion == null)) return null
        if (entry.version != null && entry.version == entry.previousVersion) return UiText.verbatim(entry.version)
        val unknown = UiText.resource(R.string.server_health_unknown_value)
        return UiText.resource(R.string.server_health_state_change, entry.previousVersion ?: unknown, entry.version ?: unknown)
    }

    /** "×3" for a run; null for a single line. */
    @Composable
    fun countTag(entry: ServerHealthActivityEntry): String? =
        if (entry.count > 1) stringResource(R.string.server_health_run_count, entry.count) else null

    fun icon(entry: ServerHealthActivityEntry): ImageVector =
        when (entry.kind) {
            ServerHealthActivityKind.Live -> OpenCodeIcons.Check
            ServerHealthActivityKind.Restart -> OpenCodeIcons.Restart
            ServerHealthActivityKind.Check, ServerHealthActivityKind.Stream ->
                when (entry.category) {
                    ServerHealthFailureCategory.Timeout, ServerHealthFailureCategory.Heartbeat -> OpenCodeIcons.Clock
                    ServerHealthFailureCategory.Auth -> OpenCodeIcons.Lock
                    ServerHealthFailureCategory.Server, ServerHealthFailureCategory.Other -> OpenCodeIcons.Cloud
                    ServerHealthFailureCategory.Network, null -> OpenCodeIcons.Plug
                }
        }

    fun tone(entry: ServerHealthActivityEntry): OpenCodeListItemStatusTone =
        when (entry.kind) {
            ServerHealthActivityKind.Live -> OpenCodeListItemStatusTone.Success
            ServerHealthActivityKind.Restart -> OpenCodeListItemStatusTone.Interactive
            ServerHealthActivityKind.Check, ServerHealthActivityKind.Stream ->
                when (entry.category) {
                    ServerHealthFailureCategory.Auth, ServerHealthFailureCategory.Server -> OpenCodeListItemStatusTone.Error
                    ServerHealthFailureCategory.Other -> OpenCodeListItemStatusTone.Info
                    ServerHealthFailureCategory.Network,
                    ServerHealthFailureCategory.Timeout,
                    ServerHealthFailureCategory.Heartbeat,
                    null,
                    -> OpenCodeListItemStatusTone.Warning
                }
        }

    @Composable
    fun filterTitle(
        filter: ServerHealthActivityFilter,
        count: Int,
    ): String {
        val name =
            stringResource(
                when (filter) {
                    ServerHealthActivityFilter.All -> R.string.server_health_filter_all
                    ServerHealthActivityFilter.Errors -> R.string.server_health_errors
                    ServerHealthActivityFilter.Connection -> R.string.server_health_connection
                    ServerHealthActivityFilter.Restarts -> R.string.server_health_filter_restarts
                },
            )
        return stringResource(R.string.server_health_filter_count, name, count)
    }

    /** "since 9:38 AM"; null when the record does not say when the status began. */
    @Composable
    fun since(uiState: ServerHealthUiState): String? =
        uiState.summary.sinceMs?.let { stringResource(R.string.server_health_since, time(LocalContext.current, it)) }

    /** One or two sentences on how the connection stands. */
    @Composable
    fun summary(uiState: ServerHealthUiState): String {
        val report = uiState.report
        return when (uiState.status) {
            ServerHealthConnectionState.Live ->
                if (report == null || (report.drops == 0 && report.failedChecks == 0)) {
                    stringResource(R.string.server_health_summary_live_clear)
                } else {
                    stringResource(
                        R.string.server_health_summary_live_range,
                        pluralStringResource(R.plurals.server_health_reconnects_summary, report.drops, report.drops),
                        stringResource(R.string.server_health_error_rate_detail, report.failedChecks, report.checks),
                    )
                }
            ServerHealthConnectionState.Connecting -> stringResource(R.string.server_health_summary_connecting)
            ServerHealthConnectionState.Stopped -> stringResource(R.string.server_health_empty_message)
            ServerHealthConnectionState.Reconnecting,
            ServerHealthConnectionState.Offline,
            ServerHealthConnectionState.AuthFailed,
            -> {
                val cause = uiState.summary.cause
                val sinceMs = uiState.summary.sinceMs
                val first =
                    if (cause != null) {
                        stringResource(R.string.server_health_summary_cause, stringResource(titleRes(cause)), subtitle(cause))
                    } else {
                        stringResource(
                            when (uiState.status) {
                                ServerHealthConnectionState.Offline -> R.string.server_health_summary_offline
                                ServerHealthConnectionState.AuthFailed -> R.string.server_health_summary_auth_failed
                                else -> R.string.server_health_summary_reconnecting
                            },
                        )
                    }
                if (uiState.summary.failedChecksSince > 0 && sinceMs != null) {
                    first + "\n" +
                        stringResource(
                            R.string.server_health_summary_failed_checks,
                            time(LocalContext.current, sinceMs),
                            uiState.summary.failedChecksSince,
                        )
                } else {
                    first
                }
            }
        }
    }

    /** An activity time: the time today, else the short date and the time. The feed spans at most seven days. */
    fun time(
        context: Context,
        atMs: Long,
    ): String {
        val flags =
            if (DateUtils.isToday(atMs)) {
                DateUtils.FORMAT_SHOW_TIME
            } else {
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH
            }
        return DateUtils.formatDateTime(context, atMs, flags)
    }

    /** [time] with seconds, for the event sheet. */
    fun timeWithSeconds(
        atMs: Long,
        locale: Locale,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val moment = Instant.ofEpochMilli(atMs).atZone(zone)
        val format =
            if (DateUtils.isToday(atMs)) {
                DateTimeFormatter.ofLocalizedTime(FormatStyle.MEDIUM)
            } else {
                DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.MEDIUM)
            }
        return format.withLocale(locale).format(moment)
    }
}
