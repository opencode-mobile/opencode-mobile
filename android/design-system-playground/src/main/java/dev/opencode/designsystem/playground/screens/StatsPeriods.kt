package dev.opencode.designsystem.playground.screens

import androidx.compose.runtime.Composable
import dev.opencode.designsystem.components.data.DSCard
import dev.opencode.designsystem.components.data.DSCharts
import dev.opencode.designsystem.components.data.DSChartsKind
import dev.opencode.designsystem.components.data.DSChartsPoint
import dev.opencode.designsystem.components.data.DSStatTile
import dev.opencode.designsystem.components.data.DSStatTileTrend
import dev.opencode.designsystem.components.layout.DSGrid
import java.math.BigDecimal

/** One chart on the stats screen: the title of its card, what a screen reader hears first, its points and the one that stands out. */
internal class StatsChart(
    val title: String,
    val summary: String,
    val points: List<DSChartsPoint>,
    val chosen: Int? = null,
    val ends: Pair<String, String> = "" to "",
)

internal class StatsTile(
    val value: String,
    val label: String,
    val change: String? = null,
)

/** What the tiles and the charts show for one choice of the control. */
internal class StatsPeriod(
    val name: String,
    val tiles: List<StatsTile>,
    val distance: StatsChart,
    val climb: StatsChart,
    val speed: StatsChart,
    val ground: StatsChart,
)

/** As short as it can be written, so 42 and not 42.0. */
private fun Double.short() = BigDecimal.valueOf(this).stripTrailingZeros().toPlainString()

private fun distances(
    labels: List<String>,
    vararg km: Double?,
) = labels.mapIndexed { index, label ->
    val value = km.getOrNull(index)
    DSChartsPoint(label, value, value?.let { "${it.short()} km" }.orEmpty())
}

private fun climbs(
    labels: List<String>,
    vararg metres: Int,
) = labels.zip(metres.toList()) { label, value -> DSChartsPoint(label, value.toDouble(), "$value m") }

private fun speeds(
    labels: List<String>,
    vararg ends: Pair<Double, Double>?,
) = labels.mapIndexed { index, label ->
    val (low, high) = ends.getOrNull(index) ?: return@mapIndexed DSChartsPoint(label)
    DSChartsPoint(label, text = "${low.short()} to ${high.short()} km/h", low = low, high = high)
}

private fun ground(
    summary: String,
    vararg km: Double,
) = StatsChart(
    "What you walked on",
    summary,
    listOf("Path", "Street", "Forest", "Beach").zip(km.toList()) { label, value -> DSChartsPoint(label, value, "${value.short()} km") },
)

private fun ago(
    units: String,
    from: Int,
    last: String,
    now: String,
) = (from downTo 2).map { "$it $units ago" } + last + now

private val days = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
private val weeks = listOf("1", "2–8", "9–15", "16–22", "23–29", "30")
private val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

internal val statsPeriods =
    listOf(
        StatsPeriod(
            name = "Week",
            tiles =
                listOf(
                    StatsTile("18.4 km", "Distance", "+12%"),
                    StatsTile("5", "Walks"),
                    StatsTile("3 h 40 min", "Moving time"),
                    StatsTile("212 m", "Climb", "-8%"),
                ),
            distance =
                StatsChart(
                    "Distance by day",
                    "18.4 km in five walks, most of it on Monday",
                    distances(days, 5.1, 2.9, 0.0, 3.6, 2.6, 4.2),
                    chosen = 5,
                ),
            climb =
                StatsChart(
                    "Climb by week",
                    "212 m this week, 8% less than last week",
                    climbs(ago("weeks", 7, "Last week", "This week"), 148, 176, 160, 205, 190, 221, 230, 212),
                ),
            speed =
                StatsChart(
                    "Speed by day",
                    "Between 3.2 and 5.9 km/h",
                    speeds(days, 3.8 to 5.2, 4.1 to 5.6, null, 3.2 to 4.9, 3.9 to 5.1, 4.3 to 5.9),
                    chosen = 5,
                    ends = "5.9" to "3.2",
                ),
            ground = ground("Half of it on paths", 9.2, 5.1, 2.8, 1.3),
        ),
        StatsPeriod(
            name = "Month",
            tiles =
                listOf(
                    StatsTile("42 km", "Distance", "-20%"),
                    StatsTile("9", "Walks"),
                    StatsTile("8 h 25 min", "Moving time"),
                    StatsTile("538 m", "Climb", "-12%"),
                ),
            distance =
                StatsChart(
                    "Distance by week",
                    "42 km in nine walks, most of it this week",
                    distances(weeks, 7.2, 16.4, 18.4),
                    chosen = 2,
                ),
            climb =
                StatsChart(
                    "Climb by month",
                    "538 m this month, 12% less than last month",
                    climbs(ago("months", 7, "Last month", "This month"), 318, 262, 290, 355, 402, 548, 611, 538),
                ),
            speed =
                StatsChart(
                    "Speed by week",
                    "Between 3.2 and 5.9 km/h",
                    speeds(weeks, 3.6 to 5.2, 3.4 to 5.7, 3.2 to 5.9),
                    chosen = 2,
                    ends = "5.9" to "3.2",
                ),
            ground = ground("Nearly half of it on paths", 19.6, 12.3, 6.9, 3.2),
        ),
        StatsPeriod(
            name = "Year",
            tiles =
                listOf(
                    StatsTile("209.5 km", "Distance"),
                    StatsTile("47", "Walks"),
                    StatsTile("41 h 50 min", "Moving time"),
                    StatsTile("2744 m", "Climb"),
                ),
            distance =
                StatsChart(
                    "Distance by month",
                    "209.5 km in 47 walks, most of it in May",
                    distances(months, 21.5, 24.8, 30.6, 38.2, 52.4, 42.0),
                    chosen = 5,
                ),
            climb =
                StatsChart(
                    "Climb by year",
                    "2744 m so far this year, 4120 m in all of last year",
                    climbs(ago("years", 4, "Last year", "This year"), 2860, 3240, 3610, 4120, 2744),
                ),
            speed =
                StatsChart(
                    "Speed by month",
                    "Between 3.1 and 6.1 km/h",
                    speeds(months, 3.4 to 5.3, 3.5 to 5.4, 3.3 to 5.6, 3.3 to 5.8, 3.1 to 6.1, 3.2 to 5.9),
                    chosen = 5,
                    ends = "6.1" to "3.1",
                ),
            ground = ground("Two fifths of it on paths", 88.4, 55.6, 44.2, 21.3),
        ),
    )

@Composable
internal fun PeriodTiles(period: StatsPeriod) =
    DSGrid {
        period.tiles.forEach { tile ->
            val trend =
                when (tile.change?.first()) {
                    null -> DSStatTileTrend.none
                    '+' -> DSStatTileTrend.up
                    else -> DSStatTileTrend.down
                }
            DSStatTile(tile.value, tile.label, trend = trend, delta = tile.change)
        }
    }

@Composable
internal fun PeriodCharts(period: StatsPeriod) {
    ChartCard(period.distance, DSChartsKind.bar, showValue = true)
    ChartCard(period.climb, DSChartsKind.sparkline)
    ChartCard(period.speed, DSChartsKind.band)
    ChartCard(period.ground, DSChartsKind.proportion)
}

@Composable
private fun ChartCard(
    chart: StatsChart,
    kind: DSChartsKind,
    showValue: Boolean = false,
) = DSCard(chart.title) {
    DSCharts(
        points = chart.points,
        accessibilityLabel = chart.title,
        kind = kind,
        chosen = chart.chosen,
        showValue = showValue,
        highText = chart.ends.first,
        lowText = chart.ends.second,
        summary = chart.summary,
    )
}
