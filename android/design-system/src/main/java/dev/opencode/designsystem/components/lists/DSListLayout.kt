package dev.opencode.designsystem.components.lists

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.layout

/** The shape a List Group gives the row at this place, so its fill and focus ring follow the group's corners. */
internal val LocalDSRowShape = staticCompositionLocalOf<Shape> { RectangleShape }

/** True inside a List Group, where a Key Value Row takes List Item's padding. */
internal val LocalDSInListGroup = staticCompositionLocalOf { false }

/** True in a Bottom Sheet, where a row outside a List Group lines its content, not its edge, up with the title. */
internal val LocalDSFlushRows = staticCompositionLocalOf { false }

/** Never wider than half of what the row has left, so the other side keeps room. */
internal fun Modifier.atMostHalfWidth(): Modifier =
    layout { measurable, constraints ->
        val limited =
            if (constraints.hasBoundedWidth) {
                constraints.copy(minWidth = 0, maxWidth = constraints.maxWidth / 2)
            } else {
                constraints
            }
        val side = measurable.measure(limited)
        layout(side.width, side.height) { side.place(0, 0) }
    }
