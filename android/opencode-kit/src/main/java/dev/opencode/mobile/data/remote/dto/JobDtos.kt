package dev.opencode.mobile.data.remote.dto

import kotlinx.serialization.Serializable

/**
 * v2 `Job.Info`: one background job (`GET /api/experimental/job`, `experimental.job.updated`).
 * Only the fields the app reads; every [kind] shares them, known or not.
 */
@Serializable
data class JobInfoDto(
    val id: String,
    /** `shell`, `subagent`, `image`, `video` or `codemode`. */
    val kind: String,
    /** The session that owns the job; for a `subagent` job, the session that started it. */
    val sessionID: String,
    /** `running`, `completed`, `error` or `cancelled`. */
    val status: String,
    /** `subagent` only: the session the job runs. */
    val childSessionID: String? = null,
    /** `subagent` only. */
    val agent: String? = null,
    /** `subagent` only: what it was asked to do. */
    val description: String? = null,
)
