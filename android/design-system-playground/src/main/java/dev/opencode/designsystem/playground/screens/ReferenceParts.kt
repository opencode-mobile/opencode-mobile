package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.offset
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.data.DSCarousel
import dev.opencode.designsystem.components.data.DSCarouselKind
import dev.opencode.designsystem.components.data.DSCarouselWidth
import dev.opencode.designsystem.components.layout.dsFullBleed
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

// Layout the reference screens need between components.

/** Things in one line, on one middle. */
@Composable
internal fun Line(
    modifier: Modifier = Modifier,
    gap: Dp = DSTheme.space.sm,
    content: @Composable RowScope.() -> Unit,
) = Row(modifier, Arrangement.spacedBy(gap), Alignment.CenterVertically, content)

/** One line with something at each end. */
@Composable
internal fun TwoEnds(
    modifier: Modifier = Modifier,
    start: @Composable () -> Unit,
    end: @Composable () -> Unit,
) = Row(modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    start()
    end()
}

/** A part in the middle, narrower than the page by [share]. */
@Composable
internal fun Centered(
    share: Float,
    content: @Composable () -> Unit,
) = Box(Modifier.fillMaxWidth(), Alignment.TopCenter) { Box(Modifier.fillMaxWidth(share)) { content() } }

/** Moves a line of plain icon buttons out, so that the first glyph, not the room around it, is on the page's edge. */
@Composable
internal fun Modifier.glyphOnEdge(): Modifier {
    val glyph = DSTheme.size.iconMd
    val button = DSTheme.component("iconButton").size("size")
    return layout { measurable, constraints ->
        val hang = ((button - glyph) / 2).roundToPx()
        val line = measurable.measure(constraints.offset(horizontal = hang))
        layout((line.width - hang).coerceAtLeast(constraints.minWidth), line.height) { line.placeRelative(-hang, 0) }
    }
}

/** Any parts in one line that scrolls as a whole, from edge to edge. Chips in it are in their `wrap` layout, or they would scroll too. */
@Composable
internal fun ScrollLine(content: @Composable RowScope.() -> Unit) =
    Row(
        modifier = Modifier.dsFullBleed().horizontalScroll(rememberScrollState()).padding(horizontal = DSTheme.space.screen),
        horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )

/** The Carousel of a page: from edge to edge, with the next item showing. */
@Composable
internal fun PageCarousel(
    label: String,
    width: DSCarouselWidth,
    onFirstChange: (Int) -> Unit = {},
    pages: List<@Composable () -> Unit>,
) = DSCarousel(
    pages = pages,
    modifier = Modifier.dsFullBleed(),
    kind = DSCarouselKind.peek,
    itemWidth = width,
    onFirstChange = onFirstChange,
    accessibilityLabel = label,
    scrollInset = DSTheme.space.screen,
)

/** A small button of a money app. */
@Composable
internal fun SmallButton(
    label: String,
    emphasis: DSButtonEmphasis = DSButtonEmphasis.secondary,
    leadingIcon: DSGlyph? = null,
) = DSButton(label, tapNotice(label), emphasis = emphasis, size = DSButtonSize.compact, leadingIcon = leadingIcon)
