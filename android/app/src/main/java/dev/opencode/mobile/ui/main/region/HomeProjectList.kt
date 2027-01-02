package dev.opencode.mobile.ui.main.region

import androidx.annotation.StringRes
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.connection.ConnectionProfileStore
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogCause
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogPath
import dev.opencode.mobile.domain.event.ForegroundEventStream
import dev.opencode.mobile.domain.event.SessionMovedUpdate
import dev.opencode.mobile.domain.event.isWorktreeUpdated
import dev.opencode.mobile.domain.event.namedProjectId
import dev.opencode.mobile.domain.event.sessionMoved
import dev.opencode.mobile.domain.filesystem.ServerPathPolicy
import dev.opencode.mobile.domain.home.HomeProject
import dev.opencode.mobile.domain.home.HomeScope
import dev.opencode.mobile.domain.home.RecentWindow
import dev.opencode.mobile.domain.live.HomeSessionPaging
import dev.opencode.mobile.domain.live.SessionAncestry
import dev.opencode.mobile.domain.live.SessionListSnapshot
import dev.opencode.mobile.domain.live.SessionLiveStore
import dev.opencode.mobile.domain.live.SessionReadyStore
import dev.opencode.mobile.domain.live.SessionStatusLiveStore
import dev.opencode.mobile.domain.message.PrefetchCandidate
import dev.opencode.mobile.domain.preferences.HomeDisplayPreferences
import dev.opencode.mobile.domain.preferences.HomeStyle
import dev.opencode.mobile.domain.project.ProjectDomainAdapter
import dev.opencode.mobile.domain.project.ProjectRepository
import dev.opencode.mobile.domain.project.ServerProbeError
import dev.opencode.mobile.domain.session.NewSessionDraftStart
import dev.opencode.mobile.domain.session.NewSessionDraftStore
import dev.opencode.mobile.domain.session.SessionActivityEntry
import dev.opencode.mobile.domain.session.SessionActivitySnapshot
import dev.opencode.mobile.domain.session.SessionActivitySource
import dev.opencode.mobile.domain.session.SessionBusyStatus
import dev.opencode.mobile.domain.session.SessionDomainAdapter
import dev.opencode.mobile.domain.session.SessionRepository
import dev.opencode.mobile.domain.session.SessionSummary
import dev.opencode.mobile.domain.session.activeSessions
import dev.opencode.mobile.domain.session.rootSessions
import dev.opencode.mobile.domain.sessioncache.SessionCache
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.ui.components.SessionListScrollPin
import dev.opencode.mobile.ui.main.AddProjectSheetUi
import dev.opencode.mobile.ui.main.HomeDirectoryRows
import dev.opencode.mobile.ui.main.HomeProjectFirstLoads
import dev.opencode.mobile.ui.main.HomeScopeRequest
import dev.opencode.mobile.ui.main.HomeSessionPagingState
import dev.opencode.mobile.ui.main.HomeSessionRows
import dev.opencode.mobile.ui.main.homeUnreadOutcome
import dev.opencode.mobile.ui.main.MainScreenUiState
import dev.opencode.mobile.ui.main.ProjectFirstLoad
import dev.opencode.mobile.ui.main.ProjectFirstLoadTiming
import dev.opencode.mobile.ui.main.ProjectRemovalUi
import dev.opencode.mobile.ui.main.ProjectSectionUi
import dev.opencode.mobile.ui.main.SessionOpenTarget
import dev.opencode.mobile.ui.main.newSessionOpenTarget
import dev.opencode.mobile.ui.main.withSessionMoved
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/** Home's content and the list state that goes with it. */
data class HomeProjectListState(
    val content: MainScreenUiState = MainScreenUiState.Probing,
    val paging: HomeSessionPagingState = HomeSessionPagingState(),
    /** Bumped when the list should scroll to its newest row. */
    val revealNewestToken: Int = 0,
    val pendingScopeRequest: HomeScopeRequest? = null,
)

/**
 * The Home content: [MainScreenUiState] and everything that writes it. Live observation of each
 * added path (sessions + statuses + ready ids + ancestry → Home rows, off the main thread),
 * first loads of newly added projects, first server snapshots that arrive before their section,
 * and paging. Every state change goes to [onChange] synchronously, in the same call as the write.
 */
internal class HomeProjectList(
    private val projectRepository: ProjectRepository,
    private val sessionRepository: SessionRepository,
    private val connectionProfileStore: ConnectionProfileStore,
    private val sessionCache: SessionCache,
    private val newSessionDraftStore: NewSessionDraftStore,
    private val sessionLiveStore: SessionLiveStore,
    private val sessionStatusLiveStore: SessionStatusLiveStore,
    private val sessionReadyStore: SessionReadyStore,
    private val sessionDomainAdapter: SessionDomainAdapter,
    private val sessionAncestry: SessionAncestry,
    private val foregroundEventStream: ForegroundEventStream,
    projectFirstLoadTiming: ProjectFirstLoadTiming,
    private val homeWorktrees: HomeWorktrees,
    private val scope: CoroutineScope,
    private val supportsSessionViewed: () -> Boolean,
    private val serverBaseUrl: () -> String,
    private val currentProfileId: () -> String,
    private val isConnected: () -> Boolean,
    /** Whether other saved addresses are still being tried. */
    private val addressCheckRunning: () -> Boolean,
    /** The user picked a server that is not bound yet; the bound one must not repaint Home. */
    private val switchPending: () -> Boolean,
    /** A probe answered; capabilities other regions wait for may have changed. */
    private val onProbed: () -> Unit,
    private val onChange: (HomeProjectListState) -> Unit,
    /** Wall clock for the Recents in-window fill (#1217). */
    private val now: () -> Long = System::currentTimeMillis,
    /** Home's lists are fresh: warm a few likely transcripts (bounded, Background priority). */
    private val prefetch: (List<PrefetchCandidate>) -> Unit = {},
) {
    var state = HomeProjectListState()
        private set

    var content: MainScreenUiState
        get() = state.content
        private set(value) = replaceContent(value)

    /** Builds Home rows off the main thread (#981); tests run it on their scheduler. */
    var homeRowsDispatcher: CoroutineDispatcher = Dispatchers.Default

    private var loadMoreJob: Job? = null

    /** The running load-more's generation; a stop or a newer load-more moves it on. */
    private var loadMoreGeneration = 0L
    private var loadMoreRunning = false

    /** Latest live list of each directory paging tracks, for the Recents in-window fill. */
    private val latestSnapshots = mutableMapOf<String, SessionListSnapshot>()

    /** Recents style: sessions each directory had loaded when its last in-window fill started. */
    private val recentsFillCounts = mutableMapOf<String, Int>()

    /** Identifies the newest [load]; an older one stops at its next check. */
    private var currentLoad = 0L

    private var lastHomeHiddenAtEpochMs: Long? = HomeDisplayPreferences.lastHomeHiddenAtEpochMs()

    /** An empty Home failed its probe while other saved addresses were still being tried. */
    private var probeWaitsOnAddressCheck = false
    private var liveObservationJobs: List<Job> = emptyList()

    /** Added paths with running live observations; empty while none run. */
    var observedWorktrees: List<String> = emptyList()
        private set

    /** Worktrees whose combined sessions + status + ready stream has painted since observations started. */
    private val livePaintedWorktrees = mutableSetOf<String>()
    private val pendingFirstServerSnapshots = mutableMapOf<String, SessionListSnapshot>()

    private val projectFirstLoads =
        HomeProjectFirstLoads(
            scope = scope,
            timing = projectFirstLoadTiming,
            observeSessions = { worktree -> sessionLiveStore.observeSessions(worktree) },
            refetchSessions = { worktree -> sessionLiveStore.invalidate(worktree) },
            onServerSnapshot = { worktree, snapshot -> paintFirstServerSnapshot(worktree, snapshot) },
            onChange = { loads ->
                updateContent { state ->
                    if (state is MainScreenUiState.Loaded) state.copy(projectLoads = loads) else state
                }
            },
        )

    /** First loads Home shows now. */
    private val visibleProjectLoads: Map<String, ProjectFirstLoad>
        get() = projectFirstLoads.visible

    /** Whether live observations run. */
    val observing: Boolean
        get() = liveObservationJobs.isNotEmpty()

    fun replaceContent(next: MainScreenUiState) {
        state = state.copy(content = next)
        onChange(state)
    }

    fun updateContent(transform: (MainScreenUiState) -> MainScreenUiState) {
        replaceContent(transform(state.content))
    }

    /** Home projects: added paths of one repository grouped, in added order. */
    fun projects(): List<HomeProject> = (content as? MainScreenUiState.Loaded)?.projects.orEmpty()

    /** Added paths for a project key, or the path itself. */
    private fun memberPathsOf(
        id: String,
        projects: List<HomeProject> = projects(),
    ): List<String> =
        projects.firstOrNull { it.key == id }?.memberPaths
            ?: projects.firstOrNull { id in it.memberPaths }?.memberPaths
            ?: listOf(id)

    /** A project just added: track its first load. */
    fun beginProjectLoad(worktree: String) {
        projectFirstLoads.start(worktree)
    }

    /** Projects painted from the switched-to server's cache whose sessions wait for the server. */
    private fun awaitServer(worktrees: Collection<String>) {
        projectFirstLoads.awaitServer(worktrees)
    }

    private fun startAwaitingProjectLoads() {
        projectFirstLoads.startAwaiting()
    }

    /**
     * Failed first load of a newly added project: show loading again and refetch its sessions.
     * [scopeId] is an added path or a Home project key (every member path retries).
     */
    fun retryProjectLoad(scopeId: String) {
        memberPathsOf(scopeId).forEach(projectFirstLoads::retry)
    }

    /** A removed project's path: its first load and any parked snapshot go. */
    private fun forgetProjectLoad(worktree: String) {
        projectFirstLoads.clear(worktree)
        pendingFirstServerSnapshots.remove(worktree)
    }

    /** Server or profile change: parked snapshots go, and first loads unless [clearFirstLoads] is false. */
    fun resetLoads(clearFirstLoads: Boolean = true) {
        if (clearFirstLoads) projectFirstLoads.clearAll()
        pendingFirstServerSnapshots.clear()
    }

    /** The project removal waiting for confirmation, if any. */
    val pendingRemoval: ProjectRemovalUi?
        get() = (content as? MainScreenUiState.Loaded)?.pendingProjectRemoval

    /**
     * New session (#1004): opens the profile's draft (it wins), else a fresh one at [start].
     * Nothing is created on the server until the draft's first send.
     */
    fun openNewSession(start: NewSessionDraftStart) {
        val draft = newSessionDraftStore.open(currentProfileId(), start)
        openDraft(draft.directory)
    }

    /** New session in [directory] (the Worktrees screen): the draft keeps its text and runs there. */
    fun openNewSessionHere(directory: String) {
        val draft = newSessionDraftStore.openAt(currentProfileId(), NewSessionDraftStart.forDirectory(projects(), directory))
        openDraft(draft.directory)
    }

    /** Opens [target] (a fork the user chose to open). */
    fun openSession(target: SessionOpenTarget) {
        updateContent { state ->
            if (state is MainScreenUiState.Loaded) state.copy(pendingOpenSession = target) else state
        }
    }

    /**
     * Takes [target] when it is still the pending open; false once another screen took it. Home
     * and All sessions both watch it, and both can be composed during a transition.
     */
    fun consumePendingOpenSession(target: SessionOpenTarget): Boolean {
        val loaded = content as? MainScreenUiState.Loaded ?: return false
        if (loaded.pendingOpenSession != target) return false
        updateContent { state ->
            if (state is MainScreenUiState.Loaded) state.copy(pendingOpenSession = null) else state
        }
        return true
    }

    fun requestScope(request: HomeScopeRequest) {
        updateState { it.copy(pendingScopeRequest = request) }
    }

    fun consumePendingScopeRequest() {
        updateState { it.copy(pendingScopeRequest = null) }
    }

    fun markHidden(nowEpochMs: Long) {
        if (lastHomeHiddenAtEpochMs != null) return
        lastHomeHiddenAtEpochMs = nowEpochMs
        HomeDisplayPreferences.setLastHomeHiddenAtEpochMs(nowEpochMs)
    }

    fun onRevealed(nowEpochMs: Long) {
        if (SessionListScrollPin.shouldResetForStaleAbsence(
                lastHiddenAtEpochMs = lastHomeHiddenAtEpochMs,
                nowEpochMs = nowEpochMs,
            )
        ) {
            updateState { it.copy(revealNewestToken = it.revealNewestToken + 1) }
        }
        lastHomeHiddenAtEpochMs = null
        HomeDisplayPreferences.setLastHomeHiddenAtEpochMs(null)
    }

    /**
     * Applies a new added-project order from the project picker; returns the new added-path
     * order, or null when nothing changed. Picker rows are projects; each moves with every
     * added path it groups.
     */
    fun reorder(projectIds: List<String>): List<String>? {
        val state = content as? MainScreenUiState.Loaded ?: return null
        val worktrees = projectIds.flatMap { id -> memberPathsOf(id, state.projects) }.distinct()
        val current = state.sections.map { it.worktree }
        if (current == worktrees || current.size != worktrees.size || current.toSet() != worktrees.toSet()) return null
        val byWorktree = state.sections.associateBy { it.worktree }
        updateContent { latest ->
            if (latest is MainScreenUiState.Loaded) {
                latest.copy(sections = worktrees.mapNotNull { byWorktree[it] })
            } else {
                latest
            }
        }
        if (observedWorktrees.isNotEmpty()) {
            observedWorktrees = worktrees
        }
        return worktrees
    }

    /** Saves the added-path order to the Connection Profile; the dock and pickers derive from it. */
    fun persistOrder(worktrees: List<String>) {
        val serverBaseUrl = serverBaseUrl()
        scope.launch {
            runCatching { connectionProfileStore.setAddedWorktrees(serverBaseUrl, worktrees) }
                .onFailure { logI("reorder projects persist failed ${DiagnosticLogCause.summarize(it)}") }
        }
    }

    /** [projectId] is a Home project key or one of its added paths; removal takes every member path. */
    fun requestRemove(projectId: String) {
        updateContent { state ->
            if (state is MainScreenUiState.Loaded) {
                val project = state.projects.firstOrNull { it.key == projectId || projectId in it.memberPaths }
                if (project != null) {
                    state.copy(
                        pendingProjectRemoval =
                            ProjectRemovalUi(
                                worktree = project.primaryPath,
                                displayName = project.displayName,
                                worktrees = project.memberPaths,
                            ),
                    )
                } else {
                    state
                }
            } else {
                state
            }
        }
    }

    fun clearPendingRemoval() {
        updateContent { state ->
            if (state is MainScreenUiState.Loaded) state.copy(pendingProjectRemoval = null) else state
        }
    }

    /** Removes every path of [pending] from the profile and its cache, then reloads Home. */
    suspend fun removeProject(pending: ProjectRemovalUi) {
        for (worktree in pending.worktrees) {
            runCatching { connectionProfileStore.removeWorktree(serverBaseUrl(), worktree) }
            runCatching { sessionCache.purgeWorktree(serverBaseUrl(), worktree) }
            forgetProjectLoad(worktree)
            homeWorktrees.forget(worktree)
            logI("remove project worktree=${DiagnosticLogPath.token(worktree)}")
        }
        clearPendingRemoval()
        load(skipProbe = true)
    }

    /**
     * Patches the Add project sheet into Empty/Loaded (null hides it). A content rebuild hides it
     * until the next sheet change (H-AH-2).
     */
    fun setSheet(sheet: AddProjectSheetUi?) {
        updateContent { state ->
            when (state) {
                is MainScreenUiState.Empty ->
                    state.copy(showAddProjectSheet = sheet != null, addProjectSheet = sheet)
                is MainScreenUiState.Loaded ->
                    state.copy(showAddProjectSheet = sheet != null, addProjectSheet = sheet)
                else -> state
            }
        }
    }

    /** The address check moved the connection: a probe no longer waits on it. */
    fun clearProbeWait() {
        probeWaitsOnAddressCheck = false
    }

    /** Whether a failed probe waited on the address check; clears it. */
    fun consumeProbeWait(): Boolean {
        if (!probeWaitsOnAddressCheck) return false
        probeWaitsOnAddressCheck = false
        return true
    }

    /** A switch or clear started: whatever [load] is running belongs to the previous server. */
    fun invalidateLoads() {
        currentLoad += 1
    }

    /** Every live list and status refetches. */
    suspend fun invalidateAll() {
        sessionLiveStore.invalidate(null)
        sessionStatusLiveStore.invalidate(null)
    }

    private fun startLiveObservations(worktrees: List<String>) {
        if (liveObservationsRunning(worktrees)) return
        stopLiveObservations()
        observedWorktrees = worktrees
        livePaintedWorktrees.clear()
        liveObservationJobs =
            worktrees.map { worktree ->
                scope.launch {
                    var rememberedBusyRoots: Map<String, String>? = null
                    observeHomeRows(worktree).collect { rows ->
                        livePaintedWorktrees += worktree
                        recordMoreSessions(worktree, rows.snapshot)
                        updateSectionFromLiveData(worktree, rows.summaries, sessionsFromCache = rows.snapshot.isFromCache)
                        offerPrefetch(worktree, rows)
                        if (rows.busyRoots != null && rows.busyRoots != rememberedBusyRoots) {
                            rememberedBusyRoots = rows.busyRoots
                            sessionCache.rememberBusyRoots(worktree, rows.busyRoots)
                        }
                    }
                }
            } +
                scope.launch {
                    foregroundEventStream.events.collect { event ->
                        event.sessionMoved()?.let { moved ->
                            applySessionMoved(moved)
                            return@collect
                        }
                        val projectId = event.namedProjectId() ?: return@collect
                        if (!event.isWorktreeUpdated) return@collect
                        homeWorktrees.onWorktreeUpdated(projectId)
                    }
                }
        homeWorktrees.syncExtraObservations()
    }

    /** Each observed worktree's latest live (not cached) rows, for prefetch once all are fresh. */
    private val freshRows = mutableMapOf<String, List<SessionSummary>>()

    private fun offerPrefetch(
        worktree: String,
        rows: HomeDirectoryRows,
    ) {
        if (rows.snapshot.isFromCache || rows.snapshot.loadFailed) {
            freshRows.remove(worktree)
            return
        }
        freshRows[worktree] = rows.summaries
        if (!observedWorktrees.all { it in freshRows }) return
        prefetch(
            observedWorktrees.flatMap { directory ->
                freshRows[directory].orEmpty().map { summary ->
                    PrefetchCandidate(
                        sessionId = summary.id,
                        directory = summary.directory ?: directory,
                        updatedAtEpochMs = summary.updatedAtEpochMs,
                        running = summary.busyStatus != null,
                        unread = summary.unreadOutcome != null,
                    )
                }
            },
        )
    }

    /** Stops every live list, load-more and worktree reload, and resets paging (H-AH-7). */
    fun stopLiveObservations() {
        loadMoreJob?.cancel()
        loadMoreJob = null
        loadMoreGeneration += 1
        loadMoreRunning = false
        latestSnapshots.clear()
        recentsFillCounts.clear()
        updatePaging { it.copy(loadingMoreScopeId = null) }
        updatePaging { it.copy(moreSessionDirectories = emptySet()) }
        liveObservationJobs.forEach { it.cancel() }
        liveObservationJobs = emptyList()
        freshRows.clear()
        homeWorktrees.stopExtraObservations()
        observedWorktrees = emptyList()
        livePaintedWorktrees.clear()
        homeWorktrees.stopReload()
    }

    private fun liveObservationsRunning(worktrees: List<String>): Boolean = liveObservationJobs.isNotEmpty() && observedWorktrees == worktrees

    private fun applyPendingFirstServerSnapshots() {
        pendingFirstServerSnapshots.toMap().forEach { (worktree, snapshot) ->
            paintFirstServerSnapshot(worktree, snapshot)
        }
    }

    /**
     * [directory]'s Home rows from its live window, statuses, and ready ids (#981). Rows are
     * built on [homeRowsDispatcher] and conflated, so only the latest reaches the main thread;
     * a new parent link learned by the ancestry rebuilds them.
     */
    fun observeHomeRows(directory: String): Flow<HomeDirectoryRows> {
        val ancestryOwner = sessionAncestry.currentOwner()
        return combine(
            sessionLiveStore.observeSessions(directory),
            sessionStatusLiveStore.observeActivity(directory),
            sessionReadyStore.observeReadyIds(directory),
            sessionAncestry.changes,
        ) { snapshot, statuses, readyIds, _ ->
            val rows = homeRows(directory, snapshot, statuses, readyIds)
            sessionAncestry.requestRoots(rows.unresolvedBusyIds, directory, ancestryOwner)
            HomeDirectoryRows(snapshot, rows.summaries, busyRoots = rows.busyRoots.takeIf { statuses.seeded })
        }.conflate()
            .flowOn(homeRowsDispatcher)
    }

    fun recordMoreSessions(
        directory: String,
        snapshot: SessionListSnapshot,
    ) {
        updatePaging { paging ->
            val more = paging.moreSessionDirectories
            paging.copy(moreSessionDirectories = if (snapshot.hasMore && !snapshot.loadFailed) more + directory else more - directory)
        }
        latestSnapshots[directory] = snapshot
        fillRecentWindow()
    }

    /** Directories whose lists stopped; paging forgets them. */
    fun dropMoreSessions(stopped: Set<String>) {
        updatePaging { it.copy(moreSessionDirectories = it.moreSessionDirectories - stopped) }
        latestSnapshots.keys.removeAll(stopped)
        recentsFillCounts.keys.removeAll(stopped)
    }

    /**
     * Recents style (#1217): grows each tracked directory's window while its oldest loaded session
     * is still inside the Recent window, so Recent lists every in-window session without the user
     * scrolling (Recent has no load-more footer, and this fill shows none). Bounded by
     * [HomeSessionPaging.recentsWindowNeedsMore]. Runs again when a fill ends.
     */
    fun fillRecentWindow() {
        if (HomeDisplayPreferences.homeStyle != HomeStyle.Recents || loadMoreRunning) return
        val cutoff = RecentWindow.cutoffEpochMs(HomeDisplayPreferences.recentWindowHours, now())
        val directories =
            latestSnapshots
                .filter { (directory, snapshot) ->
                    HomeSessionPaging.recentsWindowNeedsMore(snapshot, recentsFillCounts[directory], cutoff)
                }.keys
                .sorted()
        directories.forEach { directory -> recentsFillCounts[directory] = latestSnapshots.getValue(directory).sessions.size }
        startLoadMore(directories, footerScopeId = null)
    }

    /** Whether a directory of [scopeId] in [moreSessionDirectories] has older sessions to load. */
    fun canLoadMore(
        moreSessionDirectories: Set<String>,
        scopeId: String,
        worktreesEnabled: Boolean,
    ): Boolean =
        moreSessionDirectories.isNotEmpty() &&
            scopeDirectories(scopeId, worktreesEnabled).any { it in moreSessionDirectories }

    /**
     * The Home list scrolled near its end in [scopeId]: every observed directory of that scope
     * whose window has more lists one more page. A no-op while a load-more runs or when no
     * directory there has more.
     */
    fun loadMore(
        scopeId: String,
        worktreesEnabled: Boolean,
    ) {
        if (loadMoreRunning) return
        val directories = scopeDirectories(scopeId, worktreesEnabled).filter { it in state.paging.moreSessionDirectories }
        startLoadMore(directories, footerScopeId = scopeId)
    }

    /** Lists one more page of [directories]; [footerScopeId] shows the loading footer, null hides it. */
    private fun startLoadMore(
        directories: List<String>,
        footerScopeId: String?,
    ) {
        if (loadMoreRunning || directories.isEmpty()) return
        val generation = ++loadMoreGeneration
        loadMoreRunning = true
        updatePaging { it.copy(loadingMoreScopeId = footerScopeId) }
        loadMoreJob =
            scope.launch {
                try {
                    coroutineScope {
                        directories.forEach { directory -> launch { sessionLiveStore.loadMore(directory) } }
                    }
                } finally {
                    if (generation == loadMoreGeneration) {
                        loadMoreRunning = false
                        updatePaging { it.copy(loadingMoreScopeId = null) }
                    }
                }
                // Reached only when the load ended normally: the Recents fill may want one more page.
                if (generation == loadMoreGeneration) fillRecentWindow()
            }
    }

    /**
     * The target server's saved projects with their cached sessions, read by profile id because
     * the switch has not bound that server yet. A project with no cache shows the skeleton.
     */
    suspend fun paintSwitchedServer(
        baseUrl: String,
        id: String,
        isCurrent: () -> Boolean,
        /** Whether the target server keeps read state (v2), so its cached rows show Done/Failed. */
        serverReadState: Boolean = false,
        /** Runs in the same step as the paint, with no suspension between, so both land in one frame. */
        beforePaint: () -> Unit = {},
    ) {
        invalidateLoads()
        val worktrees = connectionProfileStore.addedWorktreesForProfile(id, baseUrl)
        val sections = worktrees.map { worktree -> sectionFromCache(worktree, connectionId = id, serverReadState = serverReadState) }
        val seeds = homeWorktrees.readSwitchSeeds(worktrees, connectionId = id)
        if (!isCurrent()) return
        // From here to the paint nothing suspends, so the rows on screen never see a reset index.
        homeWorktrees.resetTo(seeds, server = baseUrl)
        resetLoads()
        probeWaitsOnAddressCheck = false
        if (sections.isEmpty()) {
            beforePaint()
            content = MainScreenUiState.Empty()
            return
        }
        awaitServer(sections.filterNot { it.sessionsFromCache }.map { it.worktree })
        beforePaint()
        content =
            MainScreenUiState.Loaded(
                sections = sections,
                projectLoads = visibleProjectLoads,
                home = homeWorktrees.index,
            )
    }

    suspend fun load(
        skipProbe: Boolean = false,
        preserveContent: Boolean = false,
    ) {
        // The switch landing, or failing, reloads Home.
        if (switchPending()) return
        val loadId = ++currentLoad

        fun superseded() = loadId != currentLoad

        if (!isConnected()) {
            content = MainScreenUiState.Disconnected
            return
        }

        val worktrees = connectionProfileStore.addedWorktrees(serverBaseUrl())
        if (superseded()) return

        // Disk-first home: local worktrees + Session Cache paint Loaded
        // without Probing/Loading. Live store then SWR-refreshes.
        if (!preserveContent && worktrees.isNotEmpty()) {
            if (content is MainScreenUiState.Loaded && liveObservationsRunning(worktrees)) {
                homeWorktrees.reload(worktrees)
                return
            }
            // Project, worktrees and branches first, so the cached paint labels rows and the
            // project pill as the live load will instead of relabeling them a moment later.
            homeWorktrees.seedResolutions(worktrees)
            if (superseded()) return
            homeWorktrees.seedLayouts(worktrees)
            if (superseded()) return
            val sections = loadSectionsFromCache(worktrees)
            if (superseded()) return
            content =
                MainScreenUiState.Loaded(sections = sections, projectLoads = visibleProjectLoads, home = homeWorktrees.index)
            applyPendingFirstServerSnapshots()
            // Live rows start now; they share the probe through the connection manager.
            startLiveObservations(worktrees)
            startAwaitingProjectLoads()
            if (!skipProbe) {
                try {
                    probeServer()
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: Exception) {
                    // Keep cached home; connection chrome reflects reachability.
                }
                if (superseded()) return
            }
            homeWorktrees.reload(worktrees)
            return
        }

        if (worktrees.isEmpty() && !preserveContent) {
            stopLiveObservations()
            content = MainScreenUiState.Empty()
            if (!skipProbe) {
                val probedBaseUrl = serverBaseUrl()
                try {
                    probeServer()
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (error: Exception) {
                    if (superseded() || !probeFailureIsFinal(probedBaseUrl)) return
                    content =
                        MainScreenUiState.ProbeFailed(
                            when (error) {
                                is ServerProbeError -> probeErrorMessage(error)
                                else -> serverMessage(error, R.string.connection_error_unreachable)
                            },
                        )
                }
            }
            return
        }

        if (!skipProbe) {
            if (!preserveContent) {
                content = MainScreenUiState.Probing
            }
            try {
                probeServer()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: ServerProbeError) {
                if (preserveContent || superseded()) return
                stopLiveObservations()
                content = MainScreenUiState.ProbeFailed(probeErrorMessage(error))
                return
            } catch (error: Throwable) {
                if (preserveContent || superseded()) return
                stopLiveObservations()
                content = MainScreenUiState.ProbeFailed(serverMessage(error, R.string.connection_error_unreachable))
                return
            }
            if (superseded()) return
        }

        val previous = content
        if (!preserveContent) {
            content = MainScreenUiState.Loading
        }
        try {
            if (worktrees.isEmpty()) {
                stopLiveObservations()
                content =
                    when {
                        preserveContent && previous is MainScreenUiState.Empty -> previous
                        else -> MainScreenUiState.Empty()
                    }
                return
            }

            val sections = loadProjectSections(worktrees)
            if (superseded()) return
            if (sections.isEmpty()) {
                stopLiveObservations()
                content =
                    when {
                        preserveContent && previous is MainScreenUiState.Empty -> previous
                        else -> MainScreenUiState.Empty()
                    }
                return
            }
            content =
                when {
                    preserveContent && previous is MainScreenUiState.Loaded ->
                        previous.copy(sections = sections, home = homeWorktrees.index)
                    else ->
                        MainScreenUiState.Loaded(
                            sections = sections,
                            projectLoads = visibleProjectLoads,
                            home = homeWorktrees.index,
                        )
                }
            applyPendingFirstServerSnapshots()
            startLiveObservations(worktrees)
            homeWorktrees.reload(worktrees)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            if (preserveContent || superseded()) return
            stopLiveObservations()
            content = MainScreenUiState.ProbeFailed(serverMessage(error, R.string.home_error_load_projects))
        }
    }

    private suspend fun loadSectionsFromCache(worktrees: List<String>): List<ProjectSectionUi> {
        // Same server: a session Home already shows running stays running on the repaint.
        val known =
            (content as? MainScreenUiState.Loaded)
                ?.sections
                ?.flatMap { it.allSessions }
                ?.associateBy { it.id }
                .orEmpty()
        return worktrees.map { worktree -> sectionFromCache(worktree, known = known) }
    }

    private suspend fun sectionFromCache(
        worktree: String,
        connectionId: String? = null,
        serverReadState: Boolean = supportsSessionViewed(),
        /** Rows Home shows now for this server, by id; their running status carries over. */
        known: Map<String, SessionSummary> = emptyMap(),
    ): ProjectSectionUi {
        val seeded =
            runCatching {
                if (connectionId != null) {
                    sessionCache.seedSessions(worktree, connectionId)
                } else {
                    sessionCache.seedSessions(worktree)
                }
            }.getOrNull()
        val sessions =
            seeded
                ?.activeSessions()
                ?.rootSessions()
                ?.sortedByDescending { it.updatedAtEpochMs ?: 0L }
                .orEmpty()
        // The server's read state comes with the cached session, so a finished run nobody opened
        // shows Done/Failed (and stays in Recent) from this first paint; live status corrects it.
        // A session Home already shows running, or whose cached activity says so, runs instead.
        val cachedBusy = cachedBusyStatuses(worktree, connectionId, sessions.mapTo(HashSet()) { it.id })
        val summaries =
            sessions.map { session ->
                val running = known[session.id]?.busyStatus ?: cachedBusy[session.id]
                if (running != null) {
                    sessionDomainAdapter.toSessionSummary(session, busyStatus = running, statusStale = true)
                } else {
                    sessionDomainAdapter.toSessionSummary(session, unreadOutcome = session.homeUnreadOutcome(serverReadState))
                }
            }
        val displayName = ProjectDomainAdapter.displayNameFromWorktree(worktree)
        return ProjectSectionUi(
            worktree = worktree,
            displayName = displayName,
            pathSubtitle = worktree,
            allSessions = summaries,
            loadError = null,
            sessionsFromCache = seeded != null,
        )
    }

    /**
     * Busy status per root in [rootIds] from the cached activity of [worktree], a busy sub-agent
     * marking its root through the remembered links. [connectionId] reads another profile's
     * cache (a switch before its server is bound).
     */
    private suspend fun cachedBusyStatuses(
        worktree: String,
        connectionId: String?,
        rootIds: Set<String>,
    ): Map<String, SessionBusyStatus> {
        val busyRoots = sessionCache.seedBusyRoots(worktree, connectionId).orEmpty()
        // The bound server's live rows need the links too: the switch cleared its ancestry.
        if (connectionId == null) sessionAncestry.recordRoots(busyRoots)
        val cached =
            if (connectionId != null) sessionCache.seedActivity(worktree, connectionId) else sessionCache.seedActivity(worktree)
        val activity =
            SessionActivitySnapshot(
                entries =
                    cached.orEmpty().associate {
                        it.sessionId to SessionActivityEntry(it.activity, SessionActivitySource.Cached, it.observedAtMs)
                    },
                fromCache = true,
            )
        return buildMap {
            activity
                .homeActivityByRoot { id -> if (id in rootIds) id else busyRoots[id] }
                .forEach { (root, source) ->
                    activity.entries[source]?.activity?.busyStatus()?.let { put(root, it) }
                }
        }
    }

    /**
     * False while another saved address may still answer: the address check's result reloads
     * Home. Also false when the address moved during the probe, since a newer load is running.
     */
    private fun probeFailureIsFinal(probedBaseUrl: String): Boolean {
        if (serverBaseUrl() != probedBaseUrl) return false
        if (addressCheckRunning()) {
            probeWaitsOnAddressCheck = true
            return false
        }
        return true
    }

    private suspend fun loadProjectSections(worktrees: List<String>): List<ProjectSectionUi> =
        coroutineScope {
            worktrees
                .map { worktree ->
                    async {
                        runCatching { loadSection(worktree) }
                            .getOrElse { throwable ->
                                if (throwable is CancellationException) throw throwable
                                ProjectSectionUi(
                                    worktree = worktree,
                                    displayName = ProjectDomainAdapter.displayNameFromWorktree(worktree),
                                    pathSubtitle = worktree,
                                    allSessions = emptyList(),
                                    loadError = throwable.message ?: "Unable to load sessions",
                                )
                            }
                    }
                }.awaitAll()
        }

    private suspend fun loadSection(worktree: String): ProjectSectionUi {
        projectRepository.getCurrentProject(directory = worktree)
        // Home's first page only (#981); the live window takes over from here.
        val sessions =
            sessionRepository
                .listRootSessionsWindow(directory = worktree, limit = HomeSessionPaging.PAGE_SIZE)
                .sessions
                .activeSessions()
                .rootSessions()
                .sortedByDescending { it.updatedAtEpochMs ?: 0L }
        // Done/Failed from the listed read state, as on the cached paint; live status corrects it.
        val serverReadState = supportsSessionViewed()
        val summaries =
            sessions.map { session ->
                sessionDomainAdapter.toSessionSummary(session, unreadOutcome = session.homeUnreadOutcome(serverReadState))
            }
        return ProjectSectionUi(
            worktree = worktree,
            displayName = ProjectDomainAdapter.displayNameFromWorktree(worktree),
            pathSubtitle = worktree,
            allSessions = summaries,
            loadError = null,
        )
    }

    /** A probe failure in the app's own words; the kit returns only the typed error. */
    private fun probeErrorMessage(error: ServerProbeError): UiText =
        UiText.resource(
            when (error) {
                is ServerProbeError.Http ->
                    if (error.statusCode == 401 || error.statusCode == 403) {
                        R.string.connection_error_auth_failed
                    } else {
                        R.string.connection_error_unreachable
                    }
                is ServerProbeError.Transport -> R.string.connection_error_unreachable
                is ServerProbeError.Unhealthy -> R.string.connection_error_unhealthy
            },
        )

    /** The error's own text, verbatim, else the keyed [fallback]. */
    private fun serverMessage(
        error: Throwable,
        @StringRes fallback: Int,
    ): UiText = error.message?.let(UiText::verbatim) ?: UiText.resource(fallback)

    private fun openDraft(directory: String) {
        setProjectSessionCreateError(null)
        updateState { it.copy(revealNewestToken = it.revealNewestToken + 1) }
        updateContent { state ->
            if (state is MainScreenUiState.Loaded) {
                state.copy(pendingOpenSession = newSessionOpenTarget(directory))
            } else {
                state
            }
        }
    }

    private fun setProjectSessionCreateError(message: UiText?) {
        updateContent { state ->
            when (state) {
                is MainScreenUiState.Empty -> state.copy(projectSessionCreateError = message)
                is MainScreenUiState.Loaded -> state.copy(projectSessionCreateError = message)
                else -> state
            }
        }
    }

    private fun logI(message: String) {
        DiagnosticLog.info(DiagnosticLogArea.Chat, message)
    }

    /** Probes the server; its answer can turn on capabilities the menu entry was waiting for. */
    private suspend fun probeServer() {
        projectRepository.probeServer()
        onProbed()
    }

    /** Regroups a moved session's row at once; the list refetch on the same event confirms it. */
    private fun applySessionMoved(moved: SessionMovedUpdate) {
        homeWorktrees.applySessionMoved(moved)
        updateContent { state ->
            if (state is MainScreenUiState.Loaded) state.withSessionMoved(moved) else state
        }
    }

    private fun updateSectionFromLiveData(
        worktree: String,
        summaries: List<SessionSummary>,
        sessionsFromCache: Boolean,
    ) {
        val state = content as? MainScreenUiState.Loaded ?: return
        val section = state.sections.firstOrNull { it.worktree == worktree } ?: return
        val updatedSection =
            section.copy(
                allSessions = summaries,
                sessionsFromCache = sessionsFromCache,
            )
        val updatedSections =
            state.sections.map { current ->
                if (current.worktree == worktree) updatedSection else current
            }
        replaceContent(state.copy(sections = updatedSections))
    }

    /**
     * A newly added project's first server list paints right away, even while its status or
     * ready-id stream has not emitted (the combined stream waits for all three). Statuses stay
     * unknown until that stream overwrites the section.
     */
    private fun paintFirstServerSnapshot(
        worktree: String,
        snapshot: SessionListSnapshot,
    ) {
        if (worktree in livePaintedWorktrees) {
            pendingFirstServerSnapshots.remove(worktree)
            return
        }
        val loaded = content as? MainScreenUiState.Loaded
        if (loaded?.sections?.any { it.worktree == worktree } != true) {
            // Home has not painted the project's section yet; the load applies this after it does.
            pendingFirstServerSnapshots[worktree] = snapshot
            return
        }
        pendingFirstServerSnapshots.remove(worktree)
        recordMoreSessions(worktree, snapshot)
        updateSectionFromLiveData(
            worktree,
            homeRows(worktree, snapshot, SessionActivitySnapshot(), emptySet()).summaries,
            sessionsFromCache = false,
        )
    }

    private fun homeRows(
        directory: String,
        snapshot: SessionListSnapshot,
        statuses: SessionActivitySnapshot,
        readyIds: Set<String>,
    ): HomeSessionRows.Result =
        HomeSessionRows.build(
            directory = directory,
            snapshot = snapshot,
            activity = statuses,
            readyIds = readyIds,
            // v2 servers own read state; the local per-device Ready ids stay a v1 fallback.
            serverReadState = supportsSessionViewed(),
            adapter = sessionDomainAdapter,
            rootOf = sessionAncestry::rootOf,
            rootSession = sessionAncestry::rootSession,
        )

    /**
     * Observed directories whose lists feed [scopeId]: every one for All; a project's added
     * paths and (v1) its other worktrees' lists; for a worktree, the lists that can hold it
     * (its own, or a project-wide added path).
     */
    private fun scopeDirectories(
        scopeId: String,
        worktreesEnabled: Boolean,
    ): List<String> {
        val extras = homeWorktrees.extraDirectories
        val projects = projects()
        return when (val scope = HomeScope.resolve(scopeId, projects, worktreesEnabled)) {
            null, HomeScope.All -> observedWorktrees + extras
            is HomeScope.Project -> {
                val project = projects.firstOrNull { it.key == scope.key } ?: return emptyList()
                val worktrees = project.worktrees.map { ServerPathPolicy.canonical(it.directory) }.toSet()
                project.memberPaths.filter { it in observedWorktrees } + extras.filter { it in worktrees }
            }
            is HomeScope.Worktree -> {
                val project = projects.firstOrNull { it.key == scope.projectKey } ?: return emptyList()
                val directory = ServerPathPolicy.canonical(scope.directory)
                project.memberPaths.filter { it in observedWorktrees } + extras.filter { it == directory }
            }
        }.distinct()
    }

    private fun updatePaging(transform: (HomeSessionPagingState) -> HomeSessionPagingState) {
        updateState { it.copy(paging = transform(it.paging)) }
    }

    private fun updateState(transform: (HomeProjectListState) -> HomeProjectListState) {
        state = transform(state)
        onChange(state)
    }
}
