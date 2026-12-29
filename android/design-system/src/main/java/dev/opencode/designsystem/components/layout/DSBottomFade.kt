package dev.opencode.designsystem.components.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import dev.opencode.designsystem.theme.DSTheme

/**
 * Fades scrolling content out under floating controls. Put it over the content in a Box, aligned to the bottom, or [fixed] anywhere in
 * the content of a `DSScreenScaffold`: it then stays at the foot of the screen, over the page and under what floats, while the page
 * scrolls. It fades to the background of the Screen Scaffold around it and lets touches through.
 */
@Composable
fun DSBottomFade(
    modifier: Modifier = Modifier,
    fixed: Boolean = false,
) {
    val page = LocalDSPageFade.current
    if (fixed && page != null) {
        DisposableEffect(page) {
            page.count++
            onDispose { page.count-- }
        }
        return
    }
    val color = LocalDSScreenColor.current ?: DSTheme.colors.bg
    Spacer(
        modifier
            .fillMaxWidth()
            .height(DSTheme.component("bottomFade").space("height"))
            .background(Brush.verticalGradient(listOf(color.copy(alpha = 0f), color))),
    )
}

/** How many fixed Bottom Fades the page of a scaffold asks for. The scaffold draws one, since the page itself scrolls. */
@Stable
internal class PageFade {
    var count by mutableIntStateOf(0)
}

/** That of the scaffold around. Null outside a scaffold. */
internal val LocalDSPageFade = staticCompositionLocalOf<PageFade?> { null }
