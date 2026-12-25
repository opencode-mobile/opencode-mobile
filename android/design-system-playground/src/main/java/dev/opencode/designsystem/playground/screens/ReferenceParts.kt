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
