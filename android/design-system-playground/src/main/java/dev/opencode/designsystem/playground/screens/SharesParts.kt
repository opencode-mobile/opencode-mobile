package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonGroup
import dev.opencode.designsystem.components.actions.DSButtonGroupDistribution
import dev.opencode.designsystem.components.actions.DSButtonGroupItem
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.data.DSCarouselWidth
import dev.opencode.designsystem.components.data.DSCharts
import dev.opencode.designsystem.components.data.DSChartsKind
import dev.opencode.designsystem.components.data.DSChartsPoint
import dev.opencode.designsystem.components.feedback.DSStatusLabel
import dev.opencode.designsystem.components.feedback.DSStatusLabelTone
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.navigation.DSTabs
import dev.opencode.designsystem.components.navigation.DSTabsItem
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarContent
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconFill
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.spec.DSAvatarLook
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTabsLook
import dev.opencode.designsystem.theme.DSTheme

// What the screens after Trade Republic share.

/** Signs of made-up companies. */
internal object ShareLogos {
    private fun logo(
        paint: String,
        body: String,
    ) = drawing(48, 48, """<rect width="48" height="48" fill="$paint"/>$body""")

    val kite = logo("#1f5f8b", """<path d="M24 8l12 16-12 16-12-16z" fill="#fff"/>""")
    val loaf = logo("#a8641c", """<path d="M10 32V22q0-8 14-8t14 8v10z" fill="#ffe9c7"/>""")
    val wave = logo("#0c7c73", """<path d="M6 28q9-14 18 0t18 0" fill="none" stroke="#fff" stroke-width="5"/>""")
    val tile = logo("#3b3b42", """<path d="M12 12h10v10H12zM26 26h10v10H26z" fill="#fff"/>""")
}

/** A made-up run of values, the same every time and on the web. [seed] picks the run, [lift] how far it ends above its start. */
internal fun wander(
    seed: Int,
    lift: Int,
    count: Int = 72,
): List<Double> {
    var n = seed.toDouble()
    var at = 0.0
    val steps =
        List(count) {
            n = (n * 1103515245 + 12345) % WRAP
            at += n / WRAP - HALF
            at
        }
    return steps.mapIndexed { i, step -> 100 + (step - steps.last() * i / (count - 1)) * 4 + lift.toDouble() * i / (count - 1) }
}

private const val WRAP = 2147483648.0
private const val HALF = 0.5

/** The width of a Carousel item that holds words. It grows with the text size; the Carousel keeps it within the page. */
@Composable
internal fun grown(units: Int): DSCarouselWidth = DSCarouselWidth.Fixed(units.dp * LocalDensity.current.fontScale)

@Composable
internal fun Logo(
    source: ImageVector,
    size: DSAvatarSize = DSAvatarSize.mini,
) = DSAvatar("", size = size, content = DSAvatarContent.image, source = source.painter(), accessibilityLabel = "")

/** A change with its direction, in the colour of its sign. */
@Composable
internal fun Change(
    up: Boolean,
    value: String,
) = Line(gap = DSTheme.space.xs) {
    DSIcon(
        glyph = if (up) DSGlyph.triangleUp else DSGlyph.triangleDown,
        size = DSIconSize.small,
        tone = if (up) DSIconTone.success else DSIconTone.danger,
        fill = DSIconFill.solid,
    )
    DSStatusLabel((if (up) "+" else "-") + value, tone = if (up) DSStatusLabelTone.success else DSStatusLabelTone.danger)
}

/** A line beside or over a few words. It says nothing the words do not. */
@Composable
internal fun SmallLine(
    seed: Int,
    up: Boolean,
) {
    val points = remember(seed, up) { wander(seed, if (up) 5 else -5, 24).map { DSChartsPoint("", it) } }
    Box(Modifier.width(DSTheme.size.controlMd).clearAndSetSemantics {}) {
        DSCharts(points, "", kind = DSChartsKind.sparkline, height = 20.dp)
    }
}

/** A piece of news in the middle. */
@Composable
internal fun ShareNews() =
    Box(Modifier.fillMaxWidth(), Alignment.Center) {
        val news = "Lantern week: no fees until Sunday"
        DSButton(
            news,
            tapNotice(news),
            emphasis = DSButtonEmphasis.secondary,
            size = DSButtonSize.compact,
            leadingIcon = DSGlyph.gift,
            look = DSButtonLook.quiet,
        )
    }

/** The names of the two pages. On the page about the person neither is chosen, so [selected] is null. */
@Composable
internal fun SharePages(selected: Int?) {
    val pages = listOf("Shelf", "Purse")
    DSSplitRow(
        start = {
            DSTabs(
                items = pages.map { DSTabsItem(it) },
                selected = selected ?: -1,
                onSelect = tabNotices(pages, selected ?: -1),
                accessibilityLabel = "Pages",
                look = DSTabsLook.title,
            )
        },
        end = { DSAvatar("O", accessibilityLabel = "Odile", look = DSAvatarLook.quiet.takeIf { selected != null }) },
    )
}

/** Two large buttons that stay over the page. */
@Composable
internal fun ShareActions() =
    DSButtonGroup(
        buttons =
            listOf(
                DSButtonGroupItem("Find a shop", tapNotice("Find a shop"), trailingIcon = DSGlyph.search),
                DSButtonGroupItem("Swap jars", tapNotice("Swap jars"), trailingIcon = DSGlyph.swap),
            ),
        distribution = DSButtonGroupDistribution.fill,
        accessibilityLabel = "What to do",
    )
