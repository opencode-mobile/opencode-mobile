package dev.opencode.mobile.ui.components

import androidx.compose.foundation.LocalIndication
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
 * The library's controls in [content] show a press and a mouse as the app does: Material's ripple over the whole control, in the
 * colour of what is around it. [before] goes right before what takes the press, with the control's shape and whether it is enabled, for
 * what no modifier from outside reaches. The library draws the focus ring as [OpenCodeFocusRing] does; [ring] is [before] for a part
 * whose ring is another one or none, and the library then draws no ring. [ink] is for a control whose own content colour the app's
 * ripple has. [lineOver] draws its line over the ripple.
 */
@Composable
internal fun OpenCodeLibraryPress(
    ring: (@Composable (shape: Shape, enabled: Boolean) -> Modifier)? = null,
    before: (@Composable (shape: Shape, enabled: Boolean) -> Modifier)? = null,
    ink: Color = LocalContentColor.current,
    lineOver: Boolean = false,
    content: @Composable () -> Unit,
) {
    val indication = LocalIndication.current
    val hook =
        remember(indication, ring, before, lineOver) {
            DSPressHook(indication = indication, ring = ring, before = before, lineOver = lineOver)
        }
    CompositionLocalProvider(LocalDSPressHook provides hook, LocalContentColor provides ink, content = content)
}
