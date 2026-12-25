package dev.opencode.designsystem.components.feedback

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size

/** Renderer `slab.spinner`: four square blocks on a 2x2 grid; a full-size one steps around clockwise, without easing. */
@Composable
internal fun SlabSpinner(
    config: DSSpinnerConfig,
    modifier: Modifier,
) {
    val turn = rememberTurn()
    Spacer(
        modifier.size(config.size).drawBehind {
            val active = (turn.value * BLOCKS.size).toInt().coerceAtMost(BLOCKS.lastIndex)
            val cell = size.width / 2
            BLOCKS.forEachIndexed { index, (column, row) ->
                val side = cell * if (index == active) FULL else SMALL
                val inset = (cell - side) / 2
                drawRect(config.color, Offset(column * cell + inset, row * cell + inset), Size(side, side))
            }
        },
    )
}

/** Column and row of each block, clockwise from the top left. */
private val BLOCKS = listOf(0 to 0, 1 to 0, 1 to 1, 0 to 1)

// Shares of a grid cell.
private const val FULL = 0.92f
private const val SMALL = 0.45f
