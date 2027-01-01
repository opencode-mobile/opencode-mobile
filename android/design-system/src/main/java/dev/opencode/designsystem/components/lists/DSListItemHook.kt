package dev.opencode.designsystem.components.lists

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp

/**
 * For an app that moves to the library and has rows of its own: an aid for the move, as `DSPressHook` is, and no choice of a style. A row
 * that has one says no more than the app's did. It has no role by its click, and an untouchable one is read part by part. That it is
 * `selected` is only seen, and the mark before its caption is read by itself. What the app puts in `leadingContent` and `trailingContent`
 * stands in the row as it is given: no size, colour or place at the edge comes from the row. With `chevron` the trailing content goes
 * before the chevron, and with `control` it stands in the middle of a row whose words start at the top.
 */
@Immutable
class DSListItemHook(
    /** What a screen reader says for the `leadingIcon`, which says nothing by itself. */
    val leadingLabel: String? = null,
    /** The subtitle is an address or a path, which reads left to right in every language and starts where the row's words do. */
    val subtitleLeftToRight: Boolean = false,
    /** In the place of the style's least height: 0 for a row that is as tall as its text, which can be smaller than usual. */
    val minHeight: Dp? = null,
    /** False where what leads the row is weaker by itself while the row is disabled. */
    val fadesLeading: Boolean = true,
)
