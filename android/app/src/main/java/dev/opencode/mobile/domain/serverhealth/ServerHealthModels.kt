package dev.opencode.mobile.domain.serverhealth

import dev.opencode.mobile.domain.diagnostic.DiagnosticLogRedactor
import dev.opencode.mobile.domain.event.EventStreamConnectionState
import dev.opencode.mobile.domain.message.MessageTextLimit
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException

/** How the app's live connection to a server looks, as recorded for Server Health. [raw] is persisted. */
enum class ServerHealthConnectionState(
    val raw: String,
) {
    Live("live"),
    Connecting("connecting"),
    Reconnecting("reconnecting"),
    Offline("offline"),
    AuthFailed("authFailed"),

    /** Not measured: the app is in the background, the stream is stopped, or no profile is active. */
    Stopped("stopped"),
    ;

    companion object {
        fun fromRaw(raw: String): ServerHealthConnectionState? = entries.firstOrNull { it.raw == raw }

        fun from(state: EventStreamConnectionState): ServerHealthConnectionState =
            when (state) {
                EventStreamConnectionState.Idle -> Stopped
                EventStreamConnectionState.Connecting -> Connecting
                EventStreamConnectionState.Connected -> Live
                EventStreamConnectionState.Disconnected -> Offline
                EventStreamConnectionState.Reconnecting -> Reconnecting
                EventStreamConnectionState.AuthFailed -> AuthFailed
            }
    }
}

/** Why a check or a stream failed. [raw] is persisted. */
enum class ServerHealthFailureCategory(
    val raw: String,
) {
    Network("network"),
    Timeout("timeout"),
    Heartbeat("heartbeat"),
    Server("server"),
    Auth("auth"),
    Other("other"),
    ;

    companion object {
        fun fromRaw(raw: String): ServerHealthFailureCategory? = entries.firstOrNull { it.raw == raw }
    }
}

/**
 * What a failed check or live-updates attempt asked for and what came back. Identifiers and
 * error text only: never a body, a header, or a credential. Persisted as JSON with the keys
 * `request`, `status` and `error`, the same on iOS.
 */
data class ServerHealthFailureDetail(
    /** Method and path, such as "GET /api/info". */
    val request: String? = null,
    val httpStatus: Int? = null,
    /** One line of transport error text, with credentials stripped. Use [of] to clean raw text. */
    val error: String? = null,
) {
    val isEmpty: Boolean
        get() = request == null && httpStatus == null && error == null

    /** The stored form; null when there is nothing to store. */
    val encoded: String?
        get() {
            if (isEmpty) return null
            return json.encodeToString(Stored.serializer(), Stored(error = error, request = request, status = httpStatus))
        }

    /** Keys in alphabetical order, as iOS writes them. */
    @Serializable
    private data class Stored(
        /** Attempts in the row and when the first failed. Absent on a single failure. */
        val count: Int? = null,
        val error: String? = null,
        val first: Long? = null,
        val request: String? = null,
        @SerialName("status") val status: Int? = null,
    )

    companion object {
        /** In UTF-16 units, as on iOS. */
        const val MAX_ERROR_LENGTH: Int = 300

        /** Ends error text that was cut, within [MAX_ERROR_LENGTH]. */
        const val CUT_MARK: String = "…"

        private val json =
            Json {
                explicitNulls = false
                ignoreUnknownKeys = true
            }

        /** A detail with [error] cut to one clean line. */
        fun of(
            request: String? = null,
            httpStatus: Int? = null,
            error: String? = null,
        ): ServerHealthFailureDetail = ServerHealthFailureDetail(request, httpStatus, error?.let(::cleaned))

        /** The path only: a query can carry a project directory. */
        fun request(path: String): String = "GET /" + path.substringBefore('?').substringBefore('#').trimStart('/')

        /**
         * "ConnectException: Failed to connect" for transport errors, which describe the connection.
         * Any other exception gives its class name alone: its message can carry anything, such as
         * event content from a failure while reading the stream.
         */
        fun errorText(error: Throwable): String {
            val name = error.javaClass.simpleName.ifEmpty { "Exception" }
            val message = error.message?.takeIf { error is IOException && it.isNotBlank() }
            return listOfNotNull(name, message).joinToString(": ")
        }

        /** Null for null, for text that is not a stored detail, and for an empty one. */
        fun decode(raw: String?): ServerHealthFailureDetail? {
            if (raw == null) return null
            return stored(raw)?.detail()
        }

        /** The stored form of [run], recorded at [atMs]. */
        internal fun encodeRun(
            run: ServerHealthFailureRun,
            atMs: Long,
        ): String? {
            if (run.count <= 1) return run.detail?.encoded
            val detail = run.detail
            return json.encodeToString(
                Stored.serializer(),
                Stored(run.count, detail?.error, run.firstAtMs.takeIf { it != atMs }, detail?.request, detail?.httpStatus),
            )
        }

        internal fun decodeRun(
            raw: String?,
            atMs: Long,
        ): ServerHealthFailureRun {
            val stored = raw?.let(::stored)
            return ServerHealthFailureRun(stored?.detail(), stored?.count ?: 1, stored?.first ?: atMs)
        }

        private fun stored(raw: String): Stored? = runCatching { json.decodeFromString(Stored.serializer(), raw) }.getOrNull()

        private fun Stored.detail(): ServerHealthFailureDetail? =
            ServerHealthFailureDetail(request, status, error).takeUnless { it.isEmpty }

        /** A URL up to its query or fragment, which is not stored: it can carry a project directory. */
        private val urlQuery = Regex("""(\b[A-Za-z][A-Za-z0-9+.-]*://[^\s"'<>?#]*)[?#][^\s"'<>]*""")

        private fun cleaned(text: String): String? {
            val oneLine = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")
            val redacted = DiagnosticLogRedactor.redact(urlQuery.replace(oneLine, "$1"))
            if (redacted.length <= MAX_ERROR_LENGTH) return redacted.ifEmpty { null }
            // Never inside an emoji or another grapheme cluster.
            val end = MessageTextLimit.graphemeFloor(redacted, lineStart = 0, end = MAX_ERROR_LENGTH - CUT_MARK.length)
            return redacted.take(end) + CUT_MARK
        }
    }
}

/** Failed live-updates attempts of one kind that share a recorded row; the row's time is the last one's. */
data class ServerHealthFailureRun(
    /** The latest attempt's. */
    val detail: ServerHealthFailureDetail?,
    val count: Int,
    val firstAtMs: Long,
)

/** One health check. Exactly one of [latencyMs] and [failure] is set. */
data class ServerHealthPing(
    val profileId: String,
    val atMs: Long,
    val latencyMs: Int?,
    val failure: ServerHealthFailureCategory?,
    val pid: Int? = null,
    val version: String? = null,
    /** Failed checks only, and null on checks recorded before details were kept. */
    val detail: ServerHealthFailureDetail? = null,
) {
    val succeeded: Boolean
        get() = failure == null && latencyMs != null
}

enum class ServerHealthEventKind(
    val raw: String,
) {
    State("state"),
    Failure("failure"),
    Restart("restart"),
    ;

    companion object {
        fun fromRaw(raw: String): ServerHealthEventKind? = entries.firstOrNull { it.raw == raw }
    }
}

/**
 * A recorded change. State: [value] is a [ServerHealthConnectionState.raw]. Failure: a
 * [ServerHealthFailureCategory.raw] for one or more failed live-updates attempts, with an encoded
 * [ServerHealthFailureRun] in [detail]. Restart: the new version or "", with the previous
 * version in [detail].
 */
data class ServerHealthEvent(
    val profileId: String,
    val atMs: Long,
    val kind: ServerHealthEventKind,
    val value: String,
    val detail: String? = null,
) {
    val state: ServerHealthConnectionState?
        get() = if (kind == ServerHealthEventKind.State) ServerHealthConnectionState.fromRaw(value) else null

    val failure: ServerHealthFailureCategory?
        get() = if (kind == ServerHealthEventKind.Failure) ServerHealthFailureCategory.fromRaw(value) else null

    val failureRun: ServerHealthFailureRun?
        get() = if (kind == ServerHealthEventKind.Failure) ServerHealthFailureDetail.decodeRun(detail, atMs) else null

    val failureDetail: ServerHealthFailureDetail?
        get() = failureRun?.detail

    companion object {
        fun state(
            profileId: String,
            atMs: Long,
            state: ServerHealthConnectionState,
        ): ServerHealthEvent = ServerHealthEvent(profileId, atMs, ServerHealthEventKind.State, state.raw)

        fun failure(
            profileId: String,
            atMs: Long,
            category: ServerHealthFailureCategory,
            detail: ServerHealthFailureDetail? = null,
            count: Int = 1,
            firstAtMs: Long = atMs,
        ): ServerHealthEvent {
            val run = ServerHealthFailureRun(detail, count, firstAtMs)
            return ServerHealthEvent(
                profileId,
                atMs,
                ServerHealthEventKind.Failure,
                category.raw,
                ServerHealthFailureDetail.encodeRun(run, atMs),
            )
        }

        fun restart(
            profileId: String,
            atMs: Long,
            version: String?,
            previousVersion: String?,
        ): ServerHealthEvent = ServerHealthEvent(profileId, atMs, ServerHealthEventKind.Restart, version.orEmpty(), previousVersion)
    }
}

/** The active profile's connection right now. [lastPingMs] is null when the latest check failed. */
data class ServerHealthLiveStatus(
    val profileId: String? = null,
    val state: ServerHealthConnectionState = ServerHealthConnectionState.Stopped,
    val lastPingMs: Int? = null,
    val lastVersion: String? = null,
    val liveTargets: Int = 0,
    val requiredTargets: Int = 0,
)

enum class ServerHealthRange(
    val durationMs: Long,
    val bucketCount: Int,
) {
    Hour(60L * 60_000L, 60),
    Day(24L * 60L * 60_000L, 96),
    Week(7L * 24L * 60L * 60_000L, 84),
}

enum class ServerHealthBucketCondition {
    Live,
    Degraded,
    Down,
    Unobserved,
}

data class ServerHealthBucket(
    val startMs: Long,
    val endMs: Long,
    val medianMs: Int?,
    val p95Ms: Int?,
    val drops: Int,
    val checks: Int,
    val failedChecks: Int,
    val condition: ServerHealthBucketCondition,
)

data class ServerHealthFailureCount(
    val category: ServerHealthFailureCategory,
    val count: Int,
)

data class ServerHealthRestart(
    val atMs: Long,
    val version: String?,
    val previousVersion: String?,
)

data class ServerHealthReport(
    val range: ServerHealthRange,
    val rangeStartMs: Long,
    val nowMs: Long,
    val observedMs: Long,
    val liveMs: Long,
    val uptimePercent: Double?,
    val drops: Int,
    val medianRecoveryMs: Long?,
    val meanTimeBetweenDropsMs: Long?,
    val checks: Int,
    val failedChecks: Int,
    val errorRatePercent: Double?,
    val p50LatencyMs: Int?,
    val p95LatencyMs: Int?,
    val failuresByCategory: List<ServerHealthFailureCount>,
    val restarts: List<ServerHealthRestart>,
    val lastRestartAtMs: Long?,
    val buckets: List<ServerHealthBucket>,
    /** [buckets] without closed-app time: none at the ends, and one Unobserved bucket per gap between. */
    val openBuckets: List<ServerHealthBucket>,
    /** Newest first, at most [ServerHealthReportBuilder.ACTIVITY_LIMIT] lines. */
    val activity: List<ServerHealthActivityEntry>,
    /** Lines in the range before the limit. */
    val activityTotal: Int,
    val isEmpty: Boolean,
)
