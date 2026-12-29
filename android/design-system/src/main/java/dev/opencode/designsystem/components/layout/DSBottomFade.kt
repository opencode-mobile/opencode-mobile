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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.layout
import dev.opencode.designsystem.theme.DSTheme

/**
 * Fades scrolling content out under floating controls. In the content of a `DSScreenScaffold` that scrolls it stays at the foot of the
 * screen, over the page and under what floats. Over a scrolling part of its own, put it in the Box that gives that part its height,
 * aligned to the bottom. It fades to the background of the Screen Scaffold around it and lets touches through.
 */
@Composable
fun DSBottomFade(modifier: Modifier = Modifier) {
    val page = LocalDSPageFade.current
    // Known once it is measured: what scrolls has endless room, and no foot to stand at.
    var scrollsAway by remember { mutableStateOf(false) }
    if (scrollsAway && page != null) {
        DisposableEffect(page) {
            page.count++
            onDispose { page.count-- }
        }
    }
    val color = LocalDSScreenColor.current ?: DSTheme.colors.bg
    Spacer(
        modifier
            .layout { measurable, constraints ->
                scrollsAway = page != null && !constraints.hasBoundedHeight
                if (scrollsAway) {
                    layout(0, 0) {}
                } else {
                    val fade = measurable.measure(constraints)
                    layout(fade.width, fade.height) { fade.place(0, 0) }
                }
            }.fillMaxWidth()
            .height(DSTheme.component("bottomFade").space("height"))
            .background(Brush.verticalGradient(listOf(color.copy(alpha = 0f), color))),
    )
}

/** How many Bottom Fades the page of a scaffold hands to it. The scaffold draws one, since the page itself scrolls. */
@Stable
internal class PageFade {
    var count by mutableIntStateOf(0)
}

/** That of the scaffold around. Null outside a scaffold. */
internal val LocalDSPageFade = staticCompositionLocalOf<PageFade?> { null }
