package dev.opencode.mobile.domain.serverhealth

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

/**
 * The text behind Copy on Server Health: one activity line, or the selected range. Plain English
 * in a fixed layout, the same on iOS, so a pasted report reads the same from either app. Pure: no
 * clock, no store.
 */
object ServerHealthReportText {
    /** Copied text hides the server address, the way the diagnostic log export does. */
    const val MASKS_SERVER_ADDRESS: Boolean = true
    const val MASKED_ADDRESS: String = "[REDACTED-HOST]"

    /** Stands in for error text while the values to hide in it are not known. */
    const val WITHHELD_ERROR: String = "[error text withheld]"

    /** Ends error text that lost its cut-off last word. */
    const val CUT_MARK: String = ServerHealthFailureDetail.CUT_MARK

    data class Context(
        val appVersion: String,
        /** Host and port as the screen shows them. */
        val address: String?,
        /** "API v1" or "API v2". */
        val protocolLabel: String?,
        val serverVersion: String?,
        val zone: ZoneId = ZoneId.systemDefault(),
        val masksAddress: Boolean = MASKS_SERVER_ADDRESS,
        /**
         * Removes addresses and profile names from error text. Used only while masking. Null while
         * the profile's values are not known: error text is then left out, never copied unmasked.
         */
        val redact: ((String) -> String)?,
    )

    /** What the report says about the connection right now. */
    data class Live(
        val status: ServerHealthConnectionState,
        val sinceMs: Long?,
        /** Null when the profile is not the active one. */
        val liveTargets: Int?,
        val requiredTargets: Int?,
    )

    fun event(
        entry: ServerHealthActivityEntry,
        context: Context,
    ): String =
        listOf(
            "OpenCode Mobile ${context.appVersion} · server health event",
            serverLine(context),
            line(entry, context),
        ).joinToString("\n")

    fun range(
        report: ServerHealthReport,
        live: Live,
        context: Context,
    ): String {
        val lines =
            mutableListOf(
                "OpenCode Mobile ${context.appVersion} · server health report",
                serverLine(context),
                "Range: last ${rangeLabel(report.range)}, to ${dateTime(report.nowMs, context.zone)} ${offset(report.nowMs, context.zone)}",
                stateLine(live, context),
                countsLine(report),
                "Latency median ${milliseconds(report.p50LatencyMs)} · p95 ${milliseconds(report.p95LatencyMs)}",
                "Failures: " +
                    if (report.failuresByCategory.isEmpty()) {
                        "none"
                    } else {
                        report.failuresByCategory.joinToString(", ") { "${it.category.raw} ${it.count}" }
                    },
                "Restarts: ${report.restarts.size}",
                "",
            )
        val capped = report.activityTotal > report.activity.size
        lines += "Events, newest first" + if (capped) " (latest ${report.activity.size} of ${report.activityTotal})" else ""
        if (report.activity.isEmpty()) lines += "(none)"
        lines += report.activity.map { line(it, context) }
        return lines.joinToString("\n")
    }

    /** "2026-03-02 09:38:57  stream  network   GET /api/event  no connection  …  state live → reconnecting" */
    fun line(
        entry: ServerHealthActivityEntry,
        context: Context,
    ): String {
        val parts =
            mutableListOf(
                dateTime(entry.firstAtMs, context.zone),
                "${kindLabel(entry.kind).padEnd(7)} ${(entry.category?.raw ?: "-").padEnd(9)} ${body(entry)}".trim(),
            )
        entry.detail?.error?.let { parts += errorText(it, context) }
        if (entry.count > 1) parts += "x${entry.count} (to ${dateTime(entry.lastAtMs, context.zone)})"
        val from = entry.fromState
        val to = entry.toState
        if (from != null && to != null) parts += "state ${stateLabel(from)} → ${stateLabel(to)}"
        return parts.joinToString("  ")
    }

    /**
     * Error text as a report may carry it. Stored text is cut at a fixed length, so its last word
     * can be part of an address that no longer matches what is hidden: that word goes first.
     */
    fun errorText(
        stored: String,
        context: Context,
    ): String {
        if (!context.masksAddress) return stored
        val redact = context.redact ?: return WITHHELD_ERROR
        // Text stored by earlier versions was cut without the mark.
        val isCut = stored.endsWith(CUT_MARK) || stored.length >= ServerHealthFailureDetail.MAX_ERROR_LENGTH - 1
        if (!isCut) return redact(stored)
        val whole = stored.substringBeforeLast(' ', missingDelimiterValue = "")
        return if (whole.isEmpty()) CUT_MARK else "${redact(whole)} $CUT_MARK"
    }

    fun resultLabel(result: ServerHealthActivityResult): String =
        when (result) {
            is ServerHealthActivityResult.Http -> "HTTP ${result.status}"
            ServerHealthActivityResult.NoResponse -> "no response"
            ServerHealthActivityResult.NoConnection -> "no connection"
            ServerHealthActivityResult.Unhealthy -> "server reported unhealthy"
            ServerHealthActivityResult.UnexpectedResponse -> "unexpected response"
            ServerHealthActivityResult.HeartbeatStall -> "no heartbeat or data for 45 s"
            ServerHealthActivityResult.StreamEnded -> "stream ended by the server"
        }

    fun stateLabel(state: ServerHealthConnectionState): String =
        when (state) {
            ServerHealthConnectionState.Live -> "live"
            ServerHealthConnectionState.Connecting -> "connecting"
            ServerHealthConnectionState.Reconnecting -> "reconnecting"
            ServerHealthConnectionState.Offline -> "offline"
            ServerHealthConnectionState.AuthFailed -> "auth failed"
            ServerHealthConnectionState.Stopped -> "not measuring"
        }

    private val dateTimeFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT)

    /** "2026-03-02 09:38:57" in [zone]. */
    fun dateTime(
        atMs: Long,
        zone: ZoneId,
    ): String = dateTimeFormat.format(Instant.ofEpochMilli(atMs).atZone(zone))

    /** "+01:00", "-03:30". */
    fun offset(
        atMs: Long,
        zone: ZoneId,
    ): String {
        val seconds = zone.rules.getOffset(Instant.ofEpochMilli(atMs)).totalSeconds
        val minutes = abs(seconds) / 60
        return String.format(Locale.ROOT, "%s%02d:%02d", if (seconds < 0) "-" else "+", minutes / 60, minutes % 60)
    }

    /** "4.2 s" under 10 s, "42 s", "12 m", "2 h 18 m", "3 d 4 h": the screen's format, in English. */
    fun duration(ms: Long): String {
        val safe = ms.coerceAtLeast(0)
        return when {
            safe < 10_000 -> String.format(Locale.ROOT, "%.1f s", safe / 100 / 10.0)
            safe < 60_000 -> "${safe / 1_000} s"
            safe < 3_600_000 -> "${safe / 60_000} m"
            safe < 86_400_000 -> "${safe / 3_600_000} h ${(safe % 3_600_000) / 60_000} m"
            else -> "${safe / 86_400_000} d ${(safe % 86_400_000) / 3_600_000} h"
        }
    }

    /** One decimal; two from 99.95 up to (not including) 100, so 99.97% never reads as 100.0%. */
    fun percent(value: Double): String =
        if (value >= 99.95 && value < 100.0) {
            String.format(Locale.ROOT, "%.2f%%", floor(value * 100 + 1e-6) / 100)
        } else {
            String.format(Locale.ROOT, "%.1f%%", (value * 10).roundToLong() / 10.0)
        }

    private fun serverLine(context: Context): String {
        val address = if (context.masksAddress) MASKED_ADDRESS else context.address ?: "unknown address"
        return "Server: " +
            listOfNotNull(address, context.protocolLabel, context.serverVersion?.let { "opencode $it" }).joinToString(" · ")
    }

    private fun stateLine(
        live: Live,
        context: Context,
    ): String {
        var text = "State: ${stateLabel(live.status)}"
        live.sinceMs?.let { text += " since ${dateTime(it, context.zone)}" }
        val required = live.requiredTargets
        if (live.liveTargets != null && required != null && required > 0) {
            text += " · ${live.liveTargets} of $required event streams live"
        }
        return text
    }

    private fun countsLine(report: ServerHealthReport): String {
        val uptime = report.uptimePercent?.let(::percent) ?: "—"
        return "Uptime $uptime of ${duration(report.observedMs)} measured" +
            " · ${report.drops} reconnects · ${report.failedChecks} of ${report.checks} checks failed"
    }

    private fun body(entry: ServerHealthActivityEntry): String =
        when (entry.kind) {
            ServerHealthActivityKind.Live ->
                entry.recoveryMs?.let { "live again, back in ${duration(it)}" } ?: "live"
            ServerHealthActivityKind.Restart ->
                if (entry.version != null && entry.version == entry.previousVersion) {
                    "opencode ${entry.version}"
                } else {
                    "opencode ${entry.previousVersion ?: "?"} → ${entry.version ?: "?"}"
                }
            ServerHealthActivityKind.Check, ServerHealthActivityKind.Stream -> {
                val result = entry.result
                if (result == null) {
                    "live updates dropped"
                } else {
                    val fallback = if (entry.kind == ServerHealthActivityKind.Check) "health check" else "live updates"
                    "${entry.detail?.request ?: fallback}  ${resultLabel(result)}"
                }
            }
        }

    private fun kindLabel(kind: ServerHealthActivityKind): String =
        when (kind) {
            ServerHealthActivityKind.Live -> "state"
            ServerHealthActivityKind.Check -> "check"
            ServerHealthActivityKind.Stream -> "stream"
            ServerHealthActivityKind.Restart -> "restart"
        }

    private fun rangeLabel(range: ServerHealthRange): String =
        when (range) {
            ServerHealthRange.Hour -> "1 h"
            ServerHealthRange.Day -> "24 h"
            ServerHealthRange.Week -> "7 d"
        }

    private fun milliseconds(value: Int?): String = value?.let { "$it ms" } ?: "—"
}
