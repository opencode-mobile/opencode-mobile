package dev.opencode.designsystem.playground.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSChipsSelection
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSEdgeToEdgeKind
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.layout.DSSplitRowGap
import dev.opencode.designsystem.components.layout.DSSplitRowGlyphEdge
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarContent
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconFill
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSSamplePicture
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSGlyph

private const val COVER_SHARE = 0.73f

/** [picture] is the number of its sample picture. */
private class Song(
    val title: String,
    val artist: String,
    val picture: Int,
)

/** The sample picture with this [number], counted from 1. */
internal fun picture(number: Int) = DSSamplePicture.all[number - 1]

private val tracks =
    listOf(
        Song("Platform Nine", "THE LAST BUS", picture = 3),
        Song("Window", "Paper Harbour", picture = 4),
        Song("Night Ferry", "Low Tide Club", picture = 6),
        Song("Two Stops Early", "Fern and Fox", picture = 1),
    )

private val tools =
    listOf(
        DSChip("Put in", DSGlyph.plus),
        DSChip("Tune", DSGlyph.sliders),
        DSChip("Cue", DSGlyph.list),
        DSChip("Sift", DSGlyph.filter),
        DSChip("Label", DSGlyph.edit),
    )

/** A playlist, made for Spotify in dark. */
@Composable
internal fun RefSpotifyScreen() {
    val notices = rememberTapNotices()
    var selected by sample("track") { 0 }
    val cover = picture(2)
    SampleScaffold(notices = notices, wash = cover.sky) {
        ScreenColumn {
            Centered(COVER_SHARE) { DSImage(cover, "Playlist cover") }
            Together {
                DSText("Slow Trains", role = DSTextRole.title, isHeading = true)
                Line {
                    DSAvatar(
                        "RO",
                        size = DSAvatarSize.tiny,
                        content = DSAvatarContent.image,
                        source = picture(5),
                        accessibilityLabel = "Robin",
                    )
                    DSText("Robin", role = DSTextRole.label)
                }
                Line {
                    DSIcon(DSGlyph.globe, size = DSIconSize.small, tone = DSIconTone.muted)
                    DSText("1h 52m", role = DSTextRole.caption, tone = DSTextTone.muted)
                }
            }
            PlaylistActions()
            DSEdgeToEdge(kind = DSEdgeToEdgeKind.scroll) {
                DSChips(
                    items = tools,
                    onPress = { notices.demo(tools[it].label) },
                    selection = DSChipsSelection.none,
                    accessibilityLabel = "Playlist tools",
                )
            }
            DSListGroup {
                tracks.forEachIndexed { index, song ->
                    row(song.title) { Track(song, selected = index == selected) { selected = index } }
                }
            }
        }
    }
}

@Composable
private fun PlaylistActions() =
    DSSplitRow(
        start = {
            PlainButton(DSGlyph.download, "Download")
            PlainButton(DSGlyph.user, "Invite")
            PlainButton(DSGlyph.more, "More")
        },
        end = {
            PlainButton(DSGlyph.refresh, "Shuffle")
            var on by sample("playing") { false }
            DSIconButton(
                glyph = if (on) DSGlyph.pause else DSGlyph.play,
                accessibilityLabel = if (on) "Pause" else "Play",
                onClick = { on = !on },
                emphasis = DSIconButtonEmphasis.primary,
                glyphFill = DSIconFill.solid,
            )
        },
        startGap = DSSplitRowGap.none,
        glyphEdge = DSSplitRowGlyphEdge.start,
    )

@Composable
internal fun PlainButton(
    glyph: DSGlyph,
    label: String,
) = DSIconButton(glyph, label, tapNotice(label), emphasis = DSIconButtonEmphasis.tertiary)

@Composable
private fun Track(
    song: Song,
    selected: Boolean,
    onClick: () -> Unit,
) = DSListItem(
    title = song.title,
    subtitle = song.artist,
    lines = DSListItemLines.two,
    leading = DSListItemLeading.avatar,
    leadingContent = { DSImage(picture(song.picture), "Cover") },
    trailing = DSListItemTrailing.control,
    trailingContent = {
        DSIconButton(
            glyph = DSGlyph.more,
            accessibilityLabel = "More for ${song.title}",
            onClick = tapNotice("More for ${song.title}"),
            emphasis = DSIconButtonEmphasis.tertiary,
            size = DSIconButtonSize.compact,
        )
    },
    selected = selected,
    onClick = onClick,
)
