package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
import dev.opencode.designsystem.spec.DSScreenScaffoldLook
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

/** Lets a part reach past its place by these lengths, as a negative margin would. */
internal fun Modifier.reaching(
    start: Dp = 0.dp,
    end: Dp = 0.dp,
    top: Dp = 0.dp,
): Modifier =
    layout { measurable, constraints ->
        val across = (start + end).roundToPx()
        val up = top.roundToPx()
        val part = measurable.measure(constraints.offset(horizontal = across))
        layout((part.width - across).coerceAtLeast(0), (part.height - up).coerceAtLeast(0)) {
            part.placeRelative(-start.roundToPx(), -up)
        }
    }

/** Parts one under the other, [gap] apart. */
@Composable
internal fun Apart(
    gap: Dp,
    content: @Composable ColumnScope.() -> Unit,
) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(gap), content = content)

/** Starts [by] higher than its place, and takes that much less room. */
internal fun Modifier.higher(by: Dp): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val up = by.roundToPx()
        layout(placeable.width, (placeable.height - up).coerceAtLeast(0)) { placeable.placeRelative(0, -up) }
    }

/** [content] in the style of the page with some [settings] of one [component] changed, for a part that no look of the style draws. */
@Composable
internal fun Changed(
    component: String,
    vararg settings: Pair<String, String>,
    content: @Composable () -> Unit,
) {
    val style = DSTheme.style
    val changed = remember(style, component, settings.toList()) { style.withSettings(mapOf(component to settings.toMap())) }
    DSTheme(changed, DSTheme.colorTheme.id, DSTheme.isDark, content)
}

/** A drawing of ours on nothing, shown whole or, [cut], as wide as its place from the top. An Image has a ground behind what does not fill it. */
@Composable
internal fun Drawn(
    source: ImageVector,
    label: String?,
    modifier: Modifier = Modifier,
    cut: Boolean = false,
) = Image(
    painter = source.painter(),
    contentDescription = label,
    modifier = modifier,
    alignment = if (cut) Alignment.TopCenter else Alignment.Center,
    contentScale = if (cut) ContentScale.FillWidth else ContentScale.Fit,
)

/** The room the page keeps at its sides, for a part that runs to both edges and gives its own content that room back. */
@Composable
internal fun pagePadding(look: DSScreenScaffoldLook? = null): Dp = DSTheme.component("screenScaffold", look).space("padX")
