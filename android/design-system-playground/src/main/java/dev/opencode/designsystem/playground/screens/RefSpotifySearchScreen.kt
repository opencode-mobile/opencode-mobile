package dev.opencode.designsystem.playground.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.data.DSCarouselWidth
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSChipsSelection
import dev.opencode.designsystem.components.inputs.DSSearchField
import dev.opencode.designsystem.components.inputs.DSSearchFieldTone
import dev.opencode.designsystem.components.layout.dsFullBleed
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarContent
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSImageRatio
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

/** Search results, made for Spotify in dark. */
@Composable
internal fun RefSpotifySearchScreen(onBack: () -> Unit) =
    SampleScaffold(bottomBar = { MusicTabBar(selected = 1) }, strip = { MiniPlayer() }) {
        Groups {
            ScreenColumn {
                Line(Modifier.glyphOnEdge()) {
                    DSIconButton(DSGlyph.arrowLeft, "Back", onBack, emphasis = DSIconButtonEmphasis.tertiary)
                    var query by sample("query") { "l" }
                    DSSearchField(
                        value = query,
                        onValueChange = { query = it },
                        clearLabel = "Clear",
                        modifier = Modifier.weight(1f),
                        placeholder = "Search",
                        tone = DSSearchFieldTone.quiet,
                    )
                }
                KindsOfResult()
                DSListGroup { row { Artist("Low Tide Club", picture = 6, followed = true) } }
            }
            Part("Featuring Low Tide Club") {
                val covers = listOf("Harbour Hours" to 3, "Low Tide Club Radio" to 5, "Slow Trains" to 2)
                PageCarousel(
                    label = "Featuring Low Tide Club",
                    width = DSCarouselWidth.Fixed(122.dp),
                    pages = covers.map { (name, source) -> covered(source, name) { DSText(name, role = DSTextRole.label) } },
                )
            }
            Results()
            Part("Music videos") {
                PageCarousel(
                    label = "Music videos",
                    width = DSCarouselWidth.Fixed(280.dp),
                    pages = listOf(2, 3).map { source -> { DSImage(picture(source), "Music video", ratio = DSImageRatio.wide) } },
                )
            }
        }
    }

@Composable
private fun KindsOfResult() {
    val notices = LocalTapNotices.current
    val kinds = listOf("Artists", "Playlists", "Genres & Moods", "Songs", "Albums")
    DSChips(
        items = kinds.map { DSChip(it) },
        modifier = Modifier.dsFullBleed(),
        onPress = { notices.demo(kinds[it]) },
        selection = DSChipsSelection.none,
        accessibilityLabel = "Kinds of result",
        scrollInset = DSTheme.space.screen,
    )
}

@Composable
private fun Results() =
    DSListGroup {
        row { Artist("Lanterns", picture = null, followed = false) }
        row { Artist("Lark", picture = 4, followed = false) }
        row {
            DSListItem(
                title = "Weekly Finds",
                subtitle = "Playlist · Made for you",
                lines = DSListItemLines.two,
                leading = DSListItemLeading.avatar,
                leadingContent = { DSImage(picture(1), "Cover") },
                trailing = DSListItemTrailing.control,
                trailingContent = {
                    DSIconButton(
                        glyph = DSGlyph.plusCircle,
                        accessibilityLabel = "Add",
                        onClick = tapNotice("Add"),
                        emphasis = DSIconButtonEmphasis.tertiary,
                        size = DSIconButtonSize.compact,
                    )
                },
                onClick = tapNotice("Weekly Finds"),
            )
        }
        row {
            DSListItem(
                title = "Long winter?",
                subtitle = "Genre",
                lines = DSListItemLines.two,
                leading = DSListItemLeading.avatar,
                leadingContent = { DSImage(picture(6), "Cover") },
                onClick = tapNotice("Long winter?"),
            )
        }
    }

@Composable
private fun Artist(
    name: String,
    picture: Int?,
    followed: Boolean,
) {
    var follows by sample("follows $name") { followed }
    DSListItem(
        title = name,
        subtitle = "Artist",
        lines = DSListItemLines.two,
        leading = DSListItemLeading.avatar,
        leadingContent = {
            DSAvatar(
                initials = name.take(1),
                size = DSAvatarSize.large,
                content = if (picture == null) DSAvatarContent.initials else DSAvatarContent.image,
                source = picture?.let { picture(it) },
            )
        },
        trailing = DSListItemTrailing.control,
        trailingContent = {
            DSButton(
                label = if (follows) "Following" else "Follow",
                onClick = { follows = !follows },
                emphasis = DSButtonEmphasis.secondary,
                size = DSButtonSize.compact,
            )
        },
        onClick = tapNotice(name),
        titleIcon = DSGlyph.verified,
        titleIconLabel = "Verified",
    )
}
