package dev.opencode.designsystem.components.layout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import dev.opencode.designsystem.theme.DSTheme

/**
 * Fades scrolling content out under floating controls. Put it over the content in a Box, aligned to the bottom. It
 * fades to the background of the Screen Scaffold around it and lets touches through.
 */
@Composable
fun DSBottomFade(modifier: Modifier = Modifier) {
    val color = LocalDSScreenColor.current ?: DSTheme.colors.bg
    Spacer(
        modifier
            .fillMaxWidth()
            .height(DSTheme.component("bottomFade").space("height"))
            .background(Brush.verticalGradient(listOf(color.copy(alpha = 0f), color))),
    )
}
