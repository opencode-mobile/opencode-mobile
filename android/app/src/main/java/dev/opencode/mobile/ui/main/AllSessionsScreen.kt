package dev.opencode.mobile.ui.main

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.opencode.mobile.ProductAnalytics
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.preferences.HomeDisplayPreferences
import dev.opencode.mobile.domain.preferences.HomeStyle
import dev.opencode.mobile.ui.components.OpenCodeChipRows
import dev.opencode.mobile.ui.components.OpenCodeMenuChip
import dev.opencode.mobile.ui.components.OpenCodeMenuChipLeading
import dev.opencode.mobile.ui.components.OpenCodeMenuChipVariant
import dev.opencode.mobile.ui.components.OpenCodeSnackbarHost
import dev.opencode.mobile.ui.components.OpenCodeSnackbarMessage
import dev.opencode.mobile.ui.components.OpenCodeStatusStack
import dev.opencode.mobile.ui.components.OpenCodeStatusStackReveal
import dev.opencode.mobile.ui.components.OpenCodeTextInput
import dev.opencode.mobile.ui.components.OpenCodeTextInputKind
import dev.opencode.mobile.ui.components.OpenCodeTopBar
import dev.opencode.mobile.ui.components.OpenCodeTopBarLeading
import dev.opencode.mobile.ui.components.OpenCodeTopFade
import dev.opencode.mobile.ui.components.SessionListFilterTab
import dev.opencode.mobile.ui.components.SessionListGrouping
import dev.opencode.mobile.ui.components.resolvedBadge
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.keyboard.KeyboardShortcutAction
import dev.opencode.mobile.ui.keyboard.KeyboardShortcutHandler
import dev.opencode.mobile.ui.text.ResourcesUiTextLookup
import dev.opencode.mobile.ui.text.resolve

/** Test tags of the All sessions screen (#1217). */
object HomeAllSessionsTags {
    const val SCREEN = "homeAllSessions"
    const val SEARCH_FIELD = "homeAllSessionsSearch"
    const val CHIPS = "homeAllSessionsChips"
    const val INCLUDE_ARCHIVED = "homeAllSessionsIncludeArchived"

    fun chip(id: String): String = "homeAllSessionsChip:$id"
}

/**
 * All sessions (#1217), pushed over Home: Recents' All sessions link and, in either Home style,
 * Search sessions (#1336). It lists Home's sessions from [homeViewModel] (the one Home itself
 * uses) by day and week, with its own search field and project chips. The chips start on Home's
 * scope [homeFilterId] and scope both the list and the search, never Home: Home's scope also
 * decides where New session starts. [focusSearch] focuses the field when the screen opens.
 */
@Composable
fun AllSessionsScreen(
    homeFilterId: String,
    homeViewModel: MainScreenViewModel,
    onNavigateBack: () -> Unit,
    onSessionClick: (SessionOpenTarget) -> Unit,
    modifier: Modifier = Modifier,
    focusSearch: Boolean = false,
    searchViewModel: SessionSearchViewModel = hiltViewModel(),
) {
    val home by homeViewModel.uiState.collectAsStateWithLifecycle()
    val searchState by searchViewModel.uiState.collectAsStateWithLifecycle()
    val moreSessionDirectories by remember { derivedStateOf { home.paging.moreSessionDirectories } }
    val openSession: (SessionOpenTarget) -> Unit = { target ->
        homeViewModel.onSessionOpened(target.sessionId)
        onSessionClick(target)
    }
    AllSessionsScreen(
        homeFilterId = homeFilterId,
        focusSearch = focusSearch,
        state =
            AllSessionsScreenState(
                uiState = home.content,
                isRefreshing = home.isRefreshing,
                recents = home.recents,
                sessionActions = home.sessionActions,
                snackbar = home.snackbar?.toSnackbarMessage(),
                loadingMoreScopeId = home.paging.loadingMoreScopeId,
                search = searchState,
            ),
        callbacks =
            AllSessionsScreenCallbacks(
                onNavigateBack = onNavigateBack,
                onSessionClick = openSession,
                onConsumePendingOpenSession = homeViewModel::consumePendingOpenSession,
                onRefresh = homeViewModel::pullToRefresh,
                onRetryProjectLoad = homeViewModel::retryProjectLoad,
                onLoadMoreSessions = homeViewModel::loadMoreSessions,
                canLoadMoreSessions = { scopeId, worktreesEnabled ->
                    homeViewModel.canLoadMoreSessions(moreSessionDirectories, scopeId, worktreesEnabled)
                },
                onShowBranches = homeViewModel::showBranches,
                onSnackbarDismissed = homeViewModel::consumeProjectRemovalSnackbar,
                onSnackbarAction = homeViewModel::onSnackbarAction,
                sessionActions = homeViewModel.homeSessionActionsCallbacks(),
                onSearchHomeChanged = searchViewModel::homeChanged,
                onSearchOpen = searchViewModel::open,
                onSearchScope = searchViewModel::selectScope,
                onQueryChange = searchViewModel::updateQuery,
                onIncludeArchived = searchViewModel::includeArchived,
                onToggleIncludeArchived = searchViewModel::toggleIncludeArchived,
            ),
        modifier = modifier,
    )
}

/** What [AllSessionsScreen] shows: Home's state and its own search. */
internal data class AllSessionsScreenState(
    val uiState: MainScreenUiState,
    val isRefreshing: Boolean = false,
    val recents: HomeRecentsUiState = HomeRecentsUiState(),
    val sessionActions: HomeSessionActionsUiState = HomeSessionActionsUiState(),
    val snackbar: OpenCodeSnackbarMessage? = null,
    val loadingMoreScopeId: String? = null,
    val search: SessionSearchUiState = SessionSearchUiState(),
)

/** [AllSessionsScreen]'s actions; search's are the [SessionSearchViewModel]'s. */
internal data class AllSessionsScreenCallbacks(
    val onNavigateBack: () -> Unit = {},
    val onSessionClick: (SessionOpenTarget) -> Unit = {},
    /** Takes the pending open; false when Home already opened it. */
    val onConsumePendingOpenSession: (SessionOpenTarget) -> Boolean = { true },
    val onRefresh: () -> Unit = {},
    val onRetryProjectLoad: (String) -> Unit = {},
    val onLoadMoreSessions: (scopeId: String, worktreesEnabled: Boolean) -> Unit = { _, _ -> },
    val canLoadMoreSessions: (scopeId: String, worktreesEnabled: Boolean) -> Boolean = { _, _ -> false },
    val onShowBranches: (HomeBranchLookups.Source, List<String>) -> Unit = { _, _ -> },
    val onSnackbarDismissed: () -> Unit = {},
    val onSnackbarAction: (Long) -> Unit = {},
    val sessionActions: HomeSessionActionsCallbacks = HomeSessionActionsCallbacks(),
    val onSearchHomeChanged: (SessionSearchHome) -> Unit = {},
    val onSearchOpen: (scopeId: String) -> Unit = {},
    val onSearchScope: (scopeId: String) -> Unit = {},
    val onQueryChange: (String) -> Unit = {},
    val onIncludeArchived: () -> Unit = {},
    val onToggleIncludeArchived: () -> Unit = {},
)

@Composable
internal fun AllSessionsScreen(
    homeFilterId: String,
    state: AllSessionsScreenState,
    callbacks: AllSessionsScreenCallbacks,
    modifier: Modifier = Modifier,
    focusSearch: Boolean = false,
) {
    val loaded = state.uiState as? MainScreenUiState.Loaded
    // Bumped by Search sessions' open and Ctrl+F here; saved so Back from a session does not refocus.
    var focusRequest by rememberSaveable { mutableIntStateOf(if (focusSearch) 1 else 0) }
    KeyboardShortcutHandler(KeyboardShortcutAction.SearchSessions, enabled = loaded != null) { focusRequest++ }
    LaunchedEffect(loaded?.pendingOpenSession) {
        // A fork opened from the action sheet while All sessions is on top.
        loaded?.pendingOpenSession?.let { target ->
            if (callbacks.onConsumePendingOpenSession(target)) callbacks.onSessionClick(target)
        }
    }
    Box(modifier = modifier.fillMaxSize().testTag(HomeAllSessionsTags.SCREEN)) {
        Column(modifier = Modifier.fillMaxSize()) {
            OpenCodeTopBar(
                title = stringResource(R.string.recents_all_sessions_title),
                leading = OpenCodeTopBarLeading.Back(onClick = callbacks.onNavigateBack),
            )
            if (loaded == null) {
                OpenCodeStatusStack(
                    title = stringResource(R.string.common_loading_sessions),
                    subtitle = stringResource(R.string.common_checking_server),
                    reveal = OpenCodeStatusStackReveal.AfterGrace,
                    modifier = Modifier.weight(1f).fillMaxWidth().navigationBarsPadding(),
                )
            } else {
                AllSessionsLoadedContent(
                    loaded = loaded,
                    homeFilterId = homeFilterId,
                    state = state,
                    callbacks = callbacks,
                    focusRequest = focusRequest,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        }
        OpenCodeSnackbarHost(
            message = state.snackbar,
            onDismissed = callbacks.onSnackbarDismissed,
            onAction = { message -> callbacks.onSnackbarAction(message.id) },
            // No dock here: just above the navigation bar.
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
        )
    }
    HomeSessionActions(state = state.sessionActions, callbacks = callbacks.sessionActions)
}

@Composable
private fun AllSessionsLoadedContent(
    loaded: MainScreenUiState.Loaded,
    homeFilterId: String,
    state: AllSessionsScreenState,
    callbacks: AllSessionsScreenCallbacks,
    focusRequest: Int,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    // A focused field would take focus and the keyboard back on Back from the session.
    val openSession: (SessionOpenTarget) -> Unit = { target ->
        focusManager.clearFocus()
        keyboard?.hide()
        callbacks.onSessionClick(target)
    }
    var handledFocusRequest by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(focusRequest) {
        if (focusRequest == handledFocusRequest) return@LaunchedEffect
        handledFocusRequest = focusRequest
        focusRequester.requestFocus()
        keyboard?.show()
    }
    val worktreesEnabled = HomeDisplayPreferences.showsWorktrees
    // "Removed from Recents" marks only mean something while Home shows Recents (#1336).
    val recents =
        if (HomeDisplayPreferences.homeStyle == HomeStyle.Recents) state.recents else state.recents.copy(removedIds = emptySet())
    val sessions = rememberHomeSessionRows(loaded, worktreesEnabled, recents)
    val chromeProjects = rememberHomeChromeProjects(loaded, sessions)
    // Null until the person picks a chip: until then the chip follows Home's scope as it opened.
    var pickedChipId by rememberSaveable { mutableStateOf<String?>(null) }
    val chipId =
        AllSessionsFilter.resolved(
            pickedChipId ?: AllSessionsFilter.initial(homeFilterId, loaded.projects),
            loaded.projects,
        )
    LaunchedEffect(loaded.projects) { pickedChipId = AllSessionsFilter.committed(pickedChipId, loaded.projects) }
    val selectChip: (String) -> Unit = { id ->
        if (id != chipId) {
            ProductAnalytics.logUserAction(
                screenId = ProductAnalytics.Screen.HOME,
                actionId = ProductAnalytics.Action.HOME_SELECT_SESSION_FILTER,
            )
        }
        pickedChipId = id
    }
    // Search reads Home's rows, then follows the chip; it is open for as long as this screen is.
    LaunchedEffect(loaded, worktreesEnabled, chipId) {
        callbacks.onSearchHomeChanged(SessionSearchHome.from(loaded, worktreesEnabled))
        if (state.search.open) callbacks.onSearchScope(chipId) else callbacks.onSearchOpen(chipId)
    }
    val text = ResourcesUiTextLookup(LocalResources.current)
    // The dock's choices without worktrees: All (two projects on), then each project.
    val chips = SessionListHomeChrome.filterTabs(chromeProjects, text, worktreesEnabled).filterNot { it.isWorktree }
    val searching = state.search.open && state.search.content != SessionSearchContent.Hint
    val searchScope = state.search.scope
    val archive = state.search.archive?.takeIf { state.search.open && state.search.query.isNotBlank() }
    Column(modifier = modifier) {
        OpenCodeTextInput(
            value = state.search.query,
            onValueChange = callbacks.onQueryChange,
            hint =
                if (searchScope.isAll) {
                    stringResource(R.string.session_search_title)
                } else {
                    stringResource(R.string.session_search_placeholder, searchScope.title.resolve())
                },
            kind = OpenCodeTextInputKind.Search,
            busy = state.search.busy,
            // Esc clears the query; Back leaves the screen.
            onEscape = { callbacks.onQueryChange("") },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .focusRequester(focusRequester)
                    .testTag(HomeAllSessionsTags.SEARCH_FIELD),
        )
        if (AllSessionsFilter.showsChips(loaded.projects.size) && chips.size > 1) {
            OpenCodeChipRows(
                selectedIndex = chips.indexOfFirst { it.id == chipId }.takeIf { it >= 0 },
                rows = 1,
                // Include archived brings its own gap when it follows.
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = if (archive == null) 8.dp else 0.dp)
                        .testTag(HomeAllSessionsTags.CHIPS),
            ) {
                chips.forEach { chip -> AllSessionsChip(chip = chip, selected = chip.id == chipId, onClick = { selectChip(chip.id) }) }
            }
        }
        if (archive != null) {
            // One chip row, laid out like the project chips (bounds as drawn), as far below them
            // as they sit below the field.
            OpenCodeChipRows(
                selectedIndex = null,
                rows = 1,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp),
            ) {
                AllSessionsIncludeArchivedChip(archive = archive, onClick = callbacks.onToggleIncludeArchived)
            }
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (searching) {
                SessionSearchContentPane(
                    state = state.search,
                    callbacks =
                        SessionSearchCallbacks(
                            onSearchAllProjects = { selectChip(SessionListFilterTab.ALL_ID) },
                            onIncludeArchived = callbacks.onIncludeArchived,
                        ),
                    onOpenSession = { session ->
                        openSession(SessionOpenTarget(sessionId = session.id, title = session.title, worktree = session.directory))
                    },
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .imePadding()
                            .navigationBarsPadding(),
                )
            } else {
                HomeProjectsContent(
                    grouping = SessionListGrouping.AllSessions,
                    sections = loaded.sections,
                    sessions = sessions,
                    chromeProjects = chromeProjects,
                    onRetryProjectLoad = callbacks.onRetryProjectLoad,
                    projectSessionCreateError = null,
                    isRefreshing = state.isRefreshing,
                    onRefresh = callbacks.onRefresh,
                    // No dock here: nothing adds a project, starts a session, or edits projects.
                    onBrowseProjectsClick = {},
                    onSessionClick = openSession,
                    onNewSessionAction = {},
                    onRemoveProject = {},
                    onReorderProjects = {},
                    removalSnackbar = state.snackbar,
                    onSessionLongPress = callbacks.sessionActions.onSessionLongPress,
                    projects = loaded.projects,
                    selectedFilterId = chipId,
                    onSelectedFilterIdChange = { id -> pickedChipId = AllSessionsFilter.initial(id, loaded.projects) },
                    loadingMoreScopeId = state.loadingMoreScopeId,
                    onLoadMoreSessions = callbacks.onLoadMoreSessions,
                    onShowBranches = callbacks.onShowBranches,
                    canLoadMoreSessions = callbacks.canLoadMoreSessions,
                    worktreesEnabled = worktreesEnabled,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            OpenCodeTopFade(modifier = Modifier.align(Alignment.TopCenter))
        }
    }
}

/** Include archived (#1336): adds archived matches as their own section while searching. */
@Composable
private fun AllSessionsIncludeArchivedChip(
    archive: SessionSearchArchive,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OpenCodeMenuChip(
        title =
            archive.count?.takeIf { it > 0 }?.let { stringResource(R.string.session_search_include_archived_count, it) }
                ?: stringResource(R.string.session_search_include_archived),
        onClick = onClick,
        leading = OpenCodeMenuChipLeading.Icon(OpenCodeIcons.Archive),
        selected = archive.included,
        variant = OpenCodeMenuChipVariant.Toggle,
        modifier = modifier.testTag(HomeAllSessionsTags.INCLUDE_ARCHIVED),
    )
}

@Composable
private fun AllSessionsChip(
    chip: SessionListFilterTab,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val subject = chip.badge
    OpenCodeMenuChip(
        title = chip.title,
        onClick = onClick,
        leading =
            if (!chip.isAll && subject != null) {
                resolvedBadge(subject).let { OpenCodeMenuChipLeading.Letter(it.glyph, it.accent) }
            } else {
                OpenCodeMenuChipLeading.Icon(OpenCodeIcons.Widgets)
            },
        selected = selected,
        variant = OpenCodeMenuChipVariant.Choice,
        modifier = Modifier.testTag(HomeAllSessionsTags.chip(chip.id)),
    )
}
