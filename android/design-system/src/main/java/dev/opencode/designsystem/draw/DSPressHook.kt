package dev.opencode.designsystem.draw

import androidx.compose.foundation.Indication
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape

/**
 * For an app that moves to the library and has a press and a keyboard focus of its own: an aid for the move, as [DSGlyphHook] is, and
 * no choice of a style. Without one the library draws both.
 */
@Immutable
class DSPressHook(
    /** Shows a press and a mouse in place of the library's tint, over all that the control holds. */
    val indication: Indication? = null,
    /**
     * Goes right before what takes the press, with the control's shape and whether it is enabled. The library then draws no focus ring,
     * so this has to draw one.
     */
    val ring: (@Composable (shape: Shape, enabled: Boolean) -> Modifier)? = null,
)

/** Read by every control that can be pressed. */
val LocalDSPressHook = staticCompositionLocalOf<DSPressHook?> { null }
