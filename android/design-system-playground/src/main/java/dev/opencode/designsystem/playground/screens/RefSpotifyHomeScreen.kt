package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSActionTile
import dev.opencode.designsystem.components.actions.DSActionTileLayout
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.data.DSCarouselWidth
import dev.opencode.designsystem.components.data.DSMediaTile
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSEdgeToEdgeKind
import dev.opencode.designsystem.components.layout.DSGrid
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarContent
import dev.opencode.designsystem.components.primitives.DSIconFill
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSSurfaceCorner
import dev.opencode.designsystem.components.primitives.DSSurfaceLevel
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextAlign
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

private val tiles =
    listOf(
        "Night Ferry Radio" to 6,
        "Weekly Finds" to 1,
        "Slow Trains" to 2,
        "Low Tide Club" to 3,
        "Liked Songs" to null,
        "Fern and Fox Mix" to 4,
        "Paper Harbour" to 5,
        "Two Stops Early Radio" to 1,
    )

/** The home of a music app, made for Spotify in dark. */
@Composable
internal fun RefSpotifyHomeScreen() =
    SampleScaffold(bottomBar = { MusicTabBar(selected = 0) }, strip = { MusicPlayer() }) {
        Groups {
            ScreenColumn {
                var shown by sample("shown") { 0 }
                DSEdgeToEdge(kind = DSEdgeToEdgeKind.scroll) {
                    DSChips(
                        items = listOf("All", "Music", "Podcasts", "Audiobooks").map { DSChip(it) },
                        selected = setOf(shown),
                        onSelectedChange = { shown = it.first() },
                        accessibilityLabel = "Show",
                        leading = {
                            DSAvatar("RO", content = DSAvatarContent.image, source = picture(5), accessibilityLabel = "Robin")
                        },
                    )
                }
                DSGrid { tiles.forEach { (label, source) -> Tile(label, source) } }
            }
            YearInSound()
            Part("Fresh this Friday") {
                val covers =
                    listOf(
                        "New songs from Fern and Fox and Lark" to 3,
                        "From artists you follow, plus picks for you" to 4,
                        "The week's quiet releases" to 2,
                    )
                PageCarousel(
                    label = "Fresh this Friday",
                    width = DSCarouselWidth.Fixed(164.dp),
                    pages =
                        covers.map { (words, source) -> { DSMediaTile(picture(source), tapNotice(words), caption = words) } },
                )
            }
        }
    }

@Composable
private fun Tile(
    label: String,
    source: Int?,
) = DSActionTile(
    glyph = DSGlyph.heart.takeIf { source == null },
    label = label,
    onClick = tapNotice(label),
    layout = DSActionTileLayout.inline,
    glyphFill = DSIconFill.solid,
    source = source?.let { picture(it) },
)

@Composable
private fun YearInSound() =
    DSSurface(Modifier.fillMaxWidth(), level = DSSurfaceLevel.sunken, corner = DSSurfaceCorner.lg) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = INVITATION)
                    .padding(vertical = DSTheme.space.xxl, horizontal = DSTheme.space.lg),
            verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val middle = DSTextAlign.center
            DSText("Your year in sound", role = DSTextRole.display, tone = DSTextTone.accent, align = middle, isHeading = true)
            DSText("See which songs you and your friends share.", tone = DSTextTone.accent, align = middle)
            Box(Modifier.padding(top = DSTheme.space.lg)) { SmallButton("Let's go", DSButtonEmphasis.primary) }
        }
    }

private val INVITATION = 220.dp
