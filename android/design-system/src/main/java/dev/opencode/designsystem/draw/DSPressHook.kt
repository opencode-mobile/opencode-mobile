package dev.opencode.designsystem.draw

import androidx.compose.foundation.Indication
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
    /** The same place, for what is no ring, such as a cut or a pointer. The library's own ring stays, inside of it. [ring] goes first. */
    val before: (@Composable (shape: Shape, enabled: Boolean) -> Modifier)? = null,
    /** The control's line lies over what the press shows, and not under it. */
    val lineOver: Boolean = false,
    /**
     * With `pressPlace: over` and no [indication]: the library's own ripple is in this colour, not in that of the control's own words.
     */
    val ink: Color? = null,
    /**
     * With `pressPlace: over`: the library's ripple lies as the app's does, over all of the control, on glass too, cut only by what
     * [ring] or [before] cut, with the line where [lineOver] says. So it does with an [ink] unless it is said otherwise.
     */
    val covers: Boolean = ink != null,
    /** The ripple that [covers] is cut to the control's shape as well, and the line is not, as with Material's `Surface`. */
    val cutsInk: Boolean = false,
)

/** What a host puts right before that which takes the press. */
@Composable
internal fun DSPressHook?.around(
    shape: Shape,
    enabled: Boolean,
): Modifier = this?.ring?.invoke(shape, enabled) ?: this?.before?.invoke(shape, enabled) ?: Modifier

/** Read by every control that can be pressed. */
val LocalDSPressHook = staticCompositionLocalOf<DSPressHook?> { null }
