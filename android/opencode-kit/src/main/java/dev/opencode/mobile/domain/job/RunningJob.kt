package dev.opencode.mobile.domain.job

import dev.opencode.mobile.data.remote.dto.JobInfoDto

/** A background job that still runs on a v2 server: a shell, a subagent, a script. */
data class RunningJob(
    val id: String,
    /** The session that started it. */
    val sessionId: String,
    /** A subagent job's own session; null for every other kind. */
    val childSessionId: String? = null,
    val agentName: String? = null,
    val description: String? = null,
) {
    /** The session whose work this is: a subagent job belongs to the child it runs. */
    val workSessionId: String
        get() = childSessionId ?: sessionId
}

/** One `experimental.job.updated` event. */
sealed interface RunningJobUpdate {
    data class Running(
        val job: RunningJob,
    ) : RunningJobUpdate

    /** Completed, failed, cancelled, or a status the app does not know. */
    data class Ended(
        val id: String,
    ) : RunningJobUpdate
}

object RunningJobAdapter {
    const val UPDATED_EVENT = "experimental.job.updated"
    private const val RUNNING = "running"
    private const val SUBAGENT = "subagent"

    /** Null when the job no longer runs. */
    fun job(dto: JobInfoDto): RunningJob? {
        if (dto.status != RUNNING) return null
        val isSubagent = dto.kind == SUBAGENT
        return RunningJob(
            id = dto.id,
            sessionId = dto.sessionID,
            childSessionId = dto.childSessionID?.takeIf { isSubagent && it.isNotEmpty() },
            agentName = dto.agent?.takeIf { isSubagent && it.isNotEmpty() },
            description = dto.description?.takeIf { isSubagent && it.isNotEmpty() },
        )
    }

    fun update(dto: JobInfoDto): RunningJobUpdate = job(dto)?.let(RunningJobUpdate::Running) ?: RunningJobUpdate.Ended(dto.id)
}

/** [jobs] after [update]: running adds or replaces, anything else removes. */
fun List<RunningJob>.applying(update: RunningJobUpdate): List<RunningJob> =
    when (update) {
        is RunningJobUpdate.Running ->
            if (any { it.id == update.job.id }) map { if (it.id == update.job.id) update.job else it } else this + update.job
        is RunningJobUpdate.Ended -> filterNot { it.id == update.id }
    }
