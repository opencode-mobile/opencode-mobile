package dev.opencode.mobile.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.opencode.designsystem.components.data.DSCharts
import dev.opencode.designsystem.components.data.DSChartsGaps
import dev.opencode.designsystem.components.data.DSChartsKind
import dev.opencode.designsystem.components.data.DSChartsPoint
import dev.opencode.designsystem.components.data.DSChartsTone
import dev.opencode.mobile.theme.openCodeColor

/** Semantic color of a chart's marks. */
enum class OpenCodeChartTone {
    Success,
    Warning,
    Error,
    Interactive,
}

@Composable
internal fun OpenCodeChartTone.color(): Color =
    when (this) {
        OpenCodeChartTone.Success -> openCodeColor("success")
        OpenCodeChartTone.Warning -> openCodeColor("warning")
        OpenCodeChartTone.Error -> openCodeColor("error")
        OpenCodeChartTone.Interactive -> openCodeColor("interactive")
    }

private fun OpenCodeChartTone.libraryTone(): DSChartsTone =
    when (this) {
        OpenCodeChartTone.Success -> DSChartsTone.success
        OpenCodeChartTone.Warning -> DSChartsTone.warning
        OpenCodeChartTone.Error -> DSChartsTone.danger
        OpenCodeChartTone.Interactive -> DSChartsTone.accent
    }

/** A chart is heard as one summary, and not value by value. */
internal fun Modifier.chartSummary(contentDescription: String?): Modifier =
    if (contentDescription == null) this else semantics { this.contentDescription = contentDescription }

/**
 * A small line of recent values that fills the size it is given. A null value breaks the line;
 * with [showsGaps] its column is tinted as a failure. The last point gets a dot when it has a value.
 * Values run from the start edge to the end, so in a right-to-left layout the plot mirrors.
 * The Design System library draws it.
 */
@Composable
fun OpenCodeSparkline(
    values: List<Double?>,
    modifier: Modifier = Modifier,
    tone: OpenCodeChartTone = OpenCodeChartTone.Success,
    showsGaps: Boolean = true,
    contentDescription: String? = null,
) {
    val described = modifier.chartSummary(contentDescription)
    // Without anything to draw the place stays empty. The library would draw a line at its foot.
    if (values.isEmpty() || !showsGaps && values.all { it == null }) {
        Spacer(described)
        return
    }
    DSCharts(
        points = values.map { DSChartsPoint(label = "", value = it) },
        accessibilityLabel = "",
        modifier = described,
        kind = DSChartsKind.sparkline,
        tone = tone.libraryTone(),
        gaps = if (showsGaps) DSChartsGaps.mark else DSChartsGaps.`break`,
        fillHeight = true,
    )
}
