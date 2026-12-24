package dev.opencode.mobile.ui.sessionchat.region

import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.job.RunningSubagentTree
import dev.opencode.mobile.domain.job.SessionJobRepository
import dev.opencode.mobile.domain.job.SessionRunningJobs
import dev.opencode.mobile.domain.session.Session
import dev.opencode.mobile.ui.sessionchat.SessionChatRunningSubagent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Sessions below the open one that count as running subagents (#1353): their own run is
 * active, or they or a session below them own a running background job. Reads the part of the
 * session tree that needs. Empty while the server reports no jobs (v1, no route, a failed
 * read), so the rows then come from the transcript alone.
 */
class SessionChatRunningSubagents(
    private val jobRepository: SessionJobRepository,
    private val listChildSessions: suspend (sessionId: String) -> List<Session>,
    private val getSession: suspend (sessionId: String) -> Session,
    private val busySessionIds: Flow<Set<String>>,
    private val scope: CoroutineScope,
) {
    var ioDispatcher: CoroutineDispatcher = Dispatchers.IO

    private val _state = MutableStateFlow<List<SessionChatRunningSubagent>>(emptyList())
    val state: StateFlow<List<SessionChatRunningSubagent>> = _state.asStateFlow()

    private var boundSessionId: String? = null
    private var job: Job? = null

    /** What was read of the session tree, by session id. */
    private val sessions = mutableMapOf<String, Session>()

    /** Sessions that could not be read; tried again after the next job list. */
    private val unreadable = mutableSetOf<String>()

    /** The job list revision the open session's children were read for. */
    private var childrenRevision: Int? = null

    fun bind(sessionId: String) {
        if (boundSessionId == sessionId) return
        reset()
        boundSessionId = sessionId
        job =
            scope.launch {
                combine(jobRepository.runningJobs(sessionId), busySessionIds.distinctUntilChanged(), ::Pair)
                    .collectLatest { (jobs, busy) -> update(sessionId, jobs, busy) }
            }
    }

    fun reset() {
        job?.cancel()
        job = null
        boundSessionId = null
        sessions.clear()
        unreadable.clear()
        childrenRevision = null
        _state.value = emptyList()
    }

    private suspend fun update(
        sessionId: String,
        jobs: SessionRunningJobs?,
        busy: Set<String>,
    ) {
        if (jobs == null) {
            _state.value = emptyList()
            return
        }
        var tree = publish(sessionId, jobs, busy)
        if (childrenRevision != jobs.revision) {
            unreadable.clear()
            readTree(sessionId) { listChildSessions(sessionId) }
            childrenRevision = jobs.revision
            tree = publish(sessionId, jobs, busy)
        }
        while (true) {
            val missing = tree.unknown - unreadable
            if (missing.isEmpty()) return
            for (id in missing) {
                readTree(id) { listOf(getSession(id)) }
                if (id !in sessions) unreadable += id
            }
            tree = publish(sessionId, jobs, busy)
        }
    }

    private suspend fun readTree(
        id: String,
        read: suspend () -> List<Session>,
    ) {
        try {
            withContext(ioDispatcher) { read() }.forEach { sessions[it.id] = it }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            DiagnosticLog.warning(
                DiagnosticLogArea.Chat,
                "subagent tree read failed session=$id cause=${error.javaClass.simpleName}",
            )
        }
    }

    private fun publish(
        sessionId: String,
        jobs: SessionRunningJobs,
        busy: Set<String>,
    ): RunningSubagentTree {
        val tree = RunningSubagentTree(sessionId, jobs.jobs, busy, sessions.mapValues { it.value.parentId })
        val jobByChild = jobs.jobs.filter { it.childSessionId != null }.associateBy { it.childSessionId }
        _state.value =
            tree.running
                .map { id ->
                    val session = sessions[id]
                    val job = jobByChild[id]
                    SessionChatRunningSubagent(
                        sessionId = id,
                        parentId = tree.parents[id],
                        title = session?.title?.takeIf { it.isNotEmpty() } ?: job?.description,
                        agentName = session?.agentName ?: job?.agentName,
                        startedAtMs = session?.createdAtEpochMs,
                    )
                }.sortedWith(compareBy(nullsLast<Long>()) { row: SessionChatRunningSubagent -> row.startedAtMs }.thenBy { it.sessionId })
        return tree
    }
}
