package dev.opencode.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.layout.DSBottomFade
import dev.opencode.designsystem.components.layout.DSBottomFadeStrength
import dev.opencode.mobile.theme.openCodeColor

/** Distance the fade extends above the dock card top. */
val OpenCodeBottomFadeOverhang = 16.dp

/** The Design System library draws it: a veil that never hides the list, since the dock lies over it. */
@Composable
fun OpenCodeBottomFade(
    height: Dp,
    modifier: Modifier = Modifier,
) = DSBottomFade(modifier, height = height.coerceAtLeast(0.dp), strength = DSBottomFadeStrength.part)

/** How far [OpenCodeTopFade] reaches down over the content. */
val OpenCodeTopFadeHeight = 16.dp

/**
 * Non-interactive fade out of `background-base` over the top edge of scrolling content under fixed
 * chrome, so rows dissolve under the chrome instead of being cut.
 */
@Composable
fun OpenCodeTopFade(modifier: Modifier = Modifier) {
    val background = openCodeColor("background-base")
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(OpenCodeTopFadeHeight)
                .background(Brush.verticalGradient(listOf(background, background.copy(alpha = 0f)))),
    )
}
