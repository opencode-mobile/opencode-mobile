package dev.opencode.mobile.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.opencode.mobile.ProductAnalytics
import dev.opencode.mobile.ProductPresentedScreenViewEffect
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.connection.ConnectionProfile
import dev.opencode.mobile.domain.connection.ConnectionProfileIdentity
import dev.opencode.mobile.domain.filesystem.ServerPathPolicy
import dev.opencode.mobile.domain.home.HomeCompactRowPath
import dev.opencode.mobile.domain.home.HomeProject
import dev.opencode.mobile.domain.home.HomeProjectGrouping
import dev.opencode.mobile.domain.home.HomeProjectPickerState
import dev.opencode.mobile.domain.home.HomeScope
import dev.opencode.mobile.domain.home.HomeSessionLocation
import dev.opencode.mobile.domain.home.HomeWorktreeSession
import dev.opencode.mobile.domain.home.HomeWorktreesSnapshot
import dev.opencode.mobile.domain.home.RecentWindow
import dev.opencode.mobile.domain.preferences.HomeDisplayPreferences
import dev.opencode.mobile.domain.preferences.HomeStyle
import dev.opencode.mobile.domain.session.NewSessionDraftStart
import dev.opencode.mobile.domain.session.SessionBusyStatus
import dev.opencode.mobile.domain.session.SessionIdleOutcome
import dev.opencode.mobile.domain.session.SessionSummary
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.domain.text.resolve
import dev.opencode.mobile.domain.time.RelativeTimeFormatting
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.ui.archived.HomeArchivedMenuEntry
import dev.opencode.mobile.ui.components.BadgeEditRing
import dev.opencode.mobile.ui.components.BadgeSubject
import dev.opencode.mobile.ui.components.BottomSheetEntryDecorator
import dev.opencode.mobile.ui.components.OpenCodeBottomSheet
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetEntry
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetHeaderTextAction
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetHeight
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetKeyboard
import dev.opencode.mobile.ui.components.OpenCodeButton
import dev.opencode.mobile.ui.components.OpenCodeButtonContrast
import dev.opencode.mobile.ui.components.OpenCodeButtonVariant
import dev.opencode.mobile.ui.components.OpenCodeDialog
import dev.opencode.mobile.ui.components.OpenCodeDialogOption
import dev.opencode.mobile.ui.components.OpenCodeDialogTextField
import dev.opencode.mobile.ui.components.OpenCodeEmptyState
import dev.opencode.mobile.ui.components.OpenCodeEmptyStateAction
import dev.opencode.mobile.ui.components.OpenCodeListItem
import dev.opencode.mobile.ui.components.OpenCodeListItemStyle
import dev.opencode.mobile.ui.components.OpenCodeOverflowMenuEntry
import dev.opencode.mobile.ui.components.OpenCodeSectionHeader
import dev.opencode.mobile.ui.components.OpenCodeSessionConnectionStatus
import dev.opencode.mobile.ui.components.OpenCodeSnackbarHost
import dev.opencode.mobile.ui.components.refreshPullAxisGuard
import dev.opencode.mobile.ui.components.OpenCodeSnackbarMessage
import dev.opencode.mobile.ui.components.OpenCodeStatusStack
import dev.opencode.mobile.ui.components.OpenCodeStatusStackReveal
import dev.opencode.mobile.ui.components.OpenCodeTopBar
import dev.opencode.mobile.ui.components.OpenCodeTopBarAction
import dev.opencode.mobile.ui.components.OpenCodeTopBarOverflowHost
import dev.opencode.mobile.ui.components.OpenCodeTopBarSubtitleAccessory
import dev.opencode.mobile.ui.components.SessionList
import dev.opencode.mobile.ui.components.SessionListFilterTab
import dev.opencode.mobile.ui.components.SessionListGrouping
import dev.opencode.mobile.ui.components.SessionListLocationPart
import dev.opencode.mobile.ui.components.SessionListProjectPickerRows
import dev.opencode.mobile.ui.components.SessionListProjectPickerTags
import dev.opencode.mobile.ui.components.SessionListScopeLoad
import dev.opencode.mobile.ui.components.SessionListSession
import dev.opencode.mobile.ui.components.SessionListStatus
import dev.opencode.mobile.ui.components.StartDecorator
import dev.opencode.mobile.ui.components.canMarkAsRead
import dev.opencode.mobile.ui.components.visibleForFilter
import dev.opencode.mobile.ui.components.resolvedBadge
import dev.opencode.mobile.ui.components.showsDock
import dev.opencode.mobile.ui.components.staysInRecentsLabel
import dev.opencode.mobile.ui.connection.ConnectionOnboardingScreen
import dev.opencode.mobile.ui.connection.listCaption
import dev.opencode.mobile.ui.connection.listStatus
import dev.opencode.mobile.ui.icon.ItemIconEditorSheet
import dev.opencode.mobile.ui.icon.ItemIconEditorViewModel
import dev.opencode.mobile.ui.icon.ItemIconTarget
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.keyboard.KeyboardShortcutAction
import dev.opencode.mobile.ui.keyboard.KeyboardShortcutHandler
import dev.opencode.mobile.ui.keyboard.KeyboardShortcutRules
import dev.opencode.mobile.ui.keyboard.SessionStepDirection
import dev.opencode.mobile.ui.sessionchat.SessionConnectionStatus
import dev.opencode.mobile.ui.settings.RecentWindowPickerSheet
import dev.opencode.mobile.ui.text.ResourcesUiTextLookup
import dev.opencode.mobile.ui.text.resolve
import dev.opencode.mobile.ui.viewoptions.HomeViewOptionsSheet
import dev.opencode.mobile.ui.worktrees.WorktreesTags
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Long-press session actions on home: sheet, rename/fork dialogs, delete confirm. */
data class HomeSessionActionsCallbacks(
    val onSessionLongPress: (SessionListSession) -> Unit = {},
    val onDismissSheet: () -> Unit = {},
    val onChooseRename: () -> Unit = {},
    val onRenameDraftChange: (String) -> Unit = {},
    val onCancelRename: () -> Unit = {},
    val onConfirmRename: () -> Unit = {},
    val onChooseFork: () -> Unit = {},
    val onForkDraftChange: (String) -> Unit = {},
    val onCancelFork: () -> Unit = {},
    val onConfirmFork: () -> Unit = {},
    val onForkOpen: () -> Unit = {},
    val onForkStay: () -> Unit = {},
    val onChooseArchive: () -> Unit = {},
    val onChooseDelete: () -> Unit = {},
    val onConfirmDelete: () -> Unit = {},
    val onDismissDeleteConfirm: () -> Unit = {},
    /** Hide from Recents or Show in Recents (#1217). */
    val onChooseRecentsAction: () -> Unit = {},
    /** Mark as read, on an unread finished session (Recents style). */
    val onChooseMarkAsRead: () -> Unit = {},
)

@Composable
fun MainScreen(
    onSettingsClick: () -> Unit,
    onTerminalClick: () -> Unit = {},
    onArchivedSessionsClick: (scopeId: String) -> Unit = {},
    onWorktreesClick: () -> Unit = {},
    /** Recents style's Show all sessions (#1217): pushes All sessions, starting on Home's scope. */
    onShowAllSessions: (homeFilterId: String) -> Unit = {},
    onSessionClick: (SessionOpenTarget) -> Unit,
    onEditConnectionClick: (dev.opencode.mobile.domain.connection.ConnectionProfile?) -> Unit,
    onConnectClick: () -> Unit,
    onAddServerClick: () -> Unit = onConnectClick,
    onManageServersClick: () -> Unit = onSettingsClick,
    modifier: Modifier = Modifier,
    selectedSessionId: String? = null,
    sessionKeyboardNavigationEnabled: Boolean = false,
    /** Whether Home shows its sessions with nothing over them: no sheet, dialog, menu, or search. */
    onHomeIdleChange: (Boolean) -> Unit = {},
    /**
     * Home is the visible, idle screen and What's new has decided this launch; the Recents promo
     * (#1238) may show. [whatsNewOfferedThisLaunch] keeps it away on a launch with notes.
     */
    recentsPromoReady: Boolean = false,
    whatsNewOfferedThisLaunch: Boolean = false,
    viewModel: MainScreenViewModel = hiltViewModel(),
    searchViewModel: SessionSearchViewModel = hiltViewModel(),
) {
    val home by viewModel.uiState.collectAsStateWithLifecycle()
    val searchState by searchViewModel.uiState.collectAsStateWithLifecycle()
    // Read through derived state so the list that asks "can load more" only recomposes when the
    // paging set changes, not on every Home state change.
    val moreSessionDirectories by remember { derivedStateOf { home.paging.moreSessionDirectories } }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.onHomeRevealed()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.markHomeHidden()
    }
    LaunchedEffect(recentsPromoReady, whatsNewOfferedThisLaunch) {
        if (!recentsPromoReady) return@LaunchedEffect
        // Let Home settle first, as on iOS; anything that opens meanwhile cancels this.
        delay(RECENTS_PROMO_SETTLE_MS)
        viewModel.onHomeIdleForRecentsPromo(whatsNewOfferedThisLaunch)
    }
    RecentsPromoSheet(
        visible = home.recentsPromoVisible,
        onTry = viewModel::tryRecentsFromPromo,
        onDismiss = viewModel::dismissRecentsPromo,
    )
    val iconEditor: ItemIconEditorViewModel = hiltViewModel()
    MainScreen(
        uiState = home.content,
        isRefreshing = home.isRefreshing,
        liveUpdatesConnectionStatus = home.liveConnectionStatus,
        removalSnackbar = home.snackbar?.toSnackbarMessage(),
        onSnackbarAction = viewModel::onSnackbarAction,
        recents = home.recents,
        onRemoveFromRecents = viewModel::removeFromRecents,
        onMarkAsRead = viewModel::markAsRead,
        onMarkAllAsRead = viewModel::markAllAsRead,
        onSwipeCancelled = viewModel::recentsSwipeCancelled,
        onMarkAllVisibilityChanged = viewModel::markAllVisibilityChanged,
        onRecentsReorderTick = viewModel::onRecentsReorderTick,
        sessionActions = home.sessionActions,
        revealNewestToken = home.revealNewestToken,
        pendingScopeRequest = home.pendingScopeRequest,
        onConsumePendingScopeRequest = viewModel::consumePendingScopeRequest,
        onRetryProjectLoad = viewModel::retryProjectLoad,
        loadingMoreScopeId = home.paging.loadingMoreScopeId,
        onLoadMoreSessions = viewModel::loadMoreSessions,
        onShowBranches = viewModel::showBranches,
        canLoadMoreSessions = { scopeId, worktreesEnabled ->
            viewModel.canLoadMoreSessions(moreSessionDirectories, scopeId, worktreesEnabled)
        },
        serversChrome = home.servers,
        sessionActionsCallbacks = viewModel.homeSessionActionsCallbacks(),
        onSettingsClick = onSettingsClick,
        onTerminalClick = onTerminalClick,
        archivedMenu = home.archivedMenu,
        onHomeMenuOpen = viewModel::refreshArchivedMenu,
        onArchivedSessionsClick = onArchivedSessionsClick,
        onWorktreesClick = onWorktreesClick,
        onShowAllSessions = onShowAllSessions,
        onSessionClick = { target ->
            viewModel.onSessionOpened(target.sessionId)
            onSessionClick(target)
        },
        onRetryProbe = viewModel::retryProbe,
        onEditConnection = { viewModel.requestEditConnection(onEditConnectionClick) },
        onConnectClick = onConnectClick,
        onRefresh = viewModel::pullToRefresh,
        onAddProjectClick = viewModel::showAddProjectSheet,
        onDismissAddProject = viewModel::dismissAddProjectSheet,
        addProjectCallbacks =
            AddProjectSheetCallbacks(
                onFieldChange = viewModel::updateAddProjectField,
                onUp = viewModel::addProjectUp,
                onSelectRoot = viewModel::selectAddProjectRoot,
                onOpenFolder = viewModel::openAddProjectFolder,
                onSelectSuggestion = viewModel::selectAddProjectSuggestion,
                onRetry = viewModel::retryAddProjectListing,
                onConfirm = viewModel::confirmAddProject,
                onBrowse = viewModel::browseAddProjectFolders,
                onCloseBrowser = viewModel::closeAddProjectBrowser,
                onSubmitField = viewModel::submitAddProjectField,
                onFolderRowAppeared = viewModel::addProjectFolderRowAppeared,
                onFolderRowDisappeared = viewModel::addProjectFolderRowDisappeared,
            ),
        onNewSession = viewModel::openNewSession,
        onConsumePendingOpenSession = viewModel::consumePendingOpenSession,
        onRemoveProject = viewModel::requestRemoveProject,
        onReorderProjects = viewModel::reorderProjects,
        onConfirmRemoveProject = viewModel::confirmRemoveProject,
        onDismissProjectRemoval = viewModel::dismissProjectRemoval,
        onConsumeProjectRemovalSnackbar = viewModel::consumeProjectRemovalSnackbar,
        onTitleClick = viewModel::showServersSheet,
        onDismissServersSheet = viewModel::dismissServersSheet,
        onEditServerIcon = { profile ->
            iconEditor.open(ItemIconTarget.Server(profile.id, profile.displayName, ConnectionProfileIdentity.hostLabel(profile.baseUrl)))
        },
        onEditProjectIcon = { tab ->
            val server = home.servers.active
            val badge = tab.badge
            if (server != null && badge != null) {
                iconEditor.open(ItemIconTarget.Project(server.id, badge.key, badge.name, server.displayName))
            }
        },
        onSwitchProfile = viewModel::switchProfile,
        onAddServerClick = {
            viewModel.dismissServersSheet()
            onAddServerClick()
        },
        onManageServersClick = {
            viewModel.dismissServersSheet()
            onManageServersClick()
        },
        onRepairServerClick = {
            viewModel.dismissServersSheet()
            viewModel.requestRepairServer(onEditConnectionClick)
        },
        modifier = modifier,
        selectedSessionId = selectedSessionId,
        sessionKeyboardNavigationEnabled = sessionKeyboardNavigationEnabled,
        onHomeIdleChange = onHomeIdleChange,
        search =
            HomeSessionSearch(
                state = searchState,
                callbacks =
                    SessionSearchCallbacks(
                        onClose = searchViewModel::close,
                        onQueryChange = searchViewModel::updateQuery,
                        onEscape = searchViewModel::escape,
                        onSelectScope = searchViewModel::selectScope,
                        onSearchAllProjects = searchViewModel::searchAllProjects,
                        onToggleIncludeArchived = searchViewModel::toggleIncludeArchived,
                        onIncludeArchived = searchViewModel::includeArchived,
                    ),
                onOpen = searchViewModel::open,
                onHomeChanged = searchViewModel::homeChanged,
            ),
    )
    ItemIconEditorSheet(viewModel = iconEditor)
}

/** A saved server's badge in the Servers sheet; with [onEditIcon] it carries the pencil and opens the icon editor on its own. */
@Composable
private fun serverBadgeDecorator(
    profile: ConnectionProfile,
    onEditIcon: (() -> Unit)?,
): StartDecorator.Letter {
    val badge = resolvedBadge(BadgeSubject.server(profile.id, profile.displayName))
    return StartDecorator.Letter(
        glyph = badge.glyph,
        accent = badge.accent,
        editable = onEditIcon != null,
        onEdit = onEditIcon,
        editLabel = stringResource(R.string.item_icon_edit),
        // The "Using now" card and the "Switch to" rows both sit on the sheet's surface.
        editRing = BadgeEditRing.Surface,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MainScreen(
    uiState: MainScreenUiState,
    liveUpdatesConnectionStatus: SessionConnectionStatus,
    removalSnackbar: OpenCodeSnackbarMessage?,
    onSettingsClick: () -> Unit,
    onTerminalClick: () -> Unit = {},
    onWorktreesClick: () -> Unit = {},
    onShowAllSessions: (homeFilterId: String) -> Unit = {},
    onSessionClick: (SessionOpenTarget) -> Unit,
    onEditConnection: () -> Unit,
    onConnectClick: () -> Unit,
    onRetryProbe: () -> Unit,
    onRefresh: () -> Unit,
    onAddProjectClick: () -> Unit,
    onDismissAddProject: () -> Unit,
    onNewSession: (NewSessionDraftStart) -> Unit,
    /** Takes the pending open; false when another screen already opened it. */
    onConsumePendingOpenSession: (SessionOpenTarget) -> Boolean,
    onRemoveProject: (String) -> Unit,
    onConfirmRemoveProject: () -> Unit,
    onDismissProjectRemoval: () -> Unit,
    onConsumeProjectRemovalSnackbar: () -> Unit,
    modifier: Modifier = Modifier,
    onReorderProjects: (List<String>) -> Unit = {},
    addProjectCallbacks: AddProjectSheetCallbacks = AddProjectSheetCallbacks(),
    isRefreshing: Boolean = false,
    sessionActions: HomeSessionActionsUiState = HomeSessionActionsUiState(),
    sessionActionsCallbacks: HomeSessionActionsCallbacks = HomeSessionActionsCallbacks(),
    revealNewestToken: Int = 0,
    pendingScopeRequest: HomeScopeRequest? = null,
    onConsumePendingScopeRequest: () -> Unit = {},
    onRetryProjectLoad: (String) -> Unit = {},
    /** Scope whose older sessions are loading; its list shows a spinner at the end. */
    loadingMoreScopeId: String? = null,
    onLoadMoreSessions: (scopeId: String, worktreesEnabled: Boolean) -> Unit = { _, _ -> },
    /** Worktree directories a Home surface shows a branch for now; only those are looked up (#1124). */
    onShowBranches: (HomeBranchLookups.Source, List<String>) -> Unit = { _, _ -> },
    /** Whether a scope has older sessions to load; an empty scope keeps loading until it shows rows. */
    canLoadMoreSessions: (scopeId: String, worktreesEnabled: Boolean) -> Boolean = { _, _ -> false },
    serversChrome: HomeServersChrome = HomeServersChrome(),
    onTitleClick: () -> Unit = {},
    onDismissServersSheet: () -> Unit = {},
    /** Opens a saved server's icon editor from its badge in the Servers sheet; null hides the pencil. */
    onEditServerIcon: ((ConnectionProfile) -> Unit)? = null,
    /** Opens a project's icon editor from Filter by project. */
    onEditProjectIcon: ((SessionListFilterTab) -> Unit)? = null,
    onSwitchProfile: (String) -> Unit = {},
    onAddServerClick: () -> Unit = {},
    onManageServersClick: () -> Unit = {},
    onRepairServerClick: () -> Unit = {},
    selectedSessionId: String? = null,
    sessionKeyboardNavigationEnabled: Boolean = false,
    search: HomeSessionSearch = HomeSessionSearch(),
    /** Home menu's Archived sessions entry; null leaves it out (no archive support). */
    archivedMenu: HomeArchivedMenuEntry? = null,
    onHomeMenuOpen: (scopeId: String, worktreesEnabled: Boolean) -> Unit = { _, _ -> },
    onArchivedSessionsClick: (scopeId: String) -> Unit = {},
    /** Whether Home shows its sessions with nothing over them: no sheet, dialog, menu, or search. */
    onHomeIdleChange: (Boolean) -> Unit = {},
    /** The snackbar's button was tapped; receives the snackbar id. */
    onSnackbarAction: (Long) -> Unit = {},
    homeStyle: HomeStyle = HomeDisplayPreferences.homeStyle,
    recents: HomeRecentsUiState = HomeRecentsUiState(clockEpochMs = System.currentTimeMillis()),
    onRemoveFromRecents: (String) -> Unit = {},
    /** Short swipe on an unread finished Recent row. */
    onMarkAsRead: (String) -> Unit = {},
    /** Home menu's Mark all as read, with the selected scope id. */
    onMarkAllAsRead: (scopeId: String) -> Unit = {},
    onSwipeCancelled: (String) -> Unit = {},
    onMarkAllVisibilityChanged: (Boolean) -> Unit = {},
    onRecentsReorderTick: () -> Unit = {},
) {
    val pendingOpenSession = (uiState as? MainScreenUiState.Loaded)?.pendingOpenSession
    LaunchedEffect(pendingOpenSession) {
        pendingOpenSession?.let { target ->
            if (onConsumePendingOpenSession(target)) onSessionClick(target)
        }
    }
    val showAddSheet =
        when (uiState) {
            is MainScreenUiState.Empty -> uiState.showAddProjectSheet
            is MainScreenUiState.Loaded -> uiState.showAddProjectSheet
            else -> false
        }
    val addProjectSheet =
        when (uiState) {
            is MainScreenUiState.Empty -> uiState.addProjectSheet
            is MainScreenUiState.Loaded -> uiState.addProjectSheet
            else -> null
        }

    // Each server keeps its own project scope: a server with one project must not narrow the
    // next server's Home to that project, and switching back restores where the user was.
    var scopeByServer by rememberSaveable { mutableStateOf(mapOf<String, String>()) }
    val scopeServerId = serversChrome.active?.id.orEmpty()
    val selectedFilterId = scopeByServer[scopeServerId] ?: SessionListFilterTab.ALL_ID
    var homeMenuExpanded by rememberSaveable { mutableStateOf(false) }
    // Saveable like the picker it mirrors, so a restored open picker never reads as idle Home.
    var projectPickerShown by rememberSaveable { mutableStateOf(false) }
    var viewOptionsShown by rememberSaveable { mutableStateOf(false) }

    /** Height of Home's floating dock (Add project, New session); the snackbar sits above it. */
    var homeDockHeight by remember { mutableStateOf(0.dp) }
    val serverSwitchCrossfade = rememberServerSwitchCrossfadeState()
    val serverSwitchScope = rememberCoroutineScope()
    val recentsStyle = homeStyle == HomeStyle.Recents
    val homeIdle =
        (uiState is MainScreenUiState.Loaded || uiState is MainScreenUiState.Empty) &&
            !showAddSheet &&
            !serversChrome.sheetVisible &&
            !sessionActions.sheetVisible &&
            !sessionActions.hasOpenDialog &&
            (uiState as? MainScreenUiState.Loaded)?.pendingProjectRemoval == null &&
            pendingOpenSession == null &&
            !homeMenuExpanded &&
            !search.state.open &&
            !projectPickerShown &&
            !viewOptionsShown
    LaunchedEffect(homeIdle) { onHomeIdleChange(homeIdle) }
    // Counts only: the menu subtitle needs no session list.
    val loadedWorktrees =
        (uiState as? MainScreenUiState.Loaded)?.let { state ->
            remember(state.projects, state.home.inventories) {
                HomeWorktreesSnapshot(
                    projects = state.projects,
                    removableDirectories = state.home.removableWorktreeDirectories(state.projects),
                    worktreesLoaded = state.home.inventories.isNotEmpty(),
                )
            }
        }
    val archivedMenuEntry =
        archivedMenu?.let { entry ->
            val scopeTitle = entry.scopeTitle.resolve()
            OpenCodeOverflowMenuEntry(
                title = stringResource(R.string.archived_sessions_title),
                icon = OpenCodeIcons.Archive,
                subtitle =
                    entry.count?.let { stringResource(R.string.home_menu_archived_count, it, scopeTitle) } ?: scopeTitle,
                testTag = HomeMenu.ARCHIVED_SESSIONS_TEST_TAG,
                onClick = {
                    homeMenuExpanded = false
                    onArchivedSessionsClick(selectedFilterId)
                },
            )
        }
    val worktreesEnabled = HomeDisplayPreferences.showsWorktrees
    val loaded = uiState as? MainScreenUiState.Loaded
    val homeSessions = rememberHomeSessionRows(loaded, worktreesEnabled, recents)
    val chromeProjects = rememberHomeChromeProjects(loaded, homeSessions)
    // Recents' Mark all as read: shown while the selected scope lists an unread finished session.
    val unreadInScope =
        remember(homeSessions, selectedFilterId, recentsStyle) {
            recentsStyle && homeSessions.visibleForFilter(selectedFilterId).any { it.canMarkAsRead() }
        }
    LaunchedEffect(homeMenuExpanded, unreadInScope) {
        if (homeMenuExpanded) onMarkAllVisibilityChanged(unreadInScope)
    }
    val markAllAsReadEntry =
        OpenCodeOverflowMenuEntry(
            title = stringResource(R.string.recents_mark_all_as_read),
            icon = OpenCodeIcons.Check,
            testTag = HomeMenu.MARK_ALL_AS_READ_TEST_TAG,
            onClick = {
                homeMenuExpanded = false
                onMarkAllAsRead(selectedFilterId)
            },
        ).takeIf { unreadInScope }
    val showTerminalAction =
        SessionListHomeChrome.terminalAction(chromeProjects) is SessionListHomeChrome.TerminalAction.OpenCatalog
    LaunchedEffect(loaded, worktreesEnabled) {
        loaded?.let { search.onHomeChanged(SessionSearchHome.from(it, worktreesEnabled)) }
    }
    // Another server: what search found belongs to the old one, so search closes.
    val searchServerId = serversChrome.active?.id
    var searchedServerId by rememberSaveable { mutableStateOf(searchServerId) }
    LaunchedEffect(searchServerId) {
        if (searchServerId != searchedServerId) {
            searchedServerId = searchServerId
            search.callbacks.onClose()
        }
    }
    val openSearch: () -> Unit = {
        search.onOpen(homeScopeId(selectedFilterId, loaded?.projects.orEmpty(), worktreesEnabled))
    }
    // Ctrl+F: Search sessions, wherever Home shows its projects.
    KeyboardShortcutHandler(KeyboardShortcutAction.SearchSessions, enabled = loaded != null, onShortcut = openSearch)
    // Feature entries go in `features`, top to bottom; HomeMenu adds Settings last.
    val homeMenuEntries =
        HomeMenu.entries(
            features =
                listOfNotNull(
                    // Search needs Home's sessions, so it waits for a loaded Home.
                    OpenCodeOverflowMenuEntry(
                        title = stringResource(R.string.session_search_title),
                        icon = OpenCodeIcons.Search,
                        onClick = openSearch,
                        testTag = SessionSearchTags.MENU_ENTRY,
                    ).takeIf { loaded != null },
                    markAllAsReadEntry,
                    archivedMenuEntry,
                    OpenCodeOverflowMenuEntry(
                        title = stringResource(R.string.worktrees_title),
                        icon = OpenCodeIcons.CallSplit,
                        subtitle = loadedWorktrees?.let { worktreesMenuSubtitle(it) },
                        onClick = {
                            homeMenuExpanded = false
                            ProductAnalytics.logUserAction(
                                screenId = ProductAnalytics.Screen.HOME,
                                actionId = ProductAnalytics.Action.HOME_OPEN_WORKTREES,
                            )
                            onWorktreesClick()
                        },
                        testTag = WorktreesTags.MENU_ENTRY,
                    ),
                    HomeMenu.viewOptionsEntry(
                        title = stringResource(R.string.view_options_title),
                        onClick = {
                            homeMenuExpanded = false
                            ProductAnalytics.logUserAction(
                                screenId = ProductAnalytics.Screen.HOME,
                                actionId = ProductAnalytics.Action.HOME_OPEN_VIEW_OPTIONS,
                            )
                            viewOptionsShown = true
                        },
                    ),
                ),
            settingsTitle = stringResource(R.string.common_settings),
            onSettingsClick = {
                ProductAnalytics.logUserAction(
                    screenId = ProductAnalytics.Screen.HOME,
                    actionId = ProductAnalytics.Action.HOME_OPEN_SETTINGS,
                )
                onSettingsClick()
            },
        )
    val startNewSession: (SessionListHomeChrome.NewSessionAction) -> Unit = { action ->
        when (action) {
            SessionListHomeChrome.NewSessionAction.None -> Unit
            is SessionListHomeChrome.NewSessionAction.OpenDraft -> onNewSession(action.start)
        }
    }

    ProductPresentedScreenViewEffect(
        screenId = ProductAnalytics.Screen.HOME_CONNECTION_EMPTY,
        presentation = ProductAnalytics.Presentation.EMBEDDED,
        visible = uiState is MainScreenUiState.Disconnected,
    )
    ProductPresentedScreenViewEffect(
        screenId = ProductAnalytics.Screen.HOME_PROBE_FAILED,
        presentation = ProductAnalytics.Presentation.EMBEDDED,
        visible = uiState is MainScreenUiState.ProbeFailed,
    )
    ProductPresentedScreenViewEffect(
        screenId = ProductAnalytics.Screen.HOME_ADD_PROJECT,
        presentation = ProductAnalytics.Presentation.SHEET,
        visible = showAddSheet,
    )
    ProductPresentedScreenViewEffect(
        screenId = ProductAnalytics.Screen.HOME_REMOVE_PROJECT_CONFIRM,
        presentation = ProductAnalytics.Presentation.DIALOG,
        visible = (uiState as? MainScreenUiState.Loaded)?.pendingProjectRemoval != null,
    )

    Box(modifier = modifier.fillMaxSize()) {
        val activeServerId = serversChrome.active?.id.orEmpty()
        // A server switch crossfades the whole Home, top bar included: the previous server's
        // title, status and rows fade out together over the next server's.
        ServerSwitchCrossfade(state = serverSwitchCrossfade, serverId = activeServerId, modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                OpenCodeTopBarOverflowHost(
                    expanded = homeMenuExpanded,
                    onDismissRequest = { homeMenuExpanded = false },
                    entries = homeMenuEntries,
                ) {
                    OpenCodeTopBar(
                        title = serversChrome.title.resolve(),
                        onTitleClick = if (serversChrome.isSwitcher) onTitleClick else null,
                        titleMenuExpanded = serversChrome.sheetVisible,
                        subtitleAccessory =
                            if (showsLiveUpdatesStatus(uiState)) {
                                OpenCodeTopBarSubtitleAccessory.StatusDot(
                                    liveUpdatesConnectionStatus.toOpenCodeSessionConnectionStatus(),
                                )
                            } else {
                                null
                            },
                        actions =
                            buildList {
                                if (showTerminalAction) {
                                    add(
                                        OpenCodeTopBarAction.Icon(
                                            imageVector = OpenCodeIcons.Terminal,
                                            contentDescription = stringResource(R.string.common_terminal),
                                            onClick = {
                                                ProductAnalytics.logUserAction(
                                                    screenId = ProductAnalytics.Screen.HOME,
                                                    actionId = ProductAnalytics.Action.HOME_OPEN_TERMINAL,
                                                )
                                                onTerminalClick()
                                            },
                                        ),
                                    )
                                }
                                add(
                                    OpenCodeTopBarAction.Icon(
                                        imageVector = OpenCodeIcons.MoreVert,
                                        contentDescription = stringResource(R.string.home_more_options),
                                        onClick = {
                                            ProductAnalytics.logUserAction(
                                                screenId = ProductAnalytics.Screen.HOME,
                                                actionId = ProductAnalytics.Action.HOME_OPEN_MENU,
                                            )
                                            // Before expanding, so the Archived sessions entry is in the menu from its first frame.
                                            onHomeMenuOpen(selectedFilterId, worktreesEnabled)
                                            homeMenuExpanded = true
                                        },
                                    ),
                                )
                            },
                    )
                }

                // The server's Home, below the top bar; the crossfade around the column covers both.
                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    // Each server's Home is its own composition, as list state (held rows, scroll) belongs to one server.
                    key(activeServerId) {
                        when (uiState) {
                        is MainScreenUiState.Disconnected -> {
                            Box(
                                modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                                contentAlignment = Alignment.Center,
                            ) {
                                ConnectionOnboardingScreen(
                                    onConnectClick = {
                                        ProductAnalytics.logUserAction(
                                            screenId = ProductAnalytics.Screen.HOME_CONNECTION_EMPTY,
                                            actionId = ProductAnalytics.Action.HOME_CONNECT,
                                        )
                                        onConnectClick()
                                    },
                                )
                            }
                        }
                        MainScreenUiState.Probing,
                        MainScreenUiState.Loading,
                        -> {
                            OpenCodeStatusStack(
                                title = stringResource(R.string.common_loading_sessions),
                                subtitle = stringResource(R.string.common_checking_server),
                                testTag = "homeLoading",
                                // Cold launch paints the Session Cache first; skip the loader frame when it lands in time.
                                reveal = OpenCodeStatusStackReveal.AfterGrace,
                                modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                            )
                        }
                        is MainScreenUiState.ProbeFailed -> {
                            ProbeFailedContent(
                                message = uiState.message,
                                onRetry = onRetryProbe,
                                onEditConnection = onEditConnection,
                                modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                            )
                        }
                        is MainScreenUiState.Empty,
                        is MainScreenUiState.Loaded,
                        -> {
                            val sections =
                                when (uiState) {
                                    is MainScreenUiState.Loaded -> uiState.sections
                                    else -> emptyList()
                                }
                            val projectSessionCreateError =
                                when (uiState) {
                                    is MainScreenUiState.Empty -> uiState.projectSessionCreateError
                                    is MainScreenUiState.Loaded -> uiState.projectSessionCreateError
                                    else -> null
                                }
                            HomeProjectsContent(
                                grouping =
                                    if (recentsStyle) {
                                        SessionListGrouping.Recents(
                                            removedIds = recents.removedIds,
                                            clockEpochMs = recents.clockEpochMs,
                                            onShowAllSessions = { onShowAllSessions(selectedFilterId) },
                                            onRemoveFromRecents = { session -> onRemoveFromRecents(session.id) },
                                            onMarkAsRead = { session -> onMarkAsRead(session.id) },
                                            onSwipeCancelled = onSwipeCancelled,
                                            onReorderTick = onRecentsReorderTick,
                                        )
                                    } else {
                                        SessionListGrouping.TimeLadder
                                    },
                                sections = sections,
                                sessions = homeSessions,
                                chromeProjects = chromeProjects,
                                onRetryProjectLoad = onRetryProjectLoad,
                                projectSessionCreateError = projectSessionCreateError,
                                isRefreshing = isRefreshing,
                                onRefresh = onRefresh,
                                onBrowseProjectsClick = onAddProjectClick,
                                onSessionClick = { target ->
                                    ProductAnalytics.logUserAction(
                                        screenId = ProductAnalytics.Screen.HOME,
                                        actionId = ProductAnalytics.Action.HOME_OPEN_SESSION,
                                    )
                                    onSessionClick(target)
                                },
                                onNewSessionAction = startNewSession,
                                worktreesEnabled = worktreesEnabled,
                                onRemoveProject = onRemoveProject,
                                onReorderProjects = onReorderProjects,
                                onEditProjectIcon = onEditProjectIcon,
                                removalSnackbar = removalSnackbar,
                                onSessionLongPress = sessionActionsCallbacks.onSessionLongPress,
                                projects = loaded?.projects.orEmpty(),
                                revealNewestToken = revealNewestToken,
                                pendingScopeRequest = pendingScopeRequest,
                                onConsumePendingScopeRequest = onConsumePendingScopeRequest,
                                selectedFilterId = selectedFilterId,
                                onSelectedFilterIdChange = { scopeByServer = scopeByServer + (scopeServerId to it) },
                                loadingMoreScopeId = loadingMoreScopeId,
                                onLoadMoreSessions = onLoadMoreSessions,
                                onShowBranches = onShowBranches,
                                canLoadMoreSessions = canLoadMoreSessions,
                                selectedSessionId = selectedSessionId,
                                sessionKeyboardNavigationEnabled = sessionKeyboardNavigationEnabled,
                                onProjectPickerShownChange = { projectPickerShown = it },
                                onDockHeightChange = { homeDockHeight = it },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        }
                    }
                }
            }
        }

        if (search.state.open && loaded != null) {
            SessionSearchScreen(
                state = search.state,
                callbacks = search.callbacks,
                onOpenSession = { session ->
                    ProductAnalytics.logUserAction(
                        screenId = ProductAnalytics.Screen.HOME,
                        actionId = ProductAnalytics.Action.HOME_OPEN_SESSION,
                    )
                    onSessionClick(SessionOpenTarget(sessionId = session.id, title = session.title, worktree = session.directory))
                },
                selectedSessionId = selectedSessionId,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .imePadding()
                        .navigationBarsPadding(),
            )
        }

        OpenCodeSnackbarHost(
            message = removalSnackbar,
            onDismissed = {
                onConsumeProjectRemovalSnackbar()
            },
            onAction = { message -> onSnackbarAction(message.id) },
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    // Above the floating dock while Home's list shows, as on iOS.
                    .padding(
                        bottom =
                            if ((uiState is MainScreenUiState.Loaded || uiState is MainScreenUiState.Empty) && !search.state.open) {
                                homeDockHeight
                            } else {
                                0.dp
                            },
                    ),
        )
    }

    HomeViewOptionsSheet(
        visible = viewOptionsShown,
        onDismiss = { viewOptionsShown = false },
    )

    OpenCodeBottomSheet(
        visible = serversChrome.sheetVisible,
        title = stringResource(R.string.servers_title),
        onDismissRequest = onDismissServersSheet,
        pinnedBottom = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OpenCodeButton(
                    variant = OpenCodeButtonVariant.FullWidthText(stringResource(R.string.servers_add)),
                    onClick = onAddServerClick,
                )
                OpenCodeButton(
                    variant = OpenCodeButtonVariant.FullWidthText(stringResource(R.string.home_servers_sheet_manage)),
                    contrast = OpenCodeButtonContrast.Low,
                    onClick = onManageServersClick,
                )
            }
        },
    ) {
        val active = serversChrome.active
        val signInFailed = activeServerSignInFailed(active, liveUpdatesConnectionStatus)
        val repairFooter: (@Composable () -> Unit)? =
            if (signInFailed) {
                { ServersSheetRepairFooter(onRepairClick = onRepairServerClick) }
            } else {
                null
            }
        if (active != null) {
            OpenCodeSectionHeader(title = stringResource(R.string.home_servers_sheet_using_now))
            OpenCodeListItem(
                title = active.displayName,
                subtitle = active.baseUrl.trimEnd('/'),
                caption = active.listCaption(isActive = true),
                status =
                    active.listStatus(
                        isActive = true,
                        activeLabel = stringResource(R.string.servers_status_active),
                        signInFailedLabel = stringResource(R.string.home_servers_sheet_sign_in_failed).takeIf { signInFailed },
                    ),
                style = OpenCodeListItemStyle.Card,
                startDecorator = serverBadgeDecorator(active, onEditIcon = onEditServerIcon?.let { edit -> { edit(active) } }),
                onClick = onDismissServersSheet,
                modifier = Modifier.padding(horizontal = 16.dp),
                footer = repairFooter,
            )
        }
        if (serversChrome.others.isNotEmpty()) {
            OpenCodeSectionHeader(title = stringResource(R.string.home_servers_sheet_switch_to))
            serversChrome.others.forEach { profile ->
                OpenCodeListItem(
                    title = profile.displayName,
                    subtitle = ConnectionProfileIdentity.hostLabel(profile.baseUrl),
                    caption = profile.listCaption(isActive = false),
                    status = profile.listStatus(isActive = false, activeLabel = stringResource(R.string.servers_status_active)),
                    startDecorator = serverBadgeDecorator(profile, onEditIcon = onEditServerIcon?.let { edit -> { edit(profile) } }),
                    onClick = {
                        // Home as it is now stays on top until the next server's Home paints, then
                        // fades out over it; the still is taken before the switch starts.
                        serverSwitchScope.launch {
                            serverSwitchCrossfade.freeze()
                            onSwitchProfile(profile.id)
                        }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
    }

    val pendingProjectRemoval = (uiState as? MainScreenUiState.Loaded)?.pendingProjectRemoval
    OpenCodeDialog(
        visible = pendingProjectRemoval != null,
        title = stringResource(R.string.home_remove_project_title),
        subtitle =
            pendingProjectRemoval?.let { removal ->
                stringResource(R.string.home_remove_project_message, removal.displayName)
            },
        primaryOption =
            OpenCodeDialogOption(
                title = stringResource(R.string.common_remove),
                destructive = true,
                onClick = {
                    onConfirmRemoveProject()
                },
            ),
        secondaryOption =
            OpenCodeDialogOption(
                title = stringResource(R.string.common_cancel),
                onClick = onDismissProjectRemoval,
            ),
        onDismissRequest = onDismissProjectRemoval,
    )

    HomeSessionActions(state = sessionActions, callbacks = sessionActionsCallbacks)

    AddProjectSheet(
        visible = showAddSheet,
        sheet = addProjectSheet ?: AddProjectSheetUi.empty(),
        callbacks = addProjectCallbacks,
        onDismiss = onDismissAddProject,
    )
}

/** The snackbar text in the current language. */
@Composable
internal fun HomeSnackbar.toSnackbarMessage(): OpenCodeSnackbarMessage =
    OpenCodeSnackbarMessage(text = text.resolve(), variant = variant, actionLabel = action?.label?.resolve(), id = id)

/** How long Home stays idle before the Recents promo may show; matches iOS. */
private const val RECENTS_PROMO_SETTLE_MS = 600L

@Composable
internal fun HomeSessionActions(
    state: HomeSessionActionsUiState,
    callbacks: HomeSessionActionsCallbacks,
) {
    ProductPresentedScreenViewEffect(
        screenId = ProductAnalytics.Screen.HOME_SESSION_ACTIONS,
        presentation = ProductAnalytics.Presentation.SHEET,
        visible = state.sheetVisible,
    )
    ProductPresentedScreenViewEffect(
        screenId = ProductAnalytics.Screen.HOME_RENAME_SESSION,
        presentation = ProductAnalytics.Presentation.DIALOG,
        visible = state.renameVisible,
    )
    ProductPresentedScreenViewEffect(
        screenId = ProductAnalytics.Screen.HOME_FORK_SESSION,
        presentation = ProductAnalytics.Presentation.DIALOG,
        visible = state.forkVisible,
    )
    ProductPresentedScreenViewEffect(
        screenId = ProductAnalytics.Screen.HOME_FORK_RESULT,
        presentation = ProductAnalytics.Presentation.DIALOG,
        visible = state.forkResultVisible,
    )
    ProductPresentedScreenViewEffect(
        screenId = ProductAnalytics.Screen.HOME_DELETE_SESSION_CONFIRM,
        presentation = ProductAnalytics.Presentation.DIALOG,
        visible = state.deleteConfirmVisible,
    )

    OpenCodeBottomSheet(
        visible = state.sheetVisible,
        title = stringResource(R.string.home_session_actions_title),
        onDismissRequest = callbacks.onDismissSheet,
    ) {
        // Recents (#1217): Mark as read, then the Recents entry, first as on iOS.
        if (state.canMarkRead) {
            OpenCodeBottomSheetEntry(
                title = stringResource(R.string.recents_mark_as_read),
                startDecorator = BottomSheetEntryDecorator.Icon(OpenCodeIcons.Check),
                onClick = callbacks.onChooseMarkAsRead,
            )
        }
        state.recentsAction?.let { action ->
            val blocked = state.recentsRemovalBlocked.takeIf { action == HomeRecentsSheetAction.RemoveFromRecents }
            OpenCodeBottomSheetEntry(
                title =
                    stringResource(
                        when (action) {
                            HomeRecentsSheetAction.RemoveFromRecents -> R.string.recents_remove
                            HomeRecentsSheetAction.ShowInRecents -> R.string.recents_show_in_recents
                        },
                    ),
                startDecorator =
                    BottomSheetEntryDecorator.Icon(
                        when (action) {
                            HomeRecentsSheetAction.RemoveFromRecents -> OpenCodeIcons.Close
                            HomeRecentsSheetAction.ShowInRecents -> OpenCodeIcons.Clock
                        },
                    ),
                // An active session stays in Recents: shown disabled with the reason, not hidden.
                enabled = blocked == null,
                // Show in Recents explains the All sessions row mark it clears.
                subtitle =
                    when {
                        blocked != null -> stringResource(blocked.staysInRecentsLabel())
                        action == HomeRecentsSheetAction.ShowInRecents -> stringResource(R.string.recents_removed_label)
                        else -> null
                    },
                onClick = callbacks.onChooseRecentsAction,
            )
        }
        OpenCodeBottomSheetEntry(
            title = stringResource(R.string.home_session_actions_rename),
            startDecorator = BottomSheetEntryDecorator.Icon(OpenCodeIcons.Edit),
            onClick = callbacks.onChooseRename,
        )
        OpenCodeBottomSheetEntry(
            title = stringResource(R.string.home_session_actions_fork),
            startDecorator = BottomSheetEntryDecorator.Icon(OpenCodeIcons.ContentCopy),
            onClick = callbacks.onChooseFork,
        )
        if (state.canArchive) {
            OpenCodeBottomSheetEntry(
                title = stringResource(R.string.home_session_actions_archive),
                enabled = !state.lifecycleInFlight,
                startDecorator = BottomSheetEntryDecorator.Icon(OpenCodeIcons.Archive),
                onClick = callbacks.onChooseArchive,
            )
        }
        OpenCodeBottomSheetEntry(
            title = stringResource(R.string.common_delete),
            enabled = !state.lifecycleInFlight,
            destructive = true,
            startDecorator = BottomSheetEntryDecorator.Icon(OpenCodeIcons.Close),
            onClick = callbacks.onChooseDelete,
        )
    }

    // The sheet stays composed without a target so it can play its exit motion.
    val target = state.target ?: return

    OpenCodeDialog(
        visible = state.renameVisible,
        title = stringResource(R.string.home_rename_title),
        primaryOption =
            OpenCodeDialogOption(
                title = stringResource(R.string.common_save),
                enabled = !state.renameSubmitting,
                onClick = callbacks.onConfirmRename,
            ),
        secondaryOption =
            OpenCodeDialogOption(
                title = stringResource(R.string.common_cancel),
                enabled = !state.renameSubmitting,
                onClick = callbacks.onCancelRename,
            ),
        textField =
            OpenCodeDialogTextField(
                value = state.renameDraft,
                onValueChange = callbacks.onRenameDraftChange,
                hint = stringResource(R.string.home_session_title_hint),
                enabled = !state.renameSubmitting,
                errorMessage = state.renameError?.resolve(),
            ),
        onDismissRequest = {
            if (!state.renameSubmitting) {
                callbacks.onCancelRename()
            }
        },
    )

    OpenCodeDialog(
        visible = state.forkVisible,
        title = stringResource(R.string.home_fork_title),
        primaryOption =
            OpenCodeDialogOption(
                title = stringResource(R.string.home_fork_confirm),
                enabled = !state.forkSubmitting && state.forkBlockedMessage == null,
                onClick = callbacks.onConfirmFork,
            ),
        secondaryOption =
            OpenCodeDialogOption(
                title = stringResource(R.string.common_cancel),
                enabled = !state.forkSubmitting,
                onClick = callbacks.onCancelFork,
            ),
        textField =
            OpenCodeDialogTextField(
                value = state.forkDraft,
                onValueChange = callbacks.onForkDraftChange,
                hint = stringResource(R.string.home_session_title_hint),
                enabled = !state.forkSubmitting,
                errorMessage = (state.forkError ?: state.forkBlockedMessage)?.resolve(),
            ),
        onDismissRequest = {
            if (!state.forkSubmitting) {
                callbacks.onCancelFork()
            }
        },
    )

    OpenCodeDialog(
        visible = state.forkResultVisible,
        title = stringResource(R.string.home_fork_result_title),
        subtitle = stringResource(R.string.home_fork_result_message, state.forkedTitle),
        primaryOption = OpenCodeDialogOption(title = stringResource(R.string.common_open), onClick = callbacks.onForkOpen),
        secondaryOption = OpenCodeDialogOption(title = stringResource(R.string.home_fork_result_stay), onClick = callbacks.onForkStay),
        onDismissRequest = callbacks.onForkStay,
    )

    OpenCodeDialog(
        visible = state.deleteConfirmVisible,
        title = stringResource(R.string.home_delete_title),
        subtitle = stringResource(R.string.home_delete_message, target.title),
        primaryOption =
            OpenCodeDialogOption(
                title = stringResource(R.string.common_delete),
                destructive = true,
                enabled = !state.lifecycleInFlight,
                onClick = callbacks.onConfirmDelete,
            ),
        secondaryOption =
            OpenCodeDialogOption(
                title = stringResource(R.string.common_cancel),
                enabled = !state.lifecycleInFlight,
                onClick = callbacks.onDismissDeleteConfirm,
            ),
        onDismissRequest = callbacks.onDismissDeleteConfirm,
    )
}

@Composable
private fun ProbeFailedContent(
    message: UiText,
    onRetry: () -> Unit,
    onEditConnection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OpenCodeEmptyState(
        title = stringResource(R.string.home_probe_failed_title),
        message = message.resolve().ifBlank { stringResource(R.string.home_probe_failed_message) },
        primaryAction = OpenCodeEmptyStateAction(title = stringResource(R.string.common_retry), onClick = onRetry),
        secondaryAction =
            OpenCodeEmptyStateAction(title = stringResource(R.string.home_probe_failed_edit_connection), onClick = onEditConnection),
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeProjectsContent(
    grouping: SessionListGrouping,
    sections: List<ProjectSectionUi>,
    sessions: List<SessionListSession>,
    chromeProjects: List<SessionListHomeChrome.Project>,
    onRetryProjectLoad: (String) -> Unit,
    projectSessionCreateError: UiText?,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onBrowseProjectsClick: () -> Unit,
    onSessionClick: (SessionOpenTarget) -> Unit,
    onNewSessionAction: (SessionListHomeChrome.NewSessionAction) -> Unit,
    onRemoveProject: (String) -> Unit,
    onReorderProjects: (List<String>) -> Unit,
    onEditProjectIcon: ((SessionListFilterTab) -> Unit)? = null,
    removalSnackbar: OpenCodeSnackbarMessage?,
    onSessionLongPress: (SessionListSession) -> Unit,
    projects: List<HomeProject> = emptyList(),
    revealNewestToken: Int = 0,
    pendingScopeRequest: HomeScopeRequest? = null,
    onConsumePendingScopeRequest: () -> Unit = {},
    selectedFilterId: String,
    onSelectedFilterIdChange: (String) -> Unit,
    loadingMoreScopeId: String? = null,
    onLoadMoreSessions: (scopeId: String, worktreesEnabled: Boolean) -> Unit = { _, _ -> },
    onShowBranches: (HomeBranchLookups.Source, List<String>) -> Unit = { _, _ -> },
    /** Whether a scope has older sessions to load; an empty scope keeps loading until it shows rows. */
    canLoadMoreSessions: (scopeId: String, worktreesEnabled: Boolean) -> Boolean = { _, _ -> false },
    selectedSessionId: String? = null,
    sessionKeyboardNavigationEnabled: Boolean = false,
    worktreesEnabled: Boolean = true,
    onProjectPickerShownChange: (Boolean) -> Unit = {},
    /** Height of the list's floating dock, so Home's snackbar sits above it. */
    onDockHeightChange: (Dp) -> Unit = {},
    /** A pick in the Recent window picker an empty Recent opens; the window is global (#1217). */
    onRecentWindowHoursChange: (Int) -> Unit = HomeDisplayPreferences::updateRecentWindowHours,
    modifier: Modifier = Modifier,
) {
    // Rows exactly as the list renders them for the selected filter; read by Ctrl+Tab stepping.
    val displayedSessions = remember { DisplayedSessions() }
    val openSession: (SessionListSession) -> Unit = { session ->
        ProductAnalytics.logUserAction(
            screenId = ProductAnalytics.Screen.HOME,
            actionId = ProductAnalytics.Action.HOME_OPEN_SESSION,
        )
        onSessionClick(
            SessionOpenTarget(
                sessionId = session.id,
                title = session.title,
                worktree = session.directory,
            ),
        )
    }

    fun stepSession(direction: SessionStepDirection) {
        val sessions = displayedSessions.value
        val targetId =
            KeyboardShortcutRules.adjacentSessionId(
                orderedIds = sessions.map { it.id },
                selectedId = selectedSessionId,
                direction = direction,
            ) ?: return
        sessions.firstOrNull { it.id == targetId }?.let(openSession)
    }
    KeyboardShortcutHandler(KeyboardShortcutAction.NextSession, enabled = sessionKeyboardNavigationEnabled) {
        stepSession(SessionStepDirection.Next)
    }
    KeyboardShortcutHandler(KeyboardShortcutAction.PreviousSession, enabled = sessionKeyboardNavigationEnabled) {
        stepSession(SessionStepDirection.Previous)
    }
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize(),
    ) {
        // A swipe on a Recent row (Remove from Recents) never pulls to refresh (#1217).
        Box(modifier = Modifier.fillMaxSize().refreshPullAxisGuard()) {
            val text = ResourcesUiTextLookup(LocalResources.current)
            val filterTabs =
                SessionListHomeChrome.filterTabs(
                    projects = chromeProjects,
                    text = text,
                    worktreesEnabled = worktreesEnabled,
                )
            val worktreeTabs = SessionListHomeChrome.worktreeTabs(chromeProjects, text, worktreesEnabled)
            var showProjectPicker by rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(showProjectPicker) { onProjectPickerShownChange(showProjectPicker) }
            // An empty Recent opens the Recent window picker over Home (#1217).
            var showRecentWindowPicker by rememberSaveable { mutableStateOf(false) }
            val listGrouping =
                (grouping as? SessionListGrouping.Recents)?.copy(onChangeRecentWindow = { showRecentWindowPicker = true }) ?: grouping
            var pickerState by remember { mutableStateOf(HomeProjectPickerState()) }
            // An older scope id (an added path) reads as the project that path now belongs to, and
            // so does a worktree scope while worktrees are off.
            val resolvedFilterId =
                SessionListHomeChrome.resolvedFilterId(
                    selectedId = homeScopeId(selectedFilterId, projects, worktreesEnabled),
                    tabs = filterTabs,
                    worktreeTabs = worktreeTabs,
                )
            LaunchedEffect(resolvedFilterId) {
                if (selectedFilterId != resolvedFilterId) {
                    onSelectedFilterIdChange(resolvedFilterId)
                }
            }
            val currentOnShowBranches by rememberUpdatedState(onShowBranches)
            val pickerBranchDirectories =
                SessionListHomeChrome.shownBranchDirectories(
                    projects = chromeProjects,
                    state = pickerState,
                    pickerShown = showProjectPicker,
                    selectedFilterId = resolvedFilterId,
                    worktreesEnabled = worktreesEnabled,
                )
            LaunchedEffect(pickerBranchDirectories) {
                currentOnShowBranches(HomeBranchLookups.Source.Picker, pickerBranchDirectories)
            }
            DisposableEffect(Unit) {
                onDispose {
                    currentOnShowBranches(HomeBranchLookups.Source.Picker, emptyList())
                    currentOnShowBranches(HomeBranchLookups.Source.HomeRows, emptyList())
                }
            }
            // Ctrl+N: the dock's New session for the current scope. A Session Chat open beside Home
            // registers its own Ctrl+N (its project) and, being newer, takes over.
            KeyboardShortcutHandler(
                KeyboardShortcutAction.NewSession,
                // All sessions has no dock, so no New session either (#1217).
                enabled =
                    grouping.showsDock &&
                        KeyboardShortcutRules.homeHandlesNewSession(sessionChatBeside = selectedSessionId != null),
            ) {
                onNewSessionAction(
                    SessionListHomeChrome.newSessionAction(
                        projects = chromeProjects,
                        selectedFilterId = resolvedFilterId,
                        worktreesEnabled = worktreesEnabled,
                        sessions = sessions,
                    ),
                )
            }
            // Ctrl+1…Ctrl+9: the Nth project in the dock's order.
            val dockProjects = filterTabs.filterNot { it.isAll || it.isWorktree }
            val dockProjectIds = dockProjects.map { it.id }
            KeyboardShortcutAction.projects.forEachIndexed { index, action ->
                val projectId = KeyboardShortcutRules.projectForShortcut(dockProjectIds, index + 1)
                KeyboardShortcutHandler(
                    action,
                    enabled = projectId != null,
                    title = dockProjects.getOrNull(index)?.let { KeyboardShortcutRules.projectShortcutTitle(it.title) } ?: action.title,
                ) {
                    projectId?.let(onSelectedFilterIdChange)
                }
            }
            LaunchedEffect(pendingScopeRequest) {
                pendingScopeRequest?.let { request ->
                    if (request.evenFromAll || resolvedFilterId != SessionListFilterTab.ALL_ID) {
                        onSelectedFilterIdChange(homeScopeId(request.filterId, projects, worktreesEnabled))
                    }
                    onConsumePendingScopeRequest()
                }
            }
            LaunchedEffect(removalSnackbar) {
                if (removalSnackbar != null) {
                    showProjectPicker = false
                }
            }
            ProductPresentedScreenViewEffect(
                screenId = ProductAnalytics.Screen.HOME_FILTER_PROJECT_PICKER,
                presentation = ProductAnalytics.Presentation.SHEET,
                visible = showProjectPicker,
            )
            SessionList(
                sessions = sessions,
                filterTabs = filterTabs,
                selectedFilterId = resolvedFilterId,
                createError = projectSessionCreateError?.resolve(),
                onOpenProjectPicker = {
                    ProductAnalytics.logUserAction(
                        screenId = ProductAnalytics.Screen.HOME,
                        actionId = ProductAnalytics.Action.HOME_OPEN_PROJECT_PICKER,
                    )
                    // Fresh each time: a worktree scope opens with its project expanded.
                    pickerState =
                        HomeProjectPickerState.initial(
                            selectedScope = HomeScope.resolve(resolvedFilterId, projects, worktreesEnabled),
                            projects = projects,
                        )
                    showProjectPicker = true
                },
                onFilterSelected = { filterId ->
                    ProductAnalytics.logUserAction(
                        screenId = ProductAnalytics.Screen.HOME,
                        actionId = ProductAnalytics.Action.HOME_SELECT_SESSION_FILTER,
                    )
                    onSelectedFilterIdChange(filterId)
                },
                onSessionSelected = openSession,
                onDisplayedSessionsChange = { displayedSessions.value = it },
                onVisibleSessionsChange = { visible ->
                    currentOnShowBranches(HomeBranchLookups.Source.HomeRows, visible.map { it.directory })
                },
                onAddProject = onBrowseProjectsClick,
                onNewSession = {
                    onNewSessionAction(
                        SessionListHomeChrome.newSessionAction(
                            projects = chromeProjects,
                            selectedFilterId = resolvedFilterId,
                            worktreesEnabled = worktreesEnabled,
                            sessions = sessions,
                        ),
                    )
                },
                onSessionLongPress = onSessionLongPress,
                revealNewestToken = revealNewestToken,
                selectedSessionId = selectedSessionId,
                onRetryScopeLoad = onRetryProjectLoad,
                scopeTabs = worktreeTabs,
                // Recent lists only what is recent, so it never pages older sessions in; All sessions does.
                loadingMore = grouping !is SessionListGrouping.Recents && loadingMoreScopeId == resolvedFilterId,
                canLoadMore = grouping !is SessionListGrouping.Recents && canLoadMoreSessions(resolvedFilterId, worktreesEnabled),
                onNearEnd = { onLoadMoreSessions(resolvedFilterId, worktreesEnabled) },
                grouping = listGrouping,
                onDockHeightChange = onDockHeightChange,
                modifier = Modifier.fillMaxSize(),
                emptyContent =
                    if (sections.isEmpty()) {
                        { NoProjectsEmptyState() }
                    } else {
                        null
                    },
            )
            RecentWindowPickerSheet(
                visible = showRecentWindowPicker,
                selectedHours = HomeDisplayPreferences.recentWindowHours,
                analyticsScreenId = ProductAnalytics.Screen.HOME,
                onSelect = onRecentWindowHoursChange,
                onDismiss = { showRecentWindowPicker = false },
            )
            OpenCodeBottomSheet(
                visible = showProjectPicker,
                title = stringResource(R.string.home_filter_sheet_title),
                // Half + Keep keeps today's fixed height and keyboard policy; Dismiss would be more
                // natural for this list (#680).
                height = OpenCodeBottomSheetHeight.Half,
                keyboard = OpenCodeBottomSheetKeyboard.Keep,
                headerTrailingAction =
                    OpenCodeBottomSheetHeaderTextAction(
                        title = stringResource(if (pickerState.isEditing) R.string.common_done else R.string.common_edit),
                        // Reordering needs two projects; the control stays visible either way.
                        enabled = chromeProjects.size >= 2 || pickerState.isEditing,
                        active = pickerState.isEditing,
                        onClick = { pickerState = pickerState.setEditing(!pickerState.isEditing) },
                        testTag = SessionListProjectPickerTags.EDIT,
                    ),
                onDismissRequest = {
                    ProductAnalytics.logUserAction(
                        screenId = ProductAnalytics.Screen.HOME_FILTER_PROJECT_PICKER,
                        actionId = ProductAnalytics.Action.PROJECT_PICKER_DISMISS,
                    )
                    showProjectPicker = false
                },
            ) {
                SessionListProjectPickerRows(
                    rows =
                        SessionListHomeChrome.pickerRows(
                            projects = chromeProjects,
                            state = pickerState,
                            text = text,
                            worktreesEnabled = worktreesEnabled,
                        ),
                    isEditing = pickerState.isEditing,
                    onToggleWorktrees = { projectId -> pickerState = pickerState.toggleExpanded(projectId) },
                    onToggleShowAll = { projectId -> pickerState = pickerState.toggleShowAll(projectId) },
                    onSelect = { filterId ->
                        ProductAnalytics.logUserAction(
                            screenId = ProductAnalytics.Screen.HOME_FILTER_PROJECT_PICKER,
                            actionId = ProductAnalytics.Action.HOME_SELECT_SESSION_FILTER,
                        )
                        onSelectedFilterIdChange(filterId)
                        showProjectPicker = false
                    },
                    onRemoveProject = onRemoveProject,
                    onReorderProjects = onReorderProjects,
                    onEditProjectIcon = onEditProjectIcon,
                )
            }
        }
    }
}

/**
 * Home's rows for [loaded], as Home and All sessions (#1217) list them. All sessions labels a
 * removal from Recents only while the session is in the Recent window.
 */
@Composable
internal fun rememberHomeSessionRows(
    loaded: MainScreenUiState.Loaded?,
    worktreesEnabled: Boolean,
    recents: HomeRecentsUiState,
): List<SessionListSession> {
    val recentWindowHours = HomeDisplayPreferences.recentWindowHours
    return remember(loaded, worktreesEnabled, recents.needsInputIds, recents.removedIds, recents.clockEpochMs, recentWindowHours) {
        val cutoff = RecentWindow.cutoffEpochMs(recentWindowHours, recents.clockEpochMs)
        loaded
            ?.homeSessions(worktreesEnabled, recents.needsInputIds, recents.removedIds)
            ?.map { row ->
                if (row.removedFromRecents && (row.updatedAtEpochMs ?: Long.MIN_VALUE) < cutoff) {
                    row.copy(removedFromRecents = false)
                } else {
                    row
                }
            }.orEmpty()
    }
}

/** Dock, picker, and chip projects for [loaded]'s [sessions]. */
@Composable
internal fun rememberHomeChromeProjects(
    loaded: MainScreenUiState.Loaded?,
    sessions: List<SessionListSession>,
): List<SessionListHomeChrome.Project> =
    remember(loaded, sessions) {
        loaded?.let { state -> homeChromeProjects(state.projects, sessions, state.projectLoads) }.orEmpty()
    }

/** The session actions' callbacks, one per [MainScreenViewModel] action; Home and All sessions share them. */
internal fun MainScreenViewModel.homeSessionActionsCallbacks(): HomeSessionActionsCallbacks =
    HomeSessionActionsCallbacks(
        onSessionLongPress = { session ->
            onSessionLongPress(sessionId = session.id, title = session.title, worktree = session.directory)
        },
        onDismissSheet = ::dismissSessionActionsSheet,
        onChooseRename = ::chooseRename,
        onRenameDraftChange = ::updateRenameDraft,
        onCancelRename = ::cancelRename,
        onConfirmRename = ::confirmRename,
        onChooseFork = ::chooseFork,
        onForkDraftChange = ::updateForkDraft,
        onCancelFork = ::cancelFork,
        onConfirmFork = ::confirmFork,
        onForkOpen = ::chooseForkOpen,
        onForkStay = ::chooseForkStay,
        onChooseArchive = ::chooseArchive,
        onChooseDelete = ::chooseDelete,
        onConfirmDelete = ::confirmDelete,
        onDismissDeleteConfirm = ::dismissDeleteConfirm,
        onChooseRecentsAction = ::chooseRecentsAction,
        onChooseMarkAsRead = ::chooseMarkAsRead,
    )

/** Plain holder: the list reports its rows on every composition, and only key handling reads them. */
private class DisplayedSessions {
    var value: List<SessionListSession> = emptyList()
}

/**
 * Scope id for [id] against [projects]: an added path maps to its project, and so does a
 * worktree while [worktreesEnabled] is off; anything else is kept.
 */
internal fun homeScopeId(
    id: String,
    projects: List<HomeProject>,
    worktreesEnabled: Boolean = true,
): String = HomeScope.resolve(id, projects, worktreesEnabled)?.let(HomeScope::id) ?: id

/**
 * Rows for every Home project, one per session id. [needsInputIds] are root sessions with a
 * pending permission or question; [removedFromRecentsIds] those removed from Recents (#1217).
 */
internal fun MainScreenUiState.Loaded.homeSessions(
    worktreesEnabled: Boolean = true,
    needsInputIds: Set<String> = emptySet(),
    removedFromRecentsIds: Set<String> = emptySet(),
): List<SessionListSession> =
    homeSessionListSessions(
        projects,
        sections,
        home.extraSessions,
        worktreesEnabled,
        home.removedWorktrees,
        needsInputIds = needsInputIds,
        removedFromRecentsIds = removedFromRecentsIds,
    )

/** ⋯ menu subtitle of Worktrees: "N across M projects", None, or nothing before Home listed them. */
@Composable
private fun worktreesMenuSubtitle(snapshot: HomeWorktreesSnapshot): String? {
    if (!snapshot.worktreesLoaded) return null
    val count = snapshot.worktreeCount
    if (count == 0) return stringResource(R.string.worktrees_menu_none)
    val projects = snapshot.projectsWithWorktrees
    return stringResource(
        R.string.worktrees_menu_subtitle,
        count,
        pluralStringResource(R.plurals.home_project_count, projects, projects),
    )
}

/** Home's projects and sessions for the Worktrees screen. */
internal fun MainScreenUiState.Loaded.worktreesSnapshot(): HomeWorktreesSnapshot =
    HomeWorktreesSnapshot(
        projects = projects,
        removableDirectories = home.removableWorktreeDirectories(projects),
        sessions =
            homeSessions().map { session ->
                HomeWorktreeSession(
                    id = session.id,
                    title = session.title,
                    directory = ServerPathPolicy.canonical(session.directory.trim()),
                    isRunning = session.status == SessionListStatus.Running || session.status == SessionListStatus.Retrying,
                )
            },
    )

/** Without project data, each section is its own project (tests and previews). */
internal fun List<ProjectSectionUi>.toCrossProjectSessionListSessions(): List<SessionListSession> =
    homeSessionListSessions(HomeProjectGrouping.group(map { it.worktree }, emptyMap()), this)

/**
 * Home rows: each project's sessions from its added paths' lists and (v1) its other
 * worktrees' lists, including worktrees removed from this app ([removedWorktrees], directory to
 * project key). A session listed more than once keeps its newest copy (the earlier source on a
 * tie); rows are newest first.
 */
internal fun homeSessionListSessions(
    projects: List<HomeProject>,
    sections: List<ProjectSectionUi>,
    extraSessions: Map<String, List<SessionSummary>> = emptyMap(),
    worktreesEnabled: Boolean = true,
    removedWorktrees: Map<String, String> = emptyMap(),
    needsInputIds: Set<String> = emptySet(),
    removedFromRecentsIds: Set<String> = emptySet(),
): List<SessionListSession> {
    val sectionsByPath = sections.associateBy { it.worktree }
    val removed = removedWorktrees.keys
    val flattened =
        projects.flatMap { project ->
            val removedHere = removedWorktrees.filterValues { it == project.key }.keys
            project.memberPaths.flatMap { path ->
                sectionsByPath[path]?.allSessions.orEmpty().map { HomeRowSource(project, path, it, removed) }
            } +
                (project.worktrees.map { it.directory } + removedHere).distinct().flatMap { directory ->
                    extraSessions[directory].orEmpty().map { HomeRowSource(project, directory, it, removed) }
                }
        }
    val chosenIndexById = mutableMapOf<String, Int>()
    flattened.forEachIndexed { index, source ->
        val timestamp = source.session.updatedAtEpochMs ?: 0L
        val chosenIndex = chosenIndexById[source.session.id]
        val chosenTimestamp = chosenIndex?.let { flattened[it].session.updatedAtEpochMs ?: 0L }
        if (chosenTimestamp == null || timestamp > chosenTimestamp) {
            chosenIndexById[source.session.id] = index
        }
    }
    return chosenIndexById.values
        .sortedWith(
            compareByDescending<Int> { index ->
                flattened[index].session.updatedAtEpochMs ?: 0L
            }.thenBy { index -> index },
        ).map { index ->
            val source = flattened[index]
            source.toSessionListSession(
                worktreesEnabled,
                needsInput = source.session.id in needsInputIds,
                removedFromRecents = source.session.id in removedFromRecentsIds,
            )
        }
}

private data class HomeRowSource(
    val project: HomeProject,
    /** The added path or worktree whose list carried the session. */
    val listedIn: String,
    val session: SessionSummary,
    /** Worktree directories removed from this app. */
    val removedDirectories: Set<String> = emptySet(),
) {
    fun toSessionListSession(
        worktreesEnabled: Boolean = true,
        needsInput: Boolean = false,
        removedFromRecents: Boolean = false,
    ): SessionListSession {
        val directory = session.directory?.takeIf { it.isNotEmpty() } ?: listedIn
        val worktree = project.worktree(directory)?.takeIf { worktreesEnabled && project.hasManyWorktrees }
        return SessionListSession(
            id = session.id,
            title = session.title,
            worktree = project.key,
            badge = BadgeSubject.project(path = project.primaryPath, name = project.displayName),
            subtitle = listedIn,
            directory = directory,
            status = session.toSessionListStatus(hasPendingPermission = needsInput),
            isBusy = session.busyStatus != null,
            isUnseenFinish = session.unreadOutcome != null || session.isReady,
            finishedAtEpochMs = session.idleAtEpochMs,
            removedFromRecents = removedFromRecents,
            caption = session.updatedAtEpochMs?.let(RelativeTimeFormatting::format) ?: UiText.verbatim(""),
            updatedAtEpochMs = session.updatedAtEpochMs,
            retryAttempt = session.retryAttempt(),
            statusStale = session.statusStale,
            worktreeScopeId = worktree?.let { HomeScope.worktreeId(project.key, it.directory) },
            location =
                HomeSessionLocation
                    .parts(project, directory, includeProjectName = false, worktreesEnabled, removedDirectories)
                    ?.map { SessionListLocationPart(it.text, isBranch = it.isBranch, isRemoved = it.isRemoved) },
            projectName = project.displayName,
            compactWorktree = HomeCompactRowPath.worktreeLabel(project, directory, worktreesEnabled),
            compactWorktreeRemoved = HomeSessionLocation.isRemovedWorktree(project, directory, removedDirectories),
        )
    }
}

/**
 * Dock and picker projects: which project and worktree lists sessions, running counts per
 * worktree, and unfinished first loads. No session counts: Home lists a window (#981).
 */
internal fun homeChromeProjects(
    projects: List<HomeProject>,
    sessions: List<SessionListSession>,
    projectLoads: Map<String, ProjectFirstLoad> = emptyMap(),
): List<SessionListHomeChrome.Project> {
    val projectsWithSessions = sessions.mapTo(HashSet()) { it.worktree }
    val worktreesWithSessions = sessions.mapNotNullTo(HashSet()) { it.worktreeScopeId }
    val runningCounts =
        sessions
            .filter { it.status == SessionListStatus.Running || it.status == SessionListStatus.Retrying }
            .mapNotNull { it.worktreeScopeId }
            .groupingBy { it }
            .eachCount()
    return projects.map { project ->
        // A path that joined a project already on Home does not put the whole project back into loading.
        val loads = project.memberPaths.map { projectLoads[it] }
        SessionListHomeChrome.Project(
            worktree = project.primaryPath,
            title = project.displayName,
            hasSessions = project.key in projectsWithSessions,
            load = loads.takeIf { all -> all.all { it != null } }?.firstOrNull()?.toScopeLoad(),
            id = project.key,
            worktrees =
                project.worktrees.map { worktree ->
                    val scopeId = HomeScope.worktreeId(project.key, worktree.directory)
                    SessionListHomeChrome.Worktree(
                        worktree = worktree,
                        hasSessions = scopeId in worktreesWithSessions,
                        runningCount = runningCounts[scopeId] ?: 0,
                        scopeId = scopeId,
                    )
                },
        )
    }
}

internal fun ProjectFirstLoad.toScopeLoad(): SessionListScopeLoad =
    when (this) {
        is ProjectFirstLoad.Loading -> SessionListScopeLoad.Loading(isSlow = isSlow)
        is ProjectFirstLoad.Failed -> SessionListScopeLoad.Failed
    }

/** Row status, highest first: Needs input, Running/Retrying, Ready/unseen, Idle (#1217). */
internal fun SessionSummary.toSessionListStatus(hasPendingPermission: Boolean = false): SessionListStatus =
    when {
        hasPendingPermission -> SessionListStatus.NeedsInput
        busyStatus == SessionBusyStatus.Running -> SessionListStatus.Running
        busyStatus is SessionBusyStatus.Retrying -> SessionListStatus.Retrying
        // v2: server read state. Only set on servers that track it, so v1 keeps Ready.
        unreadOutcome != null ->
            when (unreadOutcome) {
                SessionIdleOutcome.Succeeded -> SessionListStatus.Done
                SessionIdleOutcome.Failed -> SessionListStatus.Failed
                SessionIdleOutcome.Interrupted -> SessionListStatus.Stopped
            }
        isReady -> SessionListStatus.Ready
        else -> SessionListStatus.Idle
    }

private fun SessionSummary.retryAttempt(): Int? = (busyStatus as? SessionBusyStatus.Retrying)?.attempt

private fun showsLiveUpdatesStatus(uiState: MainScreenUiState): Boolean =
    when (uiState) {
        MainScreenUiState.Disconnected, MainScreenUiState.Probing, MainScreenUiState.Loading -> false
        else -> true
    }

private fun SessionConnectionStatus.toOpenCodeSessionConnectionStatus(): OpenCodeSessionConnectionStatus =
    when (this) {
        SessionConnectionStatus.Live -> OpenCodeSessionConnectionStatus.Live
        SessionConnectionStatus.Connecting -> OpenCodeSessionConnectionStatus.Connecting
        SessionConnectionStatus.Offline -> OpenCodeSessionConnectionStatus.Offline
        SessionConnectionStatus.AuthFailed -> OpenCodeSessionConnectionStatus.AuthFailed
    }

@Preview(showBackground = true)
@Composable
fun MainScreenPreview() {
    OpenCodeTheme(darkTheme = false) {
        MainScreen(
            uiState =
                MainScreenUiState.Loaded(
                    sections =
                        listOf(
                            ProjectSectionUi(
                                worktree = "/Users/example/opencode-mobile",
                                displayName = "opencode-mobile",
                                pathSubtitle = "/Users/example/opencode-mobile",
                                allSessions =
                                    listOf(
                                        SessionSummary(id = "1", title = "Importing icons explanation"),
                                        SessionSummary(id = "2", title = "Material Design Icons integration plan"),
                                    ),
                            ),
                        ),
                ),
            liveUpdatesConnectionStatus = SessionConnectionStatus.Live,
            isRefreshing = false,
            removalSnackbar = null,
            onSettingsClick = {},
            onSessionClick = {},
            onEditConnection = {},
            onConnectClick = {},
            onRetryProbe = {},
            onRefresh = {},
            onAddProjectClick = {},
            onDismissAddProject = {},
            onNewSession = {},
            onConsumePendingOpenSession = { true },
            onRemoveProject = {},
            onConfirmRemoveProject = {},
            onDismissProjectRemoval = {},
            onConsumeProjectRemovalSnackbar = {},
        )
    }
}

/** Search sessions (#929) as Home hosts it: the search Screen Model's state and actions. */
data class HomeSessionSearch(
    val state: SessionSearchUiState = SessionSearchUiState(),
    val callbacks: SessionSearchCallbacks = SessionSearchCallbacks(),
    /** Opens search in Home's scope id. */
    val onOpen: (String) -> Unit = {},
    val onHomeChanged: (SessionSearchHome) -> Unit = {},
)
