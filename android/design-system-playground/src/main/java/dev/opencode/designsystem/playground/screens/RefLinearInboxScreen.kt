package dev.opencode.designsystem.playground.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.actions.DSSwipeAction
import dev.opencode.designsystem.components.actions.DSSwipeActions
import dev.opencode.designsystem.components.actions.DSSwipeActionsEdge
import dev.opencode.designsystem.components.actions.DSSwipeActionsTone
import dev.opencode.designsystem.components.actions.rememberDSSwipeActionsState
import dev.opencode.designsystem.components.feedback.DSSnackbarTone
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSChipsSelection
import dev.opencode.designsystem.components.inputs.DSTextArea
import dev.opencode.designsystem.components.inputs.DSTextInput
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSEdgeToEdgeKind
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSNavigationRail
import dev.opencode.designsystem.components.navigation.DSNavigationRailItem
import dev.opencode.designsystem.components.navigation.DSNavigationRailToggle
import dev.opencode.designsystem.components.navigation.DSNavigationRailWidth
import dev.opencode.designsystem.components.navigation.DSTabsItem
import dev.opencode.designsystem.components.overlays.DSModal
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarContent
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSSamplePicture
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.spec.DSGlyph

/** One line of the inbox, from a person with the sample picture [picture] or from someone with only [initials]. */
private class Update(
    val title: String,
    val detail: String,
    val initials: String,
    val picture: Int?,
    val age: String,
)

private val updates =
    listOf(
        Update("Quieter alerts on group walks", "Trail bot finished: alerts now wait for a stop", "TR", null, "1h"),
        Update("Filter routes by surface and climb", "Robin mentioned you in a comment", "RO", 5, "3h"),
        Update("Make the start page easier to scan", "New project update by Robin", "RO", 5, "1d"),
        Update("Guide pictures on the route page", "Marked as completed by Alma", "AL", 2, "2d"),
        Update("Map opens with a jump", "Trail bot needs input: keep the old zoom?", "TR", null, "4d"),
        Update("Autumn launch plans", "Mika replied: What do you think?", "MK", 4, "1w"),
        Update("Saved filters", "Jo requested your review", "JO", 6, "1w"),
    )

/** What is new for a person, one row swiped open, made for Linear in dark. */
@Composable
internal fun RefLinearInboxScreen(place: SampleScreenPlace) {
    val notices = rememberTapNotices()
    var writing by sample("newIssue") { place.overlay == "newIssue" }
    PlanScreen(
        title = "Inbox",
        place = 0,
        tabs = listOf(DSTabsItem("Priority"), DSTabsItem("Other")),
        notices = notices,
        onNewIssue = { writing = true },
        side = { PlanSide() },
    ) {
        DSListGroup {
            updates.forEachIndexed { index, update ->
                row(update.title) {
                    DSSwipeActions(
                        leading =
                            listOf(
                                DSSwipeAction(DSGlyph.inbox, "Unread", DSSwipeActionsTone.accent) {
                                    notices.show("${update.title} is unread")
                                },
                            ),
                        fullSwipe = true,
                        state = rememberDSSwipeActionsState(open = DSSwipeActionsEdge.leading.takeIf { index == 1 }),
                    ) { UpdateRow(update) }
                }
            }
        }
    }
    Covers("newIssue".takeIf { writing })
    ScreenPanels(place) {
        NewIssue(writing, { writing = false }) { label ->
            writing = false
            if (label == CREATE) notices.show("Issue created", DSSnackbarTone.success) else notices.demo(label)
        }
    }
}

private val sideItems =
    listOf(
        DSNavigationRailItem(DSGlyph.inbox, "Inbox", badge = 1, accessibilityLabel = "Inbox, 1 new"),
        DSNavigationRailItem(DSGlyph.focus, "My issues"),
        DSNavigationRailItem(DSGlyph.pullRequest, "Reviews"),
        DSNavigationRailItem(DSGlyph.bolt, "Pulse"),
        DSNavigationRailItem(DSGlyph.star, "Favourites"),
        DSNavigationRailItem(DSGlyph.send, "Projects"),
        DSNavigationRailItem(DSGlyph.verified, "Releases"),
        DSNavigationRailItem(DSGlyph.target, "Initiatives"),
        DSNavigationRailItem(DSGlyph.grid, "Views"),
        DSNavigationRailItem(DSGlyph.users, "Teams"),
        DSNavigationRailItem(DSGlyph.settings, "Settings"),
        DSNavigationRailItem(DSGlyph.search, "Search"),
    )

/** The app's sidebar on a wide window. */
@Composable
private fun PlanSide() {
    var width by sample("side") { DSNavigationRailWidth.expanded }
    DSNavigationRail(
        items = sideItems,
        selected = 0,
        onSelect = tabNotices(sideItems.map { it.label }, selected = 0),
        accessibilityLabel = "Main",
        width = width,
        header = {
            DSSplitRow(
                start = {
                    DSAvatar("TR", size = DSAvatarSize.small, accessibilityLabel = "")
                    DSText("Trail app", role = DSTextRole.bodyStrong)
                },
                end = {
                    DSIconButton(
                        DSGlyph.sliders,
                        "Change the sidebar",
                        tapNotice("Change the sidebar"),
                        emphasis = DSIconButtonEmphasis.tertiary,
                        size = DSIconButtonSize.compact,
                    )
                },
            )
        },
        toggle = DSNavigationRailToggle("Show less of the sidebar", "Show all of the sidebar", "Collapsed", "Expanded") { width = it },
    )
}

@Composable
private fun UpdateRow(update: Update) =
    DSListItem(
        title = update.title,
        subtitle = update.detail,
        lines = DSListItemLines.two,
        leading = DSListItemLeading.avatar,
        leadingContent = {
            DSAvatar(
                initials = update.initials,
                size = DSAvatarSize.large,
                content = if (update.picture == null) DSAvatarContent.initials else DSAvatarContent.image,
                source = update.picture?.let { DSSamplePicture.all[it - 1] },
                accessibilityLabel = "",
            )
        },
        trailing = DSListItemTrailing.value,
        trailingValue = update.age,
        onClick = tapNotice(update.title),
    )

private const val CREATE = "Create issue"

private val properties =
    listOf(
        DSChip("Todo", DSGlyph.circle),
        DSChip("Priority", DSGlyph.priority),
        DSChip("Assignee", DSGlyph.user),
        DSChip("Project", DSGlyph.send),
    )

@Composable
private fun NewIssue(
    open: Boolean,
    onClose: () -> Unit,
    onTap: (String) -> Unit,
) = DSModal(
    open = open,
    onDismiss = onClose,
    title = "Trail app",
    leadingLabel = "Close",
    action = DSBarAction(DSGlyph.send, CREATE, emphasis = DSIconButtonEmphasis.primary) { onTap(CREATE) },
) {
    var title by sample("issueTitle") { "" }
    var detail by sample("issueDetail") { "" }
    ScreenColumn {
        DSTextInput(title, { title = it }, placeholder = "Issue title", accessibilityLabel = "Issue title")
        DSTextArea(detail, { detail = it }, placeholder = "Describe it", accessibilityLabel = "Description")
        DSEdgeToEdge(kind = DSEdgeToEdgeKind.scroll) {
            DSChips(
                items = properties,
                onPress = { onTap(properties[it].label) },
                selection = DSChipsSelection.none,
                accessibilityLabel = "Properties",
            )
        }
    }
}
