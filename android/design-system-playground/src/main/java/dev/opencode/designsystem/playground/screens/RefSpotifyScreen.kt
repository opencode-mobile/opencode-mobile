package dev.opencode.designsystem.playground.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSChipsSelection
import dev.opencode.designsystem.components.layout.DSScreenScaffold
import dev.opencode.designsystem.components.layout.dsFullBleed
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.playground.pages.SamplePicture
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

private const val COVER_SHARE = 0.73f

private val tracks =
    listOf(
        "Platform Nine" to "THE LAST BUS",
        "Window" to "Paper Harbour",
        "Night Ferry" to "Low Tide Club",
        "Two Stops Early" to "Fern and Fox",
    )

/** A playlist, made for Spotify in dark. */
@Composable
internal fun RefSpotifyScreen() =
    DSScreenScaffold {
        ScreenColumn {
            Centered(COVER_SHARE) { DSImage(SamplePicture, "Playlist cover") }
            Together {
                DSText("Slow Trains", role = DSTextRole.title, isHeading = true)
                Line {
                    DSAvatar("RO", accessibilityLabel = "Robin")
                    DSText("Robin", role = DSTextRole.bodyStrong)
                }
                Line {
                    DSIcon(DSGlyph.globe, size = DSIconSize.small, tone = DSIconTone.muted)
                    DSText("1h 52m", tone = DSTextTone.muted)
                }
            }
            PlaylistActions()
            DSChips(
                items =
                    listOf(
                        DSChip("Add", DSGlyph.plus),
                        DSChip("Mix", DSGlyph.sliders),
                        DSChip("Edit", DSGlyph.list),
                        DSChip("Sort", DSGlyph.filter),
                        DSChip("Name", DSGlyph.edit),
                    ),
                modifier = Modifier.dsFullBleed(),
                selection = DSChipsSelection.none,
                accessibilityLabel = "Playlist tools",
                scrollInset = DSTheme.space.screen,
            )
            DSListGroup {
                tracks.forEachIndexed { index, (title, artist) -> row(title) { Track(title, artist, playing = index == 0) } }
            }
        }
    }

@Composable
private fun PlaylistActions() =
    TwoEnds(
        start = {
            Line(Modifier.glyphOnEdge(), gap = DSTheme.space.none) {
                PlainButton(DSGlyph.download, "Download")
                PlainButton(DSGlyph.user, "Invite")
                PlainButton(DSGlyph.more, "More")
            }
        },
        end = {
            Line {
                PlainButton(DSGlyph.refresh, "Shuffle")
                DSIconButton(DSGlyph.play, "Play", {}, emphasis = DSIconButtonEmphasis.primary)
            }
        },
    )

@Composable
private fun PlainButton(
    glyph: DSGlyph,
    label: String,
) = DSIconButton(glyph, label, {}, emphasis = DSIconButtonEmphasis.tertiary)

@Composable
private fun Track(
    title: String,
    artist: String,
    playing: Boolean,
) = DSListItem(
    title = title,
    subtitle = artist,
    lines = DSListItemLines.two,
    leading = DSListItemLeading.avatar,
    leadingContent = { DSImage(SamplePicture, "Cover") },
    trailing = DSListItemTrailing.control,
    trailingContent = {
        DSIconButton(
            glyph = DSGlyph.more,
            accessibilityLabel = "More for $title",
            onClick = {},
            emphasis = DSIconButtonEmphasis.tertiary,
            size = DSIconButtonSize.compact,
        )
    },
    selected = playing,
)
