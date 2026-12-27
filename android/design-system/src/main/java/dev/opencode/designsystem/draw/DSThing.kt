package dev.opencode.designsystem.draw

import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics

/**
 * What Swipe Actions and a Context Menu around a row, a card or a tile give to it: the [actions] a screen reader offers on it,
 * the menu it [opens], and whether it stays [held] down. The first pressable inside takes it, and what is in that one does not.
 */
@Stable
internal class DSThing(
    val actions: List<CustomAccessibilityAction>,
    val opens: ThingMenu? = null,
    val held: Boolean = false,
    /** Called with where the pressable is, which can be wider than the wrapper. */
    val onPlace: ((LayoutCoordinates) -> Unit)? = null,
) {
    val modifier: Modifier =
        Modifier
            .then(
                if (onPlace == null) Modifier else Modifier.onGloballyPositioned(onPlace),
            ).semantics {
                if (actions.isNotEmpty()) customActions = actions
                opens?.let { menu ->
                    onLongClick(menu.label) {
                        menu.open()
                        true
                    }
                }
            }
}

/** The menu of a [DSThing], and in [label] what a screen reader says holding it down does. */
internal class ThingMenu(
    val label: String,
    val open: () -> Unit,
)

internal val LocalDSThing = staticCompositionLocalOf<DSThing?> { null }

/** These actions after the ones from further out. One with the same name does the same. */
internal fun DSThing?.actionsWith(own: List<CustomAccessibilityAction>): List<CustomAccessibilityAction> =
    (this?.actions.orEmpty() + own).distinctBy { it.label }
