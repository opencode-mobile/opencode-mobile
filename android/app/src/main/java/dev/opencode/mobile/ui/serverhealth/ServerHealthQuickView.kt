package dev.opencode.mobile.ui.serverhealth

import dev.opencode.mobile.R
import dev.opencode.mobile.domain.serverhealth.ServerHealthConnectionState
import dev.opencode.mobile.domain.serverhealth.ServerHealthLiveStatus
import dev.opencode.mobile.domain.serverhealth.ServerHealthRange
import dev.opencode.mobile.domain.serverhealth.ServerHealthReportBuilder
import dev.opencode.mobile.domain.serverhealth.ServerHealthStore
import dev.opencode.mobile.domain.text.UiText

/** The active profile's health in one line, for the Servers page. */
data class ServerHealthQuickView(
    val state: ServerHealthConnectionState,
    val currentPingMs: Int?,
    /** Drops over the last 24 hours; null when nothing was measured in them. */
    val reconnects: Int?,
) {
    /** Such as "28 reconnects in 24 h". */
    val reconnectsLabel: UiText?
        get() = reconnects?.let { UiText.plural(R.plurals.server_health_quick_view_reconnects, it, it) }
}

/** What the quick view reads from the store; live state is laid over it separately. */
data class ServerHealthQuickViewData(
    val reconnects: Int?,
) {
    fun withLive(
        profileId: String,
        live: ServerHealthLiveStatus,
    ): ServerHealthQuickView {
        val isLiveProfile = live.profileId == profileId
        return ServerHealthQuickView(
            state = if (isLiveProfile) live.state else ServerHealthConnectionState.Stopped,
            currentPingMs = if (isLiveProfile) live.lastPingMs else null,
            reconnects = reconnects,
        )
    }

    companion object {
        suspend fun load(
            store: ServerHealthStore,
            profileId: String,
            nowMs: Long,
        ): ServerHealthQuickViewData {
            val events = store.events(profileId, nowMs - ServerHealthRange.Day.durationMs)
            // Reconnects come from connection events alone, so the day's pings stay unread.
            val report = ServerHealthReportBuilder.build(emptyList(), events, nowMs, ServerHealthRange.Day)
            return ServerHealthQuickViewData(reconnects = report.drops.takeIf { report.observedMs > 0 })
        }
    }
}
