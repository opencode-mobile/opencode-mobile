package dev.opencode.designsystem.components.primitives

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import dev.opencode.designsystem.spec.DSDividerLook
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme

enum class DSDividerAxis { horizontal, vertical }

enum class DSDividerInset { none, start, both }

/** A line between two pieces of content. A vertical one takes its parent's height. A style may make a horizontal one a strip of colour. */
@Composable
fun DSDivider(
    modifier: Modifier = Modifier,
    axis: DSDividerAxis = DSDividerAxis.horizontal,
    inset: DSDividerInset = DSDividerInset.none,
    look: DSDividerLook? = null,
) = DividerLine(modifier, axis, inset, look, color = null)

/** A Divider in the [color] that the component around it gives its lines, or in the Divider's own. */
@Composable
internal fun DividerLine(
    modifier: Modifier = Modifier,
    axis: DSDividerAxis = DSDividerAxis.horizontal,
    inset: DSDividerInset = DSDividerInset.none,
    look: DSDividerLook? = null,
    color: Color?,
    /** Whether it is the platform's own divider, whatever line the style's is. */
    system: Boolean = false,
) {
    val style = DSTheme.component("divider", look)
    val ink = color ?: style.color("color")
    // A strip is a break between two parts of a page. It has neither a stroke nor dashes.
    val isBand = style.option("thickness") == "band" && axis == DSDividerAxis.horizontal
    val line = if (isBand) "solid" else style.option("line")
    val thickness =
        when {
            isBand -> DSTheme.space.sm
            else -> style.stroke("stroke")
        }
    val start = if (inset == DSDividerInset.none) DSTheme.space.none else style.space("inset")
    val end = if (inset == DSDividerInset.both) style.space("inset") else DSTheme.space.none
    val room =
        when (axis) {
            DSDividerAxis.horizontal -> Modifier.padding(start = start, end = end)
            DSDividerAxis.vertical -> Modifier.padding(top = start, bottom = end)
        }
    if (system) {
        // Not a line of the same thickness: between two pixels it covers a part of the last one.
        when (axis) {
            DSDividerAxis.horizontal -> HorizontalDivider(modifier.then(room), color = ink)
            DSDividerAxis.vertical -> VerticalDivider(modifier.then(room), color = ink)
        }
        return
    }
    val sized =
        when (axis) {
            DSDividerAxis.horizontal -> room.fillMaxWidth().height(thickness)
            DSDividerAxis.vertical -> room.fillMaxHeight().width(thickness)
        }
    Spacer(
        modifier.then(sized).drawBehind {
            val horizontal = axis == DSDividerAxis.horizontal
            val width = if (horizontal) size.height else size.width
            if (width <= 0f) return@drawBehind
            val middle = width / 2
            // Round caps add half a width at each end, so a dotted line starts and stops half a dot in.
            val dotted = line == "dotted"
            val edge = if (dotted) middle else 0f
            drawLine(
                color = ink,
                start = if (horizontal) Offset(edge, middle) else Offset(middle, edge),
                end = if (horizontal) Offset(size.width - edge, middle) else Offset(middle, size.height - edge),
                strokeWidth = width,
                cap = if (dotted) StrokeCap.Round else StrokeCap.Butt,
                pathEffect =
                    when (line) {
                        "dashed" -> PathEffect.dashPathEffect(floatArrayOf(width * DASH, width * GAP))
                        "dotted" -> PathEffect.dashPathEffect(floatArrayOf(DOT, width * GAP))
                        else -> null
                    },
            )
        },
    )
}

/** The colour that List Group and Picker give the line between two rows, or null for the Divider's own. */
internal fun DSComponentStyle.separatorColor(): Color? = if (option("separatorColor") == "auto") null else color("separatorColor")

// In line widths.
private const val DASH = 4f
private const val GAP = 3f

/** A dash this short is drawn as just its two round caps: a dot. */
private const val DOT = 0.01f
