package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSFloatingActionButton
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonLabel
import dev.opencode.designsystem.components.data.DSCard
import dev.opencode.designsystem.components.data.DSCardEmphasis
import dev.opencode.designsystem.components.data.DSCardMedia
import dev.opencode.designsystem.components.data.DSTagTone
import dev.opencode.designsystem.components.feedback.DSSnackbarTone
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSSearchField
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSEdgeToEdgeKind
import dev.opencode.designsystem.components.layout.DSFlowLayout
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarSize
import dev.opencode.designsystem.components.overlays.DSMenuItem
import dev.opencode.designsystem.components.overlays.DSMenuItemKind
import dev.opencode.designsystem.components.primitives.DSAvatarGroup
import dev.opencode.designsystem.components.primitives.DSAvatarGroupItem
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

@Composable
internal fun HomeScreen(place: SampleScreenPlace) {
    val scroll = rememberScrollState()
    val notices = rememberTapNotices()
    var creating by sample("newRoute") { place.overlay == "newRoute" }
    var query by sample("query") { "" }
    var filter by sample("filter") { setOf(0) }
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = "Routes",
                size = DSTopBarSize.large,
                actions = listOf(DSBarAction(DSGlyph.bell, "Alerts, some new", badge = true, onClick = tapNotice("Alerts, some new"))),
                scrolled = scroll.isScrolled(),
            )
        },
        bottomBar = { TrailTabs(selected = 0) },
        floating = {
            DSFloatingActionButton(DSGlyph.plus, "New route", { creating = true }, label = DSFloatingActionButtonLabel.extended)
        },
        scroll = scroll,
        notices = notices,
    ) {
        ScreenColumn {
            DSSearchField(query, { query = it }, "Clear", placeholder = "Search routes")
            DSEdgeToEdge(kind = DSEdgeToEdgeKind.scroll) {
                DSChips(
                    items = listOf("All", "Nearby", "Under 1 hour", "Dog friendly", "Step free").map { DSChip(it) },
                    selected = filter,
                    onSelectedChange = { filter = it },
                    accessibilityLabel = "Filter",
                )
            }
            Part("This week", action = "See all") {
                ScreenColumn {
                    MorningWalkCard()
                    OldTownCard()
                }
            }
            Part("Saved") {
                DSListGroup {
                    row { SavedWalk("Harbour and back", "2.9 km, 35 min", startsHeld = place.overlay == "saved") }
                    row { SavedWalk("Hill path", "5.1 km, 1 h 20 min") }
                    row { SavedWalk("Canal at dusk", "3.6 km, 45 min") }
                }
            }
        }
    }
    Covers("newRoute".takeIf { creating })
    ScreenPanels(place) {
        NewRouteModal(creating, { creating = false }) {
            creating = false
            notices.show("Route created", DSSnackbarTone.success)
        }
    }
}

@Composable
private fun MorningWalkCard() =
    DSCard(
        title = "Morning walk",
        body = "Three stops along the river, about forty minutes at an easy pace.",
        media = DSCardMedia.top,
        mediaContent = { Picture() },
        actions = {
            var saved by sample("saved") { false }
            DSButton(
                label = if (saved) "Saved" else "Save",
                onClick = { saved = !saved },
                emphasis = DSButtonEmphasis.secondary,
                size = DSButtonSize.compact,
                leadingIcon = if (saved) DSGlyph.check else null,
            )
            DSButton("Start", tapNotice("Start"), size = DSButtonSize.compact)
        },
    ) { Tags("Easy" to DSTagTone.success, "4.2 km" to DSTagTone.neutral, "New" to DSTagTone.accent) }

@Composable
private fun OldTownCard() =
    DSCard("Old town loop", body = "Cobbled lanes and two viewpoints.", emphasis = DSCardEmphasis.raised) {
        Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.md)) {
            Tags("Steady" to DSTagTone.warning, "6.8 km" to DSTagTone.neutral)
            DSFlowLayout {
                DSAvatarGroup(listOf(DSAvatarGroupItem("Alma", "AL"), DSAvatarGroupItem("Mika", "MK"), DSAvatarGroupItem("Jo", "JO")))
                DSText("3 friends walked this", role = DSTextRole.caption, tone = DSTextTone.muted)
            }
        }
    }

@Composable
private fun SavedWalk(
    title: String,
    detail: String,
    startsHeld: Boolean = false,
) = HeldRow(
    name = title,
    startsOpen = startsHeld,
    sections =
        listOf(
            listOf(
                DSMenuItem("Start walk", DSMenuItemKind.icon, DSGlyph.play, onClick = tapNotice("Start walk")),
                DSMenuItem("Share", DSMenuItemKind.icon, DSGlyph.share, onClick = tapNotice("Share")),
            ),
            listOf(DSMenuItem("Remove", DSMenuItemKind.danger, DSGlyph.trash, onClick = tapNotice("Remove"))),
        ),
) {
    DSListItem(
        title = title,
        subtitle = detail,
        lines = DSListItemLines.two,
        leading = DSListItemLeading.icon,
        leadingIcon = DSGlyph.pin,
        trailing = DSListItemTrailing.chevron,
        onClick = tapNotice(title),
    )
}
