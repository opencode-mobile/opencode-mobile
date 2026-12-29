package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.data.DSCard
import dev.opencode.designsystem.components.data.DSCardEmphasis
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSSearchField
import dev.opencode.designsystem.components.layout.DSBottomFade
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSEdgeToEdgeKind
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.navigation.DSPageHeader
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSCardLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.theme.DSTheme

/** A page to look around, made for Trade Republic in dark. */
@Composable
internal fun RefTradeRepublicBrowseScreen() {
    var words by sample("words") { "" }
    SampleScaffold(
        floatingBar = {
            DSSearchField(words, { words = it }, "Clear", placeholder = "Try soup", accessibilityLabel = "Search")
            DSIconButton(DSGlyph.filter, "Filter", tapNotice("Filter"), look = DSIconButtonLook.own("traderepublic.filter"))
        },
    ) {
        Groups(DSTheme.space.xxl) {
            Column {
                Grabber()
                Groups {
                    DSPageHeader("Round the harbour")
                    WhatToSee()
                }
            }
            PageCarousel(
                "Indexes",
                grown(140),
                pages =
                    listOf<@Composable () -> Unit>(
                        { Index("Harbour 30", "4,118.20", true, "0.26%") },
                        { Index("Upland 60", "912.75", false, "0.41%") },
                        { Index("Isles 12", "2,046.10", true, "0.08%") },
                    ),
            )
            Part("Heard on the pier") {
                PageCarousel(
                    "Heard on the pier",
                    grown(108),
                    pages =
                        listOf<@Composable () -> Unit>(
                            { Heard("Kestrel", ShareLogos.kite, 51, true, "6.02%") },
                            { Heard("Oddfellow", ShareLogos.loaf, 52, false, "1.37%") },
                            { Heard("Tidewater", ShareLogos.wave, 53, true, "0.48%") },
                            { Heard("Old Tile", ShareLogos.tile, 54, true, "2.90%") },
                        ),
                )
            }
            Part("Workshops and boats") {
                ShareBlocks("Workshops and boats")
                DSText("Drawn by worth. The arrow is the change.", role = DSTextRole.caption, tone = DSTextTone.muted)
            }
            Part("Odd ones") {
                PageCarousel(
                    "Odd ones",
                    grown(264),
                    pages =
                        listOf<@Composable () -> Unit>(
                            { OddOne("Kestrel Kites", ShareLogos.kite, 71, true, sun = "64%", rain = "36%") },
                            { OddOne("Oddfellow Bakeries", ShareLogos.loaf, 72, false, sun = "28%", rain = "72%") },
                        ),
                )
            }
        }
        DSBottomFade(fixed = true)
    }
}

/** The page is one that was pulled up, and can be pulled down. */
@Composable
private fun ColumnScope.Grabber() {
    val space = DSTheme.space
    Box(
        Modifier
            .align(Alignment.CenterHorizontally)
            .offset(y = -space.xs)
            .padding(bottom = space.lg - space.xs)
            .size(DSTheme.size.iconLg, space.xs)
            .background(DSTheme.colors.borderStrong, CircleShape),
    )
}

@Composable
private fun WhatToSee() {
    var shown by sample("shown") { setOf(0) }
    DSEdgeToEdge(kind = DSEdgeToEdgeKind.scroll) {
        DSChips(
            items = listOf("Harbour", "Hills", "Odd ones").map { DSChip(it) },
            selected = shown,
            onSelectedChange = { shown = it },
            accessibilityLabel = "What to see",
        )
    }
}

@Composable
private fun Index(
    name: String,
    value: String,
    up: Boolean,
    by: String,
) = Groups(DSTheme.space.xs) {
    DSText(name, role = DSTextRole.caption, tone = DSTextTone.muted)
    Line(gap = DSTheme.space.xs) {
        DSText(value, role = DSTextRole.caption)
        Change(up, by)
    }
}

@Composable
private fun Heard(
    name: String,
    logo: ImageVector,
    seed: Int,
    up: Boolean,
    by: String,
) = DSCard(look = DSCardLook.quiet) {
    Column {
        Logo(logo)
        SmallLine(seed, up)
        DSText(name, role = DSTextRole.labelSmall)
        Change(up, by)
    }
}

@Composable
private fun OddOne(
    name: String,
    logo: ImageVector,
    seed: Int,
    up: Boolean,
    sun: String,
    rain: String,
) = DSCard(emphasis = DSCardEmphasis.tonal) {
    ScreenColumn {
        DSSplitRow(
            start = {
                Logo(logo, DSAvatarSize.tiny)
                DSText(name, role = DSTextRole.bodyStrong)
            },
            end = { SmallLine(seed, up) },
        )
        DSSplitRow(
            start = {
                DSText("Rain", role = DSTextRole.caption, tone = DSTextTone.muted)
                DSText(rain, role = DSTextRole.caption)
            },
            end = {
                DSText(sun, role = DSTextRole.caption)
                DSText("Sun", role = DSTextRole.caption, tone = DSTextTone.muted)
            },
        )
    }
}
