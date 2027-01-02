import Foundation
import Observation

struct ProjectSectionItem: Identifiable, Equatable {
    let id: String
    let worktree: String
    let displayName: String
    let pathSubtitle: String
    /// Resolved while drawing, so a changed icon shows at once.
    let badge: BadgeSubject
    var letter: BadgeGlyph { badge.identity.glyph }
    var letterAccent: LetterAccent { badge.identity.accent }
    let allSessions: [SessionListItem]
    let loadError: String?
    var sessionsFromCache: Bool = false
    var projectID: String? = nil
    var worktreeInventory: WorktreeInventory = .unloaded
    /// The live window holds only the newest sessions; the server may have older ones.
    var hasMoreSessions = false
    /// Oldest update in the live window; nil before it loads or when it is empty.
    var oldestWindowUpdatedAtEpochMs: Int64? = nil

    /// The section with the project and worktree inventory a cached layout seeded.
    func withCachedLayout(projectID: String?, inventory: WorktreeInventory?) -> ProjectSectionItem {
        var copy = self
        copy.projectID = projectID ?? self.projectID
        copy.worktreeInventory = inventory ?? worktreeInventory
        return copy
    }
}

struct ProjectRemovalItem: Equatable {
    /// Primary path of the Home project.
    let worktree: String
    let displayName: String
    /// Every added path of the project; all leave Home together.
    var worktrees: [String] = []
}

struct HomeSessionActionTarget: Equatable {
    let sessionId: String
    let title: String
    let worktree: String
}

/// Shared shape for the home rename and fork dialogs.
struct HomeSessionTitleDialogState: Equatable {
    var isVisible = false
    var draftTitle = ""
    var isSubmitting = false
    var errorMessage: OpenCodeText?
    /// Set when the action cannot run at all (a fork with no user message); disables confirm.
    var blockedMessage: OpenCodeText?
}

struct HomeSessionForkResultState: Equatable {
    var isVisible = false
    var forkedTitle = ""
}

struct HomeServersChrome: Equatable {
    /// The active profile's name, verbatim, else "Sessions".
    var title: OpenCodeText = "home.sessions_title"
    var isSwitcher = false
    var active: ConnectionProfile?
    var others: [ConnectionProfile] = []
    var sheetVisible = false
}

/// First server load of a project added on home in this session, while it is outstanding.
/// Absent once the load landed (including an empty project) or the project left home.
enum ProjectLoadState: Equatable {
    /// Still waiting on the server. `isSlow` after the slow threshold.
    case loading(isSlow: Bool)
    /// The server load failed or never answered; Retry asks again.
    case failed(message: String)

    static var failedMessage: String {
        String(localized: "home.error.project_load_failed", defaultValue: "Couldn\u{2019}t load sessions")
    }
}

/// Anti-flicker and safety timing for ``ProjectLoadState``. Tests inject short durations.
struct ProjectLoadTiming: Equatable {
    /// Loading is only exposed once the load has run this long.
    var grace: Duration = .milliseconds(300)
    /// Once exposed, loading stays at least this long before it clears.
    var minimumVisible: Duration = .milliseconds(500)
    /// After this long, loading reads as slow.
    var slowThreshold: Duration = .seconds(4)
    /// With no outcome by then, the load counts as failed.
    var timeout: Duration = .seconds(30)

    static let standard = ProjectLoadTiming()
}

/// Where the ``ProjectLoadTiming`` timers read the time and wait. Tests drive a manual one.
nonisolated struct ProjectLoadClock: Sendable {
    var now: @Sendable () -> ContinuousClock.Instant
    var sleep: @Sendable (Duration) async throws -> Void

    static let continuous = ProjectLoadClock(now: { .now }, sleep: { try await Task.sleep(for: $0) })
}

enum ProjectListHomeState: Equatable {
    case disconnected
    case probing
    case probeFailed(String)
    case loading
    case empty(
        showAddProjectSheet: Bool,
        addProjectSheet: AddProjectSheetState?,
        projectSessionCreateError: String?
    )
    case loaded(
        sections: [ProjectSectionItem],
        showAddProjectSheet: Bool,
        addProjectSheet: AddProjectSheetState?,
        projectSessionCreateError: String?
    )
}

/// Home's one UI state: the content plus the chrome, dialogs, and requests around it.
struct HomeUiState: Equatable {
    var content: ProjectListHomeState = .probing
    var servers = HomeServersChrome()
    var liveConnectionStatus: SessionConnectionStatus = .offline
    /// The active server rejected the saved sign-in; the Servers sheet offers Re-pair.
    var activeServerSignInFailed: Bool {
        servers.active != nil && liveConnectionStatus == .authFailed
    }
    /// Soft pull-to-refresh indicator; content stays on Loaded/Empty.
    var isRefreshing = false
    /// Shared home snackbar: project removal plus archive / delete failures.
    var snackbar: OpenCodeSnackbarMessage?
    var sessionActions = HomeSessionActionsState()
    /// Home menu's Archived sessions entry; nil on servers that cannot restore archived sessions.
    var archivedMenu: HomeArchivedMenuEntry?
    var addProject = HomeAddProjectUiState()
    /// Added paths grouped into Home projects: worktrees of one repository are one project.
    var projects: [HomeProject] = []
    var worktrees = HomeWorktreesUiState()
    /// Projects added this session whose first server load is outstanding, keyed by worktree.
    /// Loading appears only after the grace delay; failures appear at once.
    var projectLoadStates: [String: ProjectLoadState] = [:]
    var pendingProjectRemoval: ProjectRemovalItem?
    /// A load more is running for the scope Home shows.
    var isLoadingMoreSessions = false
    var pendingSessionOpen: SessionListItem?
    /// The project Add project last added; a New session draft that asked for it takes it.
    var lastAddedProject: HomeAddedProject?
    var pendingScopeRequest: HomeScopeRequest?
    var revealNewestToken = 0
    /// Inputs of the load-more footer and trigger; see ``HomeSessionPagingState``.
    var paging = HomeSessionPagingState()
    /// Sessions removed from Recents on this device for the active server, by id (#1217).
    var recentsRemovals: [String: RecentsRemoval] = [:]
    /// The clock Recent membership and the Removed label read, the same value the removals were
    /// pruned with. It moves when the listed sessions change and on ``ProjectListHomeViewModel/onRecentsReorderTick()``.
    var recentsClockEpochMs: Int64 = 0
    /// The one-time sheet inviting the day-by-day Home to try Recents (#1238).
    var recentsPromoVisible = false
    /// The one-time popup that leads to Support us (#1430).
    var supportPromptVisible = false
}

struct HomeWorktreesUiState: Equatable {
    /// v1: non-added worktree directories whose sessions each added path's section folds in.
    var extraDirectories: [String: [String]] = [:]
    /// Home has listed some project's worktrees.
    var hasListedWorktrees = false
    /// What the server listed as worktrees, minus every project's main checkout.
    var removableDirectories: Set<String> = []
    /// Worktree directories removed from this app; their sessions stay on Home marked removed.
    var removedDirectories: Set<String> = []
}

@MainActor
@Observable
final class ProjectListHomeViewModel {
    /// Home's only observable state; every region change republishes it.
    private(set) var uiState = HomeUiState()
    @ObservationIgnored private let projectList: HomeProjectList
    /// Soft pull-to-refresh indicator; content stays on Loaded/Empty.
    @ObservationIgnored private var userRefreshing = false
    @ObservationIgnored private var isRefreshing = false
    @ObservationIgnored private let addProjectRegion: HomeAddProject
    /// Shared home snackbar: project removal plus archive / delete failures.
    @ObservationIgnored private var snackbar: OpenCodeSnackbarMessage?
    private let connectionProfileStore: any ConnectionProfileStore
    private let activeConnectionManager: ActiveConnectionManager
    private let connectionSessionCoordinator: ConnectionSessionCoordinator
    private let liveUpdates: any LiveUpdates
    /// The Worktrees screen reads Home's projects and sessions here and asks Home to act.
    let homeWorktreesFeed: HomeWorktreesFeed
    /// The search field of the All sessions screen (#1217, #1336), scoped by its filter chips.
    let allSessionsSearch: SessionSearchModel
    private let foregroundEventStream: (any ForegroundEventStream)?
    @ObservationIgnored private var connectionStateObservationTask: Task<Void, Never>?
    /// Profile-change handlers registered on `connectionSessionCoordinator`. Held so releasing the
    /// model also removes them instead of leaving handlers behind on the shared coordinator.
    @ObservationIgnored private var coordinatorRegistrations: [ConnectionSessionCoordinator.Registration] = []
    @ObservationIgnored private var liveConnectionStatus: SessionConnectionStatus = .offline
    @ObservationIgnored private let servers: HomeServers
    @ObservationIgnored private let worktrees: HomeWorktrees
    @ObservationIgnored private let sessionActionsRegion: HomeSessionActions
    @ObservationIgnored private let archivedMenu: HomeArchivedMenu
    /// Title-edit Analytics fires once per dialog so keystrokes are not events.
    @ObservationIgnored private var loggedRenameTitleEdit = false
    @ObservationIgnored private var loggedForkTitleEdit = false
    @ObservationIgnored private let recentsRemovalStore: RecentsRemovalStore
    @ObservationIgnored private let homeDisplayPreferences: HomeDisplayPreferences
    @ObservationIgnored private let supportPromptPreferences: SupportPromptPreferences
    @ObservationIgnored private let nowEpochMs: () -> Int64
    /// What the shown Removed snackbar's Undo puts back, by snackbar id, in the profile it was
    /// removed in.
    @ObservationIgnored private var recentsUndo: RecentsUndo?
    @ObservationIgnored private var recentsPromoVisible = false
    @ObservationIgnored private var supportPromptVisible = false
    /// The "Home is now Recents" snackbar whose Undo goes back to the day-by-day Home.
    @ObservationIgnored private var recentsPromoUndoSnackbarID: UInt64?
    /// Recents clock of the last publish, and the sessions it was taken for.
    @ObservationIgnored private var recentsClockEpochMs: Int64?
    @ObservationIgnored private var recentsClockContent: ProjectListHomeState?

    private struct RecentsUndo {
        let snackbarID: UInt64
        let profileKey: String?
        let sessionId: String
        let replaced: RecentsRemoval?
    }

    /// Mark as read on Home, through the active server's read path.
    @ObservationIgnored private let readMarker: SessionReadMarker
    /// What the shown Marked as read snackbar's Undo makes unread again (v1 only).
    @ObservationIgnored private var readUndo: (snackbarID: UInt64, marks: SessionReadyMarks)?
    /// Mark as read requests in flight; a profile switch, clear, or teardown cancels them.
    @ObservationIgnored private var markReadTasks: [UUID: Task<Void, Never>] = [:]

    init(
        projectRepository: any ProjectRepository,
        filesystemRepository: any FilesystemRepository,
        sessionRepository: any SessionRepository,
        messageRepository: any MessageRepository,
        connectionProfileStore: any ConnectionProfileStore,
        activeConnectionManager: ActiveConnectionManager,
        sessionLiveStore: any SessionLiveStore,
        sessionStatusLiveStore: any SessionStatusLiveStore,
        sessionReadyStore: any SessionReadyStore,
        connectionSessionCoordinator: ConnectionSessionCoordinator,
        permissionLiveStore: (any PermissionLiveStore)? = nil,
        questionLiveStore: (any QuestionLiveStore)? = nil,
        recentsRemovalStore: RecentsRemovalStore? = nil,
        homeDisplayPreferences: HomeDisplayPreferences? = nil,
        supportPromptPreferences: SupportPromptPreferences? = nil,
        nowEpochMs: @escaping () -> Int64 = { Int64(Date().timeIntervalSince1970 * 1000) },
        sessionCache: any SessionCache = NoOpSessionCache.shared,
        liveUpdates: any LiveUpdates = FixedLiveUpdates(),
        addProjectListingDebounce: Duration = .milliseconds(250),
        projectLoadTiming: ProjectLoadTiming = .standard,
        projectLoadClock: ProjectLoadClock = .continuous,
        worktreeRepository: any WorktreeRepository = UnavailableWorktreeRepository(),
        foregroundEventStream: (any ForegroundEventStream)? = nil,
        branchRetryDelays: [Duration] = [.seconds(1), .seconds(3)],
        worktreeInventoryCache: WorktreeInventoryCache = WorktreeInventoryCache(),
        homeWorktreesFeed: HomeWorktreesFeed? = nil,
        newSessionDraftStore: NewSessionDraftStore? = nil
    ) {
        self.connectionProfileStore = connectionProfileStore
        self.activeConnectionManager = activeConnectionManager
        self.liveUpdates = liveUpdates
        self.recentsRemovalStore = recentsRemovalStore ?? RecentsRemovalStore()
        self.homeDisplayPreferences = homeDisplayPreferences ?? .shared
        self.supportPromptPreferences = supportPromptPreferences ?? .shared
        self.nowEpochMs = nowEpochMs
        let homeWorktreesFeed = homeWorktreesFeed ?? HomeWorktreesFeed()
        self.homeWorktreesFeed = homeWorktreesFeed
        self.allSessionsSearch = SessionSearchModel(
            repository: sessionRepository,
            archivedSessionsSupported: { activeConnectionManager.capabilities.supportsArchivedSessions }
        )
        self.foregroundEventStream = foregroundEventStream
        let serverBaseURL: @MainActor () -> String = {
            activeConnectionManager.connection?.baseURL.absoluteString ?? ""
        }
        let worktrees = HomeWorktrees(
            projectRepository: projectRepository,
            sessionRepository: sessionRepository,
            worktreeRepository: worktreeRepository,
            worktreeInventoryCache: worktreeInventoryCache,
            homeWorktreesFeed: homeWorktreesFeed,
            sessionCache: sessionCache,
            foregroundEventStream: foregroundEventStream,
            branchRetryDelays: branchRetryDelays,
            serverBaseURL: serverBaseURL,
            inventoryServerKey: {
                WorktreeInventoryCache.serverKey(
                    profile: activeConnectionManager.currentProfile(),
                    fallbackBaseURL: serverBaseURL()
                )
            },
            serverProtocol: { activeConnectionManager.serverProtocol }
        )
        self.worktrees = worktrees
        self.readMarker = SessionReadMarker(
            sessionRepository: sessionRepository,
            sessionLiveStore: sessionLiveStore,
            sessionReadyStore: sessionReadyStore,
            capabilities: { activeConnectionManager.capabilities }
        )
        self.projectList = HomeProjectList(
            projectRepository: projectRepository,
            sessionRepository: sessionRepository,
            connectionProfileStore: connectionProfileStore,
            sessionLiveStore: sessionLiveStore,
            sessionStatusLiveStore: sessionStatusLiveStore,
            sessionReadyStore: sessionReadyStore,
            permissionLiveStore: permissionLiveStore,
            questionLiveStore: questionLiveStore,
            sessionCache: sessionCache,
            newSessionDraftStore: newSessionDraftStore ?? NewSessionDraftStore(),
            worktrees: worktrees,
            projectLoadTiming: projectLoadTiming,
            projectLoadClock: projectLoadClock,
            serverBaseURL: serverBaseURL,
            isConnected: { activeConnectionManager.connection != nil },
            currentProfile: { activeConnectionManager.currentProfile() },
            readsServerUnread: { activeConnectionManager.capabilities.supportsSessionViewed },
            addressCheckRunning: { connectionSessionCoordinator.addressCheck.state == .running },
            homeDisplayPreferences: self.homeDisplayPreferences,
            nowEpochMs: nowEpochMs
        )
        self.connectionSessionCoordinator = connectionSessionCoordinator
        self.sessionActionsRegion = HomeSessionActions(
            sessionRepository: sessionRepository,
            messageRepository: messageRepository
        )
        self.archivedMenu = HomeArchivedMenu(
            sessionRepository: sessionRepository,
            supported: { activeConnectionManager.capabilities.supportsArchivedSessions }
        )
        self.servers = HomeServers(
            connectionProfileStore: connectionProfileStore,
            connectionSessionCoordinator: connectionSessionCoordinator,
            currentProfile: { activeConnectionManager.currentProfile() }
        )
        self.addProjectRegion = HomeAddProject(
            projectRepository: projectRepository,
            filesystemRepository: filesystemRepository,
            connectionProfileStore: connectionProfileStore,
            serverBaseURL: serverBaseURL,
            listingDebounce: addProjectListingDebounce
        )
        addProjectRegion.addedProjectIDs = { [weak self] in
            Set((self?.homeProjects ?? []).compactMap { project in
                project.key.hasPrefix(HomeProjectGrouping.pathKeyPrefix) ? nil : project.key
            })
        }
        projectList.onChange = { [weak self] in self?.publishUiState() }
        projectList.onProbed = { [weak self] in
            guard let self else { return }
            self.archivedMenu.recheck(projects: self.homeProjects)
        }
        worktrees.onChange = { [weak self] in self?.publishUiState() }
        worktrees.onSectionMark = { [weak self] update in
            self?.projectList.applySectionMark(update)
        }
        worktrees.homeProjects = { [weak self] in self?.homeProjects ?? [] }
        servers.onChange = { [weak self] in self?.publishUiState() }
        projectList.isSwitchPending = { [weak self] in self?.servers.pendingID != nil }
        servers.onSwitchStarted = { [weak self] target, generation, showTarget in
            guard let self else { return nil }
            // Drop the previous server's live updates immediately. Local projects paint next;
            // the connection switch and session lists catch up in the background.
            self.projectList.stopLiveObservations()
            self.cancelMarkRead(reason: "switch")
            return Task { [weak self] in
                guard let self else { return }
                let isCurrent = { [weak self] in
                    self?.servers.isCurrent(id: target.id, generation: generation) ?? false
                }
                var shown = false
                // The title, the Recents removals and the cached rows change in one step.
                let show = { [weak self] in
                    shown = true
                    self?.paintedProfileID = target.id
                    showTarget()
                }
                await self.projectList.paintSwitchedServer(
                    baseURL: target.baseURL,
                    id: target.id,
                    isCurrent: isCurrent,
                    readsServerUnread: target.serverProtocol.map {
                        ServerCapabilities.forProtocol($0).supportsSessionViewed
                    } ?? false,
                    beforePaint: show
                )
                // A paint that stopped early still moves the title while the switch is current.
                if !shown, isCurrent() { show() }
            }
        }
        servers.onSwitchAbandoned = { [weak self] in
            guard let self else { return }
            // Back to the bound server's removals before its rows repaint.
            self.paintedProfileID = nil
            self.projectList.clearProjectLoads()
            // The paint may have left the abandoned server's projects here; the reload keeps
            // whatever it finds for a path.
            self.worktrees.reset()
            self.projectList.stopLiveObservations()
            await self.refresh()
        }
        addProjectRegion.onChange = { [weak self] in self?.publishUiState() }
        addProjectRegion.onSheetPublished = { [weak self] sheet in
            self?.projectList.showSheet(sheet)
        }
        sessionActionsRegion.onChange = { [weak self] in self?.publishUiState() }
        archivedMenu.onChange = { [weak self] in self?.publishUiState() }
        sessionActionsRegion.onLifecycleError = { [weak self] message in
            self?.setSnackbar(OpenCodeSnackbarMessage(text: message, variant: .error))
        }
        sessionReadyStore.bindProfile(profileID: activeConnectionManager.currentProfile()?.id)
        coordinatorRegistrations.append(connectionSessionCoordinator.onProfileSaved { [weak self] in
            Task { @MainActor in
                guard let self else { return }
                let completesSwitch = self.servers.pendingID != nil
                self.cancelMarkRead(reason: "profile-saved")
                if let pending = self.servers.pendingID {
                    let active = await self.connectionProfileStore.activeProfile()
                    guard active?.id == pending else { return }
                    self.servers.completeSwitch()
                }
                // The bound server is the shown one now.
                self.paintedProfileID = nil
                // A switch already painted its projects; their skeletons stay until sessions arrive.
                if !completesSwitch {
                    self.projectList.clearProjectLoads()
                }
                self.projectList.stopLiveObservations()
                await self.refresh()
            }
        })
        coordinatorRegistrations.append(connectionSessionCoordinator.onProfileListChanged { [weak self] in
            Task { @MainActor in await self?.refreshServersChrome() }
        })
        coordinatorRegistrations.append(connectionSessionCoordinator.onAddressCheck { [weak self] check in
            Task { @MainActor in
                guard let self, self.servers.pendingID == nil else { return }
                switch check.state {
                case .running:
                    break
                case .moved:
                    self.projectList.probeWaitsOnAddressCheck = false
                    if case .loaded = self.content {
                        await self.projectList.invalidateAll()
                    } else {
                        // Empty, unreachable, or still loading against the old address.
                        await self.refresh()
                    }
                case .kept:
                    guard self.projectList.probeWaitsOnAddressCheck else { return }
                    self.projectList.probeWaitsOnAddressCheck = false
                    await self.refresh()
                }
            }
        })
        coordinatorRegistrations.append(connectionSessionCoordinator.onProfileCleared { [weak self] in
            Task { @MainActor in
                self?.cancelMarkRead(reason: "profile-cleared")
                self?.paintedProfileID = nil
                self?.projectList.clearProjectLoads()
                self?.projectList.stopLiveObservations()
                self?.worktrees.disconnect()
                self?.projectList.setDisconnected()
                self?.servers.clear()
            }
        })
        self.homeWorktreesFeed.onRequest = { [weak self] request in
            Task { @MainActor in await self?.handleWorktreeRequest(request) }
        }
        startObservingConnectionState()
    }

    /// Ends the connection-state stream subscription the model owns; the loop itself does not
    /// retain the model, so nothing else cancels it once the model goes away.
    deinit {
        connectionStateObservationTask?.cancel()
        for task in markReadTasks.values {
            task.cancel()
        }
    }

    /// Rebuilds `uiState` from the regions; assigns only when something changed, so an
    /// unchanged rebuild does not notify the view.
    private func publishUiState() {
        let projectListState = projectList.state
        let projects = projectList.projects
        let worktreesState = worktrees.state
        var next = HomeUiState()
        next.content = projectListState.content
        next.servers = servers.state
        next.liveConnectionStatus = liveConnectionStatus
        next.isRefreshing = isRefreshing
        next.snackbar = snackbar
        next.recentsPromoVisible = recentsPromoVisible
        next.supportPromptVisible = supportPromptVisible
        if case .loaded = next.content {
            // A fresh install's first loaded Home lines the Recents promo up for the next launch.
            homeDisplayPreferences.noteHomeLoadedForRecentsPromo()
        }
        next.sessionActions = sessionActionsRegion.state
        next.archivedMenu = archivedMenu.state
        next.addProject = addProjectRegion.state
        next.projects = projects
        next.worktrees = HomeWorktreesUiState(
            extraDirectories: worktreesState.extraDirectories,
            hasListedWorktrees: worktrees.hasListedWorktrees,
            removableDirectories: worktrees.removableDirectories(projects: projects),
            removedDirectories: worktrees.removedDirectories
        )
        next.projectLoadStates = projectListState.projectLoadStates
        next.pendingProjectRemoval = projectListState.pendingProjectRemoval
        next.isLoadingMoreSessions = projectListState.isLoadingMoreSessions
        next.pendingSessionOpen = projectListState.pendingSessionOpen
        next.lastAddedProject = projectListState.lastAddedProject
        next.pendingScopeRequest = projectListState.pendingScopeRequest
        next.revealNewestToken = projectListState.revealNewestToken
        next.paging = projectListState.paging
        let clock = recentsClock(content: projectListState.content)
        next.recentsClockEpochMs = clock
        next.recentsRemovals = reconciledRecentsRemovals(content: projectListState.content)
        if next != uiState {
            uiState = next
        }
    }

    private var content: ProjectListHomeState { projectList.state.content }

    // MARK: - Recents (#1217)

    /// A switch's target once its cached rows painted, until the switch lands or fails.
    private var paintedProfileID: String?

    /// Removals are kept per Connection Profile; one without an id keeps them in memory only.
    /// They follow the server whose rows Home shows: a switch's target from its first paint,
    /// before that server binds.
    private var recentsProfileKey: String? {
        if let paintedProfileID { return paintedProfileID.isEmpty ? nil : paintedProfileID }
        return RecentsRemovalStore.profileKey(for: activeConnectionManager.currentProfile())
    }

    /// The Recents clock for this publish: moves when the listed sessions changed since the last
    /// one, so a row and its removal leave the window together.
    private func recentsClock(content: ProjectListHomeState) -> Int64 {
        if let clock = recentsClockEpochMs, recentsClockContent == content { return clock }
        let clock = nowEpochMs()
        recentsClockEpochMs = clock
        recentsClockContent = content
        return clock
    }

    /// The Recents list applied a held reorder: membership is rebuilt with a fresh clock.
    func onRecentsReorderTick() {
        recentsClockEpochMs = nil
        publishUiState()
    }

    /// Binds the active profile's removals and applies the return rules to the listed sessions.
    private func reconciledRecentsRemovals(content: ProjectListHomeState) -> [String: RecentsRemoval] {
        recentsRemovalStore.bind(profileKey: recentsProfileKey)
        if case let .loaded(sections, _, _, _) = content {
            recentsRemovalStore.reconcile(Self.recentsCandidates(sections))
        }
        return recentsRemovalStore.removals
    }

    static func recentsCandidates(_ sections: [ProjectSectionItem]) -> [RecentsCandidate] {
        var seen: Set<String> = []
        var candidates: [RecentsCandidate] = []
        for section in sections {
            for session in section.allSessions where seen.insert(session.id).inserted {
                candidates.append(session.recentsCandidate)
            }
        }
        return candidates
    }

    private func recentsCandidate(sessionId: String) -> RecentsCandidate? {
        guard case let .loaded(sections, _, _, _) = content else { return nil }
        return sections.lazy.flatMap(\.allSessions).first { $0.id == sessionId }?.recentsCandidate
    }

    /// Long swipe on a Recent row, or Hide from Recents in the session sheet. Shows Undo. The
    /// session keeps its unread status and stays in All sessions. A session Home does not list
    /// (gone in a refresh) has nothing to hide. An active session (running or needing input)
    /// stays in Recents; the swipe and sheet already refuse it, so this is a no-op then.
    func removeFromRecents(sessionId: String, title _: String) {
        guard let candidate = recentsCandidate(sessionId: sessionId), candidate.activeReason == nil else { return }
        recentsRemovalStore.bind(profileKey: recentsProfileKey)
        let replaced = recentsRemovalStore.remove(candidate, nowEpochMs: nowEpochMs())
        let message = OpenCodeSnackbarMessage(
            text: String(localized: "recents.hidden_snackbar", defaultValue: "Hidden from Recents"),
            actionLabel: String(localized: "recents.undo", defaultValue: "Undo")
        )
        recentsUndo = RecentsUndo(
            snackbarID: message.id,
            profileKey: recentsProfileKey,
            sessionId: sessionId,
            replaced: replaced
        )
        setSnackbar(message)
    }

    // MARK: - Mark as read

    /// Whether Mark as read applies: finished unread, and not active. Matches Android.
    nonisolated static func canMarkRead(_ candidate: RecentsCandidate) -> Bool {
        candidate.isUnseen && candidate.activeReason == nil
    }

    private func sessionItem(sessionId: String) -> SessionListItem? {
        guard case let .loaded(sections, _, _, _) = content else { return nil }
        return sections.lazy.flatMap(\.allSessions).first { $0.id == sessionId }
    }

    /// Every listed session by id, built in one pass; the first listing of an id wins.
    private func sessionItemsByID() -> [String: SessionListItem] {
        guard case let .loaded(sections, _, _, _) = content else { return [:] }
        var items: [String: SessionListItem] = [:]
        for section in sections {
            for session in section.allSessions where items[session.id] == nil {
                items[session.id] = session
            }
        }
        return items
    }

    /// The sheet's Mark as read.
    func chooseSessionMarkRead() {
        guard let target = sessionActionsRegion.chooseMarkRead() else { return }
        markAsRead(sessionId: target.sessionId)
    }

    /// Mark as read, from a short swipe on a Recent row, the sheet, or VoiceOver: clears the
    /// unread status of one finished session without opening it. The row stays in Recent while
    /// it is inside the Recent window and leaves it otherwise. Undo where the server allows it.
    func markAsRead(sessionId: String) {
        guard let item = sessionItem(sessionId: sessionId), Self.canMarkRead(item.recentsCandidate) else {
            let reason = sessionItem(sessionId: sessionId) == nil ? "not-listed" : "not-unread"
            DiagnosticLog.info(.session, "home markRead skipped source=single session=\(sessionId) reason=\(reason)")
            return
        }
        markRead([item], source: "single")
    }

    /// A Recent row's swipe was pulled back without running an action.
    func recentsSwipeCancelled(sessionId: String) {
        DiagnosticLog.info(.session, "home swipe cancelled session=\(sessionId)")
    }

    /// The Home menu's Mark all as read entry showed or hid.
    func markAllVisibilityChanged(visible: Bool) {
        DiagnosticLog.info(.session, "home markAllRead visible=\(visible ? 1 : 0)")
    }

    /// Mark all as read from the Home menu: every finished, unread session of the ids Home's
    /// scope lists (an active one keeps its status). Hidden sessions count too: hiding keeps them
    /// unread.
    func markAllAsRead(sessionIds: [String]) {
        let listed = sessionItemsByID()
        var seen: Set<String> = []
        let items = sessionIds.compactMap { id in seen.insert(id).inserted ? listed[id] : nil }
            .filter { Self.canMarkRead($0.recentsCandidate) }
        guard !items.isEmpty else {
            DiagnosticLog.info(.session, "home markRead skipped source=all reason=none-unread")
            return
        }
        markRead(items, source: "all")
    }

    private func markRead(_ items: [SessionListItem], source: String) {
        // Mid-switch the rows can be the target's cached ones while the old server is bound.
        guard servers.pendingID == nil, paintedProfileID == nil else {
            DiagnosticLog.info(.session, "home markRead skipped source=\(source) reason=switch-pending")
            return
        }
        let profileID = activeConnectionManager.currentProfile()?.id
        let targets = items.map { SessionReadTarget(sessionID: $0.id, idleAtEpochMs: $0.finishedAtEpochMs) }
        DiagnosticLog.info(.session, "home markRead start source=\(source) count=\(targets.count)")
        let taskID = UUID()
        let task = Task { [weak self, readMarker] in
            defer { self?.markReadTasks.removeValue(forKey: taskID) }
            let result: SessionReadResult
            do {
                result = try await readMarker.markRead(targets, isCurrent: { [weak self] in
                    self?.isCurrentProfile(profileID) ?? false
                })
            } catch {
                DiagnosticLog.info(.session, "home markRead cancelled source=\(source)")
                return
            }
            guard let self else { return }
            guard !Task.isCancelled, self.isCurrentProfile(profileID) else {
                DiagnosticLog.info(.session, "home markRead cancelled source=\(source) reason=other-profile")
                return
            }
            self.showMarkReadResult(result, source: source, requested: targets.count)
        }
        markReadTasks[taskID] = task
    }

    private func isCurrentProfile(_ profileID: String?) -> Bool {
        activeConnectionManager.currentProfile()?.id == profileID
    }

    /// Stops Mark as read requests listed for a server Home no longer shows.
    private func cancelMarkRead(reason: String) {
        guard !markReadTasks.isEmpty else { return }
        DiagnosticLog.info(.session, "home markRead cancel count=\(markReadTasks.count) reason=\(reason)")
        for task in markReadTasks.values {
            task.cancel()
        }
        markReadTasks.removeAll()
    }

    private func showMarkReadResult(_ result: SessionReadResult, source: String, requested: Int) {
        let undo = result.undo.flatMap { $0.records.isEmpty ? nil : $0 }
        let counts = "source=\(source) requested=\(requested) marked=\(result.markedIDs.count) failed=\(result.failedIDs.count) undo=\(undo != nil)"
        if !result.failedIDs.isEmpty {
            // Any failure wins: a success snackbar would hide sessions that stayed unread.
            DiagnosticLog.info(.session, "home markRead failed \(counts)")
            setSnackbar(OpenCodeSnackbarMessage(
                text: String(localized: "recents.mark_read_failed", defaultValue: "Couldn\u{2019}t mark as read"),
                variant: .error
            ))
        } else if !result.markedIDs.isEmpty {
            DiagnosticLog.info(.session, "home markRead success \(counts)")
            let message = OpenCodeSnackbarMessage(
                text: Self.markedReadText(count: result.markedIDs.count),
                actionLabel: undo == nil ? nil : String(localized: "recents.undo", defaultValue: "Undo")
            )
            readUndo = undo.map { (snackbarID: message.id, marks: $0) }
            setSnackbar(message)
        } else {
            DiagnosticLog.info(.session, "home markRead skipped \(counts) reason=nothing-marked")
        }
    }

    /// "Marked as read" for one session, else the count. Matches Android.
    static func markedReadText(count: Int) -> String {
        if count == 1 {
            return String(localized: "recents.marked_read_snackbar", defaultValue: "Marked as read")
        }
        return String(localized: LocalizedStringResource(
            "recents.marked_read_count_snackbar",
            defaultValue: "Marked \(count) sessions as read",
            comment: "Snackbar after Mark all as read cleared the unread status of several sessions. The argument is how many sessions. Shown with an Undo button where the server allows it."
        ))
    }

    /// Show in Recents (All sessions' sheet), opening the session, or archive and delete.
    func showInRecents(sessionId: String, trigger: RecentsRestoreTrigger) {
        recentsRemovalStore.bind(profileKey: recentsProfileKey)
        guard recentsRemovalStore.restore(sessionId, trigger: trigger) else { return }
        publishUiState()
    }

    /// The user opened a session: a removed one comes back to Recent.
    func noteSessionOpened(sessionId: String) {
        showInRecents(sessionId: sessionId, trigger: .open)
    }

    /// Home is the visible, idle screen after it settled. Shows the Recents promo once, unless
    /// What's new had notes for this launch. Marked done the moment it shows.
    func homeIsIdleForRecentsPromo(whatsNewOfferedThisLaunch: Bool) {
        guard !recentsPromoVisible, let state = homeDisplayPreferences.recentsPromo else { return }
        let listLoaded = if case .loaded = content { true } else { false }
        guard RecentsPromoPolicy.shouldShow(
            state: state,
            pendingAtLaunch: homeDisplayPreferences.recentsPromoPendingAtLaunch,
            homeStyle: homeDisplayPreferences.homeStyle,
            listLoaded: listLoaded,
            homeIdle: true,
            whatsNewOfferedThisLaunch: whatsNewOfferedThisLaunch
        ) else { return }
        homeDisplayPreferences.finishRecentsPromo()
        // Noted as it shows: closing it makes Home idle again, and Support us must still wait.
        supportPromptPreferences.noteOtherSheet(nowMs: nowEpochMs())
        recentsPromoVisible = true
        publishUiState()
    }

    /// Try Recents: switch Home and offer Undo.
    func tryRecentsFromPromo() {
        recentsPromoVisible = false
        homeDisplayPreferences.setHomeStyle(.recents)
        let message = OpenCodeSnackbarMessage(
            text: String(localized: "recents_promo.switched", defaultValue: "Home is now Recents"),
            actionLabel: String(localized: "recents.undo", defaultValue: "Undo")
        )
        recentsPromoUndoSnackbarID = message.id
        setSnackbar(message)
    }

    /// Not now, swipe down, or a tap outside.
    func dismissRecentsPromo() {
        guard recentsPromoVisible else { return }
        recentsPromoVisible = false
        publishUiState()
    }

    /// Home is the visible, idle screen after it settled, and the Recents promo had its turn.
    /// Shows the Support us popup once, a day after an update and after any other one-time
    /// sheet. Marked done the moment it shows.
    func homeIsIdleForSupportPrompt(whatsNewOfferedThisLaunch: Bool) {
        guard !supportPromptVisible else { return }
        let now = nowEpochMs()
        if whatsNewOfferedThisLaunch {
            supportPromptPreferences.noteOtherSheet(nowMs: now)
        }
        let listLoaded = if case .loaded = content { true } else { false }
        guard supportPromptPreferences.shouldShow(listLoaded: listLoaded, nowMs: now) else { return }
        supportPromptPreferences.finish()
        supportPromptVisible = true
        publishUiState()
        ProductAnalytics.logScreenView(
            screenId: ProductAnalytics.Screen.supportPrompt,
            presentation: ProductAnalytics.Presentation.sheet
        )
    }

    /// See how to help (`opensSupportUs`), or Maybe next time, swipe down and a tap outside.
    func closeSupportPrompt(opensSupportUs: Bool) {
        guard supportPromptVisible else { return }
        supportPromptVisible = false
        publishUiState()
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.supportPrompt,
            actionId: opensSupportUs
                ? ProductAnalytics.Action.supportPromptOpen
                : ProductAnalytics.Action.supportPromptDismiss
        )
    }

    /// The snackbar's action button: Undo after Remove from Recents puts back what the removal
    /// replaced. Ignored once another server is active. Undo after Try Recents goes back to the
    /// day-by-day Home.
    func onSnackbarAction(_ message: OpenCodeSnackbarMessage) {
        if recentsPromoUndoSnackbarID == message.id {
            recentsPromoUndoSnackbarID = nil
            homeDisplayPreferences.setHomeStyle(.timeLadder)
            return
        }
        if let undo = readUndo, undo.snackbarID == message.id {
            readUndo = nil
            let requested = undo.marks.records.count
            DiagnosticLog.info(.session, "home markRead undo start count=\(requested)")
            let restored = readMarker.undo(undo.marks)
            if restored > 0 {
                DiagnosticLog.info(.session, "home markRead undo success requested=\(requested) restored=\(restored)")
            } else {
                DiagnosticLog.info(.session, "home markRead undo skipped requested=\(requested) reason=read-stands")
            }
            return
        }
        guard let undo = recentsUndo, undo.snackbarID == message.id else { return }
        recentsUndo = nil
        let profileKey = recentsProfileKey
        guard undo.profileKey == profileKey else {
            DiagnosticLog.info(.session, "recents undo skipped session=\(undo.sessionId) reason=other-profile")
            return
        }
        recentsRemovalStore.bind(profileKey: profileKey)
        recentsRemovalStore.undoRemove(undo.sessionId, replaced: undo.replaced)
        publishUiState()
    }

    /// The sheet's Recents entry: Remove from Recents, or Show in Recents.
    func chooseSessionRecentsAction() {
        let action = sessionActionsState.recentsAction
        if action == .remove, sessionActionsState.recentsRemovalBlocked != nil { return }
        guard let target = sessionActionsRegion.chooseRecentsAction() else { return }
        switch action {
        case .remove: removeFromRecents(sessionId: target.sessionId, title: target.title)
        case .show: showInRecents(sessionId: target.sessionId, trigger: .show)
        case nil: break
        }
    }

    /// Archived or deleted sessions leave the removal store.
    private func forgetRecentsRemoval(_ sessionId: String?) {
        guard let sessionId else { return }
        showInRecents(sessionId: sessionId, trigger: .gone)
    }

    /// Added paths grouped into Home projects: worktrees of one repository are one project.
    private var homeProjects: [HomeProject] { projectList.projects }

    private var sessionActionsState: HomeSessionActionsState { sessionActionsRegion.state }

    private func setSnackbar(_ message: OpenCodeSnackbarMessage?) {
        snackbar = message
        publishUiState()
    }

    private func publishRefreshing() {
        if isRefreshing != userRefreshing {
            isRefreshing = userRefreshing
            publishUiState()
        }
    }

    private func startObservingConnectionState() {
        connectionStateObservationTask?.cancel()
        applyComposedConnectionStatus()
        // The loop holds no reference to the model: a discarded model stops updating instead of
        // being kept alive by the stream, which never ends on its own.
        let liveUpdates = self.liveUpdates
        connectionStateObservationTask = Task { [weak self] in
            for await _ in liveUpdates.updates() {
                guard let self else { return }
                self.applyComposedConnectionStatus()
            }
        }
    }

    private func applyComposedConnectionStatus() {
        let status = SessionConnectionStatus(label: liveUpdates.chrome.label)
        // Idle chrome updates with the same status leave `uiState` alone.
        guard status != liveConnectionStatus else { return }
        liveConnectionStatus = status
        publishUiState()
    }

    func refresh() async {
        await refreshServersChrome()
        await projectList.load()
    }

    func showServersSheet() {
        servers.showSheet()
    }

    func dismissServersSheet() {
        servers.dismissSheet()
    }

    func switchProfile(id: String) {
        servers.switchProfile(id: id)
    }

    func refreshServersChrome() async {
        await servers.refreshChrome()
    }

    /// `directories` are what `source` on Home shows a branch for now; only those are looked up
    /// (#1124).
    func showBranches(_ source: HomeBranchLookups.Source, _ directories: [String]) {
        worktrees.showBranches(source, directories)
    }

    /// Branches other screens show (Session Chat's Move and New session lists), by owner.
    @ObservationIgnored private var sessionChatBranchClaims: [String: [String]] = [:]

    /// `owner` (a Session Chat) shows the branches of `directories` now; empty withdraws it.
    func showSessionChatBranches(owner: String, _ directories: [String]) {
        if directories.isEmpty {
            sessionChatBranchClaims[owner] = nil
        } else {
            sessionChatBranchClaims[owner] = directories
        }
        var union: [String] = []
        for directory in sessionChatBranchClaims.keys.sorted().flatMap({ sessionChatBranchClaims[$0] ?? [] })
            where !union.contains(directory)
        {
            union.append(directory)
        }
        worktrees.showBranches(.sessionChat, union)
    }

    /// Soft reload for pull-to-refresh: keeps Loaded/Empty UI, no full-screen spinner.
    func pullToRefresh() async {
        switch content {
        case .loaded, .empty:
            guard !userRefreshing else { return }
            ProductAnalytics.logUserAction(
                screenId: ProductAnalytics.Screen.home,
                actionId: ProductAnalytics.Action.homePullToRefresh
            )
            userRefreshing = true
            publishRefreshing()
            defer {
                userRefreshing = false
                publishRefreshing()
            }
            // A stream backing off (e.g. after a rejected credential) retries now.
            foregroundEventStream?.onReconnectWake()
            worktrees.refreshBranches()
            await projectList.invalidateAll()
        default:
            break
        }
    }

    func retryProbe() async {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.homeProbeFailed,
            actionId: ProductAnalytics.Action.homeRetryProbe
        )
        await refresh()
    }

    func showAddProjectSheet() async {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.home,
            actionId: ProductAnalytics.Action.homeAddProject
        )
        ProductAnalytics.logScreenView(
            screenId: ProductAnalytics.Screen.homeAddProject,
            presentation: ProductAnalytics.Presentation.sheet,
            trigger: ProductAnalytics.Trigger.present
        )
        await addProjectRegion.open()
    }

    func dismissAddProjectSheet() {
        addProjectRegion.dismiss()
        projectList.hideSheet()
    }

    /// Path field edits. Filtering is local; a new folder is listed after a short pause.
    func updateAddProjectField(_ text: String) {
        addProjectRegion.updateField(text)
    }

    func addProjectUp() async {
        guard addProjectRegion.canNavigate,
              let target = addProjectRegion.state.sheet.upTarget
        else { return }
        logAddProjectAction(ProductAnalytics.Action.addProjectGoUp)
        await addProjectRegion.showFolder(target)
    }

    func selectAddProjectRoot(path: String) async {
        guard addProjectRegion.canNavigate else { return }
        logAddProjectAction(ProductAnalytics.Action.addProjectSelectRoot)
        await addProjectRegion.showFolder(path)
    }

    func openAddProjectFolder(path: String) async {
        guard addProjectRegion.canNavigate else { return }
        logAddProjectAction(ProductAnalytics.Action.addProjectEnterDirectory)
        await addProjectRegion.showFolder(path)
    }

    /// Return in the path field ("go"): opens the typed folder, or the only matching one.
    /// It never adds; Add stays a deliberate tap.
    func submitAddProjectField() async {
        guard addProjectRegion.canNavigate,
              let target = addProjectRegion.state.sheet.goTarget
        else { return }
        logAddProjectAction(ProductAnalytics.Action.addProjectEnterDirectory)
        await addProjectRegion.showFolder(target)
    }

    /// A browser row came on screen: load its own listing for the folder count and git tag.
    func addProjectFolderRowAppeared(path: String) {
        addProjectRegion.rowAppeared(path: path)
    }

    /// A browser row left the screen before its listing started: drop it from the queue.
    func addProjectFolderRowDisappeared(path: String) {
        addProjectRegion.rowDisappeared(path: path)
    }

    func selectAddProjectSuggestion(path: String) async {
        guard addProjectRegion.canNavigate else { return }
        logAddProjectAction(ProductAnalytics.Action.addProjectSelectSuggestion)
        await addProject(worktree: path)
    }

    /// Replaces the suggestion sheet with the full-screen folder browser.
    func browseAddProjectFolders() {
        guard addProjectRegion.canNavigate else { return }
        logAddProjectAction(ProductAnalytics.Action.addProjectBrowse)
        addProjectRegion.browse()
    }

    /// Back from the browser. Returns to the suggestion sheet at the server home, so
    /// "On this server" is not lost because the field was left in a subfolder.
    func closeAddProjectBrowser() {
        guard addProjectRegion.state.isPresented, addProjectRegion.isBrowsing else { return }
        logAddProjectAction(ProductAnalytics.Action.addProjectBrowseBack)
        addProjectRegion.closeBrowser()
    }

    func retryAddProjectListing() async {
        guard addProjectRegion.canNavigate else { return }
        logAddProjectAction(ProductAnalytics.Action.addProjectRetryNavigator)
        await addProjectRegion.retryListing()
    }

    func confirmAddProject() async {
        let sheet = addProjectRegion.state.sheet
        guard addProjectRegion.state.isPresented, sheet.addEnabled,
              let target = sheet.addTarget
        else { return }
        logAddProjectAction(ProductAnalytics.Action.addProjectSelectCurrent)
        await addProject(worktree: target)
    }

    /// Add-project navigation never carries the browsed path into Analytics.
    private func logAddProjectAction(_ actionId: String) {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.homeAddProject,
            actionId: actionId
        )
    }

    func addProject(worktree: String) async {
        let result = await addProjectRegion.add(
            path: worktree,
            projects: { [weak self] in self?.homeProjects ?? [] },
            remember: { [weak self] path, resolution in self?.worktrees.remember(path, resolution: resolution) }
        )
        switch result {
        case .alreadyAdded:
            dismissAddProjectSheet()
            await projectList.load(skipProbe: true)
            projectList.requestScope(filterID: worktree, overridesAll: nil)
            let name = ProjectDomainAdapter.displayName(from: worktree)
            setSnackbar(OpenCodeSnackbarMessage(
                text: String(localized: LocalizedStringResource("home.snackbar.already_on_home", defaultValue: "\"\(name)\" is already on home"))
            ))
        case let .added(_, joined):
            projectList.beginProjectLoad(worktree, showImmediately: false)
            dismissAddProjectSheet()
            await projectList.load(skipProbe: true)
            // A newly added project always takes the scope, even from All.
            projectList.requestScope(filterID: worktree, overridesAll: true)
            projectList.noteAddedProject(path: worktree)
            if let joined {
                setSnackbar(OpenCodeSnackbarMessage(text: HomeProjectCopy.joinedExisting(joined.displayName)))
            }
        case .failed:
            break
        }
    }

    /// Retry from a project's failed first load: shows loading again and refetches its sessions.
    func retryProjectLoad(worktree: String) async {
        guard projectList.hasProjectLoad(worktree) else { return }
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.home,
            actionId: ProductAnalytics.Action.homeRetryProjectLoad
        )
        await projectList.retryProjectLoad(worktree)
    }

    /// New session (#1004): opens Session Chat as a draft. Nothing is created on the server until
    /// its first send. A kept draft (text or attachments) wins over `start`; `forcePlace` keeps
    /// its content but moves it to `start`'s place (Worktrees "New session here").
    func openNewSessionDraft(_ start: NewSessionDraft, forcePlace: Bool = false) {
        projectList.openNewSessionDraft(start, forcePlace: forcePlace)
        logCreateSession(outcome: "started")
    }

    /// Show sessions, New session here, and a finished create or remove from the Worktrees screen.
    func handleWorktreeRequest(_ request: HomeWorktreeRequest) async {
        switch request {
        case let .showSessions(projectKey, directory):
            projectList.requestScope(
                filterID: HomeScope.worktree(projectKey: projectKey, directory: directory).id,
                overridesAll: true
            )
        case let .newSession(directory):
            openNewSessionDraft(
                NewSessionDraftStart.fromDirectory(directory, projects: homeProjects, worktreesEnabled: true),
                forcePlace: true
            )
        case let .created(directory):
            await worktrees.refreshInventory(containing: directory)
        case let .removed(_, directory):
            await worktrees.handleRemoved(directory: directory)
        }
    }

    /// Reloads the checkouts of the project that owns `directory` (Session Chat after a create).
    func refreshWorktreeInventory(containing directory: String) async {
        await worktrees.refreshInventory(containing: directory)
    }

    /// v2 refetches the project's list; v1 reloads each added path, as a Home refresh does.
    func refreshWorktreeInventory(projectKey: String) async {
        await worktrees.refreshInventory(projectKey: projectKey)
    }

    private func logCreateSession(outcome: String) {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.home,
            actionId: ProductAnalytics.Action.homeCreateSession,
            parameters: [ProductAnalytics.Param.outcome: outcome]
        )
    }

    func consumePendingSessionOpen() {
        projectList.consumePendingSessionOpen()
    }

    func consumePendingSelectedFilter() {
        projectList.consumePendingScopeRequest()
    }

    func markHomeHidden(nowEpochMs: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) {
        projectList.markHidden(nowEpochMs: nowEpochMs)
    }

    func onHomeRevealed(nowEpochMs: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) {
        projectList.onRevealed(nowEpochMs: nowEpochMs)
        // Back on Home: Recent is rebuilt with a fresh clock.
        recentsClockEpochMs = nil
        publishUiState()
    }

    /// Applies a new added-project order from the project picker. The order
    /// is shown immediately and persisted to the Connection Profile; the dock,
    /// home sections, and new-session picker all derive from it.
    func reorderProjects(worktrees: [String]) {
        guard projectList.reorder(worktrees: worktrees) else { return }
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.homeFilterProjectPicker,
            actionId: ProductAnalytics.Action.homeReorderProjects
        )
    }

    /// In-flight persistence of the last `reorderProjects` call, for callers
    /// that need to observe the Connection Profile after a reorder.
    var projectOrderPersistence: Task<Void, Never>? { projectList.projectOrderPersistence }

    /// `worktree` is a Home project key or any of its added paths.
    func requestRemoveProject(worktree: String) {
        guard projectList.requestRemove(worktree: worktree) else { return }
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.home,
            actionId: ProductAnalytics.Action.homeRemoveProject
        )
        ProductAnalytics.logScreenView(
            screenId: ProductAnalytics.Screen.homeRemoveProjectConfirm,
            presentation: ProductAnalytics.Presentation.dialog,
            trigger: ProductAnalytics.Trigger.present
        )
    }

    func dismissProjectRemoval() {
        guard projectList.state.pendingProjectRemoval != nil else { return }
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.homeRemoveProjectConfirm,
            actionId: ProductAnalytics.Action.homeRemoveProjectCancel
        )
        projectList.dismissRemoval()
    }

    func confirmRemoveProject() async {
        guard projectList.state.pendingProjectRemoval != nil else { return }
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.homeRemoveProjectConfirm,
            actionId: ProductAnalytics.Action.homeRemoveProjectConfirm
        )
        guard let name = await projectList.confirmRemove() else { return }
        setSnackbar(OpenCodeSnackbarMessage(
            text: String(localized: LocalizedStringResource("home.snackbar.removed", defaultValue: "Removed \"\(name)\" from home"))
        ))
    }

    func consumeProjectRemovalSnackbar() {
        guard snackbar != nil else { return }
        if recentsUndo?.snackbarID == snackbar?.id { recentsUndo = nil }
        if recentsPromoUndoSnackbarID == snackbar?.id { recentsPromoUndoSnackbarID = nil }
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.home,
            actionId: ProductAnalytics.Action.homeDismissRemovalSnackbar
        )
        setSnackbar(nil)
    }

    func onSessionLongPress(sessionId: String, title: String, worktree: String) {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.home,
            actionId: ProductAnalytics.Action.homeLongPressSession
        )
        ProductAnalytics.logScreenView(
            screenId: ProductAnalytics.Screen.homeSessionActions,
            presentation: ProductAnalytics.Presentation.sheet,
            trigger: ProductAnalytics.Trigger.present
        )
        let candidate = recentsCandidate(sessionId: sessionId)
        let recentsAction: HomeRecentsSheetAction? = switch homeDisplayPreferences.homeStyle {
        case .timeLadder: nil
        case .recents:
            // Search can show a session Home does not list; there is nothing to remove then.
            recentsRemovalStore.isRemoved(sessionId) ? .show
                : candidate != nil ? .remove : nil
        }
        sessionActionsRegion.begin(
            sessionId: sessionId,
            title: title,
            worktree: worktree,
            canArchive: activeConnectionManager.capabilities.supportsSessionArchive,
            recentsAction: recentsAction,
            // An active session stays in Recents: the entry shows, disabled, with the reason.
            recentsRemovalBlocked: recentsAction == .remove ? candidate?.activeReason : nil,
            // Mark as read goes with the Recents entries; a read or active session has none.
            canMarkRead: recentsAction != nil && candidate.map(Self.canMarkRead) == true
        )
    }

    /// Dismissal from the sheet chrome. Action handlers hide the sheet themselves and
    /// keep the target alive for the dialog they open.
    func dismissSessionActions() {
        if sessionActionsState.sheetVisible {
            ProductAnalytics.logUserAction(
                screenId: ProductAnalytics.Screen.homeSessionActions,
                actionId: ProductAnalytics.Action.sessionActionsDismiss
            )
        }
        sessionActionsRegion.dismissSheet()
    }

    func openSessionRename() {
        guard sessionActionsState.target != nil else { return }
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.homeSessionActions,
            actionId: ProductAnalytics.Action.sessionActionsRename
        )
        ProductAnalytics.logScreenView(
            screenId: ProductAnalytics.Screen.homeRenameSession,
            presentation: ProductAnalytics.Presentation.dialog,
            trigger: ProductAnalytics.Trigger.present
        )
        loggedRenameTitleEdit = false
        sessionActionsRegion.chooseRename()
    }

    func updateSessionRenameDraft(_ text: String) {
        // Once per dialog: the title text itself must never reach Analytics.
        if !loggedRenameTitleEdit {
            loggedRenameTitleEdit = true
            ProductAnalytics.logUserAction(
                screenId: ProductAnalytics.Screen.homeRenameSession,
                actionId: ProductAnalytics.Action.homeRenameEditTitle
            )
        }
        sessionActionsRegion.updateRenameDraft(text)
    }

    func cancelSessionRename() {
        guard !sessionActionsState.renameDialog.isSubmitting else { return }
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.homeRenameSession,
            actionId: ProductAnalytics.Action.homeRenameCancel
        )
        sessionActionsRegion.cancelRename()
    }

    func confirmSessionRename() async {
        if let outcome = await sessionActionsRegion.confirmRename() {
            logHomeRename(outcome: outcome)
        }
    }

    private func logHomeRename(outcome: String) {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.homeRenameSession,
            actionId: ProductAnalytics.Action.homeRenameSave,
            parameters: [ProductAnalytics.Param.outcome: outcome]
        )
    }

    func openSessionFork() {
        guard sessionActionsState.target != nil else { return }
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.homeSessionActions,
            actionId: ProductAnalytics.Action.sessionActionsFork
        )
        ProductAnalytics.logScreenView(
            screenId: ProductAnalytics.Screen.homeForkSession,
            presentation: ProductAnalytics.Presentation.dialog,
            trigger: ProductAnalytics.Trigger.present
        )
        loggedForkTitleEdit = false
        sessionActionsRegion.chooseFork()
    }

    func updateSessionForkDraft(_ text: String) {
        if !loggedForkTitleEdit {
            loggedForkTitleEdit = true
            ProductAnalytics.logUserAction(
                screenId: ProductAnalytics.Screen.homeForkSession,
                actionId: ProductAnalytics.Action.homeForkEditTitle
            )
        }
        sessionActionsRegion.updateForkDraft(text)
    }

    func cancelSessionFork() {
        guard !sessionActionsState.forkDialog.isSubmitting else { return }
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.homeForkSession,
            actionId: ProductAnalytics.Action.homeForkCancel
        )
        sessionActionsRegion.cancelFork()
    }

    func confirmSessionFork() async {
        if let outcome = await sessionActionsRegion.confirmFork() {
            logHomeFork(outcome: outcome)
            if outcome == ProductAnalytics.Outcome.success {
                ProductAnalytics.logScreenView(
                    screenId: ProductAnalytics.Screen.homeForkResult,
                    presentation: ProductAnalytics.Presentation.dialog,
                    trigger: ProductAnalytics.Trigger.present
                )
            }
        }
    }

    private func logHomeFork(outcome: String) {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.homeForkSession,
            actionId: ProductAnalytics.Action.homeForkConfirm,
            parameters: [ProductAnalytics.Param.outcome: outcome]
        )
    }

    func chooseSessionForkOpen() {
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.homeForkResult,
            actionId: ProductAnalytics.Action.homeForkOpen
        )
        projectList.setPendingSessionOpen(sessionActionsRegion.takeForkedOpenTarget())
    }

    func chooseSessionForkStay() {
        if sessionActionsState.forkResult.isVisible {
            ProductAnalytics.logUserAction(
                screenId: ProductAnalytics.Screen.homeForkResult,
                actionId: ProductAnalytics.Action.homeForkStay
            )
        }
        sessionActionsRegion.clearForkedOpenTarget()
    }

    func archiveSessionAction() async {
        guard sessionActionsState.target != nil, sessionActionsState.canArchive, !sessionActionsState.actionInFlight else { return }
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.homeSessionActions,
            actionId: ProductAnalytics.Action.sessionActionsArchive
        )
        forgetRecentsRemoval(await sessionActionsRegion.chooseArchive())
    }

    func requestDeleteSessionAction() {
        guard sessionActionsState.target != nil else { return }
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.homeSessionActions,
            actionId: ProductAnalytics.Action.sessionActionsDelete
        )
        ProductAnalytics.logScreenView(
            screenId: ProductAnalytics.Screen.homeDeleteSessionConfirm,
            presentation: ProductAnalytics.Presentation.dialog,
            trigger: ProductAnalytics.Trigger.present
        )
        sessionActionsRegion.chooseDelete()
    }

    func cancelDeleteSessionAction() {
        guard !sessionActionsState.actionInFlight else { return }
        if sessionActionsState.deleteConfirmVisible {
            ProductAnalytics.logUserAction(
                screenId: ProductAnalytics.Screen.homeDeleteSessionConfirm,
                actionId: ProductAnalytics.Action.homeDeleteCancel
            )
        }
        sessionActionsRegion.dismissDeleteConfirm()
    }

    func confirmDeleteSessionAction() async {
        guard sessionActionsState.target != nil, !sessionActionsState.actionInFlight else { return }
        ProductAnalytics.logUserAction(
            screenId: ProductAnalytics.Screen.homeDeleteSessionConfirm,
            actionId: ProductAnalytics.Action.homeDeleteConfirm
        )
        forgetRecentsRemoval(await sessionActionsRegion.confirmDelete())
    }

    /// Recounts the ⋯ menu's Archived sessions entry for Home scope `scopeID`; the view calls it
    /// as the menu opens.
    func refreshArchivedMenu(scopeID: String, worktreesEnabled: Bool) {
        archivedMenu.refresh(scopeID: scopeID, projects: homeProjects, worktreesEnabled: worktreesEnabled)
    }

    static func suggestedForkTitle(for title: String) -> String {
        let trimmed = title.trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty ? "Forked session" : "Fork of \(trimmed)"
    }

    // MARK: - Load more

    /// Near the end of Home's list: grows the window of every directory in the scope that has
    /// more. `scopeId` is the selected filter (All, a project, or a worktree scope).
    func loadMoreSessions(scopeId: String) {
        projectList.loadMore(scopeId: scopeId)
    }

    /// The loading footer under Home's list: a load more runs and the scope still has more.
    func showsLoadMoreFooter(scopeId: String) -> Bool {
        projectList.showsLoadMoreFooter(scopeId: scopeId)
    }

    /// Whether a directory of the scope has older sessions to load. A window whose refresh failed
    /// stays out until a refresh succeeds, so paging never retries in a loop.
    func canLoadMoreSessions(scopeId: String) -> Bool {
        projectList.canLoadMore(scopeId: scopeId)
    }
}

/// One finished Add project, so the same path added twice still reads as a change.
struct HomeAddedProject: Equatable {
    let path: String
    let id = UUID()
}
