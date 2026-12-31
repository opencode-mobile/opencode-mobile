package dev.opencode.mobile.ui.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import dev.opencode.designsystem.draw.DSPressHook
import dev.opencode.designsystem.draw.LocalDSPressHook

/**
 * The library's controls in [content] show a press and a mouse as the app does: Material's ripple over the whole control, in the
 * colour of what is around it. [ring] goes right before what takes the press, with the control's shape and whether it is enabled, for
 * the app's own [OpenCodeFocusRing] on parts that no modifier from outside reaches; the library then draws no ring. Both go when the
 * library's style has words for them.
 */
@Composable
internal fun OpenCodeLibraryPress(
    ring: (@Composable (shape: Shape, enabled: Boolean) -> Modifier)? = null,
    content: @Composable () -> Unit,
) {
    val indication = LocalIndication.current
    val hook = remember(indication, ring) { DSPressHook(indication = indication, ring = ring) }
    CompositionLocalProvider(LocalDSPressHook provides hook, content = content)
}
