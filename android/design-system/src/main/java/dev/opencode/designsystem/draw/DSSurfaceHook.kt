package dev.opencode.designsystem.draw

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp

/**
 * For an app that moves to the library and whose raised ground is the system's: an aid for the move, as [DSPressHook] is, and no choice of
 * a style. It counts for the next `DSSurface` only and not for one inside it.
 */
@Immutable
class DSSurfaceHook(
    /** How high the system thinks a `raised` one is. It then casts the system's shadow and not the style's. */
    val shadow: Dp? = null,
    /** Goes round all that the surface holds, its padding too, and inside its shape. */
    val inside: Modifier = Modifier,
)

/** Read by `DSSurface`. */
val LocalDSSurfaceHook = staticCompositionLocalOf<DSSurfaceHook?> { null }
