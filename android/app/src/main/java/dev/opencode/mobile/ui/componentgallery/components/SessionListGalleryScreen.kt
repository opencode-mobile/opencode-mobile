package dev.opencode.mobile.ui.componentgallery.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.domain.home.RecentWindow
import dev.opencode.mobile.domain.preferences.HomeSessionRowStyle
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.ui.components.BadgeSubject
import dev.opencode.mobile.ui.components.OpenCodeBottomSheet
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetHeight
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetKeyboard
import dev.opencode.mobile.ui.components.OpenCodeChoiceBadge
import dev.opencode.mobile.ui.components.SessionList
import dev.opencode.mobile.ui.components.SessionListFilterTab
import dev.opencode.mobile.ui.components.SessionListGrouping
import dev.opencode.mobile.ui.components.SessionListProjectPickerRows
import dev.opencode.mobile.ui.components.SessionListScopeLoad
import dev.opencode.mobile.ui.components.SessionListSession
import dev.opencode.mobile.ui.components.SessionListStatus
import dev.opencode.mobile.ui.components.canMarkAsRead

@Composable
fun SessionListGalleryScreen(modifier: Modifier = Modifier) {
    var selectedFilterId by rememberSaveable { mutableStateOf(SessionListFilterTab.ALL_ID) }
    var oneProject by rememberSaveable { mutableStateOf(false) }
    var showProjectPicker by rememberSaveable { mutableStateOf(false) }
    var loadStep by rememberSaveable { mutableStateOf(GalleryScopeLoadStep.None) }
    var classicRows by rememberSaveable { mutableStateOf(false) }
    // Home style and screen the list draws (#1217), and sessions swiped out of Recents here.
    var listMode by rememberSaveable { mutableStateOf(SessionListGalleryMode.TimeLadder) }
    var removedIds by rememberSaveable { mutableStateOf(emptySet<String>()) }
    // Unread finished samples a short swipe marked read here.
    var readIds by rememberSaveable { mutableStateOf(emptySet<String>()) }
    // Quiet: every sample idle and days old, so Recents shows its empty state with Earlier rows.
    var quiet by rememberSaveable { mutableStateOf(false) }
    // Cleared: every sample idle and every recent one removed, so Recents says All clear.
    var cleared by rememberSaveable { mutableStateOf(false) }
    val clockEpochMs = remember(listMode, removedIds, quiet, cleared) { System.currentTimeMillis() }
    val cutoff = RecentWindow.cutoffEpochMs(RecentWindow.DEFAULT_HOURS, clockEpochMs)
    val baseSamples =
        remember(quiet, cleared) {
            when {
                quiet -> sessionListGallerySamples.map(::quietGallerySample)
                cleared -> sessionListGallerySamples.map(::idleGallerySample)
                else -> sessionListGallerySamples
            }
        }
    val shownRemovedIds =
        if (cleared) {
            removedIds + baseSamples.filter { (it.updatedAtEpochMs ?: Long.MIN_VALUE) >= cutoff }.map { it.id }
        } else {
            removedIds
        }
    val samples =
        remember(baseSamples, shownRemovedIds, readIds, cutoff) {
            baseSamples.map { session ->
                val shown = if (session.id in readIds && session.canMarkAsRead()) idleGallerySample(session) else session
                // All sessions labels a removal while the session is in the window.
                shown.copy(removedFromRecents = session.id in shownRemovedIds && (session.updatedAtEpochMs ?: Long.MIN_VALUE) >= cutoff)
            }
        }
    val grouping =
        when (listMode) {
            SessionListGalleryMode.TimeLadder -> SessionListGrouping.TimeLadder
            SessionListGalleryMode.AllSessions -> SessionListGrouping.AllSessions
            SessionListGalleryMode.Recents ->
                SessionListGrouping.Recents(
                    removedIds = shownRemovedIds,
                    clockEpochMs = clockEpochMs,
                    onShowAllSessions = { listMode = SessionListGalleryMode.AllSessions },
                    // OpenCodeSwipeToRemove: swipe a Recent row left to hide it; on an unread finished
                    // row a short swipe marks it read first. Running and Needs input rows show the
                    // blocked swipe: they give a little, name why, and spring back.
                    onRemoveFromRecents = { session -> removedIds = removedIds + session.id },
                    onMarkAsRead = { session -> readIds = readIds + session.id },
                )
        }
    val filterTabs =
        galleryTabsWithNewProject(
            base =
                if (oneProject) {
                    sessionListGalleryOneProjectFilterTabs
                } else {
                    sessionListGalleryFilterTabs
                },
            oneProject = oneProject,
            load = loadStep.load,
        )
    Box(modifier = modifier.fillMaxSize()) {
        SessionList(
            sessions = samples,
            filterTabs = filterTabs,
            selectedFilterId = selectedFilterId,
            onOpenProjectPicker = { showProjectPicker = true },
            onFilterSelected = { selectedFilterId = it },
            onSessionSelected = {},
            onAddProject = {},
            onNewSession = {},
            onRetryScopeLoad = { loadStep = GalleryScopeLoadStep.Loading },
            rowStyle = if (classicRows) HomeSessionRowStyle.Classic else HomeSessionRowStyle.Compact,
            grouping = grouping,
            modifier = Modifier.fillMaxSize(),
        )
        Column(
            modifier =
                Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OpenCodeChoiceBadge(
                    label = "1 project",
                    selected = oneProject,
                    onClick = {
                        oneProject = !oneProject
                        selectedFilterId =
                            if (oneProject) {
                                sessionListGalleryOneProjectFilterTabs.first().id
                            } else {
                                SessionListFilterTab.ALL_ID
                            }
                        loadStep = GalleryScopeLoadStep.None
                    },
                )
                OpenCodeChoiceBadge(
                    label = if (classicRows) "Classic" else "Compact",
                    selected = classicRows,
                    onClick = { classicRows = !classicRows },
                )
                OpenCodeChoiceBadge(
                    label = loadStep.label,
                    selected = loadStep != GalleryScopeLoadStep.None,
                    onClick = {
                        loadStep = loadStep.next()
                        selectedFilterId =
                            when {
                                loadStep != GalleryScopeLoadStep.None -> GALLERY_NEW_PROJECT_WORKTREE
                                oneProject -> sessionListGalleryOneProjectFilterTabs.first().id
                                else -> SessionListFilterTab.ALL_ID
                            }
                    },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SessionListGalleryMode.entries.forEach { option ->
                    OpenCodeChoiceBadge(
                        label = option.label,
                        selected = listMode == option,
                        onClick = { listMode = option },
                    )
                }
                OpenCodeChoiceBadge(
                    label = "Quiet",
                    selected = quiet,
                    onClick = {
                        quiet = !quiet
                        cleared = false
                    },
                )
                OpenCodeChoiceBadge(
                    label = "Cleared",
                    selected = cleared,
                    onClick = {
                        cleared = !cleared
                        quiet = false
                    },
                )
                if (removedIds.isNotEmpty()) {
                    OpenCodeChoiceBadge(label = "Reset", selected = false, onClick = { removedIds = emptySet() })
                }
            }
        }
    }
    OpenCodeBottomSheet(
        visible = showProjectPicker,
        title = "Filter by project",
        // Half + Keep keeps today's fixed height and keyboard policy; Dismiss would be more
        // natural for this list (#680).
        height = OpenCodeBottomSheetHeight.Half,
        keyboard = OpenCodeBottomSheetKeyboard.Keep,
        onDismissRequest = { showProjectPicker = false },
    ) {
        SessionListProjectPickerRows(
            tabs = filterTabs,
            onSelect = { id ->
                selectedFilterId = id
                showProjectPicker = false
            },
        )
    }
}

internal val sessionListGallerySamples: List<SessionListSession>
    get() {
        val now = System.currentTimeMillis()
        return listOf(
            SessionListSession(
                id = "session-needs-input",
                title = "Approve Migration Script",
                worktree = "/Users/example/api-client",
                badge = BadgeSubject.project("/Users/example/api-client", "A"),
                subtitle = "/Users/example/api-client",
                status = SessionListStatus.NeedsInput,
                caption = UiText.verbatim("2m ago"),
                updatedAtEpochMs = now - 2 * 60_000L,
                projectName = "api-client",
            ),
            SessionListSession(
                id = "session-1",
                title = "Refactor Navigation",
                worktree = "/Users/example/opencode-mobile",
                badge = BadgeSubject.project("/Users/example/opencode-mobile", "O"),
                subtitle = "/Users/example/opencode-mobile",
                status = SessionListStatus.Running,
                caption = UiText.verbatim("now"),
                updatedAtEpochMs = now,
                projectName = "opencode-mobile",
                compactWorktree = "794-readable-tool-results",
            ),
            SessionListSession(
                id = "session-2",
                title = "Bug: Header Clipping",
                worktree = "/Users/example/playground",
                badge = BadgeSubject.project("/Users/example/playground", "P"),
                subtitle = "/Users/example/playground",
                status = SessionListStatus.Idle,
                caption = UiText.verbatim("14m ago"),
                updatedAtEpochMs = now - 14 * 60_000L,
            ),
            SessionListSession(
                id = "session-3",
                title = "Add Dark Mode Assets",
                worktree = "/Users/example/opencode-mobile",
                badge = BadgeSubject.project("/Users/example/opencode-mobile", "O"),
                subtitle = "/Users/example/opencode-mobile",
                status = SessionListStatus.Ready,
                caption = UiText.verbatim("3h ago"),
                updatedAtEpochMs = now - 3 * 3_600_000L,
                projectName = "opencode-mobile",
            ),
            SessionListSession(
                id = "session-done",
                title = "Server Unread: Done",
                worktree = "/Users/example/playground",
                badge = BadgeSubject.project("/Users/example/playground", "P"),
                subtitle = "/Users/example/playground",
                status = SessionListStatus.Done,
                caption = UiText.verbatim("5m ago"),
                updatedAtEpochMs = now - 5 * 60_000L,
            ),
            SessionListSession(
                id = "session-failed",
                title = "Server Unread: Failed",
                worktree = "/Users/example/playground",
                badge = BadgeSubject.project("/Users/example/playground", "P"),
                subtitle = "/Users/example/playground",
                status = SessionListStatus.Failed,
                caption = UiText.verbatim("8m ago"),
                updatedAtEpochMs = now - 8 * 60_000L,
            ),
            SessionListSession(
                id = "session-stopped",
                title = "Server Unread: Stopped",
                worktree = "/Users/example/playground",
                badge = BadgeSubject.project("/Users/example/playground", "P"),
                subtitle = "/Users/example/playground",
                status = SessionListStatus.Stopped,
                caption = UiText.verbatim("11m ago"),
                updatedAtEpochMs = now - 11 * 60_000L,
            ),
            SessionListSession(
                id = "session-retry",
                title = "Retry Provider Error",
                worktree = "/Users/example/opencode-mobile",
                badge = BadgeSubject.project("/Users/example/opencode-mobile", "O"),
                subtitle = "/Users/example/opencode-mobile",
                status = SessionListStatus.Retrying,
                caption = UiText.verbatim("now"),
                updatedAtEpochMs = now,
                retryAttempt = 2,
                projectName = "opencode-mobile",
                compactWorktree = "ope-1042-show-worktree-and-project-on-home-rows",
            ),
            SessionListSession(
                id = "session-stale",
                title = "Cached Working Session",
                worktree = "/Users/example/opencode-mobile",
                badge = BadgeSubject.project("/Users/example/opencode-mobile", "O"),
                subtitle = "/Users/example/opencode-mobile",
                status = SessionListStatus.Running,
                statusStale = true,
                caption = UiText.verbatim("now"),
                updatedAtEpochMs = now,
            ),
            SessionListSession(
                id = "session-4",
                title = "Review Session List",
                worktree = "/Users/example/api-client",
                badge = BadgeSubject.project("/Users/example/api-client", "A"),
                subtitle = "/Users/example/api-client",
                status = SessionListStatus.Running,
                caption = UiText.verbatim("2d ago"),
                updatedAtEpochMs = now - 2 * 86_400_000L,
            ),
        )
    }

/** [session] as a quiet scope has it: idle and four days older, so nothing is recent. */
internal fun idleGallerySample(session: SessionListSession): SessionListSession =
    session.copy(
        status = SessionListStatus.Idle,
        isBusy = false,
        isUnseenFinish = false,
        statusStale = false,
        retryAttempt = null,
    )

internal fun quietGallerySample(session: SessionListSession): SessionListSession =
    session.copy(
        status = SessionListStatus.Idle,
        isBusy = false,
        isUnseenFinish = false,
        statusStale = false,
        retryAttempt = null,
        updatedAtEpochMs = session.updatedAtEpochMs?.minus(GALLERY_QUIET_AGE_MS),
        caption = UiText.verbatim("4d ago"),
    )

private const val GALLERY_QUIET_AGE_MS = 4 * 86_400_000L

internal val sessionListGalleryFilterTabs =
    listOf(
        SessionListFilterTab.all(projectCount = 3, hasSessions = true),
        SessionListFilterTab.project(
            worktree = "/Users/example/opencode-mobile",
            title = "opencode-mobile",
            hasSessions = true,
        ),
        SessionListFilterTab.project(worktree = "/Users/example/playground", title = "playground", hasSessions = true),
        SessionListFilterTab.project(worktree = "/Users/example/api-client", title = "api-client", hasSessions = true),
    )

internal val sessionListGalleryOneProjectFilterTabs =
    listOf(
        SessionListFilterTab.project(
            worktree = "/Users/example/opencode-mobile",
            title = "opencode-mobile",
            hasSessions = true,
        ),
    )

internal const val GALLERY_NEW_PROJECT_WORKTREE = "/Users/example/new-project"

/** Home style and screen the gallery's list draws (#1217). */
private enum class SessionListGalleryMode(
    val label: String,
) {
    TimeLadder("Ladder"),
    Recents("Recents"),
    AllSessions("All sessions"),
}

/** Gallery cycle through a new project's first-load states. */
internal enum class GalleryScopeLoadStep(
    val label: String,
    val load: SessionListScopeLoad?,
) {
    None("Loading", null),
    Loading("Loading", SessionListScopeLoad.Loading()),
    Slow("Slow", SessionListScopeLoad.Loading(isSlow = true)),
    Failed("Failed", SessionListScopeLoad.Failed),
    ;

    fun next(): GalleryScopeLoadStep = entries[(ordinal + 1) % entries.size]
}

/** Adds a just-added project with no sessions yet whose first load is [load]. */
internal fun galleryTabsWithNewProject(
    base: List<SessionListFilterTab>,
    oneProject: Boolean,
    load: SessionListScopeLoad?,
): List<SessionListFilterTab> {
    if (load == null) return base
    val newProject =
        SessionListFilterTab.project(
            worktree = GALLERY_NEW_PROJECT_WORKTREE,
            title = "new-project",
            hasSessions = false,
            load = load,
        )
    if (oneProject) return listOf(newProject)
    val projects = base.filterNot { it.isAll } + newProject
    return listOf(
        SessionListFilterTab.all(projectCount = projects.size, hasSessions = projects.any { it.hasSessions }),
    ) + projects
}
