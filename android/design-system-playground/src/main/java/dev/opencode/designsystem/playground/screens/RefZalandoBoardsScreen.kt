package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.data.DSCarousel
import dev.opencode.designsystem.components.data.DSCarouselKind
import dev.opencode.designsystem.components.data.DSCarouselWidth
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSEdgeToEdgeKind
import dev.opencode.designsystem.components.layout.DSGrid
import dev.opencode.designsystem.components.layout.DSGridColumns
import dev.opencode.designsystem.components.layout.DSPageSection
import dev.opencode.designsystem.components.layout.DSPageSectionGround
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.layout.DSSplitRowGlyphEdge
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSSurfaceLevel
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSCarouselLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSScreenScaffoldLook
import dev.opencode.designsystem.spec.DSSurfaceLook
import dev.opencode.designsystem.theme.DSTheme

/** What was kept, sorted in bundles, made for Zalando in light. */
@Composable
internal fun RefZalandoBoardsScreen() =
    SampleScaffold(
        bottomBar = { ShopTabs(selected = 2) },
        floatingCenter = {
            DSButton(
                label = "Tie a bundle",
                onClick = tapNotice("Tie a bundle"),
                size = DSButtonSize.medium,
                leadingIcon = DSGlyph.grid,
                look = DSButtonLook.own("zalando.block"),
            )
        },
        look = DSScreenScaffoldLook.roomy,
    ) {
        Box(Modifier.higher(DSTheme.space.md)) {
            Apart(DSTheme.space.xxl) {
                ScreenColumn {
                    Together {
                        DSSplitRow(
                            start = {
                                Column {
                                    DSText("Kept", role = DSTextRole.title)
                                    DSText("14 things", role = DSTextRole.caption, tone = DSTextTone.muted)
                                }
                            },
                            end = { BareButton(DSGlyph.chevronRight, "All that you kept") },
                            glyphEdge = DSSplitRowGlyphEdge.end,
                        )
                        Mosaic(listOf(longCoat, boatJumper, rainBoots, halfMoon, wideTrousers), MosaicKind.Kept)
                    }
                    Part("Your bundles") {
                        DSGrid(columns = DSGridColumns.two) {
                            Bundle("For the ferry", "9 things", wideTrousers, rainBoots, halfMoon, boatJumper)
                        }
                    }
                }
                Neighbours()
            }
        }
    }

@Composable
private fun Neighbours() =
    DSPageSection(ground = DSPageSectionGround.subtle) {
        ScreenColumn {
            Together {
                DSText("Bundles by neighbours", role = DSTextRole.title)
                DSText("Borrow an idea for the weekend", role = DSTextRole.caption)
            }
            DSEdgeToEdge(kind = DSEdgeToEdgeKind.scroll) {
                DSCarousel(
                    pages =
                        listOf(
                            { Bundle("Mushroom season", "21 things", gardenJacket, rainBoots, boatJumper, halfMoon) },
                            { Bundle("Opera, back row", "6 things", halfMoon, longCoat, wideTrousers, rainBoots) },
                            { Bundle("First boat out", "12 things", boatJumper, wideTrousers, rainBoots, longCoat) },
                        ),
                    kind = DSCarouselKind.peek,
                    itemWidth = DSCarouselWidth.Fixed(160.dp),
                    accessibilityLabel = "Bundles by neighbours",
                    look = DSCarouselLook.roomy,
                )
            }
        }
    }

@Composable
private fun Bundle(
    title: String,
    count: String,
    vararg wares: Ware,
) = Apart(DSTheme.space.xs) {
    DSSurface(
        Modifier.fillMaxWidth(),
        level = DSSurfaceLevel.sunken,
        look = DSSurfaceLook.tight,
    ) { Mosaic(wares.toList(), MosaicKind.Bundle) }
    Close {
        DSText(title, role = DSTextRole.labelSmall)
        DSText(count, role = DSTextRole.overline)
    }
}
