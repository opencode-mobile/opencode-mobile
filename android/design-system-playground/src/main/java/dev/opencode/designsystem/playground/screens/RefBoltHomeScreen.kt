package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.data.DSCarouselWidth
import dev.opencode.designsystem.components.data.DSMediaTile
import dev.opencode.designsystem.components.data.DSMediaTileAlign
import dev.opencode.designsystem.components.data.DSMediaTileBadgePlace
import dev.opencode.designsystem.components.data.DSMediaTileShape
import dev.opencode.designsystem.components.data.DSTag
import dev.opencode.designsystem.components.data.DSTagTone
import dev.opencode.designsystem.components.feedback.DSInlineNotice
import dev.opencode.designsystem.components.layout.DSGrid
import dev.opencode.designsystem.components.layout.DSGridColumns
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSSurfaceCorner
import dev.opencode.designsystem.components.primitives.DSSurfaceLevel
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSListItemLook
import dev.opencode.designsystem.spec.DSSurfaceLook
import dev.opencode.designsystem.theme.DSTheme

/** The first page of a travel app, made for Bolt in light. */
@Composable
internal fun RefBoltHomeScreen() =
    SampleScaffold(bottomBar = { RidePlaces(selected = 0) }) {
        ScreenColumn {
            PageCarousel(
                "News",
                DSCarouselWidth.Fixed(347.dp),
                pages =
                    listOf<@Composable () -> Unit>(
                        { News(DSGlyph.bell, "The north quay is open again", "Boats leave from both sides") },
                        { News(DSGlyph.gift, "A lantern for every tenth trip", "Fetch it at any pier") },
                    ),
            )
            DSText("Out before the rain?", role = DSTextRole.title)
            DSGrid(columns = DSGridColumns.two) { ways.forEach { Way(it) } }
            WhichPier()
            DSListGroup {
                row { Place(DSGlyph.bookmark, "Lantern Museum", "4 Cooper Lane") }
                row { Place(DSGlyph.music, "Harbour bandstand", "Pier 9, east side") }
                row { Place(DSGlyph.gift, "Aunt Vera", "Mill Hill 27") }
            }
        }
    }

@Composable
private fun News(
    glyph: DSGlyph,
    title: String,
    body: String,
) = DSInlineNotice(
    title = title,
    body = body,
    glyph = glyph,
    dismissible = true,
    dismissLabel = "Dismiss",
    onDismiss = tapNotice("Dismiss"),
)

/** One way to travel. The drawing is without the empty edge round it, as large as a tile takes. */
private class Way(
    val name: String,
    val about: String,
    val picture: ImageVector,
    val isNew: Boolean = false,
)

private val ways =
    listOf(
        Way("Cars", "With a driver", drawing(60, 33, RideDrawings.car("#dfe4e2"), left = 2, top = 6)),
        Way("Boats", "Row it yourself", drawing(60, 33, RideDrawings.ROWBOAT, left = 2, top = 4)),
        Way("Sledges", "In the snow", drawing(58, 31, RideDrawings.SLEDGE, left = 3, top = 7)),
        Way("Balloons", "On calm mornings", drawing(36, 40, RideDrawings.BALLOON, left = 14), isNew = true),
    )

@Composable
private fun Way(way: Way) =
    DSSurface(level = DSSurfaceLevel.sunken, corner = DSSurfaceCorner.sm, look = DSSurfaceLook.own("bolt.field")) {
        Box(Modifier.padding(DSTheme.space.xs)) {
            DSMediaTile(
                source = way.picture.painter(),
                onClick = tapNotice(way.name),
                title = way.name,
                caption = way.about,
                shape = DSMediaTileShape.wide,
                align = DSMediaTileAlign.center,
                badge = if (way.isNew) ({ DSTag("New", tone = DSTagTone.accent) }) else null,
                badgePlace = DSMediaTileBadgePlace.topStart,
            )
        }
    }

@Composable
private fun WhichPier() =
    DSSurface(level = DSSurfaceLevel.sunken, corner = DSSurfaceCorner.sm, look = DSSurfaceLook.own("bolt.field")) {
        DSSplitRow(
            start = {
                DSButton(
                    "Which pier?",
                    tapNotice("Which pier?"),
                    emphasis = DSButtonEmphasis.tertiary,
                    size = DSButtonSize.medium,
                    leadingIcon = DSGlyph.search,
                    look = DSButtonLook.own("bolt.search"),
                )
            },
            end = {
                DSButton(
                    "At dusk",
                    tapNotice("At dusk"),
                    emphasis = DSButtonEmphasis.secondary,
                    size = DSButtonSize.compact,
                    leadingIcon = DSGlyph.calendarClock,
                    look = DSButtonLook.own("bolt.later"),
                )
            },
        )
    }

@Composable
private fun Place(
    glyph: DSGlyph,
    title: String,
    about: String,
) = DSListItem(
    title = title,
    subtitle = about,
    lines = DSListItemLines.two,
    leading = DSListItemLeading.icon,
    leadingIcon = glyph,
    look = DSListItemLook.disc,
)
