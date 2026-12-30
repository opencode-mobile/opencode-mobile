package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonGroup
import dev.opencode.designsystem.components.actions.DSButtonGroupItem
import dev.opencode.designsystem.components.actions.DSButtonGroupLayout
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSButtonWords
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.layout.DSScreenScaffoldWashReach
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.layout.DSSplitRowGap
import dev.opencode.designsystem.components.layout.DSSplitRowGlyphEdge
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.navigation.DSTopBarSize
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.theme.DSTheme

/** Songs that were kept, made for Spotify in dark. */
@Composable
internal fun RefSpotifyLikedScreen(onBack: () -> Unit) {
    val scroll = rememberScrollState()
    val lighthouse = MusicCovers.lighthouse.painter()
    var moods by sample("moods") { true }
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = "Kept for Winter",
                subtitle = "Six hours of music",
                size = DSTopBarSize.large,
                leading = DSTopBarLeading.back,
                onLeading = onBack,
                leadingLabel = "Back",
                leadingEmphasis = DSIconButtonEmphasis.secondary,
                leadingLook = DSIconButtonLook.onPicture,
                scrolled = scroll.isScrolled(),
            )
        },
        bottomBar = { MusicTabBar(selected = 2, shelf = MusicGlyphs.shelf) },
        strip = {
            MusicPlayer("Platform Nine", "THE LAST BUS", picture(3), progress = 0.94f, tint = tinted(dark = 0xFF57100E, light = 0xFFF3D3CC))
        },
        floatingBar = if (moods) ({ Moods(onClose = { moods = false }) }) else null,
        wash = tinted(dark = 0xFF243683, light = 0xFFC9D1F7),
        washReach = DSScreenScaffoldWashReach.short,
        scroll = scroll,
    ) {
        ScreenColumn {
            DSSplitRow(
                start = { PlainButton(DSGlyph.downloadCircle, "Download") },
                end = {
                    PlainButton(DSGlyph.shuffle, "Shuffle")
                    PlayButton()
                },
                endGap = DSSplitRowGap.none,
                glyphEdge = DSSplitRowGlyphEdge.start,
            )
            Groups(DSTheme.space.md) {
                MusicTools("Show", kinds, selected = setOf(1))
                DSListGroup {
                    kept.forEach { (title, artist, cover) ->
                        row(title) { SongRow(title, artist, cover?.let { picture(it) } ?: lighthouse) }
                    }
                }
            }
        }
    }
}

/** Buttons and not Chips: the list would show through Chips. */
@Composable
private fun Moods(onClose: () -> Unit) {
    val notices = LocalTapNotices.current
    DSButton(
        "Close the moods",
        onClose,
        size = DSButtonSize.compact,
        leadingIcon = DSGlyph.close,
        words = DSButtonWords.hidden,
        look = DSButtonLook.own("spotify.disc"),
    )
    DSButtonGroup(
        buttons =
            listOf("Drizzle", "Slow", "Brass", "Trains", "Kitchen").map { mood ->
                DSButtonGroupItem(mood, { notices.demo(mood) }, look = DSButtonLook.own("spotify.mood"))
            },
        layout = DSButtonGroupLayout.scroll,
        accessibilityLabel = "Moods",
    )
}

private val kinds =
    listOf(
        DSChip("Favourites", DSGlyph.star),
        DSChip("By mood", MusicGlyphs.filter),
        DSChip("Long ones", DSGlyph.clock),
        DSChip("Played at home", DSGlyph.home),
        DSChip("With words", DSGlyph.note),
    )

/** Title, artist and the number of the sample picture; without one the cover is the lighthouse. */
private val kept =
    listOf(
        Triple("Night Ferry", "Low Tide Club", 6),
        Triple("Kettle Weather", "The Slow Lamps", null),
        Triple("Platform Nine", "THE LAST BUS", 3),
        Triple("Two Stops Early", "Fern and Fox", 1),
        Triple("Fog Signal", "Paper Harbour", 4),
        Triple("Small Brass", "Lanterns", 5),
        Triple("Harbour Hours", "Low Tide Club", 2),
        Triple("Wet Boots", "Lanterns", 3),
    )
