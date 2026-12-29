package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSFloatingActionButton
import dev.opencode.designsystem.components.actions.DSLink
import dev.opencode.designsystem.components.data.DSCard
import dev.opencode.designsystem.components.data.DSCardEmphasis
import dev.opencode.designsystem.components.data.DSCarousel
import dev.opencode.designsystem.components.data.DSCarouselKind
import dev.opencode.designsystem.components.data.DSCarouselWidth
import dev.opencode.designsystem.components.data.DSPictureOverlay
import dev.opencode.designsystem.components.data.DSPictureOverlayMode
import dev.opencode.designsystem.components.layout.DSScreenScaffoldFloatingEdge
import dev.opencode.designsystem.components.layout.DSScreenScaffoldStartPlace
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.layout.DSSplitRowGlyphEdge
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSImageRatio
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSSurfaceLevel
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSCarouselLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSScreenScaffoldLook
import dev.opencode.designsystem.theme.DSTheme

/** The feed of a shop, made for Zalando in light. */
@Composable
internal fun RefZalandoHomeScreen() =
    SampleScaffold(
        bottomBar = { ShopTabs(selected = 0) },
        floatingStart = { DSFloatingActionButton(DSGlyph.sparkles, "Ask for advice", tapNotice("Ask for advice")) },
        floatingEdge = DSScreenScaffoldFloatingEdge.attached,
        startPlace = DSScreenScaffoldStartPlace.side,
        look = DSScreenScaffoldLook.tight,
    ) {
        Box(Modifier.higher(DSTheme.space.md)) {
            ScreenColumn {
                Together {
                    DSSplitRow(
                        start = { DSText("Fresh off the rail", role = DSTextRole.title) },
                        end = {
                            DSButton(
                                label = "Regular",
                                onClick = tapNotice("Regular"),
                                emphasis = DSButtonEmphasis.secondary,
                                size = DSButtonSize.mini,
                                leadingIcon = DSGlyph.star,
                            )
                            BareButton(DSGlyph.bell, "News")
                        },
                        glyphEdge = DSSplitRowGlyphEdge.end,
                    )
                    Line {
                        InfoMark()
                        DSText("Why you see these", role = DSTextRole.overline, tone = DSTextTone.muted)
                    }
                    WoolWeek()
                }
                Maker()
                Fan(rainBoots, boatJumper, halfMoon)
                Stories()
            }
        }
    }

@Composable
private fun InfoMark() = DSIcon(DSGlyph.info, size = DSIconSize.small, tone = DSIconTone.muted)

/** An offer in the inverse colours, with links along its foot that run on past its end. */
@Composable
private fun WoolWeek() =
    DSSurface(Modifier.fillMaxWidth(), level = DSSurfaceLevel.inverse) {
        Apart(DSTheme.space.xs) {
            Close {
                DSText("Wool week, a third less", role = DSTextRole.heading, tone = DSTextTone.inverse)
                DSText("Until the first snow", role = DSTextRole.heading, tone = DSTextTone.inverse)
            }
            DSTheme(DSTheme.style, DSTheme.colorTheme.id, dark = !DSTheme.isDark) {
                Changed("link", "underline" to "none") {
                    Row(
                        modifier = Modifier.pastEnd(DSTheme.component("surface").space("pad")).horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(DSTheme.space.md),
                    ) {
                        listOf("Jumpers", "Coats", "Scarves", "Socks", "Blankets", "Gloves").forEach { DSLink(it, tapNotice(it)) }
                    }
                }
            }
        }
    }

/** Runs on [by] past the end of its place, which stays as wide as it was. */
private fun Modifier.pastEnd(by: Dp): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + by.roundToPx()))
        layout(constraints.maxWidth, placeable.height) { placeable.placeRelative(0, 0) }
    }

@Composable
private fun Maker() =
    Together {
        Close {
            Flowing(gap = DSTheme.space.none) {
                DSText("Lindqvist Bags", role = DSTextRole.caption)
                DSButton(
                    label = "Get news",
                    onClick = tapNotice("Get news"),
                    emphasis = DSButtonEmphasis.tertiary,
                    size = DSButtonSize.compact,
                    leadingIcon = DSGlyph.plus,
                    look = DSButtonLook.own("zalando.link"),
                )
            }
            Line {
                DSText("Paid for by the maker", role = DSTextRole.overline, tone = DSTextTone.muted)
                InfoMark()
            }
        }
        Apart(DSTheme.space.xs) {
            // Cut to the banner at the foot: an Image has no ratio like it.
            Box(Modifier.fillMaxWidth().aspectRatio(BANNER).clip(RoundedCornerShape(DSTheme.shape.sm))) {
                DSImage(
                    source = brownCoats.painter(),
                    accessibilityLabel = "Three brown coats on a rail",
                    modifier = Modifier.wrapContentHeight(Alignment.Top, unbounded = true),
                    ratio = DSImageRatio.wide,
                )
            }
            DSCarousel(
                pages = listOf(halfMoon, rainBoots, boatJumper, gardenJacket, wideTrousers).map { ware -> { Small(ware) } },
                kind = DSCarouselKind.peek,
                itemWidth = DSCarouselWidth.Fixed(105.dp),
                accessibilityLabel = "From Lindqvist Bags",
                look = DSCarouselLook.tight,
            )
        }
        DSSplitRow(
            start = {
                Column {
                    DSText("Lindqvist Bags")
                    DSText("Carry less, further", role = DSTextRole.bodyStrong)
                }
            },
            end = { BareButton(DSGlyph.more, "More about this") },
            glyphEdge = DSSplitRowGlyphEdge.end,
        )
    }

@Composable
private fun Small(ware: Ware) =
    DSPictureOverlay(
        picture = {
            Garment(ware, Modifier.fillMaxWidth().aspectRatio(SMALL))
        },
        mode = DSPictureOverlayMode.theme,
        topEnd = { Heart(ware.name, ware.kept) },
    )

/** Three things held like cards, the [middle] one in front. */
@Composable
private fun Fan(
    start: Ware,
    middle: Ware,
    end: Ware,
) = DSSurface(Modifier.fillMaxWidth(), level = DSSurfaceLevel.sunken) {
    val white = DSTheme.colors.bg
    Row(verticalAlignment = Alignment.CenterVertically) {
        Garment(start, Modifier.weight(1f).rotate(-LEAN).aspectRatio(TALL), ground = white)
        DSPictureOverlay(
            picture = { Garment(middle, Modifier.fillMaxWidth().aspectRatio(TALL)) },
            modifier = Modifier.weight(1f).zIndex(1f).scale(IN_FRONT),
            mode = DSPictureOverlayMode.theme,
            topEnd = { Heart(middle.name, kept = true) },
        )
        Garment(end, Modifier.weight(1f).rotate(LEAN).aspectRatio(TALL), ground = white)
    }
}

/** Two columns of uneven height. */
@Composable
private fun Stories() =
    Row(horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm)) {
        Box(Modifier.weight(1f)) {
            Together {
                DSImage(darkCoats.painter(), "Dark coats on a rail", ratio = DSImageRatio.tall)
                Flowing(gap = DSTheme.space.sm) {
                    FaceAvatar(Face(initials = "V"), DSAvatarSize.tiny)
                    DSText("verabastes", role = DSTextRole.caption)
                }
            }
        }
        Box(Modifier.weight(1f)) {
            ScreenColumn {
                Apart(DSTheme.space.xs) {
                    DSImage(greens.painter(), "Green and ochre on a rail")
                    DSText("Seven ways with moss", role = DSTextRole.label)
                }
                DSCard("Slow reads", emphasis = DSCardEmphasis.tonal) { DSImage(blues.painter(), "Blue and red on a rail") }
            }
        }
    }

private const val BANNER = 25f / 12
private const val SMALL = 5f / 7
private const val TALL = 3f / 4
private const val LEAN = 12f
private const val IN_FRONT = 1.2f

private val brownCoats = rail("#e4dcd0", "#b9a88f", listOf("#7a4b2c", "#e9e2d2", "#a8641c"))
private val darkCoats = rail("#c9c4b8", "#8f8a7e", listOf("#23262d", "#3c4a3a", "#6b2f2f"), 90, 120)
private val greens = rail("#cdd8c6", "#8ea183", listOf("#56663f", "#b98a3c", "#7a4b2c"), 120, 120)
private val blues = rail("#b8c4cf", "#6d7c89", listOf("#2f4a6d", "#8c2f39", "#e9e2d2"), 120, 120)
