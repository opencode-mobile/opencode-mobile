package dev.opencode.mobile.ui.main.region

import dev.opencode.mobile.domain.home.HomeNeedsInput
import dev.opencode.mobile.domain.live.PermissionLiveStore
import dev.opencode.mobile.domain.live.QuestionLiveStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Needs input for Home rows (#1217): pending permissions and questions of the directories Home
 * watches. Each directory reads the same live stores Session Chat uses, so v1 (`/permission`,
 * `/question`) and v2 (`/api/permission/request`, `/api/form`) stay behind the session
 * repository, the stores refetch on every reconnect, and `permission.*` / `question.*`
 * (v2 `form.*`) events keep them live. Reports root session ids through [onChange].
 */
internal class HomeNeedsInputSource(
    private val permissionLiveStore: PermissionLiveStore,
    private val questionLiveStore: QuestionLiveStore,
    private val scope: CoroutineScope,
    private val rootOf: (String) -> String?,
    private val requestRoots: (ids: List<String>, directory: String) -> Unit,
    /** Ticks when the ancestry learns a parent link, so a child's request moves to its root. */
    private val ancestryChanges: Flow<Long>,
    private val onChange: (Set<String>) -> Unit,
) {
    private val jobs = mutableMapOf<String, Job>()
    private val idsByDirectory = mutableMapOf<String, Set<String>>()
    private var ancestryJob: Job? = null
    private var published: Set<String> = emptySet()

    /** Directories watched now. */
    val directories: Set<String> get() = jobs.keys.toSet()

    /** Watches exactly [directories]; others stop and their requests leave the rows. */
    fun track(directories: Set<String>) {
        val stopped = jobs.keys - directories
        stopped.forEach { directory ->
            jobs.remove(directory)?.cancel()
            idsByDirectory.remove(directory)
        }
        (directories - jobs.keys).forEach { directory ->
            jobs[directory] =
                scope.launch {
                    combine(
                        permissionLiveStore.observePermissions(directory),
                        questionLiveStore.observeQuestions(directory),
                    ) { permissions, questions ->
                        permissions.map { it.sessionId } + questions.map { it.sessionId }
                    }.collect { ids ->
                        idsByDirectory[directory] = ids.toSet()
                        publish(directory)
                    }
                }
        }
        if (jobs.isNotEmpty() && ancestryJob == null) {
            ancestryJob = scope.launch { ancestryChanges.collect { publish(null) } }
        } else if (jobs.isEmpty()) {
            ancestryJob?.cancel()
            ancestryJob = null
        }
        if (stopped.isNotEmpty()) publish(null)
    }

    /** Server switch or sign-out: nothing is watched and no row Needs input. */
    fun stop() = track(emptySet())

    private fun publish(directory: String?) {
        val roots = HomeNeedsInput.roots(idsByDirectory.values.flatten(), rootOf)
        if (directory != null && roots.unresolvedIds.isNotEmpty()) {
            requestRoots(roots.unresolvedIds.filter { it in idsByDirectory[directory].orEmpty() }, directory)
        }
        if (roots.rootIds == published) return
        published = roots.rootIds
        onChange(published)
    }
}
