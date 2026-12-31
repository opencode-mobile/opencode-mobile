package dev.opencode.designsystem.components.overlays

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.draw.DSPressHook
import java.util.Locale

/**
 * For an app that moves to the library and has menus of its own: an aid for the move, as `DSGlyphHook` is, and no choice of a style.
 * With it a [DSMenu] or [DSContextMenu]
 * - opens and closes at once, in a window no larger than itself, which leaves the keyboard and the system's bars as they are;
 * - may be as tall as the window, or as the room under a bar, before it scrolls;
 * - has its line over its rows, so that the line takes no room, and the platform's own divider;
 * - gives its items no role, and leaves the first focus to the system.
 */
@Immutable
class DSMenuHook(
    /** The press, the mouse and the focus of an item. */
    val press: DSPressHook? = null,
    /** The corners of what a mouse and the focus draw on an item. */
    val itemRadius: Dp = 0.dp,
    /** The language whose rules the capitals of a heading follow, or null for the phone's. */
    val capitals: Locale? = null,
    /** The room between the letters of a heading, or that of the style. */
    val headingTracking: TextUnit = TextUnit.Unspecified,
)

/** Read by every [DSMenu] and [DSContextMenu] inside. */
val LocalDSMenuHook = staticCompositionLocalOf<DSMenuHook?> { null }
