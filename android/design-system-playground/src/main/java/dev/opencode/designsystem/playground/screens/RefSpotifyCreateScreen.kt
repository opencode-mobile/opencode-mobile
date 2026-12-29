package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.Painter
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSChipsSelection
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSEdgeToEdgeKind
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.layout.DSSplitRowGlyphEdge
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLeadingSize
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.overlays.DSBottomSheet
import dev.opencode.designsystem.components.overlays.DSBottomSheetEdge
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarContent
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.spec.DSBottomSheetLook
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSListItemLook
import dev.opencode.designsystem.spec.DSScreenScaffoldLook
import dev.opencode.designsystem.spec.DSTopBarLook

/** The shelf of a music app under a panel of things to make, made for Spotify in dark. */
@Composable
internal fun RefSpotifyCreateScreen() {
    val scroll = rememberScrollState()
    val notices = rememberTapNotices()
    var making by sample("making") { true }
    SampleScaffold(
        topBar = { ShelfBar(scroll) },
        bottomBar = { MusicTabBar(selected = 2, shelf = MusicGlyphs.shelf, onMake = { making = true }) },
        look = DSScreenScaffoldLook.tight,
        scroll = scroll,
        notices = notices,
    ) {
        Together {
            DSSplitRow(
                start = {
                    DSButton(
                        "My own order",
                        tapNotice("My own order"),
                        emphasis = DSButtonEmphasis.tertiary,
                        size = DSButtonSize.compact,
                        leadingIcon = MusicGlyphs.order,
                        look = DSButtonLook.own("spotify.order"),
                    )
                },
                end = {
                    DSIconButton(
                        DSGlyph.grid,
                        "Show as a grid",
                        tapNotice("Show as a grid"),
                        emphasis = DSIconButtonEmphasis.tertiary,
                        size = DSIconButtonSize.compact,
                    )
                },
                glyphEdge = DSSplitRowGlyphEdge.end,
            )
            DSListGroup {
                row { Album("Kept for Winter", "Six hours · Robin", MusicCovers.jar.painter()) }
                row { Performer("Lanterns", "Four records", "L") }
                row { Album("Lamplight Mix", "Two hours · Quiet", MusicCovers.lanterns.painter()) }
                row { Album("Rainy Kitchen", "One hour · Robin", picture(4)) }
                row { Album("Harbour Hours", "Nine songs · Low Tide Club", picture(3)) }
                row { Performer("Lark", "Two records", "L", picture(1)) }
                row { Album("Slow Trains", "Two hours · Robin", picture(6)) }
                row { Performer("Paper Harbour", "One record", "PH", picture(5)) }
                row { Album("Fog Signal", "One song · Paper Harbour", picture(4)) }
            }
        }
        DSBottomSheet(
            open = making,
            onDismiss = { making = false },
            edge = DSBottomSheetEdge.aboveBar,
            look = DSBottomSheetLook.own("spotify.menu"),
            accessibilityLabel = "Make something",
        ) {
            DSListGroup {
                things.forEach { (title, about, glyph) ->
                    row(title) {
                        Thing(title, about, glyph) {
                            making = false
                            notices.demo(title)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShelfBar(scroll: ScrollState) =
    DSTopBar(
        title = "On the Shelf",
        look = DSTopBarLook.own("spotify.shelf"),
        leadingContent = {
            DSAvatar("RO", content = DSAvatarContent.image, source = picture(5), accessibilityLabel = "Robin")
        },
        actions =
            listOf(
                DSBarAction(DSGlyph.downloadCircle, "Downloads", onClick = tapNotice("Downloads")),
                DSBarAction(DSGlyph.search, "Search the shelf", onClick = tapNotice("Search the shelf")),
                DSBarAction(DSGlyph.plus, "Add", onClick = tapNotice("Add")),
            ),
        below = {
            val notices = LocalTapNotices.current
            val shown = listOf("Evening", "With friends", "Long drives", "Unplayed")
            DSEdgeToEdge(kind = DSEdgeToEdgeKind.scroll) {
                DSChips(
                    items = shown.map { DSChip(it) },
                    onPress = { notices.demo(shown[it]) },
                    selection = DSChipsSelection.none,
                    accessibilityLabel = "Show",
                )
            }
        },
        scrolled = scroll.isScrolled(),
    )

@Composable
private fun Shelved(
    title: String,
    about: String,
    picture: @Composable () -> Unit,
) = DSListItem(
    title = title,
    subtitle = about,
    lines = DSListItemLines.two,
    leading = DSListItemLeading.avatar,
    leadingSize = DSListItemLeadingSize.large,
    leadingContent = picture,
    onClick = tapNotice(title),
)

@Composable
private fun Album(
    title: String,
    about: String,
    cover: Painter,
) = Shelved(title, about) { DSImage(cover, "Cover") }

@Composable
private fun Performer(
    name: String,
    about: String,
    initials: String,
    portrait: Painter? = null,
) = Shelved(name, about) {
    DSAvatar(
        initials,
        size = DSAvatarSize.xl,
        content = if (portrait == null) DSAvatarContent.initials else DSAvatarContent.image,
        source = portrait,
        accessibilityLabel = "",
    )
}

private val things =
    listOf(
        Triple("Song diary", "One song a day and a line about why", DSGlyph.note),
        Triple("Swap box", "Leave a song, take a song", DSGlyph.gift),
        Triple("Road music", "As long as the drive, to the minute", DSGlyph.clock),
        Triple("Letter in songs", "Six songs that say it for you", DSGlyph.mail),
        Triple("Lullaby", "Gets quieter until it stops", DSGlyph.music),
    )

@Composable
private fun Thing(
    title: String,
    about: String,
    glyph: DSGlyph,
    onClick: () -> Unit,
) = DSListItem(
    title = title,
    subtitle = about,
    lines = DSListItemLines.two,
    leading = DSListItemLeading.avatar,
    leadingContent = { DSAvatar("", size = DSAvatarSize.large, content = DSAvatarContent.icon, glyph = glyph, accessibilityLabel = "") },
    look = DSListItemLook.strong,
    onClick = onClick,
)
