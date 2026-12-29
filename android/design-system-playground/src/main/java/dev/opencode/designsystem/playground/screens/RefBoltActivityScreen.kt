package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.data.DSCard
import dev.opencode.designsystem.components.data.DSCardMedia
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.layout.DSSplitRowAlign
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLeadingSize
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarSize
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSCardLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSListItemLook
import dev.opencode.designsystem.spec.DSScreenScaffoldLook
import dev.opencode.designsystem.theme.DSTheme

/** Past trips, made for Bolt in light. */
@Composable
internal fun RefBoltActivityScreen() {
    val scroll = rememberScrollState()
    SampleScaffold(
        topBar = {
            DSTopBar(
                "Trips",
                size = DSTopBarSize.large,
                actions = listOf(DSBarAction(DSGlyph.sliders, "Choose what to show", onClick = tapNotice("Choose what to show"))),
                scrolled = scroll.isScrolled(),
            )
        },
        bottomBar = { RidePlaces(selected = 1) },
        look = DSScreenScaffoldLook.roomy,
        scroll = scroll,
    ) {
        ScreenColumn {
            DSCard(
                media = DSCardMedia.top,
                mediaContent = { RideMap("Map of the trip from Mill Hill to the museum", Modifier.fillMaxWidth().aspectRatio(MAP_SHAPE)) },
                look = DSCardLook.tight,
            ) { LastTrip() }
            LinedRows {
                row { Trip(RideDrawings.ROWBOAT, "Rowing boat, 25 min", "Sunday, 16:40", "€ 4.20") }
                row { Trip(RideDrawings.SLEDGE, "Sledge, two hills", "Saturday, 11:05", "€ 3.00") }
                row { Trip(RideDrawings.car("#6b7773"), "Heron, 18 min", "3 November, 20:30", "€ 9.10") }
                row { Trip(RideDrawings.van("#dfe4e2"), "Goose, 31 min", "28 October, 8:00", "€ 14.75") }
            }
        }
    }
}

private const val MAP_SHAPE = 2.5f
private val PICTURE = 64.dp

/** The last trip. Its button stands under the words, beside the picture. */
@Composable
private fun LastTrip() {
    val space = DSTheme.space
    Row(horizontalArrangement = Arrangement.spacedBy(space.md)) {
        Box(Modifier.width(PICTURE)) { RidePicture(remember { RideDrawings.roomy(RideDrawings.ROWBOAT) }) }
        DSSplitRow(
            start = {
                Column(verticalArrangement = Arrangement.spacedBy(space.md)) {
                    Column(verticalArrangement = Arrangement.spacedBy(space.xxs)) {
                        DSText("Rowing boat, 40 min")
                        DSText("This morning, 9:15", role = DSTextRole.caption, tone = DSTextTone.muted)
                    }
                    DSButton(
                        "Row again",
                        tapNotice("Row again"),
                        emphasis = DSButtonEmphasis.secondary,
                        size = DSButtonSize.compact,
                        look = DSButtonLook.own("bolt.small"),
                    )
                }
            },
            end = { DSText("€ 6.50", tone = DSTextTone.muted) },
            modifier = Modifier.weight(1f),
            align = DSSplitRowAlign.top,
        )
    }
}

@Composable
private fun Trip(
    picture: String,
    title: String,
    time: String,
    price: String,
) = DSListItem(
    title = title,
    subtitle = time,
    lines = DSListItemLines.two,
    leading = DSListItemLeading.avatar,
    leadingSize = DSListItemLeadingSize.large,
    leadingContent = { RidePicture(remember(picture) { RideDrawings.roomy(picture) }) },
    trailing = DSListItemTrailing.control,
    trailingContent = { DSText(price, tone = DSTextTone.muted) },
    look = DSListItemLook.own("bolt.past"),
)
