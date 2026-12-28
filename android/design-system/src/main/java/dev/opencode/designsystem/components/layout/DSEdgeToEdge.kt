package dev.opencode.designsystem.components.layout

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.theme.DSTheme

enum class DSEdgeToEdgeKind { plain, scroll }

enum class DSEdgeToEdgeFlush { none, top }

/** The room a row that scrolls from edge to edge keeps before its first item and after its last. The row takes it and sets it back to 0 for its items. */
internal val LocalDSEdgeInset = compositionLocalOf { 0.dp }

/**
 * Lets one part of a `DSScreenScaffold`'s content run to both edges of the screen, over the page margin. `scroll` is for Chips,
 * Tabs, a Button Group or a Carousel that scrolls sideways: its first item starts on the page's text edge and the last one ends
 * on it. The first part of a page can take the room above it too, with [flush] `top`, and meet the Top Bar.
 */
@Composable
fun DSEdgeToEdge(
    modifier: Modifier = Modifier,
    kind: DSEdgeToEdgeKind = DSEdgeToEdgeKind.plain,
    flush: DSEdgeToEdgeFlush = DSEdgeToEdgeFlush.none,
    content: @Composable () -> Unit,
) {
    val margin = pageMargin()
    val above = if (flush == DSEdgeToEdgeFlush.top) DSTheme.space.md else 0.dp
    Box(modifier.fillMaxWidth().outset(start = margin, end = margin, top = above), propagateMinConstraints = true) {
        CompositionLocalProvider(
            LocalDSEdgeInset provides if (kind == DSEdgeToEdgeKind.scroll) margin else 0.dp,
            LocalDSToEdge provides 0.dp,
            content = content,
        )
    }
}
