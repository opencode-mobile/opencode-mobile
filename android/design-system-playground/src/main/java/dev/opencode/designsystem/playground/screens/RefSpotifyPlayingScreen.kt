package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.data.DSCard
import dev.opencode.designsystem.components.inputs.DSSlider
import dev.opencode.designsystem.components.layout.DSScreenScaffoldWashReach
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.layout.DSSplitRowGap
import dev.opencode.designsystem.components.layout.DSSplitRowGlyphEdge
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.primitives.DSIconFill
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.spec.DSImageLook
import dev.opencode.designsystem.spec.DSScreenScaffoldLook
import dev.opencode.designsystem.spec.DSTopBarLook
import dev.opencode.designsystem.theme.DSTheme

/** The song that plays, made for Spotify in dark. */
@Composable
internal fun RefSpotifyPlayingScreen(onBack: () -> Unit) {
    val scroll = rememberScrollState()
    val space = DSTheme.space
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = "Rainy Kitchen",
                subtitle = "Side two, third song",
                look = DSTopBarLook.small,
                leadingContent = {
                    DSIconButton(
                        MusicGlyphs.down,
                        "Close the player",
                        onBack,
                        emphasis = DSIconButtonEmphasis.tertiary,
                        size = DSIconButtonSize.compact,
                    )
                },
                actions = listOf(DSBarAction(DSGlyph.moreVertical, "More", onClick = tapNotice("More"))),
                scrolled = scroll.isScrolled(),
            )
        },
        wash = tinted(dark = 0xFF4F7D76, light = 0xFFC4DAD3),
        washReach = DSScreenScaffoldWashReach.page,
        look = DSScreenScaffoldLook.roomy,
        scroll = scroll,
    ) {
        Groups {
            // The cover has room of its own above and below, so the buttons come to the thumb.
            Box(Modifier.padding(top = space.xxl + space.lg, bottom = space.xxl + space.sm)) {
                DSImage(MusicCovers.lighthouse.painter(), "Cover", look = DSImageLook.large)
            }
            ScreenColumn {
                Together {
                    DSSplitRow(
                        start = {
                            Column {
                                DSText("Kettle Weather", role = DSTextRole.heading)
                                DSText("The Slow Lamps", tone = DSTextTone.muted)
                            }
                        },
                        end = { SaveButton() },
                    )
                    Column {
                        Progress()
                        Transport()
                    }
                }
                DSSplitRow(
                    start = { StrongButton(DSGlyph.devices, "Devices") },
                    end = {
                        StrongButton(MusicGlyphs.nodes, "Share")
                        StrongButton(MusicGlyphs.upNext, "Queue")
                    },
                    endGap = DSSplitRowGap.none,
                    glyphEdge = DSSplitRowGlyphEdge.both,
                )
            }
            DSCard {
                Together {
                    DSText("Recorded in a shed", role = DSTextRole.bodyStrong)
                    DSText("Four neighbours, one harmonium and a roof that joins in when it rains.", tone = DSTextTone.muted)
                }
            }
        }
    }
}

@Composable
private fun SaveButton() {
    var saved by sample("saved") { true }
    DSIconButton(
        glyph = if (saved) DSGlyph.check else DSGlyph.plusCircle,
        accessibilityLabel = if (saved) "Saved" else "Save",
        onClick = { saved = !saved },
        emphasis = if (saved) DSIconButtonEmphasis.primary else DSIconButtonEmphasis.tertiary,
        size = DSIconButtonSize.compact,
        look = DSIconButtonLook.strong.takeIf { !saved },
    )
}

private const val SECONDS = 251

private fun clock(seconds: Int) = "%d:%02d".format(seconds / 60, seconds % 60)

@Composable
private fun Progress() {
    var place by sample("place") { 0f }
    DSSlider(place, { place = it }, "Place in the song", range = 0f..SECONDS.toFloat())
    DSSplitRow(
        start = { DSText(clock(place.toInt()), role = DSTextRole.caption, tone = DSTextTone.muted) },
        end = { DSText(clock(SECONDS), role = DSTextRole.caption, tone = DSTextTone.muted) },
    )
}

/** A button in the colour of the words, for a page with a colour of its own. */
@Composable
private fun StrongButton(
    glyph: DSGlyph,
    label: String,
    fill: DSIconFill = DSIconFill.outline,
) = DSIconButton(
    glyph,
    label,
    tapNotice(label),
    emphasis = DSIconButtonEmphasis.tertiary,
    glyphFill = fill,
    look = DSIconButtonLook.strong,
)

/** Five buttons spread over the width, in the same order in every language: playback does not turn round. The outer glyphs stand on the edge. */
@Composable
private fun Transport() {
    val out = (DSTheme.size.touch - DSTheme.size.iconMd) / 2
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(Modifier.reaching(start = out, end = out).fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            StrongButton(DSGlyph.shuffle, "Shuffle")
            StrongButton(MusicGlyphs.previous, "Previous", DSIconFill.solid)
            PlayButton(DSIconButtonSize.large, DSIconButtonLook.strong)
            StrongButton(MusicGlyphs.next, "Next", DSIconFill.solid)
            StrongButton(MusicGlyphs.again, "Repeat")
        }
    }
}
