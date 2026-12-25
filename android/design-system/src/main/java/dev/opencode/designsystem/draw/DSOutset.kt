package dev.opencode.designsystem.draw

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset

/** Lets the content reach over the parent's padding by these lengths, as a negative margin would. */
internal fun Modifier.outset(
    start: Dp = 0.dp,
    end: Dp = 0.dp,
    vertical: Dp = 0.dp,
    top: Dp = vertical,
): Modifier =
    layout { measurable, constraints ->
        val across = (start + end).roundToPx()
        val down = (top + vertical).roundToPx()
        val placeable = measurable.measure(constraints.offset(across, down))
        val width = (placeable.width - across).coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = (placeable.height - down).coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) { placeable.placeRelative(-start.roundToPx(), -top.roundToPx()) }
    }
