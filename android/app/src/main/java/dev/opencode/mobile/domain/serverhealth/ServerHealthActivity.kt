package dev.opencode.mobile.domain.serverhealth

import kotlin.math.abs

/** What a line of the Server Health activity feed is about. [raw] goes into line ids. */
enum class ServerHealthActivityKind(
    val raw: String,
) {
    /** Live updates connected, the first time or after a drop. */
    Live("live"),

    /** One failed health check, or a run of them. */
    Check("check"),

    /** Live updates failed or dropped. */
    Stream("stream"),

    /** The server process changed. */
    Restart("restart"),
}

/** What came back, in the terms the screen and the copied report both use. */
sealed interface ServerHealthActivityResult {
    data class Http(
        val status: Int,
    ) : ServerHealthActivityResult

    data object NoResponse : ServerHealthActivityResult

    data object NoConnection : ServerHealthActivityResult

    /** The server answered that it is not healthy. */
    data object Unhealthy : ServerHealthActivityResult

    data object UnexpectedResponse : ServerHealthActivityResult

    /** The idle watchdog fired: no heartbeat or data for 45 s. */
    data object HeartbeatStall : ServerHealthActivityResult

    data object StreamEnded : ServerHealthActivityResult
}

/** One line of the activity feed. Repeats of one failure share a line, with their [count]. */
data class ServerHealthActivityEntry(
    val kind: ServerHealthActivityKind,
    val firstAtMs: Long,
    val lastAtMs: Long = firstAtMs,
    val count: Int = 1,
    /** Checks and stream failures. Null on a drop no failed attempt explains. */
    val category: ServerHealthFailureCategory? = null,
    /** Null on failures recorded before details were kept. */
    val detail: ServerHealthFailureDetail? = null,
    /** The state change that came with this line, when there was one. */
    val fromState: ServerHealthConnectionState? = null,
    val toState: ServerHealthConnectionState? = null,
    /** Live lines after a drop: how long live updates were away. */
    val recoveryMs: Long? = null,
    /** Restarts. */
    val version: String? = null,
    val previousVersion: String? = null,
    val id: String = "",
) {
    val isFailure: Boolean
        get() = category != null

    /** Null for lines that are not failures. */
    val result: ServerHealthActivityResult?
        get() {
            val category = category ?: return null
            val status = detail?.httpStatus
            if (status != null && status !in 200..299) return ServerHealthActivityResult.Http(status)
            return when (category) {
                ServerHealthFailureCategory.Heartbeat -> ServerHealthActivityResult.HeartbeatStall
                ServerHealthFailureCategory.Timeout -> ServerHealthActivityResult.NoResponse
                ServerHealthFailureCategory.Network -> ServerHealthActivityResult.NoConnection
                ServerHealthFailureCategory.Server ->
                    if (kind == ServerHealthActivityKind.Stream) {
                        ServerHealthActivityResult.StreamEnded
                    } else {
                        ServerHealthActivityResult.Unhealthy
                    }
                ServerHealthFailureCategory.Auth, ServerHealthFailureCategory.Other -> ServerHealthActivityResult.UnexpectedResponse
            }
        }
}

/** The filter chips above the activity feed. */
enum class ServerHealthActivityFilter {
    All,
    Errors,
    Connection,
    Restarts,
    ;

    fun matches(entry: ServerHealthActivityEntry): Boolean =
        when (this) {
            All -> true
            Errors -> entry.isFailure
            Connection -> entry.kind == ServerHealthActivityKind.Live || entry.kind == ServerHealthActivityKind.Stream
            Restarts -> entry.kind == ServerHealthActivityKind.Restart
        }
}

/** Builds the activity feed from recorded checks and events. Pure: no clock, no store. */
object ServerHealthActivityBuilder {
    /** Failed checks further apart than three ping intervals are separate incidents. */
    const val CHECK_RUN_GAP_MS: Long = 90_000L

    /** A state change this close to a failed attempt is that attempt's doing. */
    const val STATE_MATCH_WINDOW_MS: Long = 2_000L

    private data class Transition(
        val atMs: Long,
        val from: ServerHealthConnectionState,
        val to: ServerHealthConnectionState,
    ) {
        val isDrop: Boolean
            get() =
                from == ServerHealthConnectionState.Live &&
                    to != ServerHealthConnectionState.Live &&
                    to != ServerHealthConnectionState.Stopped

        val endsStretch: Boolean
            get() = to == ServerHealthConnectionState.Live || to == ServerHealthConnectionState.Stopped
    }

    /** Lines for [rangeStartMs]..[nowMs], newest first. [events] may start with the state before the range. */
    fun build(
        pings: List<ServerHealthPing>,
        events: List<ServerHealthEvent>,
        rangeStartMs: Long,
        nowMs: Long,
    ): List<ServerHealthActivityEntry> {
        val range = rangeStartMs..nowMs
        val ordered = events.sortedBy { it.atMs }
        val recorded = transitions(ordered, nowMs)
        val transitions = recorded.filter { it.atMs >= rangeStartMs }
        // Oldest first; the order of the appends is the order of lines that share a time.
        val entries = mutableListOf<ServerHealthActivityEntry>()
        entries += streamEntries(ordered.filter { it.kind == ServerHealthEventKind.Failure && it.atMs in range }, transitions)
        entries += checkEntries(pings.filter { it.atMs in range }.sortedBy { it.atMs })
        ordered
            .filter { it.kind == ServerHealthEventKind.Restart && it.atMs in range }
            .forEach { event ->
                entries +=
                    ServerHealthActivityEntry(
                        kind = ServerHealthActivityKind.Restart,
                        firstAtMs = event.atMs,
                        version = event.value.ifEmpty { null },
                        previousVersion = event.detail,
                    )
            }
        // From the whole record: a drop from before the range still has its full length.
        entries += liveEntries(recorded).filter { it.firstAtMs >= rangeStartMs }

        val seen = mutableMapOf<String, Int>()
        return entries
            .withIndex()
            .sortedWith(compareByDescending<IndexedValue<ServerHealthActivityEntry>> { it.value.firstAtMs }.thenByDescending { it.index })
            .map { (_, entry) ->
                val base = "${entry.kind.raw}-${entry.firstAtMs}"
                val ordinal = seen[base] ?: 0
                seen[base] = ordinal + 1
                entry.copy(id = if (ordinal == 0) base else "$base-$ordinal")
            }
    }

    /** Every recorded state change up to [nowMs], oldest first. */
    private fun transitions(
        ordered: List<ServerHealthEvent>,
        nowMs: Long,
    ): List<Transition> {
        var current = ServerHealthConnectionState.Stopped
        val result = mutableListOf<Transition>()
        for (event in ordered) {
            if (event.atMs > nowMs) continue
            val state = event.state ?: continue
            if (state == current) continue
            result += Transition(event.atMs, current, state)
            current = state
        }
        return result
    }

    /**
     * One line per stretch of same failures between two live (or stopped) moments, then a line
     * for every drop that no failed attempt explains.
     */
    private fun streamEntries(
        failures: List<ServerHealthEvent>,
        transitions: List<Transition>,
    ): List<ServerHealthActivityEntry> {
        val boundaries = transitions.filter { it.endsStretch }.map { it.atMs }
        val entries = mutableListOf<ServerHealthActivityEntry>()
        var lastStretch = -1
        for (failure in failures) {
            val category = failure.failure ?: continue
            val run = failure.failureRun ?: continue
            val detail = run.detail
            val stretch = boundaries.count { it <= failure.atMs }
            val last = entries.lastOrNull()
            if (last != null && stretch == lastStretch && last.category == category && last.detail?.httpStatus == detail?.httpStatus) {
                entries[entries.lastIndex] =
                    last.copy(lastAtMs = failure.atMs, count = last.count + run.count, detail = detail ?: last.detail)
            } else {
                entries +=
                    ServerHealthActivityEntry(
                        kind = ServerHealthActivityKind.Stream,
                        firstAtMs = run.firstAtMs,
                        lastAtMs = failure.atMs,
                        count = run.count,
                        category = category,
                        detail = detail,
                    )
            }
            lastStretch = stretch
        }

        val explained = mutableSetOf<Int>()
        for (index in entries.indices) {
            val entry = entries[index]
            val match =
                transitions
                    .withIndex()
                    .filter { (offset, transition) ->
                        offset !in explained && !transition.endsStretch && abs(transition.atMs - entry.firstAtMs) <= STATE_MATCH_WINDOW_MS
                        // A drop from live wins over a later change such as reconnecting to offline,
                        // so one incident stays one line.
                    }.minWithOrNull(
                        compareBy<IndexedValue<Transition>> { !it.value.isDrop }.thenBy { abs(it.value.atMs - entry.firstAtMs) },
                    ) ?: continue
            explained += match.index
            entries[index] = entry.copy(fromState = match.value.from, toState = match.value.to)
        }
        transitions.forEachIndexed { offset, transition ->
            if (transition.isDrop && offset !in explained) {
                entries +=
                    ServerHealthActivityEntry(
                        kind = ServerHealthActivityKind.Stream,
                        firstAtMs = transition.atMs,
                        fromState = transition.from,
                        toState = transition.to,
                    )
            }
        }
        return entries.sortedBy { it.firstAtMs }
    }

    /** Consecutive failed checks of one category and status share a line. [pings] are oldest first. */
    private fun checkEntries(pings: List<ServerHealthPing>): List<ServerHealthActivityEntry> {
        val entries = mutableListOf<ServerHealthActivityEntry>()
        var run: ServerHealthActivityEntry? = null
        for (ping in pings) {
            val category = ping.failure
            val current = run
            if (category == null) {
                current?.let { entries += it }
                run = null
            } else if (current != null &&
                current.category == category &&
                current.detail?.httpStatus == ping.detail?.httpStatus &&
                ping.atMs - current.lastAtMs <= CHECK_RUN_GAP_MS
            ) {
                run = current.copy(lastAtMs = ping.atMs, count = current.count + 1, detail = ping.detail ?: current.detail)
            } else {
                current?.let { entries += it }
                run = ServerHealthActivityEntry(ServerHealthActivityKind.Check, ping.atMs, category = category, detail = ping.detail)
            }
        }
        run?.let { entries += it }
        return entries
    }

    /** A line each time live updates connect, with the time away when it follows a drop. */
    private fun liveEntries(transitions: List<Transition>): List<ServerHealthActivityEntry> {
        val entries = mutableListOf<ServerHealthActivityEntry>()
        var droppedAt: Long? = null
        for (transition in transitions) {
            when {
                transition.isDrop -> droppedAt = droppedAt ?: transition.atMs
                transition.to == ServerHealthConnectionState.Stopped -> droppedAt = null
                transition.to == ServerHealthConnectionState.Live -> {
                    entries +=
                        ServerHealthActivityEntry(
                            kind = ServerHealthActivityKind.Live,
                            firstAtMs = transition.atMs,
                            fromState = transition.from,
                            toState = ServerHealthConnectionState.Live,
                            recoveryMs = droppedAt?.let { transition.atMs - it },
                        )
                    droppedAt = null
                }
            }
        }
        return entries
    }
}

/** What the summary card says under the status chip. */
data class ServerHealthSummary(
    /** When the shown status began. Null when the record does not say. */
    val sinceMs: Long? = null,
    /** The live-updates failure behind a troubled status. */
    val cause: ServerHealthActivityEntry? = null,
    /** Failed checks since [sinceMs], for a troubled status. */
    val failedChecksSince: Int = 0,
) {
    companion object {
        val None = ServerHealthSummary()

        private val troubled =
            setOf(
                ServerHealthConnectionState.Reconnecting,
                ServerHealthConnectionState.Offline,
                ServerHealthConnectionState.AuthFailed,
            )

        /** [events] and [pings] are the loaded record; [activity] is the feed for the same record. */
        fun build(
            status: ServerHealthConnectionState,
            pings: List<ServerHealthPing>,
            events: List<ServerHealthEvent>,
            activity: List<ServerHealthActivityEntry>,
        ): ServerHealthSummary {
            val latest =
                events
                    .withIndex()
                    .filter { it.value.kind == ServerHealthEventKind.State }
                    .maxWithOrNull(compareBy<IndexedValue<ServerHealthEvent>> { it.value.atMs }.thenBy { it.index })
                    ?.value
            if (latest == null || latest.state != status) return None
            if (status !in troubled) return ServerHealthSummary(sinceMs = latest.atMs)
            // The feed is newest first, so this is the latest failure of the current trouble.
            val cause =
                activity.firstOrNull {
                    it.kind == ServerHealthActivityKind.Stream &&
                        it.isFailure &&
                        it.lastAtMs >= latest.atMs - ServerHealthActivityBuilder.STATE_MATCH_WINDOW_MS
                }
            return ServerHealthSummary(
                sinceMs = latest.atMs,
                cause = cause,
                failedChecksSince = pings.count { it.failure != null && it.atMs >= latest.atMs },
            )
        }
    }
}
