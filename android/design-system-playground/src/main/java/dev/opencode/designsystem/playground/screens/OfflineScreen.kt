package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import dev.opencode.designsystem.components.actions.DSSwipeAction
import dev.opencode.designsystem.components.actions.DSSwipeActions
import dev.opencode.designsystem.components.actions.DSSwipeActionsTone
import dev.opencode.designsystem.components.feedback.DSInlineNoticeAction
import dev.opencode.designsystem.components.feedback.DSInlineNoticeTone
import dev.opencode.designsystem.components.feedback.DSPullToRefresh
import dev.opencode.designsystem.components.feedback.DSStatusNotice
import dev.opencode.designsystem.components.feedback.DSStatusStack
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.navigation.DSBreadcrumbs
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.overlays.DSMenuItem
import dev.opencode.designsystem.components.overlays.DSMenuItemKind
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSGlyph
import kotlinx.coroutines.delay

private class OfflineMap(
    val name: String,
    val age: String,
    val size: String,
)

private val maps =
    listOf(
        OfflineMap("Harbour towns", "Updated today", "84 MB"),
        OfflineMap("Old town", "Updated last week", "31 MB"),
        OfflineMap("Hill country", "Updated in May", "212 MB"),
        OfflineMap("Lake shore", "Updated in April", "96 MB"),
        OfflineMap("River valley", "Updated in March", "58 MB"),
        OfflineMap("Forest edge", "Updated in March", "47 MB"),
    )

/** Maps kept on the phone: rows to swipe and to hold, under notices and in a page to pull. */
@Composable
internal fun OfflineScreen(place: SampleScreenPlace) {
    val scroll = rememberScrollState()
    val notices = rememberTapNotices()
    var refreshing by sample("refreshing") { false }
    var checked by sample("checked") { false }
    LaunchedEffect(refreshing) {
        if (!refreshing) return@LaunchedEffect
        delay(REFRESH_TIME)
        checked = true
        refreshing = false
    }
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = "Offline maps",
                leading = DSTopBarLeading.back,
                onLeading = place.onBack,
                leadingLabel = "Back",
                scrolled = scroll.isScrolled(),
            )
        },
        scroll = scroll,
        notices = notices,
    ) {
        DSPullToRefresh(refreshing, { refreshing = true }, "Refresh", "Refreshing", scroll) {
            ScreenColumn {
                val path = listOf("Routes", "Northern coast", "Day trips", "Offline maps")
                DSBreadcrumbs(path, { notices.demo(path[it]) }, "Where you are", "Show the places between")
                OfflineNotices()
                Part("Downloaded") { MapRows(place, notices) }
                DSText(
                    if (checked) "Checked just now" else "Checked this morning",
                    role = DSTextRole.caption,
                    tone = DSTextTone.muted,
                )
            }
        }
    }
}

@Composable
private fun OfflineNotices() {
    var gone by sample("dismissed") { emptySet<String>() }
    var expanded by sample("expanded") { false }
    val retry = tapNotice("Try again")

    fun notice(
        title: String,
        body: String,
        tone: DSInlineNoticeTone,
        action: String? = null,
    ) = DSStatusNotice(
        id = title,
        title = title,
        body = body,
        tone = tone,
        action = if (action == null) DSInlineNoticeAction.none else DSInlineNoticeAction.link,
        actionLabel = action.orEmpty(),
        onAction = retry,
        dismissLabel = "Dismiss",
    ) { gone = gone + title }
    DSStatusStack(
        notices =
            listOf(
                notice("Maps update on Wi-Fi only", "You can change this in Settings.", DSInlineNoticeTone.info),
                notice("Old town did not download", "Check the connection.", DSInlineNoticeTone.danger, "Try again"),
                notice("Storage is almost full", "Remove maps you no longer need.", DSInlineNoticeTone.warning),
            ).filter { it.id !in gone },
        expanded = expanded,
        onExpandedChange = { expanded = it },
        accessibilityLabel = "Notices",
        moreLabel = { "$it more" },
        lessLabel = "Show less",
    )
}

@Composable
private fun MapRows(
    place: SampleScreenPlace,
    notices: TapNotices,
) {
    var removed by sample("removed") { emptySet<String>() }
    val spots = remember { maps.associate { it.name to FocusRequester() } }
    var next by remember { mutableStateOf<String?>(null) }
    // Once the row is gone. Without a keyboard no row takes the focus.
    LaunchedEffect(removed) {
        next?.let { spots.getValue(it).requestFocus() }
        next = null
    }
    val shown = maps.filter { it.name !in removed }
    val update = { map: OfflineMap -> notices.show("Updating ${map.name}") }
    val remove = { map: OfflineMap ->
        val at = shown.indexOf(map)
        next = (shown.getOrNull(at + 1) ?: shown.getOrNull(at - 1))?.name
        removed = removed + map.name
        notices.show("${map.name} removed", action = "Undo")
    }
    if (shown.isEmpty()) return
    DSListGroup {
        shown.forEach { map ->
            row(map.name) {
                DSSwipeActions(
                    modifier = Modifier.focusRequester(spots.getValue(map.name)),
                    leading = listOf(DSSwipeAction(DSGlyph.refresh, "Update", DSSwipeActionsTone.accent) { update(map) }),
                    trailing =
                        listOf(
                            DSSwipeAction(DSGlyph.share, "Share") { notices.demo("Share") },
                            DSSwipeAction(DSGlyph.trash, "Remove", DSSwipeActionsTone.danger) { remove(map) },
                        ),
                    fullSwipe = true,
                ) {
                    HeldRow(
                        name = map.name,
                        startsOpen = place.overlay == "map" && map == maps.first(),
                        sections =
                            listOf(
                                listOf(
                                    DSMenuItem("Open", DSMenuItemKind.icon, DSGlyph.map) { notices.demo("Open") },
                                    DSMenuItem("Update", DSMenuItemKind.icon, DSGlyph.refresh) { update(map) },
                                    DSMenuItem("Share", DSMenuItemKind.icon, DSGlyph.share) { notices.demo("Share") },
                                ),
                                listOf(DSMenuItem("Remove", DSMenuItemKind.danger, DSGlyph.trash) { remove(map) }),
                            ),
                    ) {
                        DSListItem(
                            title = map.name,
                            subtitle = map.age,
                            lines = DSListItemLines.two,
                            leading = DSListItemLeading.icon,
                            leadingIcon = DSGlyph.map,
                            trailing = DSListItemTrailing.value,
                            trailingValue = map.size,
                            onClick = tapNotice(map.name),
                        )
                    }
                }
            }
        }
    }
}

/** Milliseconds that checking the maps takes. */
private const val REFRESH_TIME = 1500L
