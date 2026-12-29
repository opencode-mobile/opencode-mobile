package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.data.DSCard
import dev.opencode.designsystem.components.data.DSCardEmphasis
import dev.opencode.designsystem.components.data.DSCarousel
import dev.opencode.designsystem.components.data.DSCarouselKind
import dev.opencode.designsystem.components.data.DSCarouselWidth
import dev.opencode.designsystem.components.data.DSCharts
import dev.opencode.designsystem.components.data.DSChartsKind
import dev.opencode.designsystem.components.data.DSChartsPoint
import dev.opencode.designsystem.components.data.DSPageIndicator
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSEdgeToEdgeKind
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.layout.DSSplitRowGlyphEdge
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.navigation.DSTabs
import dev.opencode.designsystem.components.navigation.DSTabsItem
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconFill
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSListItemLook
import dev.opencode.designsystem.theme.DSTheme

private val ranges = listOf("Week", "Month", "Season", "Year", "Ever")
private const val RUN = 11

/** What one owns, made for Trade Republic in dark. */
@Composable
internal fun RefTradeRepublicHomeScreen() {
    val space = DSTheme.space
    var range by sample("range") { ranges.indexOf("Year") }
    SampleScaffold(floatingBar = { ShareActions() }) {
        Groups {
            ShareNews()
            SharePages(selected = 0)
            Groups(space.xs) {
                DSText("All shelves", role = DSTextRole.bodyStrong, tone = DSTextTone.muted)
                CloseTotal()
            }
            DSEdgeToEdge(kind = DSEdgeToEdgeKind.scroll) {
                DSTabs(ranges.map { DSTabsItem(it) }, range, { range = it }, accessibilityLabel = "Time range")
            }
            WorthOver(range)
            PageCarousel(
                "In short",
                grown(184),
                pages =
                    listOf<@Composable () -> Unit>(
                        { InShort("Since breakfast", "Kestrel Kites", ShareLogos.kite, true, "6.02%") },
                        { InShort("On the quay", "Tidewater", ShareLogos.wave, true, "0.48%") },
                        { InShort("After the rain", "Oddfellow", ShareLogos.loaf, false, "1.37%") },
                    ),
            )
            News()
            OnTheShelf()
        }
    }
}

/** The total and its change, which goes below where the words are large. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CloseTotal() =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(DSTheme.space.md), itemVerticalAlignment = Alignment.CenterVertically) {
        DSText("€ 8,412.07", role = DSTextRole.title)
        Line(gap = DSTheme.space.xs) {
            DSIcon(DSGlyph.triangleUp, size = DSIconSize.small, fill = DSIconFill.solid)
            DSText("+€ 176.25", role = DSTextRole.bodyStrong)
        }
    }

/** The library has no long line chart: this is its sparkline, made tall. */
@Composable
private fun WorthOver(range: Int) {
    val points =
        remember(range) {
            wander(RUN + range * 7, 6 + range * 2).mapIndexed { i, value -> DSChartsPoint("Point ${i + 1}", value, "%.2f".format(value)) }
        }
    DSCharts(
        points,
        "Everything you own, ${ranges[range]}",
        kind = DSChartsKind.sparkline,
        height = 144.dp,
        summary = "Higher at the end than at the start",
    )
}

@Composable
private fun InShort(
    label: String,
    name: String,
    logo: ImageVector,
    up: Boolean,
    value: String,
) = Groups(DSTheme.space.xs) {
    DSText(label, role = DSTextRole.caption, tone = DSTextTone.muted)
    Line(gap = DSTheme.space.xs) {
        Logo(logo)
        DSText(name, role = DSTextRole.caption)
        Change(up, value)
    }
}

@Composable
private fun News() {
    val news = listOf("Lanterns are lit all week", "A jar for each umbrella", "Slips for last year")
    DSCarousel(
        pages =
            news.mapIndexed { index, title ->
                {
                    DSCard(emphasis = DSCardEmphasis.tonal) {
                        DSSplitRow(
                            start = {
                                Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.xxs)) {
                                    Line(gap = DSTheme.space.xs) {
                                        DSText(title, Modifier.weight(1f, fill = false), role = DSTextRole.bodyStrong)
                                        DSIcon(DSGlyph.chevronRight, size = DSIconSize.small)
                                    }
                                    DSPageIndicator(news.size, index + 1)
                                }
                            },
                            end = { SmallQuietButton(DSGlyph.close, "Put away: $title") },
                            glyphEdge = DSSplitRowGlyphEdge.end,
                        )
                    }
                }
            },
        kind = DSCarouselKind.peek,
        itemWidth = DSCarouselWidth.Share(1f),
        accessibilityLabel = "News",
    )
}

@Composable
private fun SmallQuietButton(
    glyph: DSGlyph,
    label: String,
) = DSIconButton(glyph, label, tapNotice(label), emphasis = DSIconButtonEmphasis.tertiary, size = DSIconButtonSize.compact)

/** Something owned: its change this year and today. */
private class Share(
    val name: String,
    val worth: String,
    val logo: ImageVector,
    val up: Boolean,
    val year: String,
    val day: String,
)

private val shares =
    listOf(
        Share("Kestrel Kites", "€ 2,310.40", ShareLogos.kite, true, "6.02%", "0.31%"),
        Share("Oddfellow Bakeries", "€ 1,874.15", ShareLogos.loaf, false, "1.37%", "0.22%"),
        Share("Tidewater Ferries", "€ 1,102.90", ShareLogos.wave, true, "0.48%", "1.05%"),
        Share("Hundred Shops", "€ 3,124.62", ShareLogos.tile, true, "3.75%", "0.09%"),
    )

@Composable
private fun OnTheShelf() {
    var today by sample("today") { false }
    DSSplitRow(
        start = { DSText("On the shelf", role = DSTextRole.bodyStrong) },
        end = {
            DSButton(
                if (today) "Today" else "This year",
                { today = !today },
                emphasis = DSButtonEmphasis.tertiary,
                size = DSButtonSize.compact,
                trailingIcon = DSGlyph.chevronDown,
                look = DSButtonLook.quiet,
            )
        },
    )
    BoxWithConstraints {
        // The line repeats the change after it, so where a row is narrow it is gone and the name has its room.
        val hasRoom = maxWidth > DSTheme.size.touch * ROOM
        DSListGroup {
            shares.forEachIndexed { index, share ->
                row(share.name) {
                    DSListItem(
                        title = share.name,
                        subtitle = share.worth,
                        lines = DSListItemLines.two,
                        leading = DSListItemLeading.avatar,
                        leadingContent = { Logo(share.logo) },
                        trailing = DSListItemTrailing.control,
                        trailingContent = {
                            Line {
                                if (hasRoom) SmallLine(31 + index, share.up)
                                Change(share.up, if (today) share.day else share.year)
                            }
                        },
                        look = DSListItemLook.tight,
                        onClick = tapNotice(share.name),
                    )
                }
            }
        }
    }
}

private const val ROOM = 7
