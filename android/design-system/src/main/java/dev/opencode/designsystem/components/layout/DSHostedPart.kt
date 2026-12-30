package dev.opencode.designsystem.components.layout

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.LocalSwipedRows
import dev.opencode.designsystem.components.actions.SwipedRows
import dev.opencode.designsystem.components.actions.closesSwipedRow
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.ScrollStop
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.passesFocusOn
import dev.opencode.designsystem.draw.readable
import dev.opencode.designsystem.draw.scrollsWithKeys
import dev.opencode.designsystem.draw.showsFocus
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import dev.opencode.designsystem.theme.LocalDSStrongTitles

// For a page that is not drawn with the library and shows parts of it, as the playground does.

/** The margin of a [DSHostedPart], which takes the place of the scaffold's. Null in a scaffold. */
internal val LocalDSPageMargin = staticCompositionLocalOf<Dp?> { null }

/**
 * A part of someone else's page that components stand on, in the style's `bg`: what a `DSScreenScaffold` is to them on a page of
 * their own. [side] is the margin that content which runs edge to edge reaches over.
 */
@Composable
fun DSHostedPart(
    modifier: Modifier = Modifier,
    side: Dp = 0.dp,
    vertical: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    val swiped = remember { SwipedRows() }
    val color = DSTheme.colors.bg
    CompositionLocalProvider(
        LocalSwipedRows provides swiped,
        LocalDSScreenColor provides color,
        LocalDSPageMargin provides side,
        LocalDSToEdge provides side,
        LocalDSContentColor provides DSTheme.colors.text,
        LocalDSStrongTitles provides true,
    ) {
        Box(
            modifier.closesSwipedRow(swiped).background(color).padding(horizontal = side, vertical = vertical),
            propagateMinConstraints = true,
        ) {
            content()
        }
    }
}

/**
 * Scrolls a page and keeps the spec's "Keyboard focus" on it: what has focus is in view, [edge] clear of the ends and of what lies
 * [above] and [covered] over them, in pixels. When it goes, the next control has it. The reader's place outlives a change of size.
 */
@Composable
fun Modifier.dsPageScroll(
    scroll: ScrollState,
    edge: Dp = 0.dp,
    above: () -> Int = { 0 },
    covered: () -> Int = { 0 },
): Modifier {
    val stop = remember(scroll) { ScrollStop(scroll, onlyAsked = true) }
    return passesFocusOn()
        .scrollsWithKeys(stop)
        .then(Modifier.hostedScroll(scroll, stop, edge, above, covered))
}

private fun Modifier.hostedScroll(
    scroll: ScrollState,
    stop: ScrollStop,
    edge: Dp,
    above: () -> Int,
    covered: () -> Int,
): Modifier = verticalScroll(scroll).showsFocus(scroll, edge = edge, stop = stop, above = above) { _, _ -> covered() }.focusGroup()

/** Outside the `clickable` of a control that is not the library's: all of it comes into view with the focus, and the [ring] round it. */
fun Modifier.dsFocusShape(ring: Dp = 0.dp): Modifier = focusShape(ring)

/** On text that is not the library's: a page that scrolls keeps these [words] in place through a change of size. */
fun Modifier.dsReadable(words: String): Modifier = readable(words)

/** A glyph of the icon set in a [size], [color] and line of the caller's own. It is decoration. [line] is in the size's own units. */
@Composable
fun DSPlainGlyph(
    glyph: DSGlyph,
    size: Dp,
    color: Color,
    line: Dp,
    modifier: Modifier = Modifier,
) = DSGlyphMark(glyph, size, modifier, color, lineWidth = line / size)
