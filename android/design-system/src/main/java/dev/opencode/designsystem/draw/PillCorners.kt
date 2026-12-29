package dev.opencode.designsystem.draw

import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.spec.DSTypeRole
import kotlin.math.ceil

/**
 * "A pill round several lines", in the spec's README: no corner is rounder than half of what the shape is tall with one line of [type],
 * [room] above and below it and at least [height], so that the corners never reach the words of a second line.
 */
internal fun RoundedCornerShape.roundOneLine(
    height: Dp,
    type: DSTypeRole,
    room: Dp,
): RoundedCornerShape {
    fun CornerSize.limited(): CornerSize = OneLineCorner(this, height, type, room)
    return RoundedCornerShape(topStart.limited(), topEnd.limited(), bottomEnd.limited(), bottomStart.limited())
}

private data class OneLineCorner(
    val own: CornerSize,
    val height: Dp,
    val type: DSTypeRole,
    val room: Dp,
) : CornerSize {
    override fun toPx(
        shapeSize: Size,
        density: Density,
    ): Float = minOf(own.toPx(shapeSize, density), with(density) { oneLine(height, type, room) } / 2)
}

/**
 * How tall a shape with one line is, in pixels. The line and the room above and below it are each rounded when they are laid out, so it
 * has [ROUNDING] to spare: too much of it does not show, and too little would take the ends of a pill off their round.
 */
private fun Density.oneLine(
    height: Dp,
    type: DSTypeRole,
    room: Dp,
): Float = maxOf(height.toPx(), ceil(lineOf(type.text)) + 2 * room.toPx()) + ROUNDING

/** Half of that, for a shape that needs its corners before it is drawn. */
@Composable
internal fun oneLineRadius(
    height: Dp,
    type: DSTypeRole,
    room: Dp,
): Dp = with(LocalDensity.current) { (oneLine(height, type, room) / 2).toDp() }

private const val ROUNDING = 2f
