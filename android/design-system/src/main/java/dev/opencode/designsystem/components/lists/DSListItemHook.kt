package dev.opencode.designsystem.components.lists

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp

/**
 * For an app that moves to the library and has rows of its own: an aid for the move, as `DSPressHook` is, and no choice of a style. A row
 * that has one says no more than the app's did. It has no role by its click, and an untouchable one is read part by part. That it is
 * `selected` is only seen, and the mark before its caption is read by itself. What the app puts in `leadingContent` and `trailingContent`
 * stands in the row as it is given: no size, colour, fading or place at the edge comes from the row. With `chevron` the trailing content
 * goes before the chevron, and with `control` it stands in the middle of a row whose words start at the top.
 */
@Immutable
class DSListItemHook(
    /** The least height of the row, also one that is less than a target. Null leaves the style's. */
    val minHeight: Dp? = null,
    /** The row is one of several choices, and whether it is the one taken. It is then read as a radio button. */
    val choice: Boolean? = null,
    /** The subtitle is an address or a path, which reads left to right in every language and starts where the row's words do. */
    val subtitleLeftToRight: Boolean = false,
)
