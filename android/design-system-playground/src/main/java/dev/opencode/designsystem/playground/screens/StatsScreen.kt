package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.actions.DSLink
import dev.opencode.designsystem.components.data.DSCard
import dev.opencode.designsystem.components.data.DSStatTile
import dev.opencode.designsystem.components.data.DSStatTileTrend
import dev.opencode.designsystem.components.feedback.DSBanner
import dev.opencode.designsystem.components.feedback.DSBannerAction
import dev.opencode.designsystem.components.feedback.DSEmptyState
import dev.opencode.designsystem.components.feedback.DSProgressBar
import dev.opencode.designsystem.components.feedback.DSProgressRing
import dev.opencode.designsystem.components.inputs.DSSegment
import dev.opencode.designsystem.components.inputs.DSSegmentedControl
import dev.opencode.designsystem.components.inputs.DSSegmentedControlWidth
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSEdgeToEdgeFlush
import dev.opencode.designsystem.components.layout.DSGrid
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.overlays.DSPopover
import dev.opencode.designsystem.components.overlays.DSPopoverAlign
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

@Composable
internal fun StatsScreen(place: SampleScreenPlace) {
    val scroll = rememberScrollState()
    var period by sample("period") { 0 }
    SampleScaffold(
        topBar = { DSTopBar("Stats", scrolled = scroll.isScrolled()) },
        bottomBar = { TrailTabs(selected = 2) },
        scroll = scroll,
    ) {
        ScreenColumn {
            DSEdgeToEdge(flush = DSEdgeToEdgeFlush.top) {
                DSBanner(
                    message = "You are 2 walks from your monthly goal.",
                    action = DSBannerAction.button,
                    actionLabel = "View goal",
                    onAction = tapNotice("View goal"),
                )
            }
            DSSegmentedControl(
                segments = listOf("Week", "Month", "Year").map { DSSegment(it) },
                selected = period,
                onSelect = { period = it },
                width = DSSegmentedControlWidth.fill,
                accessibilityLabel = "Period",
            )
            DSGrid {
                DSStatTile("18.4 km", "Distance", trend = DSStatTileTrend.up, delta = "+12%")
                DSStatTile("5", "Walks")
                DSStatTile("3 h 40 min", "Moving time")
                DSStatTile("212 m", "Climb", trend = DSStatTileTrend.down, delta = "-8%")
            }
            Goals(place.overlay == "streak")
            Part("Recent") {
                DSListGroup {
                    row { RecentWalk("Morning walk", "Today", "4.2 km") }
                    row { RecentWalk("Hill path", "Monday", "5.1 km") }
                    row { RecentWalk("Canal at dusk", "Last week", "3.6 km") }
                }
            }
            DSEmptyState(
                title = "No shared walks yet",
                body = "Invite a friend to see their walks here.",
                glyph = DSGlyph.inbox,
                actionLabel = "Invite",
                onAction = tapNotice("Invite"),
            )
        }
    }
}

@Composable
private fun Goals(startsOpen: Boolean) {
    DSCard {
        Together {
            DSText("Monthly goal", role = DSTextRole.heading, isHeading = true)
            DSProgressBar(0.75f, accessibilityLabel = "Monthly goal")
            DSText("9 of 12 walks", role = DSTextRole.caption, tone = DSTextTone.muted)
        }
    }
    DSCard {
        DSSplitRow(
            start = {
                Row(horizontalArrangement = Arrangement.spacedBy(DSTheme.space.lg), verticalAlignment = Alignment.CenterVertically) {
                    DSProgressRing(0.4f, "40%")
                    Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.xxs)) {
                        DSText("Weekly streak", role = DSTextRole.heading, isHeading = true)
                        DSText("2 of 5 days", role = DSTextRole.caption, tone = DSTextTone.muted)
                    }
                }
            },
            end = { AboutStreak(startsOpen) },
        )
    }
}

@Composable
private fun RecentWalk(
    title: String,
    day: String,
    length: String,
) = DSListItem(
    title = title,
    subtitle = day,
    lines = DSListItemLines.two,
    trailing = DSListItemTrailing.value,
    trailingValue = length,
    onClick = tapNotice(title),
)

private const val ABOUT_STREAK = "About the streak"

/** The button on the streak's card and what it opens. */
@Composable
private fun AboutStreak(startsOpen: Boolean) {
    var open by sample("streak") { false }
    var begun by sample("begun") { false }
    val spot = remember { BringIntoViewRequester() }
    LaunchedEffect(Unit) {
        if (!startsOpen || begun) return@LaunchedEffect
        begun = true
        spot.bringIntoView()
        open = true
    }
    val change = tapNotice("Change the goal")
    Covers("streak".takeIf { open })
    DSPopover(
        open = open,
        onDismiss = { open = false },
        accessibilityLabel = ABOUT_STREAK,
        modifier = Modifier.bringIntoViewRequester(spot),
        align = DSPopoverAlign.end,
        anchor = {
            DSIconButton(
                glyph = DSGlyph.info,
                accessibilityLabel = ABOUT_STREAK,
                onClick = { open = true },
                emphasis = DSIconButtonEmphasis.tertiary,
                size = DSIconButtonSize.compact,
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm)) {
            DSText("Weekly streak", role = DSTextRole.bodyStrong)
            DSText(
                "Walk on five days of a week to keep it going. A day counts from one kilometre.",
                role = DSTextRole.caption,
                tone = DSTextTone.muted,
            )
            DSLink("Change the goal", {
                open = false
                change()
            })
        }
    }
}
