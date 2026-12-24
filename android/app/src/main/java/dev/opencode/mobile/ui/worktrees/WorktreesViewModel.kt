package dev.opencode.mobile.ui.worktrees

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.opencode.mobile.domain.connection.ServerProtocol
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.home.HomeProject
import dev.opencode.mobile.domain.home.HomeWorktree
import dev.opencode.mobile.domain.home.HomeWorktreeRequest
import dev.opencode.mobile.domain.home.HomeWorktreesFeed
import dev.opencode.mobile.domain.home.HomeWorktreesSnapshot
import dev.opencode.mobile.domain.home.worktreePathKey
import dev.opencode.mobile.domain.session.SessionRepository
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.domain.worktree.RemoveWorktreeRequest
import dev.opencode.mobile.domain.worktree.WorktreeCreateScope
import dev.opencode.mobile.domain.worktree.WorktreeRemoveError
import dev.opencode.mobile.domain.worktree.WorktreeRepository
import dev.opencode.mobile.domain.worktree.worktreeLogCause
import dev.opencode.mobile.network.ActiveConnectionManager
import dev.opencode.mobile.ui.worktree.NewWorktreeAvailability
import dev.opencode.mobile.ui.worktree.WorktreeCreateForm
import dev.opencode.mobile.ui.worktree.WorktreeCreateFormState
import dev.opencode.mobile.ui.worktree.WorktreeCreateOrigin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One worktree row: never the main checkout. */
data class WorktreeRowUi(
    val projectKey: String,
    val directory: String,
    /** Branch, else folder name. */
    val name: String,
    val isRunning: Boolean,
    /** Uncommitted changes the server reported; null until known or when it could not tell. */
    val changeCount: Int?,
    val isRemoving: Boolean,
)

/** A project group: the project (its main checkout), its worktrees, then "New worktree…". */
data class WorktreesGroupUi(
    val projectKey: String,
    val displayName: String,
    /** Added path that colours the project badge. */
    val primaryPath: String,
    val mainCheckout: String,
    val worktrees: List<WorktreeRowUi>,
    /** The group's "New worktree…" row; a disabled one says why. */
    val newWorktree: NewWorktreeAvailability = NewWorktreeAvailability(false),
)

/** Bottom sheet of a worktree's actions. */
data class WorktreeActionsUi(
    val projectKey: String,
    val directory: String,
    val name: String,
    val projectName: String,
    /** Home shows worktrees, so its scope picker can select this one. */
    val canShowOnHome: Boolean,
)

sealed interface WorktreeRemoveDialogUi {
    val name: String

    /**
     * Remove, or Remove anyway when uncommitted work may be lost: [changeCount] changes,
     * [changesUnknown] (the server refused without force and gave no count), or
     * [changesUnchecked] (the change count could not be read, so the screen cannot say).
     */
    data class Confirm(
        val directory: String,
        override val name: String,
        val changeCount: Int?,
        val changesUnknown: Boolean,
        /** Home lists a session here; the dialog says sessions stay, without a count (#981). */
        val hasSessions: Boolean,
        val changesUnchecked: Boolean = false,
    ) : WorktreeRemoveDialogUi {
        /** Known to lose changes, so a v2 remove forces. */
        val losesChanges: Boolean
            get() = changesUnknown || (changeCount ?: 0) > 0

        /** Remove anyway rather than Remove. */
        val warnsAboutChanges: Boolean
            get() = losesChanges || changesUnchecked
    }

    /** A session runs in the worktree: stop it first. */
    data class Blocked(
        override val name: String,
        val sessionId: String,
        val sessionTitle: String,
        val sessionDirectory: String,
    ) : WorktreeRemoveDialogUi
}

sealed interface WorktreesSnackbarUi {
    val id: Long

    data class Removed(
        val name: String,
        override val id: Long = System.nanoTime(),
    ) : WorktreesSnackbarUi

    /** [message] is the server's own words; null when the server could not be reached. */
    data class Failed(
        val name: String,
        val directory: String,
        /** Null when the server could not be reached. */
        val message: UiText?,
        override val id: Long = System.nanoTime(),
    ) : WorktreesSnackbarUi
}

data class WorktreesUiState(
    val groups: List<WorktreesGroupUi> = emptyList(),
    val actions: WorktreeActionsUi? = null,
    val dialog: WorktreeRemoveDialogUi? = null,
    val snackbar: WorktreesSnackbarUi? = null,
    /** The New worktree form in its bottom sheet; null while closed. */
    val createForm: WorktreeCreateFormState? = null,
    /** The About worktrees sheet. */
    val aboutVisible: Boolean = false,
) {
    val worktreeCount: Int
        get() = groups.sumOf { it.worktrees.size }

    val projectCount: Int
        get() = groups.size
}

sealed interface WorktreesEvent {
    /** Back to Home, which already has the request. */
    data object Close : WorktreesEvent

    data class OpenSession(
        val sessionId: String,
        val title: String,
        val directory: String,
    ) : WorktreesEvent
}

/**
 * Worktrees screen: every worktree of Home's projects, its sessions and uncommitted changes, and
 * creating and removing one. Projects and sessions come from Home through [HomeWorktreesFeed];
 * Show sessions, New session, a finished create and a finished remove go back to Home the same way.
 */
@HiltViewModel
class WorktreesViewModel
    internal constructor(
        private val feed: HomeWorktreesFeed,
        private val worktreeRepository: WorktreeRepository,
        private val sessionRepository: SessionRepository,
        /** Where a create runs: it finishes, and Home lists it, after this screen closes. */
        createScope: WorktreeCreateScope,
        /** The Connection Profile the app is on; a create belongs to the one it started on. */
        private val profileId: () -> String?,
        /** The connected server's protocol, which decides the New worktree form's branch and base rows. */
        private val protocolHint: () -> ServerProtocol,
    ) : ViewModel() {
        @Inject
        constructor(
            feed: HomeWorktreesFeed,
            worktreeRepository: WorktreeRepository,
            sessionRepository: SessionRepository,
            createScope: WorktreeCreateScope,
            activeConnectionManager: ActiveConnectionManager,
        ) : this(
            feed,
            worktreeRepository,
            sessionRepository,
            createScope,
            { activeConnectionManager.currentProfile()?.id },
            { activeConnectionManager.protocolHint() },
        )

        private val _state = MutableStateFlow(WorktreesUiState())
        val state: StateFlow<WorktreesUiState> = _state.asStateFlow()

        private val _events = Channel<WorktreesEvent>(Channel.BUFFERED)
        val events: Flow<WorktreesEvent> = _events.receiveAsFlow()

        /** Home shows worktrees; false hides Show sessions on Home. */
        var homeShowsWorktrees: Boolean = true

        private var snapshot = HomeWorktreesSnapshot()
        private val changeCounts = mutableMapOf<String, Int?>()

        /** One load per worktree Home lists. */
        private val changeLoads = mutableMapOf<String, Job>()
        private val removing = mutableSetOf<String>()

        /** Removed here; hidden until Home's list no longer has them. */
        private val removed = mutableSetOf<String>()

        /**
         * The New worktree form: it creates in place and stays on this screen. Home lists the
         * project again once the server has the checkout, which is what adds the row here.
         */
        private val createForm =
            WorktreeCreateForm(
                repository = worktreeRepository,
                scope = viewModelScope,
                onCreated = { _, _ -> },
                onFailed = { _, request, error ->
                    DiagnosticLog.warning(
                        DiagnosticLogArea.Session,
                        "worktree create failed project=${request.projectId} cause=${worktreeLogCause(error)}",
                    )
                },
                onCancelled = { _, request ->
                    DiagnosticLog.info(DiagnosticLogArea.Session, "worktree create cancelled project=${request.projectId}")
                },
                createScope = createScope.coroutineScope,
            )

        init {
            viewModelScope.launch {
                createForm.state.collect { form ->
                    _state.update { it.copy(createForm = form?.takeIf { open -> open.origin is WorktreeCreateOrigin.Worktrees }) }
                }
            }
            viewModelScope.launch {
                // A v1 server without the worktree route disables every "New worktree…" row.
                worktreeRepository.canCreate.collect { publish() }
            }
            viewModelScope.launch {
                feed.snapshot.collect { next ->
                    // Another server or a disconnect: an open form does not apply.
                    if (next.projects.isEmpty()) createForm.dismiss()
                    snapshot = next
                    loadChangeCounts()
                    publish()
                }
            }
        }

        fun openActions(directory: String) {
            val (project, worktree) = find(directory) ?: return
            _state.update {
                it.copy(
                    actions =
                        WorktreeActionsUi(
                            projectKey = project.key,
                            directory = worktree.directory,
                            name = worktree.folderName,
                            projectName = project.displayName,
                            canShowOnHome = homeShowsWorktrees,
                        ),
                )
            }
        }

        fun dismissActions() {
            _state.update { it.copy(actions = null) }
        }

        fun openAbout() {
            _state.update { it.copy(aboutVisible = true) }
        }

        fun dismissAbout() {
            _state.update { it.copy(aboutVisible = false) }
        }

        /** "New worktree…" of project [projectKey]: the form, made from the project's main checkout. */
        fun openCreate(projectKey: String) {
            val project = snapshot.projects.firstOrNull { it.key == projectKey }
            if (project == null || !newWorktreeAvailability(project).enabled) {
                DiagnosticLog.info(DiagnosticLogArea.Session, "worktree create skipped reason=unavailable")
                return
            }
            val source = project.mainCheckoutDirectory
            createForm.open(
                origin = WorktreeCreateOrigin.Worktrees(project.key),
                protocol = protocolHint(),
                projectId = project.projectId,
                sourceDirectory = source,
                sourceBranch = project.worktree(source)?.branch,
            )
        }

        fun updateCreateName(name: String) = createForm.updateName(name)

        fun showCreateBasePicker() = createForm.showBasePicker()

        fun hideCreateBasePicker() = createForm.hideBasePicker()

        fun selectCreateBase(ref: String?) = createForm.selectBase(ref)

        fun submitCreate() {
            val form = createForm.state.value ?: return
            if (form.canSubmit) {
                DiagnosticLog.info(DiagnosticLogArea.Session, "worktree create start project=${form.projectId}")
            }
            val startedOn = profileId()
            createForm.submit(
                onInventoryChanged = { _, request ->
                    DiagnosticLog.info(DiagnosticLogArea.Session, "worktree create success project=${request.projectId}")
                    // After a server switch Home shows another server, which does not have this worktree.
                    if (profileId() == startedOn) feed.send(HomeWorktreeRequest.Created(request.sourceDirectory))
                },
            )
        }

        /** The sheet closed. A create in flight still finishes on the server, and still lists. */
        fun dismissCreate() = createForm.dismiss()

        fun showOnHome(directory: String) {
            val (project, worktree) = find(directory) ?: return
            dismissActions()
            feed.send(HomeWorktreeRequest.ShowSessions(project.key, worktree.directory))
            _events.trySend(WorktreesEvent.Close)
        }

        fun newSessionHere(directory: String) {
            val (_, worktree) = find(directory) ?: return
            dismissActions()
            feed.send(HomeWorktreeRequest.NewSession(worktree.directory))
            _events.trySend(WorktreesEvent.Close)
        }

        /** Remove worktree…: a running session blocks it; otherwise confirm. */
        fun requestRemove(directory: String) {
            val (_, worktree) = find(directory) ?: return
            dismissActions()
            val sessions = snapshot.sessionsIn(worktree.directory)
            val name = worktree.folderName
            val running = sessions.firstOrNull { it.isRunning }
            val dialog =
                if (running != null) {
                    WorktreeRemoveDialogUi.Blocked(name, running.id, running.title, running.directory)
                } else {
                    WorktreeRemoveDialogUi.Confirm(
                        directory = worktree.directory,
                        name = name,
                        changeCount = changeCounts[worktree.directory],
                        changesUnknown = false,
                        hasSessions = sessions.isNotEmpty(),
                        // Still loading or failed. v1 removes with force, so say it rather than act clean.
                        changesUnchecked = changeCounts[worktree.directory] == null,
                    )
                }
            _state.update { it.copy(dialog = dialog) }
        }

        fun dismissDialog() {
            _state.update { it.copy(dialog = null) }
        }

        fun confirmRemove() {
            val dialog = _state.value.dialog as? WorktreeRemoveDialogUi.Confirm ?: return
            _state.update { it.copy(dialog = null) }
            remove(dialog.directory, force = dialog.losesChanges)
        }

        fun showRunningSession() {
            val dialog = _state.value.dialog as? WorktreeRemoveDialogUi.Blocked ?: return
            _state.update { it.copy(dialog = null) }
            _events.trySend(WorktreesEvent.OpenSession(dialog.sessionId, dialog.sessionTitle, dialog.sessionDirectory))
        }

        /** Retry from the failure snackbar: the same remove, after the same confirmation. */
        fun retry(directory: String) {
            _state.update { it.copy(snackbar = null) }
            requestRemove(directory)
        }

        fun snackbarShown(id: Long) {
            _state.update { if (it.snackbar?.id == id) it.copy(snackbar = null) else it }
        }

        private fun remove(
            directory: String,
            force: Boolean,
        ) {
            val (project, worktree) = find(directory) ?: return
            if (!removing.add(worktree.directory)) return
            val name = worktree.folderName
            publish()
            viewModelScope.launch {
                val outcome =
                    try {
                        worktreeRepository.remove(
                            RemoveWorktreeRequest(
                                projectId = project.projectId,
                                projectDirectory = project.mainCheckoutDirectory,
                                directory = worktree.directory,
                                force = force,
                            ),
                        )
                        null
                    } catch (cancellation: CancellationException) {
                        removing.remove(worktree.directory)
                        throw cancellation
                    } catch (error: WorktreeRemoveError) {
                        error
                    }
                removing.remove(worktree.directory)
                when (outcome) {
                    null -> {
                        removed += worktree.directory
                        feed.send(HomeWorktreeRequest.Removed(project.key, worktree.directory))
                        _state.update { it.copy(snackbar = WorktreesSnackbarUi.Removed(name)) }
                    }
                    is WorktreeRemoveError.ForceRequired -> {
                        // The count was unknown or stale: say changes will be lost, then force.
                        val knownChanges = changeCounts[worktree.directory]?.takeIf { count -> count > 0 }
                        changeCounts[worktree.directory] = null
                        _state.update {
                            it.copy(
                                dialog =
                                    WorktreeRemoveDialogUi.Confirm(
                                        directory = worktree.directory,
                                        name = name,
                                        changeCount = knownChanges,
                                        changesUnknown = true,
                                        hasSessions = snapshot.sessionsIn(worktree.directory).isNotEmpty(),
                                    ),
                            )
                        }
                    }
                    else -> {
                        DiagnosticLog.warning(
                            DiagnosticLogArea.Session,
                            "worktree remove failed project=${project.projectId.orEmpty()} cause=${worktreeLogCause(outcome)}",
                        )
                        val message = outcome.text.takeUnless { outcome is WorktreeRemoveError.Unreachable }
                        _state.update {
                            it.copy(snackbar = WorktreesSnackbarUi.Failed(name, worktree.directory, message))
                        }
                    }
                }
                publish()
            }
        }

        private fun loadChangeCounts() {
            val listed =
                snapshot.projects
                    .flatMap { project -> snapshot.removableWorktrees(project) }
                    .mapTo(LinkedHashSet()) { it.directory }
            // A worktree that left the list takes its count along: a later one at its path is new.
            for (directory in changeLoads.keys - listed) {
                changeLoads.remove(directory)?.cancel()
                changeCounts.remove(directory)
            }
            for (directory in listed - changeLoads.keys) {
                changeLoads[directory] =
                    viewModelScope.launch {
                        val count =
                            try {
                                sessionRepository.getVcsStatus(directory).size
                            } catch (cancellation: CancellationException) {
                                throw cancellation
                            } catch (_: Exception) {
                                null
                            }
                        changeCounts[directory] = count
                        publish()
                    }
            }
        }

        private fun newWorktreeAvailability(project: HomeProject): NewWorktreeAvailability =
            NewWorktreeAvailability.worktrees(
                isRepository = project.isRepository,
                projectId = project.projectId,
                serverCanCreate = worktreeRepository.canCreate.value,
            )

        private fun find(directory: String): Pair<HomeProject, HomeWorktree>? {
            val key = worktreePathKey(directory)
            for (project in snapshot.projects) {
                val worktree = snapshot.removableWorktrees(project).firstOrNull { worktreePathKey(it.directory) == key } ?: continue
                return project to worktree
            }
            return null
        }

        private fun publish() {
            // Home lists the project again after a remove; until then the row stays hidden here.
            removed.retainAll { directory -> find(directory) != null }
            val groups =
                snapshot.projects.filter { it.isRepository }.map { project ->
                    WorktreesGroupUi(
                        projectKey = project.key,
                        displayName = project.displayName,
                        primaryPath = project.primaryPath,
                        mainCheckout = project.mainCheckoutDirectory,
                        worktrees =
                            snapshot
                                .removableWorktrees(project)
                                .filter { it.directory !in removed }
                                .map { worktree ->
                                    val sessions = snapshot.sessionsIn(worktree.directory)
                                    WorktreeRowUi(
                                        projectKey = project.key,
                                        directory = worktree.directory,
                                        name = worktree.folderName,
                                        isRunning = sessions.any { it.isRunning },
                                        changeCount = changeCounts[worktree.directory],
                                        isRemoving = worktree.directory in removing,
                                    )
                                },
                        newWorktree = newWorktreeAvailability(project),
                    )
                }
            _state.update { it.copy(groups = groups) }
        }
    }
