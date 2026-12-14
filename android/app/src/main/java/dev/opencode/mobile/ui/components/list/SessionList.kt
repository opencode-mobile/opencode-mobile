package dev.opencode.mobile.ui.components

import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.home.HomeSessionLadder
import dev.opencode.mobile.domain.home.HomeSessionLadderKind
import dev.opencode.mobile.domain.home.HomeSessionLadderSection
import dev.opencode.mobile.domain.home.HomeSessionOrderStabilizer
import dev.opencode.mobile.domain.home.RecentWindow
import dev.opencode.mobile.domain.home.RecentsActiveReason
import dev.opencode.mobile.domain.home.RecentsMembership
import dev.opencode.mobile.domain.home.RecentsRowFacts
import dev.opencode.mobile.domain.preferences.AppearanceTextRegion
import dev.opencode.mobile.domain.preferences.HomeDisplayPreferences
import dev.opencode.mobile.domain.preferences.HomeSessionRowStyle
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.domain.text.UiTextLookup
import dev.opencode.mobile.domain.text.resolve
import dev.opencode.mobile.theme.OpenCodeTextRegion
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.settings.recentWindowHoursLabel
import dev.opencode.mobile.ui.settings.recentWindowShortLabel
import dev.opencode.mobile.ui.text.ResourcesUiTextLookup
import dev.opencode.mobile.ui.text.currentLocale
import dev.opencode.mobile.ui.text.resolve
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged

private val SessionListFallbackBottomSpacer = 168.dp

/** End space of a list with no dock, above the navigation bar. */
private val SessionListDocklessBottomSpacer = 16.dp
private const val SCOPE_LOAD_CROSSFADE_MS = 220

enum class SessionListStatus {
    Idle,
    Running,
    Retrying,
    Ready,

    /** Server-tracked unread run that succeeded (v2). */
    Done,

    /** Server-tracked unread run that failed (v2). */
    Failed,

    /** Server-tracked unread run that was interrupted (v2). */
    Stopped,

    /**
     * A pending permission or question waits on the user (#1217). Outranks every other status:
     * Needs input, then Running/Retrying, then Ready/unseen, then Idle.
     */
    NeedsInput,
    ;

    /** Finished work the user has not opened yet (local Ready or server unread). */
    val isUnreadFinish: Boolean
        get() = this == Ready || this == Done || this == Failed || this == Stopped

    /** Rows that belong in the attention band: input wanted, live work, or unseen finished work. */
    val needsAttention: Boolean
        get() = this == NeedsInput || this == Running || this == Retrying || isUnreadFinish
}

data class SessionListSession(
    val id: String,
    val title: String,
    val worktree: String,
    /** The project badge; resolved through [LocalBadgeResolver] when drawn. */
    val badge: BadgeSubject,
    val subtitle: String,
    val status: SessionListStatus,
    /** Trailing caption, such as the relative update time; empty shows none. */
    val caption: UiText,
    val updatedAtEpochMs: Long? = null,
    /** Retry attempt shown with the Retrying chip, e.g. "Retrying · 2". */
    val retryAttempt: Int? = null,
    /** Cached activity that has not been confirmed by REST yet. */
    val statusStale: Boolean = false,
    /**
     * Directory the session runs in. [worktree] stays the project scope id so project
     * filters and counts keep grouping worktree sessions with that project.
     */
    val directory: String = worktree,
    /** Scope id of the session's worktree when its project lists more than one. */
    val worktreeScopeId: String? = null,
    /** Branch and worktree folder for a repository project; null keeps the [subtitle] path. */
    val location: List<SessionListLocationPart>? = null,
    /** Project name shown on the line above [location]. */
    val projectName: String? = null,
    /** Worktree part of the compact row's `project / worktree`; null on the main checkout. */
    val compactWorktree: String? = null,
    /** [compactWorktree] was removed from the server. */
    val compactWorktreeRemoved: Boolean = false,
    /** Running or Retrying underneath a higher-ranked status such as Needs input (#1217). */
    val isBusy: Boolean = status == SessionListStatus.Running || status == SessionListStatus.Retrying,
    /** Finished and not seen, even while a higher-ranked status shows (#1217). */
    val isUnseenFinish: Boolean = status.isUnreadFinish,
    /** When the session last went idle (v2 `time.idle`); null when unknown. */
    val finishedAtEpochMs: Long? = null,
    /** Removed from Recents on this device; All sessions labels it while it is in the window (#1217). */
    val removedFromRecents: Boolean = false,
) {
    /**
     * Line 2 of the compact row: the project name (else the folder), then [compactWorktree],
     * struck through with [removedNote] for screen readers when it was removed.
     */
    fun compactPath(removedNote: String = ""): OpenCodeListItemPath {
        val project =
            projectName?.takeIf { it.isNotEmpty() }
                ?: subtitle.trimEnd('/').substringAfterLast('/').ifEmpty { subtitle }
        return OpenCodeListItemPath(
            project = project,
            worktree = compactWorktree?.takeIf { it.isNotEmpty() },
            worktreeRemovedNote = removedNote.takeIf { compactWorktreeRemoved },
        )
    }

    /**
     * Git project rows: the project name (folder icon) on the subtitle line, and the worktree
     * (branch icon, then folder) on the detail line under it, in every scope. Each line cuts on
     * its own, so a long project name never hides the branch. Null keeps the path subtitle.
     */
    fun locationLines(removedNote: String = ""): SessionListLocationLines? {
        val parts = location ?: return null
        val name =
            projectName?.takeIf { it.isNotEmpty() }
                ?: return SessionListLocationLines(parts.toSubtitleSegments(removedNote = removedNote), detail = null)
        val worktree = parts.toSubtitleSegments(OpenCodeListItemSubtitleTone.Tertiary, removedNote)
        return SessionListLocationLines(
            subtitle = listOf(OpenCodeListItemSubtitleSegment(name, OpenCodeListItemSubtitleTone.Secondary, OpenCodeIcons.Folder)),
            detail = worktree.ifEmpty { null },
        )
    }
}

/** Row lines of a session on Home. */
data class SessionListLocationLines(
    val subtitle: List<OpenCodeListItemSubtitleSegment>,
    val detail: List<OpenCodeListItemSubtitleSegment>?,
)

/** One part of a row's location subtitle; parts read joined with " · ". */
data class SessionListLocationPart(
    val text: String,
    /** Drawn with the branch mark. */
    val isBranch: Boolean = false,
    /** A worktree folder removed from the server: struck through, followed by the removed note. */
    val isRemoved: Boolean = false,
)

/** First load of a project scope's sessions that has not finished yet. */
sealed interface SessionListScopeLoad {
    /** Loading; [isSlow] once it has taken long enough to say so. */
    data class Loading(
        val isSlow: Boolean = false,
    ) : SessionListScopeLoad

    /** The server did not return the scope's sessions; the list offers Retry. */
    data object Failed : SessionListScopeLoad

    companion object {
        @StringRes val LOADING_SUBTITLE = R.string.session_list_scope_load_loading

        @StringRes val SLOW_SUBTITLE = R.string.session_list_scope_load_slow

        @StringRes val FAILED_SUBTITLE = R.string.session_list_scope_load_failed_subtitle

        @StringRes val SLOW_CAPTION = R.string.session_list_scope_load_slow_caption

        @StringRes val FAILED_MESSAGE = R.string.session_list_scope_load_failed_message

        @StringRes val RETRY_TITLE = R.string.common_retry

        fun failedTitle(scopeTitle: String): UiText = UiText.resource(R.string.session_list_scope_load_failed_title, scopeTitle)
    }
}

data class SessionListFilterTab(
    val id: String,
    val title: String,
    /** Home lists sessions here; decides where an empty worktree's "Clear filter" leads. */
    val hasSessions: Boolean = false,
    val subtitle: String = "",
    /** The project badge; null for All and worktree rows. */
    val badge: BadgeSubject? = null,
    /** Unfinished first load; the dock shows a spinner and the list shows a placeholder. */
    val load: SessionListScopeLoad? = null,
    /** Set on a worktree row: the id of the project scope it narrows. */
    val parentId: String? = null,
    /** Dock title when it differs from the picker row (a worktree shows its project). */
    val dockTitle: String? = null,
    /** Dock subtitle when it differs from the picker row. */
    val dockSubtitle: String? = null,
    /** Picker row title when it differs from [title] (a localised "All projects"); as on iOS. */
    val pickerTitleOverride: String? = null,
) {
    val isAll: Boolean get() = id == ALL_ID
    val isWorktree: Boolean get() = parentId != null
    val pickerTitle: String get() = pickerTitleOverride ?: if (isAll) PICKER_ALL_TITLE else title

    companion object {
        const val ALL_ID = "all"
        const val ALL_TITLE = "All"
        const val PICKER_ALL_TITLE = "All projects"

        /** [load] is loading while any project's first list is outstanding (a server switch). */
        fun all(
            projectCount: Int,
            hasSessions: Boolean = false,
            load: SessionListScopeLoad.Loading? = null,
        ): SessionListFilterTab =
            SessionListFilterTab(
                id = ALL_ID,
                title = ALL_TITLE,
                hasSessions = hasSessions,
                subtitle = if (projectCount == 1) "1 project" else "$projectCount projects",
                load = load,
            )

        fun project(
            worktree: String,
            title: String,
            hasSessions: Boolean = false,
            load: SessionListScopeLoad? = null,
        ): SessionListFilterTab =
            SessionListFilterTab(
                id = worktree,
                title = title,
                hasSessions = hasSessions,
                subtitle = worktree,
                badge = BadgeSubject.project(path = worktree, name = title),
                load = load,
            )
    }

    /**
     * Broader scope to offer when this worktree filter has no sessions. Null while the
     * project is still loading or failed, and for any scope that is not a worktree.
     * Prefers the project when another worktree has sessions, otherwise All when another
     * project does, otherwise the project so the empty worktree is not a dead end.
     */
    fun worktreeFilterClear(
        broaderTabs: List<SessionListFilterTab>,
        visibleIsEmpty: Boolean,
    ): WorktreeFilterClear? {
        if (!isWorktree || !visibleIsEmpty || load != null) return null
        val parent = parentId?.let { id -> broaderTabs.firstOrNull { it.id == id } }
        if (parent?.load != null) return null
        val all = broaderTabs.firstOrNull { it.isAll }
        return when {
            parent != null && parent.hasSessions ->
                WorktreeFilterClear(parent.id, SessionListWorktreeEmptyCopy.OTHER_WORKTREES)
            all != null && all.hasSessions ->
                WorktreeFilterClear(all.id, SessionListWorktreeEmptyCopy.OTHER_PROJECTS)
            parent != null ->
                WorktreeFilterClear(parent.id, SessionListWorktreeEmptyCopy.EVERY_WORKTREE)
            parentId != null ->
                WorktreeFilterClear(parentId, SessionListWorktreeEmptyCopy.EVERY_WORKTREE)
            all != null ->
                WorktreeFilterClear(all.id, SessionListWorktreeEmptyCopy.EVERY_PROJECT)
            else -> null
        }
    }
}

/** Scope a "Clear filter" action selects, and the line that explains why. */
data class WorktreeFilterClear(
    val filterId: String,
    @param:StringRes val message: Int,
)

object SessionListWorktreeEmptyCopy {
    @StringRes val TITLE = R.string.session_list_worktree_empty_title

    @StringRes val ACTION = R.string.session_list_worktree_empty_action

    @StringRes val OTHER_WORKTREES = R.string.session_list_worktree_empty_other_worktrees

    @StringRes val OTHER_PROJECTS = R.string.session_list_worktree_empty_other_projects

    @StringRes val EVERY_WORKTREE = R.string.session_list_worktree_empty_every_worktree

    @StringRes val EVERY_PROJECT = R.string.session_list_worktree_empty_every_project
}

/** How [SessionList] groups its rows (#1217). */
sealed interface SessionListGrouping {
    /** Today's Home: a Recent section, then days and weeks. */
    data object TimeLadder : SessionListGrouping

    /** All sessions of the Recents style: days and weeks, no Recent section. */
    data object AllSessions : SessionListGrouping

    /**
     * The Recents style: only Recent rows ([RecentsMembership]), then the All sessions row. Rows
     * are kept by session id, so a swipe or a reorder animates the row itself. [clockEpochMs] is
     * the moment the Recent window ends at; it moves when the list is rebuilt (new rows, refresh,
     * foreground, and the reorder tick, reported through [onReorderTick]), never on a timer of its
     * own, so rows do not vanish while nothing changes. An empty Recent offers the Recent window
     * through [onChangeRecentWindow] and lists a few Earlier sessions ([RecentsMembership.earlier]);
     * one the user cleared by removing its sessions says All clear instead, with no Earlier rows.
     */
    data class Recents(
        val removedIds: Set<String>,
        val clockEpochMs: Long,
        val onShowAllSessions: () -> Unit,
        val onRemoveFromRecents: (SessionListSession) -> Unit,
        val onReorderTick: () -> Unit = {},
        val onChangeRecentWindow: () -> Unit = {},
        /** Short swipe on an unread finished row ([canMarkAsRead]); null offers only Hide. */
        val onMarkAsRead: ((SessionListSession) -> Unit)? = null,
        val onSwipeCancelled: (String) -> Unit = {},
    ) : SessionListGrouping
}

/**
 * Whether Mark as read applies to the row: finished and not yet seen, and not active (an active
 * session's swipe is blocked, and its finish is not the outcome on show).
 */
fun SessionListSession.canMarkAsRead(): Boolean = isUnseenFinish && recentsFacts().activeReason == null

/** What Recent needs to know about a row (#1217). */
fun SessionListSession.recentsFacts(): RecentsRowFacts =
    RecentsRowFacts(
        id = id,
        updatedAtEpochMs = updatedAtEpochMs,
        isRunning = isBusy,
        isUnseenFinish = isUnseenFinish,
        finishedAtEpochMs = finishedAtEpochMs,
        needsInput = status == SessionListStatus.NeedsInput,
    )

/** The short reason a Recent row's blocked swipe shows: the status that keeps it in Recents. */
@StringRes
fun RecentsActiveReason.swipeLabel(): Int =
    when (this) {
        RecentsActiveReason.Running -> R.string.session_list_status_running
        RecentsActiveReason.NeedsInput -> R.string.session_list_status_needs_input
    }

/** Why Remove from Recents is disabled in the session sheet, as its second line. */
@StringRes
fun RecentsActiveReason.staysInRecentsLabel(): Int =
    when (this) {
        RecentsActiveReason.Running -> R.string.recents_stays_running
        RecentsActiveReason.NeedsInput -> R.string.recents_stays_needs_input
    }

/** The Recents style's one section: Recent rows of [sessions] (one scope), or none. */
internal fun recentsSections(
    sessions: List<SessionListSession>,
    windowHours: Int,
    clockEpochMs: Long,
    removedIds: Set<String>,
): List<HomeSessionLadderSection<SessionListSession>> {
    val rows =
        RecentsMembership.select(
            rows = sessions,
            facts = SessionListSession::recentsFacts,
            windowHours = windowHours,
            nowEpochMs = clockEpochMs,
            removedIds = removedIds,
        )
    if (rows.isEmpty()) return emptyList()
    return listOf(
        HomeSessionLadderSection(
            id = RECENTS_SECTION_ID,
            kind = HomeSessionLadderKind.Recent,
            title = UiText.resource(R.string.recents_title),
            items = rows,
        ),
    )
}

/** Earlier rows of an empty Recent in [sessions] (one scope), newest first. */
internal fun recentsEarlierRows(
    sessions: List<SessionListSession>,
    windowHours: Int,
    clockEpochMs: Long,
): List<SessionListSession> =
    RecentsMembership.earlier(
        rows = sessions,
        facts = SessionListSession::recentsFacts,
        windowHours = windowHours,
        nowEpochMs = clockEpochMs,
    )

/** Sessions of [sessions] (one scope) removed from Recents while inside the Recent window. */
internal fun recentsClearedCount(
    sessions: List<SessionListSession>,
    windowHours: Int,
    clockEpochMs: Long,
    removedIds: Set<String>,
): Int =
    RecentsMembership.clearedCount(
        rows = sessions,
        facts = SessionListSession::recentsFacts,
        windowHours = windowHours,
        nowEpochMs = clockEpochMs,
        removedIds = removedIds,
    )

/** Rows of an empty Recent's Earlier section at LazyColumn [indices], top to bottom. */
internal fun recentsEarlierAtItemIndices(
    earlierRows: List<SessionListSession>,
    indices: Collection<Int>,
): List<SessionListSession> = indices.sorted().mapNotNull { earlierRows.getOrNull(it - RECENTS_EMPTY_EARLIER_FIRST_INDEX) }

/** When the Recent header carries its own All sessions link (#1217). */
object SessionListRecentsOverflow {
    /**
     * True when the All sessions row would sit behind the floating dock with the list at the
     * top: its bottom in list-content coordinates ([rowBottom]) is below [viewportHeight] less
     * [dockHeight]. A row not laid out ([rowBottom] null) is far down, so it overflows. A list
     * not measured yet ([viewportHeight] 0) shows no link. All values are pixels.
     */
    fun headerShowsAllSessions(
        rowBottom: Int?,
        viewportHeight: Int,
        dockHeight: Int,
    ): Boolean {
        if (viewportHeight <= 0) return false
        if (rowBottom == null) return true
        return rowBottom > viewportHeight - dockHeight
    }
}

internal const val RECENTS_SECTION_ID = "recents"
private const val RECENTS_ALL_SESSIONS_KEY = "recents-all-sessions"
private const val RECENTS_HEADER_KEY = "header-$RECENTS_SECTION_ID"

/** LazyColumn index of an empty Recent's first Earlier row: Recent header, placeholder, Earlier header. */
private const val RECENTS_EMPTY_EARLIER_FIRST_INDEX = 3

@Composable
fun SessionList(
    sessions: List<SessionListSession>,
    filterTabs: List<SessionListFilterTab>,
    selectedFilterId: String,
    onSessionSelected: (SessionListSession) -> Unit,
    onAddProject: () -> Unit,
    onNewSession: () -> Unit,
    modifier: Modifier = Modifier,
    createError: String? = null,
    onOpenProjectPicker: () -> Unit = {},
    onFilterSelected: (String) -> Unit = {},
    emptyContent: (@Composable () -> Unit)? = null,
    onSessionLongPress: ((SessionListSession) -> Unit)? = null,
    onNewSessionLongPress: (() -> Unit)? = null,
    revealNewestToken: Int = 0,
    selectedSessionId: String? = null,
    /** Rows of [selectedFilterId] in display order (sections flattened, top to bottom). */
    onDisplayedSessionsChange: ((List<SessionListSession>) -> Unit)? = null,
    /** Rows of [selectedFilterId] on screen now, top to bottom; again whenever that set changes. */
    onVisibleSessionsChange: ((List<SessionListSession>) -> Unit)? = null,
    /** Retry for a scope whose [SessionListFilterTab.load] failed; receives the tab id. */
    onRetryScopeLoad: (String) -> Unit = {},
    /** Selectable scopes outside [filterTabs] (worktrees); the dock shows them but never swipes to them. */
    scopeTabs: List<SessionListFilterTab> = emptyList(),
    rowStyle: HomeSessionRowStyle = HomeDisplayPreferences.sessionRowStyle,
    /** Older sessions are loading for [selectedFilterId]: a spinner closes the list. */
    loadingMore: Boolean = false,
    /** [selectedFilterId] has older sessions to load; [onNearEnd] fires only while true. */
    canLoadMore: Boolean = false,
    /**
     * The list scrolled within [SessionListPaging.NEAR_END_ITEMS] of its end, or shows no rows,
     * while [canLoadMore] (#981).
     */
    onNearEnd: (() -> Unit)? = null,
    grouping: SessionListGrouping = SessionListGrouping.TimeLadder,
    /**
     * Height of the floating dock (Add project, New session) above the navigation bar, so the
     * screen can keep its snackbar above it.
     */
    onDockHeightChange: (Dp) -> Unit = {},
) {
    val background = openCodeColor("background-base")

    // All sessions is its own screen with no dock (#1217): nothing to reserve but the navigation bar.
    val showsDock = grouping.showsDock
    var dockBlockHeight by remember { mutableStateOf(0.dp) }
    val navigationBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listBottomFadeHeight =
        when {
            !showsDock -> navigationBarBottom + SessionListDocklessBottomSpacer
            dockBlockHeight > 0.dp -> dockBlockHeight + OpenCodeBottomFadeOverhang
            else -> SessionListFallbackBottomSpacer
        }
    // What the dock covers at the bottom of the list, for the Recent header's All sessions link.
    val dockCoverHeight =
        when {
            !showsDock -> 0.dp
            dockBlockHeight > 0.dp -> dockBlockHeight
            else -> SessionListFallbackBottomSpacer
        }

    Box(
        modifier =
            modifier
                .fillMaxSize()
                .background(background),
    ) {
        OpenCodeReadableColumn {
            Crossfade(
                targetState = selectedFilterId,
                animationSpec =
                    tween(
                        durationMillis = SessionListScopePaging.LIST_CROSSFADE_DURATION_MS,
                        easing = EaseInOut,
                    ),
                modifier = Modifier.fillMaxSize(),
                label = "sessionListFilter",
            ) { filterId ->
                SessionListFeedPage(
                    sessions = sessions,
                    filterId = filterId,
                    scopeTab = filterTabs.firstOrNull { it.id == filterId } ?: scopeTabs.firstOrNull { it.id == filterId },
                    broaderTabs = filterTabs,
                    onFilterSelected = onFilterSelected,
                    onRetryScopeLoad = onRetryScopeLoad,
                    listBottomFadeHeight = listBottomFadeHeight,
                    dockCoverHeight = dockCoverHeight,
                    background = background,
                    emptyContent = emptyContent,
                    revealNewestToken = revealNewestToken,
                    selectedSessionId = selectedSessionId,
                    onSessionSelected = onSessionSelected,
                    onSessionLongPress = onSessionLongPress,
                    onDisplayedSessionsChange =
                        onDisplayedSessionsChange.takeIf { filterId == selectedFilterId },
                    onVisibleSessionsChange = onVisibleSessionsChange.takeIf { filterId == selectedFilterId },
                    rowStyle = rowStyle,
                    loadingMore = loadingMore && filterId == selectedFilterId,
                    canLoadMore = canLoadMore && filterId == selectedFilterId,
                    onNearEnd = onNearEnd.takeIf { filterId == selectedFilterId },
                    grouping = grouping,
                )
            }

            OpenCodeBottomFade(
                height = listBottomFadeHeight,
                modifier = Modifier.align(Alignment.BottomCenter),
            )

            if (showsDock) {
                SessionListDockSlot(
                    filterTabs = filterTabs,
                    selectedFilterId = selectedFilterId,
                    createError = createError,
                    onOpenProjectPicker = onOpenProjectPicker,
                    onFilterSelected = onFilterSelected,
                    onAddProject = onAddProject,
                    onNewSession = onNewSession,
                    onNewSessionLongPress = onNewSessionLongPress,
                    scopeTabs = scopeTabs,
                    onBlockHeightChange = { height -> if (height != dockBlockHeight) dockBlockHeight = height },
                    onDockHeightChange = onDockHeightChange,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            } else {
                // A dock shown before (grouping changed) leaves no space behind for a snackbar.
                LaunchedEffect(Unit) { onDockHeightChange(0.dp) }
            }
        }
    }
}

/** Whether [SessionList] shows its floating dock: every grouping but All sessions (#1217). */
internal val SessionListGrouping.showsDock: Boolean
    get() = this != SessionListGrouping.AllSessions

@Composable
private fun SessionListDockSlot(
    filterTabs: List<SessionListFilterTab>,
    selectedFilterId: String,
    createError: String?,
    onOpenProjectPicker: () -> Unit,
    onFilterSelected: (String) -> Unit,
    onAddProject: () -> Unit,
    onNewSession: () -> Unit,
    onNewSessionLongPress: (() -> Unit)?,
    scopeTabs: List<SessionListFilterTab>,
    onBlockHeightChange: (Dp) -> Unit,
    onDockHeightChange: (Dp) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    OpenCodeSessionListDock(
        filterTabs = filterTabs,
        selectedFilterId = selectedFilterId,
        createError = createError,
        onOpenProjectPicker = onOpenProjectPicker,
        onFilterSelected = onFilterSelected,
        onAddProject = onAddProject,
        onNewSession = onNewSession,
        onNewSessionLongPress = onNewSessionLongPress,
        scopeTabs = scopeTabs,
        modifier =
            modifier
                .fillMaxWidth()
                .onGloballyPositioned { coordinates ->
                    onBlockHeightChange(with(density) { coordinates.size.height.toDp() })
                }.navigationBarsPadding()
                // The dock itself, above the navigation bar, for a snackbar to clear.
                .onSizeChanged { size -> onDockHeightChange(with(density) { size.height.toDp() }) },
    )
}

@Composable
private fun SessionListFeedPage(
    sessions: List<SessionListSession>,
    filterId: String,
    scopeTab: SessionListFilterTab?,
    broaderTabs: List<SessionListFilterTab>,
    onFilterSelected: (String) -> Unit,
    onRetryScopeLoad: (String) -> Unit,
    listBottomFadeHeight: Dp,
    dockCoverHeight: Dp,
    background: androidx.compose.ui.graphics.Color,
    emptyContent: (@Composable () -> Unit)?,
    revealNewestToken: Int,
    selectedSessionId: String?,
    onSessionSelected: (SessionListSession) -> Unit,
    onSessionLongPress: ((SessionListSession) -> Unit)?,
    onDisplayedSessionsChange: ((List<SessionListSession>) -> Unit)?,
    onVisibleSessionsChange: ((List<SessionListSession>) -> Unit)?,
    rowStyle: HomeSessionRowStyle,
    loadingMore: Boolean,
    canLoadMore: Boolean,
    onNearEnd: (() -> Unit)?,
    grouping: SessionListGrouping,
) {
    val recentWindowHours = HomeDisplayPreferences.recentWindowHours
    val visibleSessions =
        remember(sessions, filterId) {
            sessions.visibleForFilter(filterId)
        }
    val recents = grouping as? SessionListGrouping.Recents
    val desiredSections =
        remember(visibleSessions, recentWindowHours, grouping::class, recents?.removedIds, recents?.clockEpochMs) {
            if (recents != null) {
                recentsSections(visibleSessions, recentWindowHours, recents.clockEpochMs, recents.removedIds)
            } else {
                HomeSessionLadder.group(
                    sessions = visibleSessions,
                    updatedAtEpochMs = { it.updatedAtEpochMs },
                    isAttention = { it.status.needsAttention },
                    recentWindowHours = recentWindowHours,
                    nowEpochMs = System.currentTimeMillis(),
                    includeRecent = grouping != SessionListGrouping.AllSessions,
                )
            }
        }
    val ladderSections = rememberStabilizedLadder(filterId, desiredSections, onReorderTick = recents?.onReorderTick)
    // An empty Recent lists a few older sessions under Earlier (#1217), unless the user cleared
    // it: then it says All clear and lists none.
    val recentIsEmpty = recents != null && ladderSections.isEmpty()
    val recentsClearedCount =
        remember(visibleSessions, recentWindowHours, recents?.clockEpochMs, recents?.removedIds, recentIsEmpty) {
            if (recents != null && recentIsEmpty) {
                recentsClearedCount(visibleSessions, recentWindowHours, recents.clockEpochMs, recents.removedIds)
            } else {
                0
            }
        }
    val earlierRows =
        remember(visibleSessions, recentWindowHours, recents?.clockEpochMs, recentIsEmpty, recentsClearedCount) {
            if (recents != null && recentIsEmpty && recentsClearedCount == 0) {
                recentsEarlierRows(visibleSessions, recentWindowHours, recents.clockEpochMs)
            } else {
                emptyList()
            }
        }
    val listState = rememberLazyListState()
    var followingTop by remember { mutableStateOf(true) }
    var seenIds by remember(filterId) { mutableStateOf(emptySet<String>()) }
    val displayedIds = ladderSections.flatMap { section -> section.items.map { it.id } }
    val newcomerId = displayedIds.firstOrNull { it !in seenIds }

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { inProgress ->
            if (inProgress) {
                followingTop =
                    SessionListScrollPin.followingTop(
                        currentlyFollowing = followingTop,
                        isUserScrolling = true,
                        isAtTop =
                            SessionListScrollPin.isAtTop(
                                firstVisibleItemIndex = listState.firstVisibleItemIndex,
                                firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
                            ),
                    )
            }
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow {
            SessionListScrollPin.isAtTop(
                firstVisibleItemIndex = listState.firstVisibleItemIndex,
                firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
            )
        }.collect { atTop ->
            if (atTop) followingTop = true
        }
    }
    SideEffect {
        if (displayedIds.isNotEmpty()) {
            seenIds = seenIds + displayedIds
        }
    }
    val currentOnNearEnd by rememberUpdatedState(onNearEnd)
    val showsNoRows by rememberUpdatedState(visibleSessions.isEmpty())
    val currentCanLoadMore by rememberUpdatedState(canLoadMore)
    val currentLoadingMore by rememberUpdatedState(loadingMore)
    LaunchedEffect(listState) {
        // Again whenever the list grows, a load ends, or more becomes available while still near
        // the end, so a short scope fills up and an empty worktree filter keeps looking.
        snapshotFlow {
            val layout = listState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index
            val nearEnd =
                showsNoRows ||
                    lastVisible != null &&
                    SessionListPaging.isNearEnd(lastVisibleIndex = lastVisible, totalItemCount = layout.totalItemsCount)
            SessionListPaging.Trigger(
                nearEnd = nearEnd,
                totalItemCount = layout.totalItemsCount,
                canLoadMore = currentCanLoadMore,
                loadingMore = currentLoadingMore,
            )
        }.distinctUntilChanged()
            .collect { trigger -> if (trigger.loadsMore) currentOnNearEnd?.invoke() }
    }
    val currentOnVisibleSessions by rememberUpdatedState(onVisibleSessionsChange)
    val visibleLadderSections by rememberUpdatedState(ladderSections)
    val visibleEarlierRows by rememberUpdatedState(earlierRows)
    val reportsVisibleSessions = onVisibleSessionsChange != null
    LaunchedEffect(listState, reportsVisibleSessions) {
        if (!reportsVisibleSessions) return@LaunchedEffect
        // Only rows on screen get their worktree branch looked up (#1124).
        snapshotFlow {
            val indices = listState.layoutInfo.visibleItemsInfo.map { it.index }
            sessionsAtItemIndices(visibleLadderSections, indices) + recentsEarlierAtItemIndices(visibleEarlierRows, indices)
        }.distinctUntilChanged()
            .collect { visible -> currentOnVisibleSessions?.invoke(visible) }
    }
    LaunchedEffect(newcomerId) {
        if (newcomerId != null &&
            SessionListScrollPin.shouldScrollToTrueTop(
                followingTop = followingTop,
                newestIdentityChanged = true,
                forceRevealNewest = false,
            )
        ) {
            listState.scrollToItem(0)
        }
    }
    LaunchedEffect(revealNewestToken) {
        if (revealNewestToken > 0) {
            followingTop = true
            listState.scrollToItem(0)
        }
    }
    if (onDisplayedSessionsChange != null) {
        val displayedSessions = ladderSections.flatMap { section -> section.items } + earlierRows
        SideEffect { onDisplayedSessionsChange(displayedSessions) }
    }
    // A selection made elsewhere (keyboard stepping) scrolls its row into view. The first
    // composition keeps the restored scroll position.
    val revealedSelection = remember { SelectionRevealHold(selectedSessionId) }
    val currentLadderSections by rememberUpdatedState(ladderSections)
    val currentEarlierRows by rememberUpdatedState(earlierRows)
    LaunchedEffect(selectedSessionId) {
        val previous = revealedSelection.sessionId
        revealedSelection.sessionId = selectedSessionId
        if (selectedSessionId == null || selectedSessionId == previous) return@LaunchedEffect
        val index =
            sessionListItemIndex(currentLadderSections, selectedSessionId)
                ?: currentEarlierRows
                    .indexOfFirst { it.id == selectedSessionId }
                    .takeIf { it >= 0 }
                    ?.let { it + RECENTS_EMPTY_EARLIER_FIRST_INDEX }
                ?: return@LaunchedEffect
        listState.revealItem(index)
        // A reveal that leaves the top stops following it, so a newcomer does not scroll the
        // selected row back out of view. The scroll-start sample cannot see this: it fires
        // while the list is still at the top.
        followingTop =
            SessionListScrollPin.isAtTop(
                firstVisibleItemIndex = listState.firstVisibleItemIndex,
                firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
            )
    }

    SessionListFeed(
        visibleSessions = visibleSessions,
        scopeTab = scopeTab,
        broaderTabs = broaderTabs,
        onFilterSelected = onFilterSelected,
        onRetryScopeLoad = onRetryScopeLoad,
        ladderSections = ladderSections,
        earlierRows = earlierRows,
        recentsClearedCount = recentsClearedCount,
        listState = listState,
        listBottomFadeHeight = listBottomFadeHeight,
        dockCoverHeight = dockCoverHeight,
        emptyContent = emptyContent,
        selectedSessionId = selectedSessionId,
        onSessionSelected = onSessionSelected,
        onSessionLongPress = onSessionLongPress,
        rowStyle = rowStyle,
        loadingMore = loadingMore,
        canLoadMore = canLoadMore,
        grouping = grouping,
        modifier =
            Modifier
                .fillMaxSize()
                .background(background),
    )
}

@Composable
private fun SessionListFeed(
    visibleSessions: List<SessionListSession>,
    scopeTab: SessionListFilterTab?,
    broaderTabs: List<SessionListFilterTab>,
    onFilterSelected: (String) -> Unit,
    onRetryScopeLoad: (String) -> Unit,
    ladderSections: List<HomeSessionLadderSection<SessionListSession>>,
    earlierRows: List<SessionListSession>,
    recentsClearedCount: Int,
    listState: LazyListState,
    listBottomFadeHeight: Dp,
    dockCoverHeight: Dp,
    emptyContent: (@Composable () -> Unit)?,
    selectedSessionId: String?,
    onSessionSelected: (SessionListSession) -> Unit,
    onSessionLongPress: ((SessionListSession) -> Unit)?,
    rowStyle: HomeSessionRowStyle,
    loadingMore: Boolean,
    canLoadMore: Boolean,
    grouping: SessionListGrouping,
    modifier: Modifier = Modifier,
) {
    // A loading or failed scope shows its placeholder only while it has no rows to show. A
    // scope with no rows yet but older sessions to load is still loading.
    val placeholder =
        (scopeTab?.load ?: SessionListScopeLoad.Loading().takeIf { scopeTab != null && canLoadMore })
            ?.takeIf { visibleSessions.isEmpty() }
    Crossfade(
        targetState = placeholder?.let { it::class },
        animationSpec = tween(durationMillis = SCOPE_LOAD_CROSSFADE_MS, easing = EaseInOut),
        modifier = modifier,
        label = "sessionListScopeLoad",
    ) { placeholderKind ->
        when {
            placeholderKind == SessionListScopeLoad.Failed::class && scopeTab != null ->
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(bottom = listBottomFadeHeight),
                    contentAlignment = Alignment.Center,
                ) {
                    OpenCodeEmptyState(
                        title = SessionListScopeLoad.failedTitle(scopeTab.title).resolve(),
                        message = stringResource(SessionListScopeLoad.FAILED_MESSAGE),
                        primaryAction =
                            OpenCodeEmptyStateAction(
                                title = stringResource(SessionListScopeLoad.RETRY_TITLE),
                                onClick = { onRetryScopeLoad(scopeTab.id) },
                            ),
                    )
                }
            placeholderKind != null ->
                OpenCodeSessionListSkeleton(
                    accent = scopeTab?.badge?.let { resolvedBadge(it).accent },
                    title = scopeTab?.title,
                    caption =
                        stringResource(SessionListScopeLoad.SLOW_CAPTION).takeIf {
                            (scopeTab?.load as? SessionListScopeLoad.Loading)?.isSlow == true
                        },
                    modifier = Modifier.fillMaxSize(),
                )
            else -> {
                val clear =
                    scopeTab?.worktreeFilterClear(
                        broaderTabs = broaderTabs,
                        visibleIsEmpty = visibleSessions.isEmpty(),
                    )
                if (clear != null) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .padding(bottom = listBottomFadeHeight),
                        contentAlignment = Alignment.Center,
                    ) {
                        OpenCodeEmptyState(
                            title = stringResource(SessionListWorktreeEmptyCopy.TITLE),
                            message = stringResource(clear.message),
                            icon = OpenCodeIcons.CallSplit,
                            primaryAction =
                                OpenCodeEmptyStateAction(
                                    title = stringResource(SessionListWorktreeEmptyCopy.ACTION),
                                    onClick = { onFilterSelected(clear.filterId) },
                                ),
                        )
                    }
                } else {
                    SessionListFeedRows(
                        visibleSessions = visibleSessions,
                        ladderSections = ladderSections,
                        earlierRows = earlierRows,
                        recentsClearedCount = recentsClearedCount,
                        listState = listState,
                        listBottomFadeHeight = listBottomFadeHeight,
                        dockCoverHeight = dockCoverHeight,
                        emptyContent = emptyContent,
                        selectedSessionId = selectedSessionId,
                        onSessionSelected = onSessionSelected,
                        onSessionLongPress = onSessionLongPress,
                        rowStyle = rowStyle,
                        loadingMore = loadingMore,
                        grouping = grouping,
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionListFeedRows(
    visibleSessions: List<SessionListSession>,
    ladderSections: List<HomeSessionLadderSection<SessionListSession>>,
    earlierRows: List<SessionListSession>,
    recentsClearedCount: Int,
    listState: LazyListState,
    listBottomFadeHeight: Dp,
    dockCoverHeight: Dp,
    emptyContent: (@Composable () -> Unit)?,
    selectedSessionId: String?,
    onSessionSelected: (SessionListSession) -> Unit,
    onSessionLongPress: ((SessionListSession) -> Unit)?,
    rowStyle: HomeSessionRowStyle,
    loadingMore: Boolean,
    grouping: SessionListGrouping,
    modifier: Modifier = Modifier,
) {
    val recents = grouping as? SessionListGrouping.Recents
    when {
        visibleSessions.isEmpty() && emptyContent != null ->
            Box(
                modifier =
                    modifier
                        .fillMaxSize()
                        .padding(bottom = listBottomFadeHeight),
                contentAlignment = Alignment.Center,
            ) {
                emptyContent()
            }
        recents != null ->
            RecentsRows(
                recents = recents,
                ladderSections = ladderSections,
                earlierRows = earlierRows,
                clearedCount = recentsClearedCount,
                listState = listState,
                listBottomFadeHeight = listBottomFadeHeight,
                dockCoverHeight = dockCoverHeight,
                selectedSessionId = selectedSessionId,
                onSessionSelected = onSessionSelected,
                onSessionLongPress = onSessionLongPress,
                rowStyle = rowStyle,
                modifier = modifier,
            )
        else ->
            LadderRows(
                ladderSections = ladderSections,
                listState = listState,
                listBottomFadeHeight = listBottomFadeHeight,
                selectedSessionId = selectedSessionId,
                onSessionSelected = onSessionSelected,
                onSessionLongPress = onSessionLongPress,
                rowStyle = rowStyle,
                loadingMore = loadingMore,
                grouping = grouping,
                modifier = modifier,
            )
    }
}

/** The time ladder and All sessions: a header per section, then its rows. */
@Composable
private fun LadderRows(
    ladderSections: List<HomeSessionLadderSection<SessionListSession>>,
    listState: LazyListState,
    listBottomFadeHeight: Dp,
    selectedSessionId: String?,
    onSessionSelected: (SessionListSession) -> Unit,
    onSessionLongPress: ((SessionListSession) -> Unit)?,
    rowStyle: HomeSessionRowStyle,
    loadingMore: Boolean,
    grouping: SessionListGrouping,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(bottom = listBottomFadeHeight),
    ) {
        ladderSections.forEach { section ->
            val isRecent = section.kind == HomeSessionLadderKind.Recent
            item(key = "header-${section.id}") {
                OpenCodeTextRegion(AppearanceTextRegion.HomeList) { OpenCodeSectionHeader(title = section.title.resolve()) }
            }
            items(
                section.items,
                key = { session -> "${section.id}-${session.id}" },
            ) { session ->
                SessionListRow(
                    session = session,
                    showStatusDot = isRecent,
                    selected = session.id == selectedSessionId,
                    onSessionSelected = onSessionSelected,
                    onSessionLongPress = onSessionLongPress,
                    rowStyle = rowStyle,
                    showsRemovedFromRecents = !isRecent && grouping == SessionListGrouping.AllSessions,
                )
            }
        }
        if (loadingMore) {
            // One placeholder row while older sessions load, as on iOS; it reads "Loading session".
            item(key = SessionListPaging.LOADING_FOOTER_KEY) {
                OpenCodeSessionListSkeletonRow()
            }
        }
    }
}

/**
 * The Recents style (#1217): the Recent header, rows that swipe out of Recents, then the All
 * sessions row. The header repeats All sessions as a link when that row would sit behind the dock
 * with the list at the top ([SessionListRecentsOverflow]).
 *
 * An empty Recent stays in the same list, so its rows animate between the two states: the Recent
 * header holds still, the last swiped row leaves like any other, and All sessions slides up. It
 * shows a row that names the window and opens its picker, up to [RecentsMembership.EARLIER_LIMIT]
 * Earlier sessions ([earlierRows]); a Recent the user cleared ([clearedCount] above zero) shows an
 * All clear row and no Earlier sessions instead.
 */
@Composable
private fun RecentsRows(
    recents: SessionListGrouping.Recents,
    ladderSections: List<HomeSessionLadderSection<SessionListSession>>,
    earlierRows: List<SessionListSession>,
    clearedCount: Int,
    listState: LazyListState,
    listBottomFadeHeight: Dp,
    dockCoverHeight: Dp,
    selectedSessionId: String?,
    onSessionSelected: (SessionListSession) -> Unit,
    onSessionLongPress: ((SessionListSession) -> Unit)?,
    rowStyle: HomeSessionRowStyle,
    modifier: Modifier = Modifier,
) {
    val headerShowsAllSessions = rememberRecentsHeaderShowsAllSessions(listState, dockCoverHeight)
    val allSessionsLink = stringResource(R.string.recents_all_sessions_title)
    // All clear springs in only when the user just cleared rows here, not on a cold start.
    var showedRecentRows by remember { mutableStateOf(false) }
    if (ladderSections.isNotEmpty()) {
        SideEffect { showedRecentRows = true }
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(bottom = listBottomFadeHeight),
    ) {
        if (ladderSections.isEmpty()) {
            recentsEmptyItems(
                recents = recents,
                earlierRows = earlierRows,
                clearedCount = clearedCount,
                clearedPopsIn = showedRecentRows,
                selectedSessionId = selectedSessionId,
                onSessionSelected = onSessionSelected,
                onSessionLongPress = onSessionLongPress,
                rowStyle = rowStyle,
            )
        }
        ladderSections.forEachIndexed { sectionIndex, section ->
            item(key = "header-${section.id}") {
                OpenCodeTextRegion(AppearanceTextRegion.HomeList) {
                    if (section.id == RECENTS_SECTION_ID) {
                        RecentsHeader(
                            recents = recents,
                            trailing =
                                OpenCodeSectionHeaderTrailing
                                    .Action(allSessionsLink, recents.onShowAllSessions)
                                    .takeIf { sectionIndex == 0 && headerShowsAllSessions },
                        )
                    } else {
                        OpenCodeSectionHeader(
                            title = section.title.resolve(),
                            trailing =
                                OpenCodeSectionHeaderTrailing
                                    .Action(allSessionsLink, recents.onShowAllSessions)
                                    .takeIf { sectionIndex == 0 && headerShowsAllSessions },
                        )
                    }
                }
            }
            // Keyed by session id alone, so a swipe or reorder moves the row itself.
            items(section.items, key = { session -> session.id }) { session ->
                val markAsRead = recents.onMarkAsRead
                OpenCodeSwipeToRemove(
                    label = stringResource(R.string.recents_hide_swipe),
                    onRemove = { recents.onRemoveFromRecents(session) },
                    // An active session stays in Recents: the swipe gives a little and names why.
                    blockedReason = session.recentsFacts().activeReason?.let { stringResource(it.swipeLabel()) },
                    // An unread finished row: a short swipe marks it read, a long one hides it.
                    shortAction =
                        if (markAsRead != null && session.canMarkAsRead()) {
                            OpenCodeSwipeShortAction(
                                label = stringResource(R.string.recents_mark_as_read),
                                icon = OpenCodeIcons.Check,
                                onAction = { markAsRead(session) },
                            )
                        } else {
                            null
                        },
                    onSwipeCancelled = { recents.onSwipeCancelled(session.id) },
                    // A swiped row is already off screen: its strip goes quickly so the rows below
                    // close up without a pause.
                    modifier = Modifier.recentsAnimateItem(this),
                ) {
                    SessionListRow(
                        session = session,
                        showStatusDot = true,
                        selected = session.id == selectedSessionId,
                        onSessionSelected = onSessionSelected,
                        onSessionLongPress = onSessionLongPress,
                        rowStyle = rowStyle,
                    )
                }
            }
        }
        item(key = RECENTS_ALL_SESSIONS_KEY) {
            RecentsAllSessionsRow(onClick = recents.onShowAllSessions, modifier = Modifier.recentsAnimateItem(this))
        }
    }
}

/**
 * Whether the Recent header shows its All sessions link. Measured from the laid-out items, as the
 * All sessions row's bottom relative to the Recent header's top, so it follows the content and
 * not the scroll offset. The header is measured without the link (its text is a little taller),
 * so showing the link never moves the row back above the line.
 */
@Composable
private fun rememberRecentsHeaderShowsAllSessions(
    listState: LazyListState,
    dockCoverHeight: Dp,
): Boolean {
    val dockPx = with(LocalDensity.current) { dockCoverHeight.roundToPx() }
    val hold = remember { RecentsHeaderHold() }
    val shows by remember(listState, dockPx) {
        derivedStateOf {
            val info = listState.layoutInfo
            val header = info.visibleItemsInfo.firstOrNull { it.key == RECENTS_HEADER_KEY }
            val row = info.visibleItemsInfo.firstOrNull { it.key == RECENTS_ALL_SESSIONS_KEY }
            if (header != null && !hold.linkShown) hold.plainHeaderHeight = header.size
            val rowBottom =
                if (header != null && row != null) {
                    row.offset + row.size - (header.offset + header.size) + (hold.plainHeaderHeight ?: header.size)
                } else {
                    null
                }
            SessionListRecentsOverflow
                .headerShowsAllSessions(rowBottom, info.viewportSize.height, dockPx)
                .also { hold.linkShown = it }
        }
    }
    return shows
}

/** The Recent header's height without its link, and whether the link shows now. */
private class RecentsHeaderHold {
    var plainHeaderHeight: Int? = null
    var linkShown: Boolean = false
}

/**
 * An empty Recent's items, top to bottom: the Recent header (same key as the Recent section's, so
 * it holds still when the last row leaves), the All clear row of a cleared Recent or the row that
 * names the window, then any Earlier sessions. The All sessions row follows in [RecentsRows].
 */
private fun LazyListScope.recentsEmptyItems(
    recents: SessionListGrouping.Recents,
    earlierRows: List<SessionListSession>,
    clearedCount: Int,
    clearedPopsIn: Boolean,
    selectedSessionId: String?,
    onSessionSelected: (SessionListSession) -> Unit,
    onSessionLongPress: ((SessionListSession) -> Unit)?,
    rowStyle: HomeSessionRowStyle,
) {
    item(key = RECENTS_HEADER_KEY) {
        OpenCodeTextRegion(AppearanceTextRegion.HomeList) {
            RecentsHeader(recents = recents)
        }
    }
    if (clearedCount > 0) {
        item(key = RECENTS_CLEARED_KEY) {
            RecentsClearedRow(
                clearedCount = clearedCount,
                popsIn = clearedPopsIn,
                modifier = Modifier.recentsAnimateItem(this),
            )
        }
    } else {
        item(key = RECENTS_NOTHING_KEY) {
            RecentsNothingRow(
                windowHours = HomeDisplayPreferences.recentWindowHours,
                onClick = recents.onChangeRecentWindow,
                modifier = Modifier.recentsAnimateItem(this),
            )
        }
    }
    if (earlierRows.isNotEmpty()) {
        item(key = RECENTS_EARLIER_HEADER_KEY) {
            OpenCodeTextRegion(AppearanceTextRegion.HomeList) {
                OpenCodeSectionHeader(
                    title = stringResource(R.string.recents_earlier),
                    modifier = Modifier.recentsAnimateItem(this),
                )
            }
        }
        items(earlierRows, key = { session -> "earlier-${session.id}" }) { session ->
            Box(modifier = Modifier.recentsAnimateItem(this)) {
                SessionListRow(
                    session = session,
                    showStatusDot = false,
                    selected = session.id == selectedSessionId,
                    onSessionSelected = onSessionSelected,
                    onSessionLongPress = onSessionLongPress,
                    rowStyle = rowStyle,
                )
            }
        }
    }
}

/** The Recent header: `RECENT · 24h`; a tap on the title opens the Recent window picker. */
@Composable
private fun RecentsHeader(
    recents: SessionListGrouping.Recents,
    trailing: OpenCodeSectionHeaderTrailing? = null,
) {
    val windowHours = HomeDisplayPreferences.recentWindowHours
    val windowTitle = stringResource(R.string.settings_recent_window_title)
    val windowLabel = recentWindowHoursLabel(windowHours).resolve()
    OpenCodeSectionHeader(
        title = stringResource(R.string.recents_title),
        value = recentWindowShortLabel(windowHours, currentLocale()),
        valueDescription = "$windowTitle: $windowLabel",
        onClick = recents.onChangeRecentWindow,
        trailing = trailing,
        modifier = Modifier.testTag(SessionListRecentsTags.HEADER),
    )
}

/** Names the empty Recent window; a tap opens the Recent window picker. */
@Composable
private fun RecentsNothingRow(
    windowHours: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(R.string.recents_nothing_recent, recentWindowHoursLabel(windowHours).resolve())
    val subtitle =
        stringResource(
            if (RecentWindow.isLongest(windowHours)) R.string.recents_change_window else R.string.recents_widen_window,
        )
    OpenCodeTextRegion(AppearanceTextRegion.HomeList) {
        OpenCodeListItem(
            title = title,
            subtitle = subtitle,
            startDecorator = StartDecorator.IconCircle(OpenCodeIcons.Clock, null),
            onClick = onClick,
            modifier = modifier.testTag(SessionListRecentsTags.EMPTY),
        )
    }
}

/**
 * Says the user cleared Recent: a success check, All clear, and how many sessions went. When
 * [popsIn], it grows in with a light spring as the last row leaves.
 */
@Composable
private fun RecentsClearedRow(
    clearedCount: Int,
    popsIn: Boolean,
    modifier: Modifier = Modifier,
) {
    val scale = remember { Animatable(if (popsIn) RECENTS_CLEARED_POP_FROM else 1f) }
    LaunchedEffect(Unit) {
        if (scale.value != 1f) {
            scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
        }
    }
    OpenCodeTextRegion(AppearanceTextRegion.HomeList) {
        OpenCodeListItem(
            title = stringResource(R.string.recents_cleared_title),
            subtitle = pluralStringResource(R.plurals.recents_cleared_subtitle, clearedCount, clearedCount),
            startDecorator =
                StartDecorator.IconCircle(
                    imageVector = OpenCodeIcons.Check,
                    contentDescription = null,
                    tone = OpenCodeListItemStatusTone.Success,
                ),
            modifier =
                modifier
                    .graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }.testTag(SessionListRecentsTags.CLEARED),
        )
    }
}

/** The destination row at the end of Recent: All sessions, by day, with search. */
@Composable
private fun RecentsAllSessionsRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OpenCodeTextRegion(AppearanceTextRegion.HomeList) {
        OpenCodeListItem(
            title = stringResource(R.string.recents_all_sessions_title),
            subtitle = stringResource(R.string.recents_all_sessions_subtitle),
            startDecorator = StartDecorator.IconCircle(OpenCodeIcons.List, null),
            accessory = OpenCodeListItemAccessory.Disclosure,
            onClick = onClick,
            modifier = modifier.testTag(SessionListRecentsTags.SHOW_ALL),
        )
    }
}

private const val RECENTS_NOTHING_KEY = "recents-nothing"
private const val RECENTS_CLEARED_KEY = "recents-cleared"

/**
 * How Recent's rows come and go: a removed row (already swiped off screen) fades in
 * [RECENTS_FADE_OUT_MS] instead of holding its place, the rows below close up at once, and a row
 * that comes in fades in over [RECENTS_FADE_IN_MS] after a short [RECENTS_FADE_IN_DELAY_MS], as the
 * one it replaces leaves.
 */
private fun Modifier.recentsAnimateItem(scope: LazyItemScope): Modifier =
    with(scope) {
        animateItem(
            fadeInSpec = tween(RECENTS_FADE_IN_MS, delayMillis = RECENTS_FADE_IN_DELAY_MS, easing = EaseInOut),
            placementSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
            fadeOutSpec = tween(RECENTS_FADE_OUT_MS, easing = EaseInOut),
        )
    }

private const val RECENTS_FADE_OUT_MS = 120
private const val RECENTS_FADE_IN_MS = 220
private const val RECENTS_FADE_IN_DELAY_MS = 80

/** All clear's starting scale when it springs in. */
private const val RECENTS_CLEARED_POP_FROM = 0.9f
private const val RECENTS_EARLIER_HEADER_KEY = "header-recents-earlier"

/** Test tags of the Recents style's list (#1217). */
object SessionListRecentsTags {
    /** The All sessions row at the end of Recent. */
    const val SHOW_ALL = "recentsShowAllSessions"

    /** The row that names an empty Recent window. */
    const val EMPTY = "recentsEmpty"

    /** The All clear row of a Recent the user cleared. */
    const val CLEARED = "recentsCleared"

    /** The Recent header, which shows the Recent window and opens its picker. */
    const val HEADER = "recentsHeader"
}

/** When Home's list asks for older sessions (#981). */
object SessionListPaging {
    /** Items (rows and headers) from the end at which the list asks for more. */
    const val NEAR_END_ITEMS = 10
    internal const val LOADING_FOOTER_KEY = "load-more-footer"

    fun isNearEnd(
        lastVisibleIndex: Int,
        totalItemCount: Int,
    ): Boolean = totalItemCount > 0 && lastVisibleIndex >= totalItemCount - 1 - NEAR_END_ITEMS

    /**
     * What the list samples to decide on a load-more. A change in any field samples again, so a
     * load that ends or a window that gains more while near the end asks once more.
     */
    data class Trigger(
        val nearEnd: Boolean,
        val totalItemCount: Int,
        val canLoadMore: Boolean,
        val loadingMore: Boolean,
    ) {
        val loadsMore: Boolean get() = nearEnd && canLoadMore && !loadingMore
    }
}

/**
 * Home's session row in either [rowStyle]. Other session lists (Archived sessions) reuse it;
 * [showsStatus] false drops the status, [trailing] adds a control after the row's text, and
 * [titleHighlight] marks the part of the title a search matched (#929).
 */
@Composable
internal fun SessionListRow(
    session: SessionListSession,
    showStatusDot: Boolean,
    selected: Boolean,
    onSessionSelected: (SessionListSession) -> Unit,
    onSessionLongPress: ((SessionListSession) -> Unit)?,
    rowStyle: HomeSessionRowStyle,
    titleHighlight: IntRange? = null,
    showsStatus: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    /**
     * All sessions (#1217): a row removed from Recents (and still in the window) carries a small
     * muted mark just before its time, read as "Removed from Recents", as on iOS. The status
     * stays free for Running, Needs input and the rest.
     */
    showsRemovedFromRecents: Boolean = false,
) {
    // Home list text size (#1044), also where Archived sessions and session search reuse the row.
    OpenCodeTextRegion(AppearanceTextRegion.HomeList) {
        SessionListRowContent(
            showsRemovedFromRecents = showsRemovedFromRecents,
            session = session,
            showStatusDot = showStatusDot,
            selected = selected,
            onSessionSelected = onSessionSelected,
            onSessionLongPress = onSessionLongPress,
            rowStyle = rowStyle,
            titleHighlight = titleHighlight,
            showsStatus = showsStatus,
            trailing = trailing,
        )
    }
}

@Composable
private fun SessionListRowContent(
    session: SessionListSession,
    showStatusDot: Boolean,
    selected: Boolean,
    onSessionSelected: (SessionListSession) -> Unit,
    onSessionLongPress: ((SessionListSession) -> Unit)?,
    rowStyle: HomeSessionRowStyle,
    titleHighlight: IntRange?,
    showsStatus: Boolean,
    trailing: (@Composable () -> Unit)?,
    showsRemovedFromRecents: Boolean = false,
) {
    val status =
        session.status.toListItemStatus(
            session.retryAttempt,
            stale = session.statusStale,
            text = ResourcesUiTextLookup(LocalResources.current),
        )
    // Before the time, as on iOS: the status keeps saying Running, Needs input or Ready.
    val removedMark =
        OpenCodeListItemCaptionMark(OpenCodeIcons.EyeOff, stringResource(R.string.recents_removed_label))
            .takeIf { showsRemovedFromRecents && session.removedFromRecents }
    if (rowStyle == HomeSessionRowStyle.Compact) {
        SessionListCompactRow(
            session = session,
            status = status,
            selected = selected,
            onSessionSelected = onSessionSelected,
            onSessionLongPress = onSessionLongPress,
            titleHighlight = titleHighlight,
            showsStatus = showsStatus,
            trailing = trailing,
            captionMark = removedMark,
        )
        return
    }
    val lines = session.locationLines(removedNote = stringResource(R.string.session_list_worktree_removed))
    OpenCodeListItem(
        title = session.title,
        titleHighlight = titleHighlight,
        subtitle = if (lines == null) compactHomePath(session.subtitle) else null,
        subtitleReadsLeftToRight = true,
        subtitleSegments = lines?.subtitle,
        detailSegments = lines?.detail,
        status = status.takeIf { showsStatus },
        caption = session.caption.resolve().takeIf { it.isNotEmpty() },
        captionMark = removedMark,
        startDecorator =
            resolvedBadge(session.badge).let { badge ->
                StartDecorator.Letter(
                    glyph = badge.glyph,
                    accent = badge.accent,
                    statusDot = if (showStatusDot) status.tone else null,
                )
            },
        selected = selected,
        onClick = { onSessionSelected(session) },
        onLongPress = onSessionLongPress?.let { handler -> { handler(session) } },
        trailing = trailing,
    )
}

/** Two-line row (#803): the same in every scope; Idle shows no dot and no status. */
@Composable
private fun SessionListCompactRow(
    session: SessionListSession,
    status: OpenCodeListItemStatus,
    selected: Boolean,
    onSessionSelected: (SessionListSession) -> Unit,
    onSessionLongPress: ((SessionListSession) -> Unit)?,
    titleHighlight: IntRange? = null,
    showsStatus: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    captionMark: OpenCodeListItemCaptionMark? = null,
) {
    val active = session.compactStatus(text = ResourcesUiTextLookup(LocalResources.current), status = status).takeIf { showsStatus }
    OpenCodeListItem(
        title = session.title,
        titleHighlight = titleHighlight,
        variant = OpenCodeListItemVariant.Compact,
        path = session.compactPath(removedNote = stringResource(R.string.session_list_worktree_removed)),
        titleEmphasized = session.status.isUnreadFinish,
        status = active,
        caption = session.caption.resolve().takeIf { it.isNotEmpty() },
        captionMark = captionMark,
        startDecorator =
            StartDecorator.Tile(
                glyph = resolvedBadge(session.badge).glyph,
                accent = resolvedBadge(session.badge).accent,
                statusDot = active?.tone,
                pulsing = session.status == SessionListStatus.Running && !session.statusStale,
            ),
        selected = selected,
        onClick = { onSessionSelected(session) },
        onLongPress = onSessionLongPress?.let { handler -> { handler(session) } },
        trailing = trailing,
    )
}

/** Compact rows show a status only when the session is not Idle. */
internal fun SessionListSession.compactStatus(
    text: UiTextLookup,
    status: OpenCodeListItemStatus = this.status.toListItemStatus(retryAttempt, stale = statusStale, text = text),
): OpenCodeListItemStatus? = status.takeIf { this.status != SessionListStatus.Idle }

private class SelectionRevealHold(
    var sessionId: String?,
)

/** Scrolls the least distance that shows item [index] above the bottom content padding (the dock). */
private suspend fun LazyListState.revealItem(index: Int) {
    val info = layoutInfo
    val item = info.visibleItemsInfo.firstOrNull { it.index == index }
    if (item == null) {
        animateScrollToItem(index)
        return
    }
    val visibleEnd = info.viewportEndOffset - info.afterContentPadding
    val itemEnd = item.offset + item.size
    when {
        item.offset < 0 -> animateScrollBy(item.offset.toFloat())
        itemEnd > visibleEnd -> animateScrollBy(minOf(itemEnd - visibleEnd, item.offset).toFloat())
    }
}

/** LazyColumn index of [sessionId]'s row: every ladder section is a header item plus its rows. */
internal fun sessionListItemIndex(
    sections: List<HomeSessionLadderSection<SessionListSession>>,
    sessionId: String,
): Int? {
    var index = 0
    sections.forEach { section ->
        index += 1
        section.items.forEach { session ->
            if (session.id == sessionId) return index
            index += 1
        }
    }
    return null
}

/** Rows at LazyColumn [indices] (headers and the footer skipped), in [sections] order. */
internal fun sessionsAtItemIndices(
    sections: List<HomeSessionLadderSection<SessionListSession>>,
    indices: Collection<Int>,
): List<SessionListSession> {
    if (indices.isEmpty()) return emptyList()
    val wanted = indices.toSet()
    val rows = mutableListOf<SessionListSession>()
    var index = 0
    sections.forEach { section ->
        index += 1
        section.items.forEach { session ->
            if (index in wanted) rows += session
            index += 1
        }
    }
    return rows
}

private class HomeSessionOrderHold {
    var sections: List<HomeSessionLadderSection<SessionListSession>> = emptyList()
    var lastAppliedAtEpochMs: Long? = null
}

@Composable
private fun rememberStabilizedLadder(
    filterId: String,
    desired: List<HomeSessionLadderSection<SessionListSession>>,
    onReorderTick: (() -> Unit)? = null,
): List<HomeSessionLadderSection<SessionListSession>> {
    val hold = remember(filterId) { HomeSessionOrderHold() }
    val currentOnReorderTick by rememberUpdatedState(onReorderTick)
    var flushTick by remember(filterId) { mutableIntStateOf(0) }
    val result =
        remember(desired, flushTick) {
            val next =
                HomeSessionOrderStabilizer.stabilize(
                    previousSections = hold.sections,
                    previousLastAppliedAtEpochMs = hold.lastAppliedAtEpochMs,
                    desired = desired,
                    itemId = SessionListSession::id,
                    isAttention = { it.status.needsAttention },
                    isReady = { it.status.isUnreadFinish },
                    nowEpochMs = System.currentTimeMillis(),
                    needsInput = { it.status == SessionListStatus.NeedsInput },
                )
            hold.sections = next.sections
            hold.lastAppliedAtEpochMs = next.lastAppliedAtEpochMs
            next
        }
    LaunchedEffect(result.nextApplyAtEpochMs, desired, filterId) {
        val nextAt = result.nextApplyAtEpochMs ?: return@LaunchedEffect
        val wait = nextAt - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        flushTick++
        // Recents rebuilds its membership with a fresh clock on this tick (#1217).
        currentOnReorderTick?.invoke()
    }
    return result.sections
}

fun List<SessionListSession>.visibleForFilter(selectedFilterId: String): List<SessionListSession> =
    if (selectedFilterId == SessionListFilterTab.ALL_ID) {
        this
    } else {
        filter { it.worktree == selectedFilterId || it.worktreeScopeId == selectedFilterId }
    }

/**
 * Location parts as list subtitle segments: the branch carries the branch mark, parts joined with
 * " · ". A removed worktree folder is struck through and followed by [removedNote].
 */
internal fun List<SessionListLocationPart>.toSubtitleSegments(
    tone: OpenCodeListItemSubtitleTone = OpenCodeListItemSubtitleTone.Secondary,
    removedNote: String = "",
): List<OpenCodeListItemSubtitleSegment> =
    flatMapIndexed { index, part ->
        listOfNotNull(
            OpenCodeListItemSubtitleSegment(LOCATION_SEPARATOR, tone).takeIf { index > 0 },
            OpenCodeListItemSubtitleSegment(
                text = part.text,
                tone = if (part.isRemoved) OpenCodeListItemSubtitleTone.Removed else tone,
                icon = if (part.isBranch) OpenCodeIcons.CallSplit else null,
            ),
            OpenCodeListItemSubtitleSegment(LOCATION_SEPARATOR, tone).takeIf { part.isRemoved && removedNote.isNotEmpty() },
            OpenCodeListItemSubtitleSegment(removedNote, tone).takeIf { part.isRemoved && removedNote.isNotEmpty() },
        )
    }

private const val LOCATION_SEPARATOR = " · "

/** Status pill label; [retryAttempt] numbers a retry. */
internal fun SessionListStatus.label(retryAttempt: Int? = null): UiText =
    when (this) {
        SessionListStatus.Idle -> UiText.resource(R.string.session_list_status_idle)
        SessionListStatus.Running -> UiText.resource(R.string.session_list_status_running)
        SessionListStatus.Retrying ->
            retryAttempt?.let { UiText.resource(R.string.session_list_status_retrying_attempt, it) }
                ?: UiText.resource(R.string.session_list_status_retrying)
        SessionListStatus.Ready -> UiText.resource(R.string.session_list_status_ready)
        SessionListStatus.Done -> UiText.resource(R.string.session_list_status_done)
        SessionListStatus.Failed -> UiText.resource(R.string.session_list_status_failed)
        SessionListStatus.Stopped -> UiText.resource(R.string.session_list_status_stopped)
        SessionListStatus.NeedsInput -> UiText.resource(R.string.session_list_status_needs_input)
    }

internal fun SessionListStatus.toListItemStatus(
    retryAttempt: Int? = null,
    stale: Boolean = false,
    text: UiTextLookup,
): OpenCodeListItemStatus {
    val tone =
        if (stale) {
            OpenCodeListItemStatusTone.Stale
        } else {
            when (this) {
                SessionListStatus.Idle -> OpenCodeListItemStatusTone.Info
                SessionListStatus.Running -> OpenCodeListItemStatusTone.Interactive
                SessionListStatus.Retrying -> OpenCodeListItemStatusTone.Warning
                SessionListStatus.Ready -> OpenCodeListItemStatusTone.Success
                SessionListStatus.Done -> OpenCodeListItemStatusTone.Success
                SessionListStatus.Failed -> OpenCodeListItemStatusTone.Error
                SessionListStatus.Stopped -> OpenCodeListItemStatusTone.Warning
                SessionListStatus.NeedsInput -> OpenCodeListItemStatusTone.Warning
            }
        }
    return OpenCodeListItemStatus(text = label(retryAttempt).resolve(text), tone = tone)
}

internal fun compactHomePath(path: String): String {
    val home = System.getProperty("user.home").orEmpty()
    if (home.isNotEmpty()) {
        if (path == home) return "~"
        if (path.startsWith("$home/")) return "~" + path.removePrefix(home)
    }
    if (!HomeDisplayPreferences.hideUserDirectoryPrefix) return path
    remoteUnixHomePrefix(path)?.let { remoteHome ->
        if (path == remoteHome) return "~"
        if (path.startsWith("$remoteHome/")) return "~" + path.removePrefix(remoteHome)
    }
    return path
}

/** `/Users/<name>` or `/home/<name>` prefix when the path is a remote server worktree. */
private fun remoteUnixHomePrefix(path: String): String? {
    val parts = path.split('/', limit = 4)
    if (parts.size < 3 || parts[0].isNotEmpty()) return null
    val root = parts[1]
    if (root != "Users" && root != "home") return null
    val user = parts[2]
    if (user.isEmpty()) return null
    return "/$root/$user"
}

@Preview(showBackground = true)
@Composable
private fun SessionListPreview() {
    OpenCodeTheme(darkTheme = false) {
        SessionList(
            sessions =
                listOf(
                    SessionListSession(
                        id = "1",
                        title = "Refactor Navigation",
                        worktree = "/Users/example/opencode-mobile",
                        badge = BadgeSubject.project("/Users/example/opencode-mobile", "opencode-mobile"),
                        subtitle = "/Users/example/opencode-mobile",
                        status = SessionListStatus.Running,
                        caption = UiText.verbatim("now"),
                        updatedAtEpochMs = System.currentTimeMillis(),
                    ),
                    SessionListSession(
                        id = "2",
                        title = "Bug: Header Clipping",
                        worktree = "/Users/example/playground",
                        badge = BadgeSubject.project("/Users/example/playground", "playground"),
                        subtitle = "/Users/example/playground",
                        status = SessionListStatus.Idle,
                        caption = UiText.verbatim("14m ago"),
                        updatedAtEpochMs = System.currentTimeMillis() - 14 * 60_000L,
                    ),
                ),
            filterTabs =
                listOf(
                    SessionListFilterTab.all(projectCount = 2, hasSessions = true),
                    SessionListFilterTab.project(
                        worktree = "/Users/example/opencode-mobile",
                        title = "opencode-mobile",
                        hasSessions = true,
                    ),
                    SessionListFilterTab.project(
                        worktree = "/Users/example/playground",
                        title = "playground",
                        hasSessions = true,
                    ),
                ),
            selectedFilterId = SessionListFilterTab.ALL_ID,
            onSessionSelected = {},
            onAddProject = {},
            onNewSession = {},
        )
    }
}
