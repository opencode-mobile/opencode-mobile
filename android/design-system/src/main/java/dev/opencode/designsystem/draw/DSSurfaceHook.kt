package dev.opencode.designsystem.draw

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

/**
 * For an app that moves to the library and puts something of its own inside the ground: an aid for the move, as [DSPressHook] is, and no
 * choice of a style. It counts for the next `DSSurface` only and not for one inside it.
 */
@Immutable
class DSSurfaceHook(
    /** Goes round all that the surface holds, its padding too, and inside its shape. */
    val inside: Modifier = Modifier,
)

/** Read by `DSSurface`. */
val LocalDSSurfaceHook = staticCompositionLocalOf<DSSurfaceHook?> { null }
