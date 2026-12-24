package dev.opencode.mobile.domain.job

/**
 * Which sessions below the open one count as running subagents, as the official desktop app
 * (`running_subagents`) and TUI (`busyCounts`) count them: a descendant whose own run is
 * active, or that owns, itself or through a session below it, a running background job.
 */
class RunningSubagentTree(
    private val openSessionId: String,
    private val jobs: List<RunningJob>,
    private val busySessionIds: Set<String>,
    /** Parent per session the app knows; a null value is a session without a parent. */
    parents: Map<String, String?>,
) {
    /** The given parents, plus the ones subagent jobs name: those need no session read. */
    val parents: Map<String, String?> =
        jobs.mapNotNull { job -> job.childSessionId?.let { it to job.sessionId } }.toMap() + parents

    private val sources: Set<String> = jobs.mapTo(linkedSetOf()) { it.workSessionId } + busySessionIds

    /** The running subagents. The open session itself is never one. */
    val running: Set<String> =
        buildSet {
            jobs.forEach { job -> pathBelowOpenSession(job.workSessionId)?.let(::addAll) }
            busySessionIds.forEach { id -> if (pathBelowOpenSession(id)?.isNotEmpty() == true) add(id) }
        }

    /** Sessions whose parent must be read before [running] can be complete. */
    val unknown: Set<String> =
        sources.mapNotNullTo(linkedSetOf()) { source -> walk(source).lastOrNull()?.takeIf { it !in this.parents } }

    /** [sessionId] up to, but without, the open session; null when it is not below it (as far as known). */
    private fun pathBelowOpenSession(sessionId: String): List<String>? {
        val path = walk(sessionId)
        val top = path.lastOrNull() ?: return path
        return path.takeIf { this.parents[top] == openSessionId }
    }

    /** [sessionId] and its known parents, stopping below the open session. */
    private fun walk(sessionId: String): List<String> {
        val path = linkedSetOf<String>()
        var current: String? = sessionId
        while (current != null && current != openSessionId && path.size < MAX_DEPTH && path.add(current)) {
            current = parents[current]
        }
        return path.toList()
    }

    companion object {
        /** Parent levels walked, as in the official desktop app. */
        const val MAX_DEPTH = 32
    }
}
