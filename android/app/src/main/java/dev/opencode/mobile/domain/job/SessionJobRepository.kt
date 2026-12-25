package dev.opencode.mobile.domain.job

import dev.opencode.mobile.data.remote.JobApi
import dev.opencode.mobile.data.remote.dto.JobInfoDto
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.event.EventStreamConnectionState
import dev.opencode.mobile.domain.event.ForegroundEventStream
import dev.opencode.mobile.domain.event.OpencodeEvent
import dev.opencode.mobile.network.ActiveConnectionManager
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import javax.inject.Inject

/** The running background jobs below one session. */
data class SessionRunningJobs(
    val jobs: List<RunningJob>,
    /** Goes up with every list the server answered, so readers can retry what failed before it. */
    val revision: Int,
)

interface SessionJobRepository {
    /**
     * Running background jobs of [sessionId] and every session below it, live. Events are not
     * filtered by session, so a job of an unrelated session can be among them. Null while the
     * server cannot say: v1, a v2 release without the route, or a failed read.
     */
    fun runningJobs(sessionId: String): Flow<SessionRunningJobs?>
}

/** No job data. View-model tests and previews use this when they do not pass a repository. */
object UnavailableSessionJobRepository : SessionJobRepository {
    override fun runningJobs(sessionId: String): Flow<SessionRunningJobs?> = flowOf(null)
}

/**
 * `GET /api/experimental/job` on start and on every stream (re)connect, which a return to the
 * foreground causes too, and `experimental.job.updated` in between.
 */
class DefaultSessionJobRepository internal constructor(
    private val api: JobApi,
    private val json: Json,
    private val eventStream: ForegroundEventStream,
    private val isV2: suspend () -> Boolean,
) : SessionJobRepository {
    @Inject
    constructor(
        api: JobApi,
        json: Json,
        eventStream: ForegroundEventStream,
        activeConnectionManager: ActiveConnectionManager,
    ) : this(api, json, eventStream, { activeConnectionManager.currentProtocolOrProbe() == ServerProtocol.V2 })

    private sealed interface Step {
        data object Refresh : Step

        data class Update(
            val update: RunningJobUpdate,
        ) : Step
    }

    override fun runningJobs(sessionId: String): Flow<SessionRunningJobs?> =
        channelFlow {
            // One queue in arrival order: events sent while a list loads apply after its answer.
            val steps = Channel<Step>(Channel.UNLIMITED)
            launch(start = CoroutineStart.UNDISPATCHED) {
                eventStream.events.collect { event -> update(event)?.let { steps.send(Step.Update(it)) } }
            }
            launch(start = CoroutineStart.UNDISPATCHED) {
                var wasConnected = eventStream.connectionState.value == EventStreamConnectionState.Connected
                steps.send(Step.Refresh)
                eventStream.connectionState.map { it == EventStreamConnectionState.Connected }.collect { connected ->
                    if (connected && !wasConnected) steps.send(Step.Refresh)
                    wasConnected = connected
                }
            }
            var revision = 0
            var known: SessionRunningJobs? = null
            for (step in steps) {
                known =
                    when (step) {
                        Step.Refresh -> list(sessionId)?.let { SessionRunningJobs(it, ++revision) }
                        is Step.Update ->
                            when {
                                known != null -> known.copy(jobs = known.jobs.applying(step.update))
                                // A server that announces a job has jobs, whatever happened to the list.
                                step.update is RunningJobUpdate.Running -> SessionRunningJobs(listOf(step.update.job), revision)
                                else -> null
                            }
                    }
                send(known)
            }
        }.distinctUntilChanged()

    /** Null, dropping what was held, when the server is v1, has no job route, or the read failed. */
    private suspend fun list(sessionId: String): List<RunningJob>? {
        return try {
            if (!isV2()) return null
            val jobs = api.listRunningV2(sessionId).mapNotNull(RunningJobAdapter::job)
            DiagnosticLog.info(DiagnosticLogArea.Chat, "jobs refresh success session=$sessionId running=${jobs.size}")
            jobs
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            DiagnosticLog.warning(DiagnosticLogArea.Chat, "jobs refresh failed session=$sessionId cause=${logCause(error)}")
            null
        }
    }

    private fun update(event: OpencodeEvent): RunningJobUpdate? {
        if (event.type != RunningJobAdapter.UPDATED_EVENT) return null
        val info = event.rawProperties?.get("info") as? JsonObject ?: return null
        return try {
            RunningJobAdapter.update(json.decodeFromJsonElement<JobInfoDto>(info))
        } catch (error: IllegalArgumentException) {
            DiagnosticLog.warning(DiagnosticLogArea.Chat, "jobs event failed cause=${logCause(error)}")
            null
        }
    }

    /** An HTTP status or the error's type: its message can carry server text or an address. */
    private fun logCause(error: Throwable): String =
        when (error) {
            is ResponseException -> "HTTP_${error.response.status.value}"
            else -> error.javaClass.simpleName.ifEmpty { "Exception" }
        }
}
