package dev.opencode.designsystem.components.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.theme.DSTheme

/** `full` ends in the page's own colour. `part` is a veil for a page whose own bar lies over it. */
enum class DSBottomFadeStrength { full, part }

/**
 * Fades scrolling content out under floating controls. In the content of a `DSScreenScaffold` that scrolls it stays at the foot of the
 * screen, over the page and under what floats. Over a scrolling part of its own, put it in the Box that gives that part its height,
 * aligned to the bottom. It fades to the background of the Screen Scaffold around it and lets touches through.
 *
 * [height] for this one takes the place of the style's.
 */
@Composable
fun DSBottomFade(
    modifier: Modifier = Modifier,
    height: Dp? = null,
    strength: DSBottomFadeStrength = DSBottomFadeStrength.full,
) {
    val page = LocalDSPageFade.current
    // Known once it is measured: what scrolls has endless room, and no foot to stand at.
    var scrollsAway by remember { mutableStateOf(false) }
    if (scrollsAway && page != null) {
        DisposableEffect(page, height, strength) {
            val asked = AskedFade(height, strength)
            page.asked += asked
            onDispose { page.asked -= asked }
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
            .height(height ?: DSTheme.component("bottomFade").space("height"))
            .background(strength.brush(color)),
    )
}

private fun DSBottomFadeStrength.brush(color: Color): Brush =
    when (this) {
        DSBottomFadeStrength.full -> Brush.verticalGradient(listOf(color.copy(alpha = 0f), color))
        DSBottomFadeStrength.part -> {
            val stops = veil.map { (at, alpha) -> at to color.copy(alpha = alpha) }
            Brush.verticalGradient(*stops.toTypedArray())
        }
    }

/** How strong the page's colour is on the way down a `part` fade: as strong at half its height as at its foot. */
internal val veil = listOf(0f to 0f, 0.5f to 0.7f, 1f to 0.7f)

/** What one Bottom Fade was called with. Not a data class: two alike are two. */
internal class AskedFade(
    val height: Dp?,
    val strength: DSBottomFadeStrength,
)

/** The Bottom Fades that the page of a scaffold hands to it. The scaffold draws the last one, since the page itself scrolls. */
@Stable
internal class PageFade {
    val asked = mutableStateListOf<AskedFade>()
}

/** That of the scaffold around. Null outside a scaffold. */
internal val LocalDSPageFade = staticCompositionLocalOf<PageFade?> { null }
