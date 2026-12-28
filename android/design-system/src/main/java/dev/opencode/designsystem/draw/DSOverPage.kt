package dev.opencode.designsystem.draw

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import dev.opencode.designsystem.spec.DSColors
import dev.opencode.designsystem.theme.DSTheme

/** True for what stands straight in a floating place of a Screen Scaffold, over a page that must not show through it. */
internal val LocalDSOverPage = staticCompositionLocalOf { false }

/** This fill with nothing of the page in it. One without a colour is left alone. */
@Composable
internal fun DSFill.overPage(): DSFill = if (LocalDSOverPage.current) opaque(DSTheme.colors) else this

/** The same for a control that is filled with the page's colour where it has none, such as an outlined button or a Chip. */
@Composable
internal fun DSFill.filledOverPage(): DSFill =
    if (LocalDSOverPage.current && background.alpha == 0f) copy(background = DSTheme.colors.bg) else this

internal fun DSFill.opaque(colors: DSColors): DSFill =
    if (material == DSFillMaterial.solid && background.alpha > 0f) copy(background = background.compositeOver(colors.bg)) else this

@Composable
internal fun Color.overPage(): Color = if (LocalDSOverPage.current) compositeOver(DSTheme.colors.bg) else this
