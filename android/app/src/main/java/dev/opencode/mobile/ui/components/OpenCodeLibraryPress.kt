package dev.opencode.mobile.ui.components

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import dev.opencode.designsystem.draw.DSPressHook
import dev.opencode.designsystem.draw.LocalDSPressHook

/**
 * The library's controls in [content] show a press, a mouse and the focus as the app does: the system's ripple over the whole
 * control, in the colour of what is around it. The library draws it, since the style says so, and hears only the colour from here.
 * [before] goes right before what takes the press, with the control's shape and whether it is enabled, for what no modifier from
 * outside reaches. The library draws the focus ring as [OpenCodeFocusRing] does; [ring] is [before] for a part whose ring is another
 * one or none, and the library then draws no ring. [ink] is null for a control whose ripple is in the colour of its own words, as the
 * library has it. [lineOver] draws its line over the ripple.
 */
@Composable
internal fun OpenCodeLibraryPress(
    ring: (@Composable (shape: Shape, enabled: Boolean) -> Modifier)? = null,
    before: (@Composable (shape: Shape, enabled: Boolean) -> Modifier)? = null,
    ink: Color? = LocalContentColor.current,
    lineOver: Boolean = false,
    cutsInk: Boolean = false,
    content: @Composable () -> Unit,
) {
    val hook =
        remember(ring, before, lineOver, ink, cutsInk) {
            DSPressHook(ring = ring, before = before, lineOver = lineOver, ink = ink, covers = true, cutsInk = cutsInk)
        }
    CompositionLocalProvider(LocalDSPressHook provides hook, LocalContentColor provides (ink ?: LocalContentColor.current), content = content)
}
