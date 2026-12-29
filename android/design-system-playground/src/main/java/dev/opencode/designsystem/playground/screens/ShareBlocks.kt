package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import dev.opencode.designsystem.theme.DSTheme
import kotlin.math.abs

/** A workshop in the drawing: where it stands in 338 by 170 units, its name and its change in percent. */
private class Block(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
    val name: String,
    val by: Double,
) {
    val up get() = by > 0
    val change get() = "${if (up) "+" else "-"}${abs(by)}%"
    val size get() = width * height

    /** Whether there is room for the change under the name. */
    val roomy get() = height > 60
}

private val blocks =
    listOf(
        Block(0, 0, 130, 84, "Kite", 0.4),
        Block(132, 0, 124, 84, "Ferry", 0.7),
        Block(258, 0, 80, 84, "Wool", 1.6),
        Block(0, 86, 130, 84, "Lamp", 0.2),
        Block(132, 86, 70, 84, "Oats", -0.9),
        Block(204, 86, 68, 36, "Reed", 0.5),
        Block(274, 86, 64, 36, "Salt", -2.1),
        Block(204, 124, 66, 46, "Bell", -0.3),
        Block(272, 124, 66, 46, "Pear", -1.2),
    )

private const val WIDTH = 338f
private const val HEIGHT = 170f

/** The most the words in the drawing grow with the text size: past it they leave their blocks. The list has every word in full. */
private const val MOST_GROWN = 1.3f

/**
 * Nine workshops, sized by worth and coloured by their change, with an arrow that says the same as the colour. A drawing in place of a
 * heat map, which the library does not have. A screen reader finds every name and change in it.
 */
@Composable
internal fun ShareBlocks(name: String) {
    val colors = DSTheme.colors
    val ups = colors.success.copy(alpha = STRENGTH).compositeOver(colors.bg)
    val downs = colors.danger.copy(alpha = STRENGTH).compositeOver(colors.bg)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val words =
        DSTheme.type.overline.text
            .copy(color = colors.text, letterSpacing = 0.sp)
    val grown = density.fontScale.coerceAtMost(MOST_GROWN) / density.fontScale
    val count = blocks.count { it.up }
    val largest = blocks.filter { it.size == blocks.maxOf(Block::size) }.joinToString(" and ") { it.name }
    val said =
        "$name, a drawing of ${blocks.size} blocks: $count up, ${blocks.size - count} down. " +
            "$largest are the largest. The list after it has every change."
    Box(Modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(WIDTH / HEIGHT).semantics { contentDescription = said }) {
            val unit = size.width / WIDTH
            // The words grow with the drawing, as its blocks do.
            val style = words.copy(fontSize = words.fontSize * grown * (unit / density.density))
            blocks.forEach { block -> draw(block, unit, if (block.up) ups else downs, measurer, style) }
        }
        Column(Modifier.matchParentSize().semantics { contentDescription = "$name, changes" }) {
            blocks.forEach { Spacer(Modifier.weight(1f).fillMaxWidth().semantics { contentDescription = "${it.name}, ${it.change}" }) }
        }
    }
}

private const val STRENGTH = 0.6f

private fun DrawScope.draw(
    block: Block,
    unit: Float,
    fill: Color,
    measurer: TextMeasurer,
    style: TextStyle,
) = with(block) {
    drawRoundRect(fill, Offset(x * unit, y * unit), Size(width * unit, height * unit), CornerRadius(4 * unit))
    val foot = (y + height - 8) * unit

    fun write(
        text: String,
        left: Float,
        baseline: Float,
    ) = measurer.measure(text, style).let { drawText(it, topLeft = Offset(left * unit, baseline - it.firstBaseline)) }

    fun arrow(
        left: Int,
        top: Int,
    ) {
        val path =
            Path().apply {
                moveTo(left * unit, (top + if (up) 6 else 0) * unit)
                relativeLineTo(7 * unit, 0f)
                relativeLineTo(-3.5f * unit, (if (up) -6 else 6) * unit)
                close()
            }
        drawPath(path, style.color)
    }
    if (roomy) {
        write(name, x + 6f, foot - style.fontSize.toPx() * 1.3f)
        write(change, x + 15f, foot)
        arrow(x + 6, y + height - 14)
    } else {
        write(name, x + 6f, foot)
        arrow(x + width - 12, y + 6)
    }
}
