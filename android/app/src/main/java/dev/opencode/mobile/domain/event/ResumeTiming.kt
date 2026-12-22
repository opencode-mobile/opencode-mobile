package dev.opencode.mobile.domain.event

import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea

/** What opened a sync timing window. */
enum class SyncWindowKind(
    val wireValue: String,
) {
    ColdStart("cold-start"),
    ResumeStopped("resume-stopped"),
    ResumeGrace("resume-grace"),
    Reconnect("reconnect"),
    SessionOpen("session-open"),
}

/** Request classes counted per window. */
enum class SyncRouteClass(
    val wireValue: String,
) {
    Location("location"),
    List("list"),
    Active("active"),
    Status("status"),
    Message("message"),
    Inbox("inbox"),
}

/**
 * One sync timing window: marks are absolute times, printed as offsets from its start. The line
 * holds identifiers and counts only: never directories, titles, or content. Same format as iOS.
 * Not thread-safe.
 */
internal class SyncTimingWindow(
    val kind: SyncWindowKind,
    val originMs: Long,
) {
    private var cachePainted: Long? = null
    private var connected: Long? = null
    private var restStarted: Long? = null
    private var firstListFresh: Long? = null
    private var listsFresh: Triple<Int, Int, Long>? = null
    private var statusesFresh: Long? = null
    private var leases: Triple<Int, Int, Long>? = null
    private var transcriptFrame: Pair<String, Long>? = null

    /** Settled except for its first painted frame: closes when [transcriptFrame] lands. */
    var closeOnFrame = false

    val hasTranscriptFrame: Boolean get() = transcriptFrame != null
    private var transcriptTailFresh: Long? = null
    private var backfillDone: Long? = null
    private val requests = LinkedHashMap<SyncRouteClass, Int>()
    private var confirmReads = 0
    private var listRefetches = 0
    private var listRefetchesSkipped = 0
    private var longestEventWaitMs = 0L

    fun cachePainted(nowMs: Long) {
        if (cachePainted == null) cachePainted = nowMs
    }

    fun connected(nowMs: Long) {
        if (connected == null) connected = nowMs
    }

    fun restStarted(nowMs: Long) {
        if (restStarted == null) restStarted = nowMs
    }

    fun listsFresh(
        fresh: Int,
        total: Int,
        nowMs: Long,
    ) {
        if (fresh > 0 && firstListFresh == null) firstListFresh = nowMs
        val current = listsFresh
        if (current == null || current.first != fresh || current.second != total) listsFresh = Triple(fresh, total, nowMs)
    }

    fun statusesFresh(nowMs: Long) {
        if (statusesFresh == null) statusesFresh = nowMs
    }

    fun leases(
        live: Int,
        total: Int,
        nowMs: Long,
    ) {
        val current = leases
        if (current == null || current.first != live || current.second != total) leases = Triple(live, total, nowMs)
    }

    fun transcriptFrame(
        source: String,
        nowMs: Long,
    ) {
        if (transcriptFrame == null) transcriptFrame = source to nowMs
    }

    fun transcriptTailFresh(nowMs: Long) {
        if (transcriptTailFresh == null) transcriptTailFresh = nowMs
    }

    fun backfillDone(nowMs: Long) {
        if (backfillDone == null) backfillDone = nowMs
    }

    fun request(route: SyncRouteClass) {
        requests[route] = (requests[route] ?: 0) + 1
    }

    fun confirmRead() {
        confirmReads += 1
    }

    fun listRefetch(eventWaitMs: Long) {
        listRefetches += 1
        longestEventWaitMs = maxOf(longestEventWaitMs, eventWaitMs)
    }

    fun refetchSkipped() {
        listRefetchesSkipped += 1
    }

    fun line(endMs: Long): String {
        fun delta(at: Long) = "+${maxOf(0L, at - originMs)}ms"
        val parts = mutableListOf<String>()
        cachePainted?.let { parts += "cache ${delta(it)}" }
        connected?.let { parts += "connected ${delta(it)}" }
        restStarted?.let { parts += "rest start ${delta(it)}" }
        firstListFresh?.let { parts += "first list ${delta(it)}" }
        listsFresh?.let { (fresh, total, at) -> parts += "lists $fresh/$total ${delta(at)}" }
        statusesFresh?.let { parts += "statuses ${delta(it)}" }
        transcriptFrame?.let { (source, at) -> parts += "transcript frame $source ${delta(at)}" }
        transcriptTailFresh?.let { parts += "transcript tail ${delta(it)}" }
        backfillDone?.let { parts += "backfill ${delta(it)}" }
        leases?.let { (live, total, at) -> parts += "leases $live/$total ${delta(at)}" }
        parts += "confirm reads $confirmReads"
        val byRoute = SyncRouteClass.entries.mapNotNull { route -> requests[route]?.takeIf { it > 0 }?.let { "${route.wireValue}=$it" } }
        parts += "requests ${requests.values.sum()}" + if (byRoute.isEmpty()) "" else " (${byRoute.joinToString(" ")})"
        parts += "list refetch $listRefetches skipped $listRefetchesSkipped max wait ${longestEventWaitMs}ms"
        parts += "done ${delta(endMs)}"
        return "sync[${kind.wireValue}]: " + parts.joinToString(", ")
    }
}

/**
 * Sync timing diagnostics (not analytics): one log line per window ([SyncWindowKind]), with
 * identifiers and counts only. The sync coordinator closes a window once it settles
 * ([finishIfSettled]); one that never settles is logged after [MAX_WINDOW_MS]. Same as iOS.
 */
object ResumeTiming {
    /** A window that never settles (a lease that never comes up) is logged after this long. */
    const val MAX_WINDOW_MS = 30_000L

    /** A session-open window whose tail is Fresh waits at most this long for its first painted frame. */
    const val FRAME_PAINT_WAIT_MS = 1_000L

    private val lock = Any()
    private var window: SyncTimingWindow? = null
    private var windowSeq = 0L

    /** Resume after the stream stopped (the window the old single-kind API measured). */
    fun begin(nowMs: Long) = begin(SyncWindowKind.ResumeStopped, nowMs)

    /** Opens a window, logging the one still open as it stands. */
    fun begin(
        kind: SyncWindowKind,
        nowMs: Long,
    ) {
        val flushed =
            synchronized(lock) {
                val line = window?.line(nowMs)
                window = SyncTimingWindow(kind, nowMs)
                windowSeq += 1
                line
            }
        flushed?.let(::log)
    }

    /** Opens a window only when none is open. True when it opened one. */
    fun beginIfIdle(
        kind: SyncWindowKind,
        nowMs: Long,
    ): Boolean =
        synchronized(lock) {
            if (window != null) return false
            window = SyncTimingWindow(kind, nowMs)
            windowSeq += 1
            true
        }

    fun isOpen(): Boolean = synchronized(lock) { window != null }

    /** Identifies the open window (null when none), so a caller can tell a new one began. */
    fun openWindowId(): Long? = synchronized(lock) { if (window == null) null else windowSeq }

    fun openWindowKind(): SyncWindowKind? = synchronized(lock) { window?.kind }

    fun markCachePainted(nowMs: Long) = update { cachePainted(nowMs) }

    fun markConnected(nowMs: Long) = update { connected(nowMs) }

    fun markRestStarted(nowMs: Long) = update { restStarted(nowMs) }

    fun markListsFresh(
        fresh: Int,
        total: Int,
        nowMs: Long,
    ) = update { listsFresh(fresh, total, nowMs) }

    fun markStatusesFresh(nowMs: Long) = update { statusesFresh(nowMs) }

    fun markLeases(
        nowMs: Long,
        live: Int,
        total: Int,
    ) = update { leases(live, total, nowMs) }

    /** [source] is `cache` or `rest`. Closes a window that only waited for this frame. */
    fun markTranscriptFrame(
        nowMs: Long,
        source: String,
    ) {
        val line =
            synchronized(lock) {
                val open = window ?: return
                open.transcriptFrame(source, nowMs)
                if (!open.closeOnFrame) return
                window = null
                open.line(nowMs)
            }
        log(line)
    }

    /**
     * The window is settled once its first frame is painted: closes now when it was, else when
     * [markTranscriptFrame] lands. True when it closed now. Same as iOS.
     */
    fun finishOnceFramePainted(nowMs: Long): Boolean {
        val line =
            synchronized(lock) {
                val open = window ?: return false
                if (!open.hasTranscriptFrame) {
                    open.closeOnFrame = true
                    return false
                }
                window = null
                open.line(nowMs)
            }
        log(line)
        return true
    }

    fun markTranscriptTailFresh(nowMs: Long) = update { transcriptTailFresh(nowMs) }

    fun markBackfillDone(nowMs: Long) = update { backfillDone(nowMs) }

    fun countConfirmRead() = update { confirmRead() }

    fun countRequest(route: SyncRouteClass) = update { request(route) }

    fun countListRefetch(eventWaitMs: Long) = update { listRefetch(eventWaitMs) }

    fun countRefetchSkipped() = update { refetchSkipped() }

    /** Logs and closes the window once sync [settled], or once it ran [MAX_WINDOW_MS]. */
    fun finishIfSettled(
        settled: Boolean,
        nowMs: Long,
    ) {
        val line =
            synchronized(lock) {
                val open = window ?: return
                if (!settled && nowMs - open.originMs < MAX_WINDOW_MS) return
                window = null
                open.line(nowMs)
            }
        log(line)
    }

    /** Ends the open window now, settled or not. */
    fun markBootstrapDone(nowMs: Long) {
        val line =
            synchronized(lock) {
                val open = window ?: return
                window = null
                open.line(nowMs)
            }
        log(line)
    }

    fun reset() {
        synchronized(lock) { window = null }
    }

    private fun update(block: SyncTimingWindow.() -> Unit) {
        synchronized(lock) { window?.block() }
    }

    private fun log(line: String) {
        DiagnosticLog.info(DiagnosticLogArea.Sse, line)
    }
}
