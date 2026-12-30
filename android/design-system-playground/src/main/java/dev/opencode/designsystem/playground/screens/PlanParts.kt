package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import dev.opencode.designsystem.components.actions.DSFloatingActionButton
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSEdgeToEdgeKind
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.lists.DSSectionHeader
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSTabBar
import dev.opencode.designsystem.components.navigation.DSTabBarItem
import dev.opencode.designsystem.components.navigation.DSTabBarLabels
import dev.opencode.designsystem.components.navigation.DSTabs
import dev.opencode.designsystem.components.navigation.DSTabsItem
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.spec.DSGlyph

// What the two list pages of a planning app share.

/** One line of a list: its [title], [glyphs] before it and how old it is. */
internal class PlanRow(
    val title: String,
    val glyphs: List<Pair<DSGlyph, DSIconTone>>,
    val age: String? = null,
)

/**
 * A page with a title, maybe [tabs], and the app's bar at the bottom, where the place at [place] is open. On a wide
 * window [side] stands in for that bar.
 */
@Composable
internal fun PlanScreen(
    title: String,
    place: Int,
    tabs: List<DSTabsItem> = emptyList(),
    notices: TapNotices = rememberTapNotices(),
    onNewIssue: () -> Unit = { notices.demo("New task") },
    side: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = title,
                actions =
                    listOf(
                        DSBarAction(DSGlyph.compose, "New task", onClick = onNewIssue),
                        DSBarAction(DSGlyph.more, "More", onClick = tapNotice("More")),
                    ),
                scrolled = scroll.isScrolled(),
            )
        },
        bottomBar = { PlanTabBar(place) },
        side = side,
        besideBar = { DSFloatingActionButton(DSGlyph.note, "New note", tapNotice("New note")) },
        scroll = scroll,
        notices = notices,
    ) {
        ScreenColumn {
            if (tabs.isNotEmpty()) {
                DSEdgeToEdge(kind = DSEdgeToEdgeKind.scroll) {
                    DSTabs(
                        items = tabs,
                        selected = 0,
                        onSelect = tabNotices(tabs.map { it.label }, selected = 0),
                        accessibilityLabel = title,
                    )
                }
            }
            content()
        }
    }
}

/** Dense: the header sits right on its rows. */
@Composable
internal fun PlanPart(
    title: String,
    rows: List<PlanRow>,
) = Column {
    DSSectionHeader(title)
    DSListGroup {
        rows.forEach { plan ->
            row(plan.title) {
                DSListItem(
                    title = plan.title,
                    leading = DSListItemLeading.icon,
                    leadingContent = { plan.glyphs.forEach { (glyph, tone) -> DSIcon(glyph, tone = tone) } },
                    trailing = if (plan.age == null) DSListItemTrailing.none else DSListItemTrailing.value,
                    trailingValue = plan.age,
                    onClick = tapNotice(plan.title),
                )
            }
        }
    }
}

@Composable
private fun PlanTabBar(selected: Int) {
    val items =
        listOf(
            DSTabBarItem(DSGlyph.inbox, "Letters", accessibilityLabel = "Letters, new", dot = true),
            DSTabBarItem(DSGlyph.pullRequest, "Checks"),
            DSTabBarItem(DSGlyph.focus, "My share"),
            DSTabBarItem(DSGlyph.chevronsUpDown, "Crews"),
        )
    DSTabBar(items, selected, tabNotices(items.map { it.label }, selected), labels = DSTabBarLabels.none)
}
