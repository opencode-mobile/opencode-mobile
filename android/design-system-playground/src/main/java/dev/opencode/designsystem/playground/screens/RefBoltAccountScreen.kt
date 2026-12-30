package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.components.data.DSBadgeKind
import dev.opencode.designsystem.components.data.DSBadgeTone
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarSize
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarContent
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconFill
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSListItemLook
import dev.opencode.designsystem.spec.DSScreenScaffoldLook
import dev.opencode.designsystem.theme.DSTheme

/** The page about the person, made for Bolt in light. */
@Composable
internal fun RefBoltAccountScreen() {
    val scroll = rememberScrollState()
    SampleScaffold(
        topBar = { DSTopBar("Me", size = DSTopBarSize.large, scrolled = scroll.isScrolled()) },
        bottomBar = { RidePlaces(selected = 2) },
        look = DSScreenScaffoldLook.roomy,
        scroll = scroll,
    ) {
        ScreenColumn {
            DSSplitRow(
                start = {
                    Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.xs)) {
                        DSText("Odile Marsh", role = DSTextRole.heading)
                        Line(gap = DSTheme.space.xs) {
                            DSIcon(DSGlyph.star, size = DSIconSize.small, tone = DSIconTone.accent, fill = DSIconFill.solid)
                            DSText("4.8 of 5", role = DSTextRole.label)
                            DSIcon(DSGlyph.info, size = DSIconSize.small, tone = DSIconTone.muted)
                        }
                    }
                },
                end = {
                    DSAvatar(
                        "",
                        size = DSAvatarSize.large,
                        content = DSAvatarContent.icon,
                        glyph = DSGlyph.camera,
                        accessibilityLabel = "Show your face",
                    )
                },
            )
            LinedRows {
                row { More(DSGlyph.user, "Crew and guests") }
                row { More(DSGlyph.card, "The blue card") }
                row { More(DSGlyph.note, "Logbook") }
                row { More(DSGlyph.shield, "Life jackets") }
                row { More(DSGlyph.pin, "Moorings") }
                row { More(DSGlyph.settings, "Oars and lamps") }
            }
            Band()
            LinedRows {
                row { Offer(DSGlyph.heart, "Friends of the harbour", "Quieter boats, softer seats") }
                row { Offer(DSGlyph.bag, "Found on board", "One glove and an umbrella", count = 2) }
                row { Offer(DSGlyph.ticket, "Lantern night", "First Friday, bring a jar") }
            }
        }
    }
}

@Composable
private fun More(
    glyph: DSGlyph,
    title: String,
) = DSListItem(
    title = title,
    leading = DSListItemLeading.icon,
    leadingIcon = glyph,
    trailing = DSListItemTrailing.chevron,
    look = DSListItemLook.plain,
)

@Composable
private fun Offer(
    glyph: DSGlyph,
    title: String,
    about: String,
    count: Int = 0,
) = DSListItem(
    title = title,
    subtitle = about,
    lines = DSListItemLines.two,
    leading = DSListItemLeading.icon,
    leadingIcon = glyph,
    trailing = if (count == 0) DSListItemTrailing.chevron else DSListItemTrailing.control,
    trailingContent =
        if (count == 0) {
            null
        } else {
            {
                Line {
                    DSBadge(kind = DSBadgeKind.count, tone = DSBadgeTone.accent, count = count)
                    DSIcon(DSGlyph.chevronRight, size = DSIconSize.large, tone = DSIconTone.faint)
                }
            }
        },
    look = DSListItemLook.own("bolt.place"),
)

/** The band between two parts, with the round corners of the part before it and of the part after it. */
@Composable
private fun Band() {
    val color = DSTheme.colors.surfaceSunken
    val radius = DSTheme.shape.lg
    DSEdgeToEdge {
        Box(
            Modifier.fillMaxWidth().height(DSTheme.space.sm).drawBehind {
                val r = radius.toPx()
                drawRect(color)
                drawCorners(color, r, edge = 0f, past = -r)
                drawCorners(color, r, edge = size.height, past = size.height + r)
            },
        )
    }
}

/** The two corners that are left of the part beside the band, whose edge is at [edge] and whose round corners start at [past]. */
private fun DrawScope.drawCorners(
    color: Color,
    r: Float,
    edge: Float,
    past: Float,
) = listOf(0f to r, size.width to size.width - r).forEach { (side, inner) ->
    val path =
        Path().apply {
            moveTo(side, past)
            // The quarter of a circle, close enough for a corner.
            cubicTo(side, past + (edge - past) * ROUND, side + (inner - side) * (1 - ROUND), edge, inner, edge)
            lineTo(side, edge)
            close()
        }
    drawPath(path, color)
}

private const val ROUND = 0.5523f
