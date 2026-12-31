package dev.opencode.designsystem.components.overlays

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import dev.opencode.designsystem.draw.DSPressHook
import java.util.Locale

/**
 * For an app that moves to the library and has menus of its own: an aid for the move, as `DSGlyphHook` is, and no choice of a style.
 * With it a [DSMenu] or [DSContextMenu]
 * - is in a window no larger than itself, there at once, which leaves the keyboard and the system's bars as they are;
 * - gives its items no role, and leaves the first focus to the system.
 */
@Immutable
class DSMenuHook(
    /** What goes round the press of an item, such as what a control of the app does with a right click. */
    val press: DSPressHook? = null,
    /** The language whose rules the capitals of a heading follow, or null for the phone's. */
    val capitals: Locale? = null,
)

/** Read by every [DSMenu] and [DSContextMenu] inside. */
val LocalDSMenuHook = staticCompositionLocalOf<DSMenuHook?> { null }
