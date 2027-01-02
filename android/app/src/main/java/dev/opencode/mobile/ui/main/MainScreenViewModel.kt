package dev.opencode.mobile.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.opencode.mobile.ProductAnalytics
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.connection.AddressCheck
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.connection.ConnectionProfileStore
import dev.opencode.mobile.domain.connection.ConnectionSessionCoordinator
import dev.opencode.mobile.domain.connection.ServerCapabilities
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.event.FixedLiveUpdates
import dev.opencode.mobile.domain.event.ForegroundEventStream
import dev.opencode.mobile.domain.event.IdleForegroundEventStream
import dev.opencode.mobile.domain.event.LiveUpdates
import dev.opencode.mobile.domain.event.SessionMovedUpdate
import dev.opencode.mobile.domain.filesystem.FilesystemRepository
import dev.opencode.mobile.domain.home.HomeNeedsInput
import dev.opencode.mobile.domain.home.HomeProject
import dev.opencode.mobile.domain.home.HomeProjectAdded
import dev.opencode.mobile.domain.home.HomeProjectsSnapshot
import dev.opencode.mobile.domain.home.HomeScope
import dev.opencode.mobile.domain.home.HomeWorktreeRequest
import dev.opencode.mobile.domain.home.HomeWorktreesFeed
import dev.opencode.mobile.domain.home.HomeWorktreesSnapshot
import dev.opencode.mobile.domain.home.InMemoryRecentsRemovalStore
import dev.opencode.mobile.domain.home.RecentsActiveReason
import dev.opencode.mobile.domain.home.RecentsPromoPolicy
import dev.opencode.mobile.domain.home.RecentsRemovalStore
import dev.opencode.mobile.domain.home.RecentsRemovalUndo
import dev.opencode.mobile.domain.live.IdlePermissionLiveStore
import dev.opencode.mobile.domain.live.IdleQuestionLiveStore
import dev.opencode.mobile.domain.live.PermissionLiveStore
import dev.opencode.mobile.domain.live.QuestionLiveStore
import dev.opencode.mobile.domain.live.SessionAncestry
import dev.opencode.mobile.domain.live.SessionListSnapshot
import dev.opencode.mobile.domain.live.SessionLiveStore
import dev.opencode.mobile.domain.live.SessionReadMarker
import dev.opencode.mobile.domain.live.SessionReadResult
import dev.opencode.mobile.domain.live.SessionReadTarget
import dev.opencode.mobile.domain.live.SessionReadyMarks
import dev.opencode.mobile.domain.live.SessionReadyStore
import dev.opencode.mobile.domain.live.SessionStatusLiveStore
import dev.opencode.mobile.domain.message.MessageRepository
import dev.opencode.mobile.domain.message.TranscriptPrefetcher
import dev.opencode.mobile.domain.preferences.HomeDisplayPreferences
import dev.opencode.mobile.domain.preferences.HomeStyle
import dev.opencode.mobile.domain.preferences.SupportPromptPreferences
import dev.opencode.mobile.domain.project.ProjectDomainAdapter
import dev.opencode.mobile.domain.project.ProjectRepository
import dev.opencode.mobile.domain.session.NewSessionDraftStart
import dev.opencode.mobile.domain.session.NewSessionDraftStore
import dev.opencode.mobile.domain.session.OptimisticSessionCreate
import dev.opencode.mobile.domain.session.Session
import dev.opencode.mobile.domain.session.SessionDomainAdapter
import dev.opencode.mobile.domain.session.SessionForkTitle
import dev.opencode.mobile.domain.session.SessionIdleOutcome
import dev.opencode.mobile.domain.session.SessionRepository
import dev.opencode.mobile.domain.session.SessionSummary
import dev.opencode.mobile.domain.sessioncache.SessionCache
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.domain.worktree.UnavailableWorktreeRepository
import dev.opencode.mobile.domain.worktree.WorktreeInventoryCache
import dev.opencode.mobile.domain.worktree.WorktreeRepository
import dev.opencode.mobile.network.ActiveConnectionManager
import dev.opencode.mobile.ui.archived.HomeArchivedMenu
import dev.opencode.mobile.ui.archived.HomeArchivedMenuEntry
import dev.opencode.mobile.ui.components.OpenCodeSnackbarVariant
import dev.opencode.mobile.ui.components.SessionListSession
import dev.opencode.mobile.ui.components.canMarkAsRead
import dev.opencode.mobile.ui.components.recentsFacts
import dev.opencode.mobile.ui.components.visibleForFilter
import dev.opencode.mobile.ui.main.region.HomeNeedsInputSource
import dev.opencode.mobile.ui.main.region.HomeProjectList
import dev.opencode.mobile.ui.main.region.HomeRecents
import dev.opencode.mobile.ui.main.region.RecentsRestoreTrigger
import dev.opencode.mobile.ui.main.region.HomeServers
import dev.opencode.mobile.ui.main.region.HomeSessionActions
import dev.opencode.mobile.ui.main.region.HomeWorktrees
import dev.opencode.mobile.ui.sessionchat.SessionConnectionStatus
import dev.opencode.mobile.ui.sessionchat.toSessionConnectionStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainScreenViewModel
    @Inject
    constructor(
        projectRepository: ProjectRepository,
        filesystemRepository: FilesystemRepository,
        sessionRepository: SessionRepository,
        messageRepository: MessageRepository,
        private val connectionProfileStore: ConnectionProfileStore,
        sessionDomainAdapter: SessionDomainAdapter,
        sessionLiveStore: SessionLiveStore,
        sessionStatusLiveStore: SessionStatusLiveStore,
        sessionReadyStore: SessionReadyStore,
        private val activeConnectionManager: ActiveConnectionManager,
        private val connectionSessionCoordinator: ConnectionSessionCoordinator,
        sessionCache: SessionCache,
        sessionAncestry: SessionAncestry,
        liveUpdates: LiveUpdates = FixedLiveUpdates(),
        worktreeRepository: WorktreeRepository = UnavailableWorktreeRepository,
        private val foregroundEventStream: ForegroundEventStream = IdleForegroundEventStream,
        projectFirstLoadTiming: ProjectFirstLoadTiming = ProjectFirstLoadTiming(),
        homeProjectsSnapshot: HomeProjectsSnapshot = HomeProjectsSnapshot(),
        worktreeInventoryCache: WorktreeInventoryCache = WorktreeInventoryCache(),
        homeWorktreesFeed: HomeWorktreesFeed = HomeWorktreesFeed(),
        newSessionDraftStore: NewSessionDraftStore = NewSessionDraftStore(),
        private val permissionLiveStore: PermissionLiveStore = IdlePermissionLiveStore,
        private val questionLiveStore: QuestionLiveStore = IdleQuestionLiveStore,
        recentsRemovalStore: RecentsRemovalStore = InMemoryRecentsRemovalStore(),
        transcriptPrefetcher: TranscriptPrefetcher? = null,
    ) : ViewModel() {
        /** Wall clock for the Recent window and removals; tests set their own. */
        internal var clock: () -> Long = System::currentTimeMillis

        private val _uiState =
            MutableStateFlow(
                HomeUiState(
                    liveConnectionStatus =
                        liveUpdates.chrome.value.label
                            .toSessionConnectionStatus(),
                ),
            )

        /** Home's one immutable UI state; every region reports into it synchronously. */
        val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

        /** Builds Home rows off the main thread (#981); tests run it on their scheduler. */
        internal var homeRowsDispatcher: CoroutineDispatcher
            get() = projectList.homeRowsDispatcher
            set(value) {
                projectList.homeRowsDispatcher = value
            }
        private val sessionActionsRegion =
            HomeSessionActions(
                sessionRepository = sessionRepository,
                messageRepository = messageRepository,
                scope = viewModelScope,
                onLifecycleError = { message ->
                    setSnackbar(
                        HomeSnackbar(
                            text = message,
                            variant = OpenCodeSnackbarVariant.Error,
                        ),
                    )
                },
                onChange = { actions -> _uiState.update { it.copy(sessionActions = actions) } },
                // An archived or deleted session needs no removal entry (#1217).
                onSessionGone = { sessionId -> recentsRegion.forget(sessionId, RecentsRestoreTrigger.Gone) },
            )

        /** A switch's target once its cached rows painted, until the switch lands or fails. */
        private var paintedProfileId: String? = null

        private val recentsRegion: HomeRecents =
            HomeRecents(
                store = recentsRemovalStore,
                // The server whose rows Home shows: a switch's target from its first paint, before it binds.
                profileId = { paintedProfileId ?: currentProfileId() },
                now = { clock() },
                onChange = { removed ->
                    _uiState.update { state ->
                        if (state.recents.removedIds == removed) state else state.copy(recents = state.recents.copy(removedIds = removed))
                    }
                },
            )

        private val needsInputSource: HomeNeedsInputSource =
            HomeNeedsInputSource(
                permissionLiveStore = permissionLiveStore,
                questionLiveStore = questionLiveStore,
                scope = viewModelScope,
                rootOf = sessionAncestry::rootOf,
                requestRoots = { ids, directory -> sessionAncestry.requestRoots(ids, directory) },
                ancestryChanges = sessionAncestry.changes,
                onChange = { ids ->
                    _uiState.update { it.copy(recents = it.recents.copy(needsInputIds = ids)) }
                },
            )

        /** Mark as read on Home, through the active server's read path. */
        private val readMarker =
            SessionReadMarker(
                sessionRepository = sessionRepository,
                sessionLiveStore = sessionLiveStore,
                sessionReadyStore = sessionReadyStore,
                capabilities = { activeConnectionManager.currentCapabilities() },
            )

        /** Mark as read requests in flight; a profile switch or clear cancels them. */
        private val markReadJobs = mutableSetOf<Job>()

        private val archivedMenuRegion =
            HomeArchivedMenu(
                sessionRepository = sessionRepository,
                projects = homeProjectsSnapshot.projects,
                scope = viewModelScope,
                supported = { activeConnectionManager.currentCapabilities().supportsArchivedSessions },
                onChange = { entry -> _uiState.update { it.copy(archivedMenu = entry) } },
            )

        fun refreshArchivedMenu(
            scopeId: String,
            worktreesEnabled: Boolean,
        ) = archivedMenuRegion.refresh(scopeId, worktreesEnabled)

        private val serversRegion: HomeServers =
            HomeServers(
                connectionProfileStore = connectionProfileStore,
                connectionSessionCoordinator = connectionSessionCoordinator,
                currentProfile = { activeConnectionManager.currentProfile() },
                scope = viewModelScope,
                onSwitchStarted = { target, generation, showTarget ->
                    // Drop the previous server's live updates immediately. Local projects paint next;
                    // the connection switch and session lists catch up in the background.
                    projectList.invalidateLoads()
                    projectList.stopLiveObservations()
                    needsInputSource.stop()
                    cancelMarkRead(reason = "switch")
                    DiagnosticLog.info(DiagnosticLogArea.Connection, "switch profile ui id=${target.id}")
                    val isCurrent = { serversRegion.isCurrent(generation, target.id) }
                    viewModelScope.launch {
                        var shown = false
                        // The title, the Recents removals and the cached rows change in one step.
                        val show = {
                            shown = true
                            paintedProfileId = target.id
                            recentsRegion.showProfile()
                            showTarget()
                        }
                        try {
                            projectList.paintSwitchedServer(
                                target.baseUrl,
                                target.id,
                                isCurrent,
                                serverReadState =
                                    target.serverProtocol?.let { ServerCapabilities.forProtocol(it).supportsSessionViewed } == true,
                                beforePaint = show,
                            )
                        } finally {
                            // A paint that stopped early still moves the title while the switch is current.
                            if (!shown && isCurrent()) show()
                        }
                    }
                },
                onSwitchAbandoned = ::abandonSwitch,
                onChange = { chrome -> _uiState.update { it.copy(servers = chrome) } },
            )

        private val serverBaseUrl: String
            get() = activeConnectionManager.current()?.baseUrl.orEmpty()
        private val worktreesRegion: HomeWorktrees =
            HomeWorktrees(
                worktreeRepository = worktreeRepository,
                projectRepository = projectRepository,
                sessionRepository = sessionRepository,
                sessionCache = sessionCache,
                worktreeInventoryCache = worktreeInventoryCache,
                homeWorktreesFeed = homeWorktreesFeed,
                homeProjectsSnapshot = homeProjectsSnapshot,
                scope = viewModelScope,
                serverBaseUrl = { serverBaseUrl },
                projects = { projectList.projects() },
                observedWorktrees = { projectList.observedWorktrees },
                observing = { projectList.observing },
                observeRows = { directory -> projectList.observeHomeRows(directory) },
                recordMoreSessions = { directory, snapshot -> projectList.recordMoreSessions(directory, snapshot) },
                dropMoreSessions = { stopped -> projectList.dropMoreSessions(stopped) },
                onIndexChanged = { next ->
                    projectList.updateContent { state ->
                        if (state is MainScreenUiState.Loaded) state.copy(home = next) else state
                    }
                },
            )

        private val projectList: HomeProjectList =
            HomeProjectList(
                projectRepository = projectRepository,
                sessionRepository = sessionRepository,
                connectionProfileStore = connectionProfileStore,
                sessionCache = sessionCache,
                newSessionDraftStore = newSessionDraftStore,
                sessionLiveStore = sessionLiveStore,
                sessionStatusLiveStore = sessionStatusLiveStore,
                sessionReadyStore = sessionReadyStore,
                sessionDomainAdapter = sessionDomainAdapter,
                sessionAncestry = sessionAncestry,
                foregroundEventStream = foregroundEventStream,
                projectFirstLoadTiming = projectFirstLoadTiming,
                homeWorktrees = worktreesRegion,
                scope = viewModelScope,
                supportsSessionViewed = ::supportsSessionViewed,
                serverBaseUrl = { serverBaseUrl },
                currentProfileId = ::currentProfileId,
                isConnected = { activeConnectionManager.current() != null },
                addressCheckRunning = {
                    connectionSessionCoordinator.addressCheck.value.state == AddressCheck.State.Running
                },
                switchPending = { serversRegion.pendingId != null },
                onProbed = archivedMenuRegion::recheck,
                now = { clock() },
                prefetch = { candidates -> transcriptPrefetcher?.offer(candidates) },
                onChange = { list ->
                    if (list.content is MainScreenUiState.Loaded) {
                        // A fresh install's first loaded Home lines the Recents promo up for the next launch.
                        HomeDisplayPreferences.noteHomeLoadedForRecentsPromo()
                    }
                    _uiState.update {
                        it.copy(
                            content = list.content,
                            paging = list.paging,
                            revealNewestToken = list.revealNewestToken,
                            pendingScopeRequest = list.pendingScopeRequest,
                        )
                    }
                },
            )

        /** Home's content; HomeProjectList owns it and every write goes through it. */
        private val content: MainScreenUiState
            get() = projectList.content

        // Title fields report one edit per dialog appearance instead of per keystroke.
        private var renameDraftEditReported = false
        private var forkDraftEditReported = false

        private val addProjectRegion: AddProjectFlow =
            AddProjectFlow(
                filesystemRepository = filesystemRepository,
                projectRepository = projectRepository,
                connectionProfileStore = connectionProfileStore,
                scope = viewModelScope,
                serverBaseUrl = { serverBaseUrl },
                addedProjectIds = { added ->
                    added
                        .mapNotNull { path -> worktreesRegion.index.resolutions[path]?.takeIf { it.isMergeable }?.projectId }
                        .toSet()
                },
                onSheetChanged = ::publishAddProjectSheet,
            )

        init {
            refresh()
            viewModelScope.launch {
                // Recents (#1217): removals come back or expire, and Needs input follows the rows.
                _uiState
                    .map { it.content to it.recents.needsInputIds }
                    .distinctUntilChanged()
                    .collect { (content, needsInputIds) -> onHomeRowsChanged(content, needsInputIds) }
            }
            viewModelScope.launch {
                // Session Chat reads the session's project and worktrees from here.
                worktreesRegion.publishProjects(_uiState.map { (it.content as? MainScreenUiState.Loaded)?.projects.orEmpty() })
            }
            viewModelScope.launch {
                // A checkout created in Session Chat (Move to worktree) lists here at once.
                worktreesRegion.followRefreshRequests()
            }
            viewModelScope.launch { worktreesRegion.followShownBranches() }
            viewModelScope.launch {
                // The Worktrees screen lists Home's projects and sessions and asks Home to act.
                worktreesRegion.publishWorktrees(
                    _uiState.map { (it.content as? MainScreenUiState.Loaded)?.worktreesSnapshot() ?: HomeWorktreesSnapshot() },
                )
            }
            viewModelScope.launch { homeWorktreesFeed.requests.collect(::onWorktreeRequest) }
            viewModelScope.launch {
                // A New session draft added a project from its own Add project sheet (#1021).
                homeProjectsSnapshot.projectAddedRequests.collect(::onProjectAddedElsewhere)
            }
            viewModelScope.launch { worktreesRegion.followRemoved() }
            viewModelScope.launch {
                connectionSessionCoordinator.profileSaved.collect {
                    val active = connectionProfileStore.activeProfile()
                    val pending = serversRegion.pendingId
                    if (pending != null && active?.id != pending) return@collect
                    // The switch's paint already reset and seeded this server's projects and worktrees.
                    val painted = pending != null && paintedProfileId == pending
                    cancelMarkRead(reason = "profile-saved")
                    serversRegion.completeSwitch()
                    // The bound server is the shown one now.
                    paintedProfileId = null
                    projectList.stopLiveObservations()
                    needsInputSource.stop()
                    // A switch already painted its projects; their skeletons stay until sessions arrive.
                    projectList.resetLoads(clearFirstLoads = pending == null)
                    // Resetting again would publish projects without their resolutions until the
                    // reload seeds them back: the scope stops matching and Recent shows empty.
                    if (!painted) worktreesRegion.reset()
                    refresh()
                }
            }
            viewModelScope.launch {
                connectionSessionCoordinator.addressCheck.collect { check ->
                    if (serversRegion.pendingId != null) return@collect
                    when (check.state) {
                        AddressCheck.State.Running -> Unit
                        AddressCheck.State.Moved -> {
                            projectList.clearProbeWait()
                            if (content is MainScreenUiState.Loaded) {
                                projectList.invalidateAll()
                            } else {
                                // Empty, unreachable, or still loading against the old address.
                                refresh()
                            }
                        }
                        AddressCheck.State.Kept ->
                            if (projectList.consumeProbeWait()) {
                                refresh()
                            }
                    }
                }
            }
            viewModelScope.launch {
                connectionSessionCoordinator.profileListChanged.collect { serversRegion.refreshChrome() }
            }
            viewModelScope.launch {
                connectionSessionCoordinator.profileCleared.collect {
                    cancelMarkRead(reason = "profile-cleared")
                    paintedProfileId = null
                    projectList.invalidateLoads()
                    projectList.stopLiveObservations()
                    needsInputSource.stop()
                    projectList.resetLoads()
                    worktreesRegion.reset()
                    projectList.replaceContent(MainScreenUiState.Disconnected)
                    serversRegion.clear()
                }
            }
            viewModelScope.launch {
                // Pure mapping of the live updates chrome; no network, so it runs while Home lives.
                liveUpdates.chrome.collect { chrome ->
                    _uiState.update { it.copy(liveConnectionStatus = chrome.label.toSessionConnectionStatus()) }
                }
            }
        }

        fun refresh() {
            moveRecentsClock()
            viewModelScope.launch {
                refreshSuspending()
            }
        }

        private suspend fun refreshSuspending() {
            serversRegion.refreshChrome()
            projectList.load()
        }

        fun showServersSheet() {
            serversRegion.showSheet()
        }

        fun dismissServersSheet() {
            serversRegion.dismissSheet()
        }

        fun switchProfile(id: String) {
            serversRegion.switchProfile(id)
        }

        /** A switch did not stick: reload Home and its title from the server that is actually active. */
        private fun abandonSwitch() {
            // Back to the bound server's removals before its rows repaint.
            paintedProfileId = null
            recentsRegion.showProfile()
            projectList.resetLoads()
            worktreesRegion.reset()
            refresh()
        }

        /** Soft reload for pull-to-refresh: keeps Loaded/Empty UI, no full-screen spinner. */
        fun pullToRefresh() {
            logAction(ProductAnalytics.Screen.HOME, ProductAnalytics.Action.HOME_PULL_TO_REFRESH)
            when (content) {
                is MainScreenUiState.Loaded,
                is MainScreenUiState.Empty,
                -> {
                    viewModelScope.launch {
                        if (_uiState.value.isRefreshing) return@launch
                        _uiState.update { it.copy(isRefreshing = true) }
                        moveRecentsClock()
                        // A stream backing off (e.g. after a rejected credential) retries now.
                        foregroundEventStream.onReconnectWake()
                        needsInputSource.directories.forEach { directory ->
                            permissionLiveStore.invalidate(directory)
                            questionLiveStore.invalidate(directory)
                        }
                        try {
                            val observed = projectList.observedWorktrees
                            if (observed.isNotEmpty()) worktreesRegion.reload(observed, refreshProjects = true)
                            projectList.invalidateAll()
                        } finally {
                            _uiState.update { it.copy(isRefreshing = false) }
                        }
                    }
                }
                else -> Unit
            }
        }

        fun retryProbe() {
            logAction(
                ProductAnalytics.Screen.HOME_PROBE_FAILED,
                ProductAnalytics.Action.HOME_RETRY_PROBE,
            )
            refresh()
        }

        fun requestEditConnection(onProfileReady: (ConnectionProfile?) -> Unit) {
            logAction(
                ProductAnalytics.Screen.HOME_PROBE_FAILED,
                ProductAnalytics.Action.HOME_EDIT_CONNECTION,
            )
            resolveActiveProfile(onProfileReady)
        }

        /** Servers sheet Re-pair: opens setup for the active server whose sign-in failed. */
        fun requestRepairServer(onProfileReady: (ConnectionProfile?) -> Unit) {
            resolveActiveProfile(onProfileReady)
        }

        private fun resolveActiveProfile(onProfileReady: (ConnectionProfile?) -> Unit) {
            activeConnectionManager.currentProfile()?.let { profile ->
                onProfileReady(profile)
                return
            }
            viewModelScope.launch {
                onProfileReady(connectionProfileStore.activeProfile())
            }
        }

        fun showAddProjectSheet() {
            logAction(ProductAnalytics.Screen.HOME, ProductAnalytics.Action.HOME_ADD_PROJECT)
            addProjectRegion.open()
        }

        fun dismissAddProjectSheet() {
            addProjectRegion.end()
            projectList.setSheet(null)
        }

        /** Typing in the path field: filters locally, and lists a new folder after a pause. */
        fun updateAddProjectField(text: String) = addProjectRegion.updateField(text)

        fun addProjectUp() = addProjectRegion.up()

        fun selectAddProjectRoot(path: String) = addProjectRegion.selectRoot(path)

        fun openAddProjectFolder(path: String) = addProjectRegion.openFolder(path)

        /** Return in the path field: opens the matching folder; never adds. */
        fun submitAddProjectField() = addProjectRegion.submitField()

        /** A browser row came on screen: queue its folder count and git check. */
        fun addProjectFolderRowAppeared(path: String) = addProjectRegion.rowAppeared(path)

        /** A browser row left the screen: drop its summary if it has not started. */
        fun addProjectFolderRowDisappeared(path: String) = addProjectRegion.rowDisappeared(path)

        fun selectAddProjectSuggestion(path: String) {
            addProjectRegion.suggestionToAdd(path)?.let(::addProject)
        }

        /** Replaces the suggestion sheet with the full-screen folder browser. */
        fun browseAddProjectFolders() = addProjectRegion.browseFolders()

        /** Back from the browser to the suggestion sheet at the server home. */
        fun closeAddProjectBrowser() = addProjectRegion.backFromBrowser()

        fun retryAddProjectListing() = addProjectRegion.retry()

        fun confirmAddProject() {
            addProjectRegion.confirmTarget()?.let(::addProject)
        }

        fun addProject(worktree: String) {
            viewModelScope.launch {
                var joined: HomeProject? = null
                val result =
                    addProjectRegion.add(worktree) { resolution ->
                        // A path of a repository already on Home joins that project as a worktree.
                        joined =
                            projectList.projects().firstOrNull { home ->
                                resolution.isMergeable && home.projectId == resolution.projectId
                            }
                        worktreesRegion.remember(worktree, resolution)
                    }
                when (result) {
                    AddProjectResult.AlreadyAdded -> {
                        dismissAddProjectSheet()
                        projectList.load(skipProbe = true)
                        projectList.requestScope(HomeScopeRequest(filterId = worktree, evenFromAll = false))
                        setSnackbar(HomeSnackbar(text = HomeText.alreadyOnHome(ProjectDomainAdapter.displayNameFromWorktree(worktree))))
                    }
                    is AddProjectResult.Added -> {
                        projectList.beginProjectLoad(worktree)
                        dismissAddProjectSheet()
                        projectList.load(skipProbe = true)
                        projectList.requestScope(HomeScopeRequest(filterId = worktree, evenFromAll = true))
                        joined?.let { project ->
                            setSnackbar(HomeSnackbar(text = HomeText.joinedProject(project.displayName)))
                        }
                    }
                    AddProjectResult.Failed -> Unit
                }
            }
        }

        /**
         * The draft's Add project sheet saved [added] to the Connection Profile (#1021): Home
         * lists it, and Session Chat reads the new project from the snapshot Home publishes.
         */
        private fun onProjectAddedElsewhere(added: HomeProjectAdded) {
            viewModelScope.launch {
                added.resolution?.let { resolution ->
                    worktreesRegion.remember(added.worktree, resolution)
                    projectList.beginProjectLoad(added.worktree)
                }
                projectList.load(skipProbe = true)
            }
        }

        /**
         * New session (#1004): opens the profile's draft (it wins), else a fresh one at [start].
         * Nothing is created on the server until the draft's first send.
         */
        fun openNewSession(start: NewSessionDraftStart) {
            logAction(ProductAnalytics.Screen.HOME, ProductAnalytics.Action.HOME_CREATE_SESSION)
            projectList.openNewSession(start)
        }

        /** New session in [directory] (the Worktrees screen): the draft keeps its text and runs there. */
        fun openNewSessionHere(directory: String) {
            logAction(ProductAnalytics.Screen.HOME, ProductAnalytics.Action.HOME_CREATE_SESSION)
            projectList.openNewSessionHere(directory)
        }

        private fun currentProfileId(): String = connectionSessionCoordinator.currentProfile()?.id.orEmpty()

        /** Takes the pending open [target] once; true only for the screen that should open it. */
        fun consumePendingOpenSession(target: SessionOpenTarget): Boolean = projectList.consumePendingOpenSession(target)

        fun consumePendingScopeRequest() {
            projectList.consumePendingScopeRequest()
        }

        /**
         * Failed first load of a newly added project: show loading again and refetch its sessions.
         * [scopeId] is an added path or a Home project key (every member path retries).
         */
        fun retryProjectLoad(scopeId: String) {
            logAction(ProductAnalytics.Screen.HOME, ProductAnalytics.Action.HOME_RETRY_PROJECT_LOAD)
            projectList.retryProjectLoad(scopeId)
        }

        fun markHomeHidden(nowEpochMs: Long = System.currentTimeMillis()) {
            projectList.markHidden(nowEpochMs)
        }

        fun onHomeRevealed(nowEpochMs: Long = System.currentTimeMillis()) {
            moveRecentsClock()
            projectList.onRevealed(nowEpochMs)
            // The Home style or Recent window may have changed in Settings.
            projectList.fillRecentWindow()
        }

        /**
         * Applies a new added-project order from the project picker. The order
         * shows immediately and persists to the Connection Profile; the dock,
         * home sections, and new-session picker all derive from it.
         */
        fun reorderProjects(projectIds: List<String>) {
            val worktrees = projectList.reorder(projectIds) ?: return
            logAction(ProductAnalytics.Screen.HOME_FILTER_PROJECT_PICKER, ProductAnalytics.Action.HOME_REORDER_PROJECTS)
            projectList.persistOrder(worktrees)
        }

        /** [projectId] is a Home project key or one of its added paths; removal takes every member path. */
        fun requestRemoveProject(projectId: String) {
            logAction(ProductAnalytics.Screen.HOME, ProductAnalytics.Action.HOME_REMOVE_PROJECT)
            projectList.requestRemove(projectId)
        }

        fun dismissProjectRemoval() {
            logAction(
                ProductAnalytics.Screen.HOME_REMOVE_PROJECT_CONFIRM,
                ProductAnalytics.Action.HOME_REMOVE_PROJECT_CANCEL,
            )
            projectList.clearPendingRemoval()
        }

        fun confirmRemoveProject() {
            val pending = projectList.pendingRemoval ?: return
            logAction(
                ProductAnalytics.Screen.HOME_REMOVE_PROJECT_CONFIRM,
                ProductAnalytics.Action.HOME_REMOVE_PROJECT_CONFIRM,
            )
            viewModelScope.launch {
                projectList.removeProject(pending)
                setSnackbar(HomeSnackbar(text = HomeText.removedProject(pending.displayName)))
            }
        }

        fun consumeProjectRemovalSnackbar() {
            if (_uiState.value.snackbar != null) {
                logAction(
                    ProductAnalytics.Screen.HOME,
                    ProductAnalytics.Action.HOME_DISMISS_REMOVAL_SNACKBAR,
                )
            }
            setSnackbar(null)
        }

        fun onSessionLongPress(
            sessionId: String,
            title: String,
            worktree: String,
        ) {
            logAction(
                ProductAnalytics.Screen.HOME,
                ProductAnalytics.Action.HOME_LONG_PRESS_SESSION,
            )
            val row = currentHomeRows().firstOrNull { it.id == sessionId }
            val recentsAction =
                when {
                    HomeDisplayPreferences.homeStyle != HomeStyle.Recents -> null
                    recentsRegion.isRemoved(sessionId) -> HomeRecentsSheetAction.ShowInRecents
                    // Search can show a session Home does not list; there is nothing to remove then.
                    row == null -> null
                    else -> HomeRecentsSheetAction.RemoveFromRecents
                }
            sessionActionsRegion.begin(
                sessionId = sessionId,
                title = title,
                worktree = worktree,
                canArchive = activeConnectionManager.currentCapabilities().supportsSessionArchive,
                recentsAction = recentsAction,
                // An active session stays in Recents: the entry shows, disabled, with the reason.
                recentsRemovalBlocked =
                    row?.recentsFacts()?.activeReason?.takeIf { recentsAction == HomeRecentsSheetAction.RemoveFromRecents },
                // Mark as read goes with the Recents entries; a read or active session has none.
                canMarkRead = recentsAction != null && row?.canMarkAsRead() == true,
            )
        }

        /** The sheet's Mark as read. */
        fun chooseMarkAsRead() {
            val target = sessionActionsRegion.takeMarkReadTarget() ?: return
            markAsRead(target.sessionId)
        }

        /**
         * Mark as read, from a short swipe on a Recent row, the sheet, or a screen reader: clears the
         * unread status of one finished session without opening it. The row stays in Recent while
         * it is inside the Recent window and leaves it otherwise. Undo where the server allows it.
         */
        fun markAsRead(sessionId: String) {
            val row = currentHomeRows().firstOrNull { it.id == sessionId }
            if (row == null || !row.canMarkAsRead()) {
                DiagnosticLog.info(
                    DiagnosticLogArea.Session,
                    "home markRead skipped source=single session=$sessionId reason=${if (row == null) "not-listed" else "not-unread"}",
                )
                return
            }
            markRead(listOf(row), source = "single")
        }

        /** A Recent row's swipe was pulled back without running an action. */
        fun recentsSwipeCancelled(sessionId: String) {
            DiagnosticLog.info(DiagnosticLogArea.Session, "home swipe cancelled session=$sessionId")
        }

        /** The Home menu's Mark all as read entry showed or hid. */
        fun markAllVisibilityChanged(visible: Boolean) {
            DiagnosticLog.info(DiagnosticLogArea.Session, "home markAllRead visible=${if (visible) 1 else 0}")
        }

        /**
         * Mark all as read from the Home menu: every finished, unread session of [scopeId] (an
         * active one keeps its status). Hidden sessions count too: hiding keeps them unread.
         */
        fun markAllAsRead(scopeId: String) {
            val rows = currentHomeRows().visibleForFilter(scopeId).filter { it.canMarkAsRead() }
            if (rows.isEmpty()) {
                DiagnosticLog.info(DiagnosticLogArea.Session, "home markRead skipped source=all reason=none-unread")
                return
            }
            markRead(rows, source = "all")
        }

        private fun markRead(
            rows: List<SessionListSession>,
            source: String,
        ) {
            // Mid-switch the rows can be the target's cached ones while the old server is bound.
            if (serversRegion.pendingId != null || paintedProfileId != null) {
                DiagnosticLog.info(DiagnosticLogArea.Session, "home markRead skipped source=$source reason=switch-pending")
                return
            }
            val profileId = currentProfileId()
            val targets = rows.map { SessionReadTarget(sessionId = it.id, idleAtEpochMs = it.finishedAtEpochMs) }
            DiagnosticLog.info(DiagnosticLogArea.Session, "home markRead start source=$source count=${targets.size}")
            val job =
                viewModelScope.launch {
                    val result =
                        try {
                            readMarker.markRead(targets, isCurrent = { currentProfileId() == profileId })
                        } catch (cancel: CancellationException) {
                            DiagnosticLog.info(DiagnosticLogArea.Session, "home markRead cancelled source=$source")
                            throw cancel
                        }
                    if (currentProfileId() != profileId) {
                        DiagnosticLog.info(DiagnosticLogArea.Session, "home markRead cancelled source=$source reason=other-profile")
                        return@launch
                    }
                    showMarkReadResult(result, source, requested = targets.size)
                }
            markReadJobs += job
            job.invokeOnCompletion { markReadJobs -= job }
        }

        private fun showMarkReadResult(
            result: SessionReadResult,
            source: String,
            requested: Int,
        ) {
            val counts =
                "source=$source requested=$requested marked=${result.markedIds.size} failed=${result.failedIds.size} " +
                    "undo=${result.undo?.records?.isNotEmpty() == true}"
            when {
                // Any failure wins: a success snackbar would hide sessions that stayed unread.
                result.failedIds.isNotEmpty() -> {
                    DiagnosticLog.info(DiagnosticLogArea.Session, "home markRead failed $counts")
                    setSnackbar(HomeSnackbar(text = HomeText.markReadFailed, variant = OpenCodeSnackbarVariant.Error))
                }
                result.markedIds.isNotEmpty() -> {
                    DiagnosticLog.info(DiagnosticLogArea.Session, "home markRead success $counts")
                    setSnackbar(
                        HomeSnackbar(
                            text = HomeText.markedRead(result.markedIds.size),
                            action = result.undo?.takeIf { it.records.isNotEmpty() }?.let(HomeSnackbarAction::UndoMarkRead),
                        ),
                    )
                }
                else -> DiagnosticLog.info(DiagnosticLogArea.Session, "home markRead skipped $counts reason=nothing-marked")
            }
        }

        /** Stops Mark as read requests listed for a server Home no longer shows. */
        private fun cancelMarkRead(reason: String) {
            if (markReadJobs.isEmpty()) return
            DiagnosticLog.info(DiagnosticLogArea.Session, "home markRead cancel count=${markReadJobs.size} reason=$reason")
            markReadJobs.toList().forEach { it.cancel() }
            markReadJobs.clear()
        }

        /** The sheet's Remove from Recents or Show in Recents (#1217). */
        fun chooseRecentsAction() {
            val state = sessionActionsRegion.state.value
            val action = state.recentsAction ?: return
            if (action == HomeRecentsSheetAction.RemoveFromRecents && state.recentsRemovalBlocked != null) return
            val target = sessionActionsRegion.takeRecentsTarget() ?: return
            when (action) {
                HomeRecentsSheetAction.RemoveFromRecents -> removeFromRecents(target.sessionId)
                HomeRecentsSheetAction.ShowInRecents -> recentsRegion.forget(target.sessionId, RecentsRestoreTrigger.Show)
            }
        }

        /**
         * Hide from Recents (#1217), from a long swipe or the sheet: local to this device and server,
         * at once, with Undo on the snackbar. The session keeps its unread status and stays in All
         * sessions. An active session (Running/Retrying or Needs input) stays in Recents; the swipe
         * and sheet already refuse it, so this is a no-op then.
         */
        fun removeFromRecents(sessionId: String) {
            // A row Home no longer lists (gone in a refresh) has nothing to remove or name.
            val row = currentHomeRows().firstOrNull { it.id == sessionId } ?: return
            if (row.recentsFacts().activeReason != null) return
            val undo = recentsRegion.remove(sessionId, updatedAtEpochMs = row.updatedAtEpochMs)
            setSnackbar(
                HomeSnackbar(
                    text = HomeText.hiddenFromRecents,
                    action = HomeSnackbarAction.UndoRecentsRemoval(undo),
                ),
            )
        }

        /** The snackbar's action was tapped. */
        fun onSnackbarAction(snackbarId: Long) {
            val snackbar = _uiState.value.snackbar?.takeIf { it.id == snackbarId } ?: return
            when (val action = snackbar.action) {
                is HomeSnackbarAction.UndoRecentsRemoval -> recentsRegion.undo(action.undo)
                is HomeSnackbarAction.UndoMarkRead -> {
                    val requested = action.marks.records.size
                    DiagnosticLog.info(DiagnosticLogArea.Session, "home markRead undo start count=$requested")
                    val restored = readMarker.undo(action.marks)
                    DiagnosticLog.info(
                        DiagnosticLogArea.Session,
                        if (restored > 0) {
                            "home markRead undo success requested=$requested restored=$restored"
                        } else {
                            "home markRead undo skipped requested=$requested reason=read-stands"
                        },
                    )
                }
                HomeSnackbarAction.UndoTryRecents -> HomeDisplayPreferences.updateHomeStyle(HomeStyle.TimeLadder)
                null -> Unit
            }
        }

        /**
         * Home is the visible, idle screen after it settled. Shows the Recents promo (#1238) once,
         * unless What's new had notes for this launch. Marked done the moment it shows.
         */
        fun onHomeIdleForRecentsPromo(whatsNewOfferedThisLaunch: Boolean) {
            if (_uiState.value.recentsPromoVisible) return
            val state = HomeDisplayPreferences.recentsPromo ?: return
            val show =
                RecentsPromoPolicy.shouldShow(
                    state = state,
                    pendingAtLaunch = HomeDisplayPreferences.recentsPromoPendingAtLaunch,
                    homeStyle = HomeDisplayPreferences.homeStyle,
                    listLoaded = content is MainScreenUiState.Loaded,
                    homeIdle = true,
                    whatsNewOfferedThisLaunch = whatsNewOfferedThisLaunch,
                )
            if (!show) return
            HomeDisplayPreferences.finishRecentsPromo()
            // Noted as it shows: closing it makes Home idle again, and Support us must still wait.
            SupportPromptPreferences.noteOtherSheet(clock())
            _uiState.update { it.copy(recentsPromoVisible = true) }
        }

        /** Try Recents: switch Home and offer Undo. */
        fun tryRecentsFromPromo() {
            _uiState.update { it.copy(recentsPromoVisible = false) }
            HomeDisplayPreferences.updateHomeStyle(HomeStyle.Recents)
            setSnackbar(
                HomeSnackbar(
                    text = UiText.resource(R.string.recents_promo_switched),
                    action = HomeSnackbarAction.UndoTryRecents,
                ),
            )
        }

        /** Not now, swipe down, or a tap outside. */
        fun dismissRecentsPromo() {
            _uiState.update { it.copy(recentsPromoVisible = false) }
        }

        /**
         * Home is the visible, idle screen after it settled, and the Recents promo had its turn.
         * Shows the Support us popup (#1430) once, a day after an update and after any other
         * one-time sheet. Marked done the moment it shows.
         */
        fun onHomeIdleForSupportPrompt(whatsNewOfferedThisLaunch: Boolean) {
            if (_uiState.value.supportPromptVisible) return
            val now = clock()
            if (whatsNewOfferedThisLaunch) {
                SupportPromptPreferences.noteOtherSheet(now)
            }
            if (!SupportPromptPreferences.shouldShow(listLoaded = content is MainScreenUiState.Loaded, nowMs = now)) return
            SupportPromptPreferences.finish()
            _uiState.update { it.copy(supportPromptVisible = true) }
            ProductAnalytics.logScreenView(
                screenId = ProductAnalytics.Screen.SUPPORT_PROMPT,
                presentation = ProductAnalytics.Presentation.SHEET,
            )
        }

        /** See how to help ([opensSupportUs]), or Maybe next time, swipe down and a tap outside. */
        fun closeSupportPrompt(opensSupportUs: Boolean) {
            if (!_uiState.value.supportPromptVisible) return
            _uiState.update { it.copy(supportPromptVisible = false) }
            ProductAnalytics.logUserAction(
                screenId = ProductAnalytics.Screen.SUPPORT_PROMPT,
                actionId =
                    if (opensSupportUs) {
                        ProductAnalytics.Action.SUPPORT_PROMPT_OPEN
                    } else {
                        ProductAnalytics.Action.SUPPORT_PROMPT_DISMISS
                    },
            )
        }

        /** Home opened [sessionId]; a session removed from Recents comes back (#1217). */
        fun onSessionOpened(sessionId: String) {
            recentsRegion.forget(sessionId, RecentsRestoreTrigger.Open)
        }

        /**
         * Moves the Recents clock (#1217): on refresh, foreground, a new list of rows, and the
         * list's reorder tick ([onRecentsReorderTick]). Membership and the Needs input watch read
         * the returned value, so they agree on which rows are inside the window.
         */
        private fun advanceRecentsClock(): Long {
            val now = clock()
            _uiState.update { it.copy(recents = it.recents.copy(clockEpochMs = now)) }
            return now
        }

        /** The Recents list applies a held reorder: membership is rebuilt with a fresh clock. */
        fun onRecentsReorderTick() {
            moveRecentsClock()
        }

        /** Moves the Recents clock and applies the return rules to the rows it lists. */
        private fun moveRecentsClock() {
            advanceRecentsClock()
            val loaded = content as? MainScreenUiState.Loaded ?: return
            val rows = loaded.homeSessions(HomeDisplayPreferences.showsWorktrees, _uiState.value.recents.needsInputIds)
            recentsRegion.reconcile(rows.map { it.recentsFacts() })
        }

        private fun currentHomeRows(): List<SessionListSession> {
            val loaded = content as? MainScreenUiState.Loaded ?: return emptyList()
            return loaded.homeSessions(HomeDisplayPreferences.showsWorktrees, _uiState.value.recents.needsInputIds)
        }

        /** Applies the Recents return rules to Home's rows and watches the directories that need it. */
        private fun onHomeRowsChanged(
            content: MainScreenUiState,
            needsInputIds: Set<String>,
        ) {
            val loaded = content as? MainScreenUiState.Loaded
            if (loaded == null) {
                if (content is MainScreenUiState.Disconnected || content is MainScreenUiState.Empty) needsInputSource.stop()
                return
            }
            val rows = loaded.homeSessions(HomeDisplayPreferences.showsWorktrees, needsInputIds)
            val facts = rows.map { it.recentsFacts() }
            // The list is rebuilt from these rows: one clock for membership and the watch window.
            val now = advanceRecentsClock()
            recentsRegion.reconcile(facts)
            needsInputSource.track(
                HomeNeedsInput.watchedDirectories(
                    rows = rows,
                    directory = { it.directory },
                    // Home rows carry the added path they are listed under as their subtitle.
                    projectFolder = { it.subtitle },
                    facts = { it.recentsFacts() },
                    windowHours = HomeDisplayPreferences.recentWindowHours,
                    nowEpochMs = now,
                ),
            )
        }

        /**
         * Dismissal from the sheet chrome. Action handlers hide the sheet themselves and keep the
         * target alive for the dialog they open.
         */
        fun dismissSessionActionsSheet() {
            logAction(
                ProductAnalytics.Screen.HOME_SESSION_ACTIONS,
                ProductAnalytics.Action.SESSION_ACTIONS_DISMISS,
            )
            sessionActionsRegion.dismissSheet()
        }

        fun chooseRename() {
            if (sessionActionsRegion.state.value.target == null) return
            logAction(
                ProductAnalytics.Screen.HOME_SESSION_ACTIONS,
                ProductAnalytics.Action.SESSION_ACTIONS_RENAME,
            )
            renameDraftEditReported = false
            sessionActionsRegion.chooseRename()
        }

        fun updateRenameDraft(text: String) {
            if (!renameDraftEditReported) {
                renameDraftEditReported = true
                logAction(
                    ProductAnalytics.Screen.HOME_RENAME_SESSION,
                    ProductAnalytics.Action.HOME_RENAME_EDIT_TITLE,
                )
            }
            sessionActionsRegion.updateRenameDraft(text)
        }

        fun cancelRename() {
            if (sessionActionsRegion.state.value.renameSubmitting) return
            logAction(
                ProductAnalytics.Screen.HOME_RENAME_SESSION,
                ProductAnalytics.Action.HOME_RENAME_CANCEL,
            )
            sessionActionsRegion.cancelRename()
        }

        fun confirmRename() {
            sessionActionsRegion.confirmRename { outcome ->
                logAction(
                    ProductAnalytics.Screen.HOME_RENAME_SESSION,
                    ProductAnalytics.Action.HOME_RENAME_SAVE,
                    mapOf(ProductAnalytics.Param.OUTCOME to outcome),
                )
            }
        }

        fun chooseFork() {
            val state = sessionActionsRegion.state.value
            if (state.target == null) return
            logAction(
                ProductAnalytics.Screen.HOME_SESSION_ACTIONS,
                ProductAnalytics.Action.SESSION_ACTIONS_FORK,
            )
            forkDraftEditReported = false
            sessionActionsRegion.chooseFork()
        }

        fun updateForkDraft(text: String) {
            if (!forkDraftEditReported) {
                forkDraftEditReported = true
                logAction(
                    ProductAnalytics.Screen.HOME_FORK_SESSION,
                    ProductAnalytics.Action.HOME_FORK_EDIT_TITLE,
                )
            }
            sessionActionsRegion.updateForkDraft(text)
        }

        fun cancelFork() {
            if (sessionActionsRegion.state.value.forkSubmitting) return
            logAction(
                ProductAnalytics.Screen.HOME_FORK_SESSION,
                ProductAnalytics.Action.HOME_FORK_CANCEL,
            )
            sessionActionsRegion.cancelFork()
        }

        fun confirmFork() {
            sessionActionsRegion.confirmFork { outcome ->
                logAction(
                    ProductAnalytics.Screen.HOME_FORK_SESSION,
                    ProductAnalytics.Action.HOME_FORK_CONFIRM,
                    mapOf(ProductAnalytics.Param.OUTCOME to outcome),
                )
            }
        }

        fun chooseForkOpen() {
            logAction(
                ProductAnalytics.Screen.HOME_FORK_RESULT,
                ProductAnalytics.Action.HOME_FORK_OPEN,
            )
            val target = sessionActionsRegion.takeForkedOpenTarget() ?: return
            projectList.openSession(target)
        }

        fun chooseForkStay() {
            logAction(
                ProductAnalytics.Screen.HOME_FORK_RESULT,
                ProductAnalytics.Action.HOME_FORK_STAY,
            )
            sessionActionsRegion.clearForkedOpenTarget()
        }

        fun chooseArchive() {
            val state = sessionActionsRegion.state.value
            if (state.target == null || !state.canArchive || state.lifecycleInFlight) return
            logAction(
                ProductAnalytics.Screen.HOME_SESSION_ACTIONS,
                ProductAnalytics.Action.SESSION_ACTIONS_ARCHIVE,
            )
            sessionActionsRegion.chooseArchive()
        }

        fun chooseDelete() {
            if (sessionActionsRegion.state.value.target == null) return
            logAction(
                ProductAnalytics.Screen.HOME_SESSION_ACTIONS,
                ProductAnalytics.Action.SESSION_ACTIONS_DELETE,
            )
            sessionActionsRegion.chooseDelete()
        }

        fun dismissDeleteConfirm() {
            if (sessionActionsRegion.state.value.lifecycleInFlight) return
            logAction(
                ProductAnalytics.Screen.HOME_DELETE_SESSION_CONFIRM,
                ProductAnalytics.Action.HOME_DELETE_CANCEL,
            )
            sessionActionsRegion.dismissDeleteConfirm()
        }

        fun confirmDelete() {
            val state = sessionActionsRegion.state.value
            if (state.target == null || state.lifecycleInFlight) return
            logAction(
                ProductAnalytics.Screen.HOME_DELETE_SESSION_CONFIRM,
                ProductAnalytics.Action.HOME_DELETE_CONFIRM,
            )
            sessionActionsRegion.confirmDelete()
        }

        private fun setSnackbar(snackbar: HomeSnackbar?) {
            _uiState.update { it.copy(snackbar = snackbar) }
        }

        private fun logAction(
            screenId: String,
            actionId: String,
            parameters: Map<String, String> = emptyMap(),
        ) {
            ProductAnalytics.logUserAction(
                screenId = screenId,
                actionId = actionId,
                parameters = parameters,
            )
        }

        private fun currentAddProjectSheet(): AddProjectSheetUi? =
            when (val state = content) {
                is MainScreenUiState.Empty -> state.addProjectSheet
                is MainScreenUiState.Loaded -> state.addProjectSheet
                else -> null
            }

        /** Patches the Add project sheet into Empty/Loaded; a content rebuild hides it until the next change. */
        private fun publishAddProjectSheet(sheet: AddProjectSheetUi) {
            projectList.setSheet(sheet)
        }

        private fun onWorktreeRequest(request: HomeWorktreeRequest) {
            when (request) {
                is HomeWorktreeRequest.ShowSessions ->
                    projectList.requestScope(
                        HomeScopeRequest(HomeScope.worktreeId(request.projectKey, request.directory), evenFromAll = true),
                    )
                is HomeWorktreeRequest.NewSession -> openNewSessionHere(request.directory)
                is HomeWorktreeRequest.Created -> worktreesRegion.refreshProjectWorktrees(request.directory)
                is HomeWorktreeRequest.Removed -> worktreesRegion.onWorktreeRemoved(request.directory)
            }
        }

        /** Whether a directory of [scopeId] in [moreSessionDirectories] has older sessions to load. */
        fun canLoadMoreSessions(
            moreSessionDirectories: Set<String>,
            scopeId: String,
            worktreesEnabled: Boolean = true,
        ): Boolean =
            projectList.canLoadMore(moreSessionDirectories, scopeId, worktreesEnabled)

        /** [directories] are what [source] on Home shows a branch for now; only those are looked up (#1124). */
        internal fun showBranches(
            source: HomeBranchLookups.Source,
            directories: List<String>,
        ) = worktreesRegion.showBranches(source, directories)

        /**
         * The Home list scrolled near its end in [scopeId]: every observed directory of that scope
         * whose window has more lists one more page. A no-op while a load-more runs or when no
         * directory there has more.
         */
        fun loadMoreSessions(
            scopeId: String,
            worktreesEnabled: Boolean = true,
        ) {
            projectList.loadMore(scopeId, worktreesEnabled)
        }

        private fun supportsSessionViewed(): Boolean = activeConnectionManager.currentCapabilities().supportsSessionViewed

    }

fun suggestedHomeForkTitle(currentTitle: String): String = SessionForkTitle.suggested(currentTitle)

/** Home's one UI state: the content mode plus the chrome that persists across modes. */
data class HomeUiState(
    val content: MainScreenUiState = MainScreenUiState.Probing,
    val recents: HomeRecentsUiState = HomeRecentsUiState(),
    val servers: HomeServersChrome = HomeServersChrome(),
    val liveConnectionStatus: SessionConnectionStatus,
    val isRefreshing: Boolean = false,
    val snackbar: HomeSnackbar? = null,
    val sessionActions: HomeSessionActionsUiState = HomeSessionActionsUiState(),
    /** Home menu's Archived sessions entry; null on servers that cannot restore archived sessions. */
    val archivedMenu: HomeArchivedMenuEntry? = null,
    val paging: HomeSessionPagingState = HomeSessionPagingState(),
    val revealNewestToken: Int = 0,
    val pendingScopeRequest: HomeScopeRequest? = null,
    /** The one-time sheet inviting the day-by-day Home to try Recents (#1238). */
    val recentsPromoVisible: Boolean = false,
    /** The one-time popup that leads to Support us (#1430). */
    val supportPromptVisible: Boolean = false,
)

/** Home's paging: which scope loads more now, and which observed directories have more. */
data class HomeSessionPagingState(
    val loadingMoreScopeId: String? = null,
    /**
     * Observed directories whose latest window says older sessions may follow. A window whose
     * refresh failed stays out until a refresh succeeds, so paging never retries in a loop.
     */
    val moreSessionDirectories: Set<String> = emptySet(),
)

/** One directory's live window and the Home rows built from it. */
internal data class HomeDirectoryRows(
    val snapshot: SessionListSnapshot,
    val summaries: List<SessionSummary>,
    /** Root of each busy sub-session; null until the server's status arrived. */
    val busyRoots: Map<String, String>? = null,
)

/** A Home snackbar; the screen resolves [text] when it shows it. */
data class HomeSnackbar(
    val text: UiText,
    val variant: OpenCodeSnackbarVariant = OpenCodeSnackbarVariant.Default,
    val id: Long = System.nanoTime(),
    /** Trailing button, such as Undo. */
    val action: HomeSnackbarAction? = null,
)

/** What a Home snackbar's button does. */
sealed interface HomeSnackbarAction {
    val label: UiText

    /** Puts a session removed from Recents back, in the Connection Profile it was removed in. */
    data class UndoRecentsRemoval(
        val undo: RecentsRemovalUndo,
    ) : HomeSnackbarAction {
        override val label: UiText get() = UiText.resource(R.string.recents_undo)
    }

    /** Makes sessions unread again after Mark as read; only v1's local read state can go back. */
    data class UndoMarkRead(
        val marks: SessionReadyMarks,
    ) : HomeSnackbarAction {
        override val label: UiText get() = UiText.resource(R.string.recents_undo)
    }

    /** Goes back to the day-by-day Home after Try Recents on the promo sheet. */
    data object UndoTryRecents : HomeSnackbarAction {
        override val label: UiText get() = UiText.resource(R.string.recents_undo)
    }
}

/**
 * Recents (#1217) state shared by both Home styles: removed session ids of the active Connection
 * Profile, root sessions that Need input, and the moment the Recent window ends at. The clock
 * moves when the list is rebuilt (new rows, refresh, foreground, the reorder tick), never on a
 * timer of its own, so rows do not leave Recent while nothing changes. Removal pruning uses the
 * same value.
 */
data class HomeRecentsUiState(
    val removedIds: Set<String> = emptySet(),
    val needsInputIds: Set<String> = emptySet(),
    val clockEpochMs: Long = 0L,
)

/** The session action sheet's Recents entry, shown in the Recents Home style. */
enum class HomeRecentsSheetAction {
    RemoveFromRecents,
    ShowInRecents,
}

data class HomeServersChrome(
    /** The active profile's name, verbatim, else "Sessions". */
    val title: UiText = UiText.resource(R.string.home_sessions_title),
    val isSwitcher: Boolean = false,
    val active: ConnectionProfile? = null,
    val others: List<ConnectionProfile> = emptyList(),
    val sheetVisible: Boolean = false,
)

sealed interface MainScreenUiState {
    data object Disconnected : MainScreenUiState

    data object Probing : MainScreenUiState

    data class ProbeFailed(
        val message: UiText,
    ) : MainScreenUiState

    data object Loading : MainScreenUiState

    data class Empty(
        val showAddProjectSheet: Boolean = false,
        val addProjectSheet: AddProjectSheetUi? = null,
        val projectSessionCreateError: UiText? = null,
    ) : MainScreenUiState

    data class Loaded(
        val sections: List<ProjectSectionUi>,
        val showAddProjectSheet: Boolean = false,
        val addProjectSheet: AddProjectSheetUi? = null,
        val pendingOpenSession: SessionOpenTarget? = null,
        val projectSessionCreateError: UiText? = null,
        val pendingProjectRemoval: ProjectRemovalUi? = null,
        /** Unfinished first loads of projects added this session, keyed by worktree. */
        val projectLoads: Map<String, ProjectFirstLoad> = emptyMap(),
        /** Projects, worktrees, and branches behind [sections]. */
        val home: HomeWorktreeIndex = HomeWorktreeIndex(),
    ) : MainScreenUiState {
        /** Home projects: added paths of one repository grouped, in added order. */
        val projects: List<HomeProject> = home.projects(sections.map { it.worktree })
    }
}

/**
 * One-shot request for Home to switch its project scope. [evenFromAll] also switches away from
 * "All" (a newly added project); otherwise "All" stays selected.
 */
data class HomeScopeRequest(
    val filterId: String,
    val evenFromAll: Boolean,
)

data class ProjectRemovalUi(
    val worktree: String,
    val displayName: String,
    /** Every added path of the project; all leave Home together. */
    val worktrees: List<String> = listOf(worktree),
)

data class HomeSessionActionTarget(
    val sessionId: String,
    val title: String,
    val worktree: String,
)

data class HomeSessionActionsUiState(
    val target: HomeSessionActionTarget? = null,
    val sheetVisible: Boolean = false,
    val canArchive: Boolean = true,
    val renameVisible: Boolean = false,
    val renameDraft: String = "",
    val renameSubmitting: Boolean = false,
    val renameError: UiText? = null,
    val forkVisible: Boolean = false,
    val forkDraft: String = "",
    val forkSubmitting: Boolean = false,
    val forkError: UiText? = null,
    /** Set when there is nothing to fork (no user message); disables confirm. */
    val forkBlockedMessage: UiText? = null,
    val forkResultVisible: Boolean = false,
    val forkedTitle: String = "",
    val deleteConfirmVisible: Boolean = false,
    val lifecycleInFlight: Boolean = false,
    /** Remove from Recents or Show in Recents; null outside the Recents style (#1217). */
    val recentsAction: HomeRecentsSheetAction? = null,
    /**
     * Set when Remove from Recents is shown disabled: the session runs or Needs input, and an
     * active session stays in Recents.
     */
    val recentsRemovalBlocked: RecentsActiveReason? = null,
    /** Mark as read shows: the session finished unread and is not active (Recents style). */
    val canMarkRead: Boolean = false,
) {
    val hasOpenDialog: Boolean
        get() = renameVisible || forkVisible || forkResultVisible || deleteConfirmVisible || lifecycleInFlight
}

data class ProjectSectionUi(
    val worktree: String,
    val displayName: String,
    val pathSubtitle: String,
    val allSessions: List<SessionSummary>,
    val loadError: String? = null,
    val sessionsFromCache: Boolean = false,
)

data class SessionOpenTarget(
    val sessionId: String,
    val title: String,
    val worktree: String,
    val optimisticNavigationInstanceId: String? = null,
)

/**
 * The New session draft, whose checkout is [worktree]: Session Chat opens at once and the server
 * session (and any new worktree) is created with the first send (#1004). Home's New session,
 * Ctrl+N (Home and Session Chat), `/new` and the Worktrees screen all open this.
 */
fun newSessionOpenTarget(worktree: String): SessionOpenTarget =
    SessionOpenTarget(
        sessionId = OptimisticSessionCreate.PLACEHOLDER_SESSION_ID,
        title = OptimisticSessionCreate.PLACEHOLDER_TITLE,
        worktree = worktree,
        optimisticNavigationInstanceId =
            java.util.UUID
                .randomUUID()
                .toString(),
    )

/** Home with [moved]'s session row in its new directory, so it regroups under that worktree. */
internal fun MainScreenUiState.Loaded.withSessionMoved(moved: SessionMovedUpdate): MainScreenUiState.Loaded {
    val patched =
        sections.map { section ->
            if (section.allSessions.none { it.id == moved.sessionId }) {
                section
            } else {
                section.copy(allSessions = section.allSessions.map { it.movedTo(moved) })
            }
        }
    return copy(sections = patched, home = home.copy(extraSessions = home.extraSessions.withSessionMoved(moved)))
}

internal fun Map<String, List<SessionSummary>>.withSessionMoved(moved: SessionMovedUpdate): Map<String, List<SessionSummary>> =
    mapValues { (_, sessions) ->
        if (sessions.none { it.id == moved.sessionId }) sessions else sessions.map { it.movedTo(moved) }
    }

private fun SessionSummary.movedTo(moved: SessionMovedUpdate): SessionSummary =
    if (id == moved.sessionId) copy(directory = moved.directory) else this

/** Unread finished-run outcome for Home; null when read or when the server has no read state. */
internal fun Session.homeUnreadOutcome(serverReadState: Boolean): SessionIdleOutcome? =
    if (serverReadState && isServerUnread) idleOutcome ?: SessionIdleOutcome.Succeeded else null
