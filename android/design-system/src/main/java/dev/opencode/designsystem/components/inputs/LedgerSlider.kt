package dev.opencode.designsystem.components.inputs

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.opencode.designsystem.draw.dsFocusRing
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

/** Renderer `ledger.slider`: a ruler with ticks under its rule and a needle for a thumb. */
@Composable
internal fun LedgerSlider(
    config: DSSliderConfig,
    modifier: Modifier,
) {
    val ink = DSTheme.colors.borderStrong
    val strokes = DSTheme.stroke
    val ticks = if (config.steps > 0) config.steps else RULER_TICKS
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        Spacer(
            Modifier.matchParentSize().drawBehind {
                val middle = size.height / 2
                val fine = strokes.hairline.toPx()
                drawRect(ink, Offset(0f, middle - fine / 2), Size(size.width, fine))
                repeat(ticks) { tick ->
                    val major = tick == 0 || tick == ticks - 1 || tick * 2 == ticks - 1
                    val x = centerAt(tick / (ticks - 1f), config.thumbWidth)
                    drawRect(ink, Offset(x - fine / 2, middle), Size(fine, (if (major) TICK_MAJOR else TICK).toPx()))
                }
                val bold = strokes.thick.toPx()
                val center = centerAt(config.fraction, config.thumbWidth)
                val rtl = layoutDirection == LayoutDirection.Rtl
                drawRect(
                    color = config.color,
                    topLeft = Offset(if (rtl) center else 0f, middle - bold / 2),
                    size = Size(if (rtl) size.width - center else center, bold),
                )
            },
        )
        Spacer(
            Modifier
                .sliderThumb(config.fraction, config.thumbWidth, NEEDLE_HEIGHT)
                .dsFocusRing(config.press.focused, dsShape(DSTheme.shape.none))
                .drawBehind {
                    val width = lerp(NEEDLE.toPx(), NEEDLE_HELD.toPx(), config.press.fraction)
                    drawRect(config.color, Offset((size.width - width) / 2, 0f), Size(width, size.height))
                },
        )
    }
}

private const val RULER_TICKS = 11

// The renderer's own geometry.
private val TICK = 6.dp
private val TICK_MAJOR = 10.dp
private val NEEDLE = 2.dp
private val NEEDLE_HELD = 4.dp
private val NEEDLE_HEIGHT = 22.dp
