package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonWidth
import dev.opencode.designsystem.components.data.DSCharts
import dev.opencode.designsystem.components.data.DSChartsPoint
import dev.opencode.designsystem.components.inputs.DSSegment
import dev.opencode.designsystem.components.inputs.DSSegmentedControl
import dev.opencode.designsystem.components.inputs.DSSegmentedControlWidth
import dev.opencode.designsystem.components.layout.DSScreenScaffoldPlacement
import dev.opencode.designsystem.components.lists.DSKeyValueRow
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import java.util.Locale

private fun months(vararg list: Pair<String, Double>) =
    list.map { (month, euros) -> DSChartsPoint(month, euros, String.format(Locale.ROOT, "%.2f EUR", euros)) }

private val lastYear = months("Jul" to 0.9, "Aug" to 1.05, "Sep" to 1.2, "Oct" to 1.1, "Nov" to 1.46, "Dec" to 1.7)
private val thisYear = months("Jan" to 2.1, "Feb" to 1.8, "Mar" to 2.64, "Apr" to 2.9, "May" to 3.12, "Jun" to 3.42)

/** An amount over a chart of months, made for Wise in light. */
@Composable
internal fun RefWiseInterestScreen(place: SampleScreenPlace) {
    val scroll = rememberScrollState()
    var period by sample("period") { 0 }
    val points = if (period == 0) thisYear else lastYear + thisYear
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = null,
                leading = DSTopBarLeading.back,
                onLeading = place.onBack,
                leadingLabel = "Back",
                actions = listOf(DSBarAction(DSGlyph.info, "About interest", onClick = tapNotice("About interest"))),
                scrolled = scroll.isScrolled(),
            )
        },
        placement = DSScreenScaffoldPlacement.spread,
        foot = { DSButton("Add money", tapNotice("Add money"), width = DSButtonWidth.fill) },
        scroll = scroll,
    ) {
        ScreenColumn {
            Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.xs)) {
                DSText("Interest in June", tone = DSTextTone.muted)
                DSText("3.42 EUR", role = DSTextRole.display)
                DSText("0.30 EUR more than in May", tone = DSTextTone.muted)
            }
            DSCharts(
                points = points,
                accessibilityLabel = "Interest by month",
                chosen = points.lastIndex,
                height = 160.dp,
                summary = if (period == 0) "15.98 EUR in 6 months" else "23.39 EUR in 12 months",
            )
            DSSegmentedControl(
                segments = listOf("6 months", "Year").map { DSSegment(it) },
                selected = period,
                onSelect = { period = it },
                width = DSSegmentedControlWidth.fill,
                accessibilityLabel = "Period",
            )
            DSListGroup {
                row { DSKeyValueRow("Rate today", "2.14%") }
                row { DSKeyValueRow("Paid out", "Every month") }
            }
        }
    }
}
