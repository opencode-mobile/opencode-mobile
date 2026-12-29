package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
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
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSEdgeToEdgeKind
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

/** A part in the middle, narrower than the page by [share]. */
@Composable
internal fun Centered(
    share: Float,
    content: @Composable () -> Unit,
) = Box(Modifier.fillMaxWidth(), Alignment.TopCenter) { Box(Modifier.fillMaxWidth(share)) { content() } }

/** The Carousel of a page: from edge to edge, with the next item showing. */
@Composable
internal fun PageCarousel(
    label: String,
    width: DSCarouselWidth,
    onFirstChange: (Int) -> Unit = {},
    pages: List<@Composable () -> Unit>,
) = DSEdgeToEdge(kind = DSEdgeToEdgeKind.scroll) {
    DSCarousel(
        pages = pages,
        kind = DSCarouselKind.peek,
        itemWidth = width,
        onFirstChange = onFirstChange,
        accessibilityLabel = label,
    )
}

/** A small button of a money app. */
@Composable
internal fun SmallButton(
    label: String,
    emphasis: DSButtonEmphasis = DSButtonEmphasis.secondary,
    leadingIcon: DSGlyph? = null,
) = DSButton(label, tapNotice(label), emphasis = emphasis, size = DSButtonSize.compact, leadingIcon = leadingIcon)

/** Lets a part reach [by] past its place at both sides, so that a glyph and not the button round it stands on the edge. */
internal fun Modifier.widerBy(by: Dp): Modifier =
    layout { measurable, constraints ->
        val room = by.roundToPx()
        val part = measurable.measure(constraints.offset(horizontal = room * 2))
        val width = (part.width - room * 2).coerceAtLeast(0)
        layout(width, part.height) { part.place(-room, 0) }
    }
