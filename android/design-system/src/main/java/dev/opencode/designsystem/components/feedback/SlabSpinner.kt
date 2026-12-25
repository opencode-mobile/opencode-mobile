package dev.opencode.designsystem.components.feedback

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size

/** Renderer `slab.spinner`: four square blocks on a 2x2 grid; the solid one steps around clockwise, without easing. */
@Composable
internal fun SlabSpinner(
    config: DSSpinnerConfig,
    modifier: Modifier,
) {
    val turn = rememberTurn()
    Spacer(
        modifier.size(config.size).drawBehind {
            val active = (turn.value * BLOCKS.size).toInt().coerceAtMost(BLOCKS.lastIndex)
            val side = size.width * BLOCK
            val step = size.width - side
            BLOCKS.forEachIndexed { index, (column, row) ->
                val alpha = if (index == active) 1f else FAINT
                drawRect(config.color, Offset(column * step, row * step), Size(side, side), alpha)
            }
        },
    )
}

/** Column and row of each block, clockwise from the top left. */
private val BLOCKS = listOf(0 to 0, 1 to 0, 1 to 1, 0 to 1)

/** One block's share of the spinner's side. */
private const val BLOCK = 0.44f
private const val FAINT = 0.25f
