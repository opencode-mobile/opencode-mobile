package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.data.DSCarouselWidth
import dev.opencode.designsystem.components.data.DSMediaTile
import dev.opencode.designsystem.components.data.DSMediaTileShape
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSChipsSelection
import dev.opencode.designsystem.components.inputs.DSSearchField
import dev.opencode.designsystem.components.inputs.DSSearchFieldIcon
import dev.opencode.designsystem.components.inputs.DSSearchFieldTone
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSEdgeToEdgeKind
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarContent
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

/** Search results, made for Spotify in dark. */
@Composable
internal fun RefSpotifySearchScreen(onBack: () -> Unit) {
    val scroll = rememberScrollState()
    SampleScaffold(
        topBar = {
            var query by sample("query") { "l" }
            DSTopBar(
                title = null,
                leading = DSTopBarLeading.back,
                onLeading = onBack,
                leadingLabel = "Back",
                scrolled = scroll.isScrolled(),
                search = {
                    DSSearchField(
                        value = query,
                        onValueChange = { query = it },
                        clearLabel = "Clear",
                        placeholder = "Search",
                        tone = DSSearchFieldTone.quiet,
                        icon = DSSearchFieldIcon.none,
                    )
                },
                below = { KindsOfResult() },
            )
        },
        bottomBar = { MusicTabBar(selected = 1) },
        strip = { MusicPlayer() },
        scroll = scroll,
    ) {
        // A part with a title stands closer to the one before it than the others.
        Groups(DSTheme.space.md) {
            DSListGroup { row { Artist("Low Tide Club", picture = 6, followed = true) } }
            ScreenColumn {
                Part("Featuring Low Tide Club") {
                    val covers = listOf("Harbour Hours" to 3, "Low Tide Club Radio" to 5, "Slow Trains" to 2)
                    PageCarousel(
                        label = "Featuring Low Tide Club",
                        width = DSCarouselWidth.Fixed(122.dp),
                        pages = covers.map { (name, source) -> { DSMediaTile(picture(source), tapNotice(name), title = name) } },
                    )
                }
                Results()
            }
            Part("Music videos") {
                val videos = listOf("Slow Trains, music video" to 2, "Harbour Hours, music video" to 3)
                PageCarousel(
                    label = "Music videos",
                    width = DSCarouselWidth.Fixed(280.dp),
                    pages =
                        videos.map { (name, source) ->
                            {
                                DSMediaTile(
                                    source = picture(source),
                                    onClick = tapNotice(name),
                                    accessibilityLabel = name,
                                    shape = DSMediaTileShape.wide,
                                )
                            }
                        },
                )
            }
        }
    }
}

@Composable
private fun KindsOfResult() {
    val notices = LocalTapNotices.current
    val kinds = listOf("Artists", "Playlists", "Genres & Moods", "Songs", "Albums")
    DSEdgeToEdge(kind = DSEdgeToEdgeKind.scroll) {
        DSChips(
            items = kinds.map { DSChip(it) },
            onPress = { notices.demo(kinds[it]) },
            selection = DSChipsSelection.none,
            accessibilityLabel = "Kinds of result",
        )
    }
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
