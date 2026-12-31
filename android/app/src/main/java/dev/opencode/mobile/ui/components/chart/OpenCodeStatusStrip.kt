package dev.opencode.mobile.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.data.DSCharts
import dev.opencode.designsystem.components.data.DSChartsKind
import dev.opencode.designsystem.components.data.DSChartsPoint
import dev.opencode.designsystem.components.data.DSChartsTone

enum class OpenCodeStatusStripSegment {
    Success,
    Warning,
    Error,
    Unobserved,
}

private const val UNOBSERVED_TINT_ALPHA = 0.05f
private const val UNOBSERVED_STRIPE_ALPHA = 0.10f

/** Diagonal stripes over a slot, for time that was not measured. */
internal fun DrawScope.drawOpenCodeUnobserved(
    color: Color,
    topLeft: Offset,
    slotSize: Size,
) {
    drawRect(color.copy(alpha = UNOBSERVED_TINT_ALPHA), topLeft, slotSize)
    val right = topLeft.x + slotSize.width
    val bottom = topLeft.y + slotSize.height
    clipRect(left = topLeft.x, top = topLeft.y, right = right, bottom = bottom) {
        val spacing = 5.dp.toPx()
        var x = topLeft.x - slotSize.height
        while (x < right) {
            drawLine(
                color = color.copy(alpha = UNOBSERVED_STRIPE_ALPHA),
                start = Offset(x, bottom),
                end = Offset(x + slotSize.height, topLeft.y),
                strokeWidth = 1.dp.toPx(),
            )
            x += spacing
        }
    }
}

/**
 * A row of equal-width bars, one per period, colored by how that period went. Periods run from
 * the start edge to the end, so in a right-to-left layout the strip mirrors.
 * The Design System library draws it.
 */
@Composable
fun OpenCodeStatusStrip(
    segments: List<OpenCodeStatusStripSegment>,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val described = modifier.chartSummary(contentDescription)
    // Without anything to draw the place stays empty. The library would draw a line at its foot.
    if (segments.isEmpty()) {
        Spacer(described.fillMaxWidth().height(14.dp))
        return
    }
    DSCharts(
        points = segments.map { it.point() },
        accessibilityLabel = "",
        modifier = described,
        kind = DSChartsKind.strip,
        describes = false,
    )
}

private fun OpenCodeStatusStripSegment.point(): DSChartsPoint =
    when (this) {
        OpenCodeStatusStripSegment.Success -> DSChartsPoint(label = "", value = 1.0, tone = DSChartsTone.success)
        OpenCodeStatusStripSegment.Warning -> DSChartsPoint(label = "", value = 1.0, tone = DSChartsTone.warning)
        OpenCodeStatusStripSegment.Error -> DSChartsPoint(label = "", value = 1.0, tone = DSChartsTone.danger)
        OpenCodeStatusStripSegment.Unobserved -> DSChartsPoint(label = "", unknown = true)
    }

/**
 * Bars of [values] on a baseline, 70% of each slot wide, with the largest value labeled.
 * Slots in [unobservedSlots] are striped as time that was not measured.
 * Values run from the start edge to the end, so in a right-to-left layout the plot mirrors.
 * The Design System library draws it.
 */
@Composable
fun OpenCodeBarChart(
    values: List<Double>,
    modifier: Modifier = Modifier,
    unobservedSlots: Set<Int> = emptySet(),
    tone: OpenCodeChartTone = OpenCodeChartTone.Warning,
    valueLabel: (Double) -> String = { it.toInt().toString() },
    contentDescription: String? = null,
) {
    val highest = values.maxOrNull() ?: 0.0
    DSCharts(
        points = values.mapIndexed { index, value -> DSChartsPoint(label = "", value = value, unknown = index in unobservedSlots) },
        accessibilityLabel = "",
        modifier = modifier.chartSummary(contentDescription),
        kind = DSChartsKind.bar,
        tone = tone.libraryTone(),
        highText = if (highest > 0.0) valueLabel(highest) else "",
        fillHeight = true,
        describes = false,
    )
}
