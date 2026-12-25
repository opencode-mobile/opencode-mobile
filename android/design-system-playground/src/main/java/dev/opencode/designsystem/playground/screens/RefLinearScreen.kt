package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.DSFloatingActionButton
import dev.opencode.designsystem.components.data.DSTag
import dev.opencode.designsystem.components.data.DSTagTone
import dev.opencode.designsystem.components.layout.dsFullBleed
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
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconFill
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

private enum class Mark(
    val tone: DSTagTone,
    val glyph: DSGlyph,
    val label: String,
) {
    OnTrack(DSTagTone.success, DSGlyph.check, "On track"),
    AtRisk(DSTagTone.warning, DSGlyph.clock, "At risk"),
    OffTrack(DSTagTone.danger, DSGlyph.chevronDown, "Off track"),
}

private class Project(
    val title: String,
    val glyph: DSGlyph,
    val tone: DSIconTone,
    val mark: Mark = Mark.OnTrack,
)

private val inProgress =
    listOf(
        Project("Low-battery route saving", DSGlyph.bolt, DSIconTone.warning),
        Project("Offline maps - Coast pilot", DSGlyph.phone, DSIconTone.default),
        Project("Live Walk Sharing with Friends", DSGlyph.pin, DSIconTone.accent),
        Project("Regional ticket prices", DSGlyph.card, DSIconTone.info, Mark.OffTrack),
        Project("Island launch", DSGlyph.send, DSIconTone.accent),
        Project("Planned Group Walks", DSGlyph.calendar, DSIconTone.danger, Mark.AtRisk),
    )
private val discovery = listOf(Project("Clearer turn-by-turn view", DSGlyph.globe, DSIconTone.success))
private val idea = listOf(Project("Yearly summary for guides and their groups", DSGlyph.chart, DSIconTone.muted))

private val tabs = listOf("Overview", "Activity", "Projects", "Top Priority")
private const val OPEN_TAB = 2
private const val OPEN_PLACE = 3

/** A project page, made for Linear in dark. */
@Composable
internal fun RefLinearScreen(onBack: () -> Unit) {
    val scroll = rememberScrollState()
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = null,
                leading = DSTopBarLeading.back,
                onLeading = onBack,
                leadingLabel = "Back",
                actions =
                    listOf(
                        DSBarAction(DSGlyph.plus, "Add", onClick = tapNotice("Add")),
                        DSBarAction(DSGlyph.more, "More", onClick = tapNotice("More")),
                    ),
                scrolled = scroll.isScrolled(),
            )
        },
        bottomBar = { ProjectTabBar() },
        besideBar = { DSFloatingActionButton(DSGlyph.edit, "New issue", tapNotice("New issue")) },
        scroll = scroll,
    ) {
        ScreenColumn {
            Together {
                DSText("P-18", role = DSTextRole.caption, tone = DSTextTone.subtle)
                Line {
                    DSIcon(DSGlyph.globe, size = DSIconSize.large, tone = DSIconTone.accent)
                    DSText("Open the harbour routes", role = DSTextRole.title, isHeading = true)
                }
            }
            DSTabs(
                items = tabs.map { DSTabsItem(it) },
                selected = OPEN_TAB,
                onSelect = tabNotices(tabs, OPEN_TAB),
                modifier = Modifier.dsFullBleed(),
                accessibilityLabel = "Project",
                scrollInset = DSTheme.space.screen,
            )
            Projects("In Progress", inProgress)
            Projects("Discovery", discovery)
            Projects("Idea", idea)
        }
    }
}

/** Dense: the header sits right on its rows. */
@Composable
private fun Projects(
    title: String,
    projects: List<Project>,
) = Column {
    DSSectionHeader(title)
    DSListGroup {
        projects.forEach { project ->
            row(project.title) {
                DSListItem(
                    title = project.title,
                    leading = DSListItemLeading.icon,
                    leadingContent = { DSIcon(project.glyph, tone = project.tone, fill = DSIconFill.solid) },
                    trailing = DSListItemTrailing.badge,
                    trailingContent = { DSTag(project.mark.glyph, project.mark.label, tone = project.mark.tone) },
                    onClick = tapNotice(project.title),
                )
            }
        }
    }
}

@Composable
private fun ProjectTabBar() {
    val items =
        listOf(
            DSTabBarItem(DSGlyph.inbox, "Inbox"),
            DSTabBarItem(DSGlyph.search, "Search"),
            DSTabBarItem(DSGlyph.bolt, "Pulse"),
            DSTabBarItem(DSGlyph.send, "Projects"),
        )
    DSTabBar(
        items = items,
        selected = OPEN_PLACE,
        onSelect = tabNotices(items.map { it.label }, OPEN_PLACE),
        labels = DSTabBarLabels.none,
    )
}
