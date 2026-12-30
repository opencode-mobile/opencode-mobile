package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.layout.DSSplitRowGap
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSMediaHeader
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarContent
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSImageRatio
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

/** A mix, made for Spotify in dark. */
@Composable
internal fun RefSpotifyMixScreen(onBack: () -> Unit) {
    val lighthouse = MusicCovers.lighthouse.painter()
    SampleScaffold(
        bottomBar = { MusicTabBar(selected = 0, shelf = MusicGlyphs.shelf) },
        strip = {
            MusicPlayer(
                "Kettle Weather",
                "The Slow Lamps",
                lighthouse,
                progress = 0f,
                kept = true,
                tint = tinted(dark = 0xFF476B67, light = 0xFFC4DAD3),
            )
        },
    ) {
        ScreenColumn {
            Groups(DSTheme.space.xs) {
                DSMediaHeader(
                    picture = { DSImage(MusicCovers.lanterns.painter(), "Paper lanterns at night", ratio = DSImageRatio.free) },
                    title = "Lamplight Mix",
                    leading = DSTopBarLeading.back,
                    onLeading = onBack,
                    leadingLabel = "Back",
                    actions = listOf(DSBarAction(DSGlyph.moreVertical, "More", onClick = tapNotice("More"))),
                    tint = tinted(dark = 0xFF501F19, light = 0xFFF3D3CC),
                )
                Together {
                    DSText(
                        "Quiet songs for the walk home, one lamp after another. Bring a coat, the last mile has none.",
                        role = DSTextRole.caption,
                        tone = DSTextTone.muted,
                    )
                    Groups(DSTheme.space.md) {
                        Line {
                            DSAvatar(
                                "",
                                size = DSAvatarSize.tiny,
                                content = DSAvatarContent.icon,
                                glyph = DSGlyph.music,
                                accessibilityLabel = "",
                            )
                            DSText("Picked for Robin", role = DSTextRole.label, tone = DSTextTone.muted)
                        }
                        DSText("1h 47m", role = DSTextRole.caption, tone = DSTextTone.muted)
                        MixActions()
                    }
                }
            }
            Groups(DSTheme.space.md) {
                MusicTools("Tools", mixTools)
                DSListGroup {
                    row { SongRow("Kettle Weather", "The Slow Lamps", lighthouse) }
                    songs.forEach { (title, artist, cover) -> row(title) { SongRow(title, artist, picture(cover)) } }
                }
            }
        }
    }
}

@Composable
private fun MixActions() =
    DSSplitRow(
        start = {
            Line(gap = DSTheme.space.md) {
                Box(Modifier.width(PREVIEW)) { DSImage(picture(3), "Preview", ratio = DSImageRatio.tall) }
                Line(gap = DSTheme.space.none) {
                    PlainButton(DSGlyph.plusCircle, "Add")
                    PlainButton(DSGlyph.downloadCircle, "Download")
                    PlainButton(MusicGlyphs.nodes, "Share")
                }
            }
        },
        end = {
            PlainButton(MusicGlyphs.mixer, "Sound")
            PlainButton(DSGlyph.shuffle, "Shuffle")
            PlayButton()
        },
        endGap = DSSplitRowGap.none,
    )

private val PREVIEW = 32.dp

private val mixTools =
    listOf(
        DSChip("Longer", DSGlyph.plus),
        DSChip("Softer", DSGlyph.sliders),
        DSChip("Song words", DSGlyph.note),
        DSChip("Stop at ten", DSGlyph.clock),
        DSChip("Surprise me", DSGlyph.sparkles),
    )

private val songs =
    listOf(
        Triple("Harbour Hours", "Low Tide Club", 3),
        Triple("Fog Signal", "Paper Harbour", 4),
        Triple("Window", "Paper Harbour", 1),
        Triple("Last Ferry But One", "Fern and Fox", 6),
        Triple("Wet Boots", "Lanterns", 2),
    )
