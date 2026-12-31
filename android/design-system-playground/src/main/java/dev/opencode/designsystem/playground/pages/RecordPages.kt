package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.components.data.DSBadgeKind
import dev.opencode.designsystem.components.data.DSBadgeTone
import dev.opencode.designsystem.components.data.DSCharts
import dev.opencode.designsystem.components.data.DSChartsGaps
import dev.opencode.designsystem.components.data.DSChartsKind
import dev.opencode.designsystem.components.data.DSChartsPoint
import dev.opencode.designsystem.components.data.DSChartsTone
import dev.opencode.designsystem.components.inputs.DSDateAndTime
import dev.opencode.designsystem.components.inputs.DSDateAndTimePicker
import dev.opencode.designsystem.components.inputs.DSDateAndTimePickerKind
import dev.opencode.designsystem.components.inputs.DSDay
import dev.opencode.designsystem.components.inputs.DSTime
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSReorderableList
import dev.opencode.designsystem.components.lists.DSReorderableListHandleSide
import dev.opencode.designsystem.components.lists.DSReorderableListRow
import dev.opencode.designsystem.components.lists.DSTable
import dev.opencode.designsystem.components.lists.DSTableAlign
import dev.opencode.designsystem.components.lists.DSTableCell
import dev.opencode.designsystem.components.lists.DSTableColumn
import dev.opencode.designsystem.components.lists.DSTableDensity
import dev.opencode.designsystem.components.lists.DSTableDirection
import dev.opencode.designsystem.components.lists.DSTableSort
import dev.opencode.designsystem.components.lists.DSTreeRow
import dev.opencode.designsystem.components.lists.DSTreeRowItem
import dev.opencode.designsystem.components.lists.DSTreeRowKind
import dev.opencode.designsystem.playground.Block
import dev.opencode.designsystem.playground.ComponentSample
import dev.opencode.designsystem.playground.Picture
import dev.opencode.designsystem.playground.SampleMarkdown
import dev.opencode.designsystem.playground.SettingSection
import dev.opencode.designsystem.playground.SpecimenProps
import dev.opencode.designsystem.playground.WideSpecimen
import dev.opencode.designsystem.playground.rememberKept
import dev.opencode.designsystem.playground.screens.reorderWords
import dev.opencode.designsystem.playground.screens.treePlace
import dev.opencode.designsystem.spec.DSCut
import dev.opencode.designsystem.spec.DSGlyph
import java.util.Locale

private val wide: (SpecimenProps) -> Boolean = { true }

/** Text, tables, charts, trees and lists that hold what an app knows. */
val RecordPages: PageMap =
    mapOf(
        "renderedMarkdown" to ComponentSample(wide, extra = { Documents() }, settings = { MarkdownSettings() }) { Markdown("default") },
        "table" to
            ComponentSample(wide, extra = { WideTable() }, settings = { TableSettings() }) {
                Parts(it.variant("density"), sorted = it.state == "sorted")
            },
        "charts" to
            ComponentSample(wide, extra = { MoreCharts() }, settings = { ChartSettings() }) {
                SampleChart(it.variant("kind"), empty = it.state == "empty", tone = it.variant("tone"))
            },
        "treeRow" to
            ComponentSample(wide, extra = { Trees() }, settings = { TreeSettings() }) {
                DSTreeRow(
                    title = "Weekend walks",
                    onClick = {},
                    kind = it.variant("kind"),
                    glyph = DSGlyph.folder,
                    expanded = it.state == "expanded",
                    selected = it.state == "selected",
                    loading = it.state == "loading",
                    loadingLabel = "Loading",
                )
            },
        "reorderableList" to
            ComponentSample(wide, extra = { TwoLines() }, settings = { ReorderSettings() }) {
                Stops(it.variant("handleSide"), lifted = 1.takeIf { _ -> it.state == "lifted" })
            },
        "dateTimePicker" to
            ComponentSample(
                wide,
                extra = { Days() },
                settings = { DaySettings() },
            ) { SampleDays(it.variant("kind"), enabled = it.enabled) },
    )

@Composable
private fun Markdown(name: String) = SampleMarkdown(name, onLink = {})

@Composable
private fun Documents() =
    listOf("headings", "lists", "quote", "code", "table", "links", "plain").forEach { name -> Block(name) { Markdown(name) } }

@Composable
private fun MarkdownSettings() {
    val gaps = listOf("none", "sm", "xl")
    SettingSection("renderedMarkdown", "gap", values = gaps) { Markdown("headings") }
    SettingSection("renderedMarkdown", "headingGap", values = gaps) { Markdown("headings") }
    SettingSection("renderedMarkdown", "itemGap", values = gaps) { Markdown("lists") }
    SettingSection("renderedMarkdown", "indent", values = listOf("lg", "xxl")) { Markdown("lists") }
    listOf("marker" to "lists", "markerColor" to "lists", "quote" to "quote", "quoteColor" to "quote", "inlineCode" to "code")
        .forEach { (key, name) -> SettingSection("renderedMarkdown", key) { Markdown(name) } }
}

private val parts =
    listOf(
        listOf("Ferry steps", "0.6 km", "8 min", "4 m", "Paved", "Steps at both ends"),
        listOf("Harbour light", "0.9 km", "12 min", "9 m", "Stone, uneven", "Under water at a spring tide"),
        listOf("Fish market", "1.4 km", "15 min", "6 m", "Paved", "Closed on Mondays"),
    )

@Composable
private fun Parts(
    density: DSTableDensity = DSTableDensity.regular,
    sorted: Boolean = false,
    columns: Int = 4,
) {
    var sort by rememberSaveable { mutableStateOf(listOf(1, 0)) }
    val (column, direction) = sort
    val labels = listOf("Part", "Distance", "Time", "Climb", "Surface", "What to know").take(columns)
    val rows =
        parts.sortedBy { row ->
            row[column].substringBefore(' ').toDoubleOrNull()
                ?: parts
                    .map { it[column] }
                    .sorted()
                    .indexOf(row[column])
                    .toDouble()
        }
    DSTable(
        columns =
            labels.mapIndexed { index, label ->
                DSTableColumn(
                    label,
                    if (index in
                        1..3
                    ) {
                        DSTableAlign.number
                    } else {
                        DSTableAlign.start
                    },
                    sorted,
                )
            },
        rows =
            (
                if (!sorted) {
                    parts
                } else if (direction == 0) {
                    rows
                } else {
                    rows.reversed()
                }
            ).map { row -> row.take(columns).map(::DSTableCell) },
        accessibilityLabel = "Parts of the walk",
        density = density,
        sort = if (sorted) DSTableSort(column, DSTableDirection.entries[direction]) else null,
        onSort = { sort = listOf(it.column, it.direction.ordinal) },
        ascendingLabel = "Ascending",
        unsortedLabel = "Not sorted",
        descendingLabel = "Descending",
    )
}

@Composable
private fun WideTable() = Block("more columns than fit") { Parts(columns = 6) }

@Composable
private fun TableSettings() {
    SettingSection("table", "container") { Parts() }
    SettingSection("table", "radius", values = listOf("none", "md", "xl"), with = mapOf("container" to "card")) { Parts() }
    listOf("stripes", "headerFill").forEach { key -> SettingSection("table", key) { Parts() } }
    SettingSection("table", "stroke", values = listOf("none", "hairline", "thick")) { Parts() }
}

private val days = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
private val speeds = listOf(3.8 to 5.2, 4.1 to 5.6, null, 3.2 to 4.9, 3.9 to 5.1, 4.3 to 5.9, null)

private fun samplePoints(kind: DSChartsKind) =
    when (kind) {
        DSChartsKind.sparkline ->
            listOf(38, 52, 44, 61, 58, 74, 69, 88).mapIndexed {
                index,
                value,
                ->
                DSChartsPoint("Week ${index + 1}", value.toDouble(), "$value m")
            }
        DSChartsKind.bar ->
            listOf(5.1, 2.9, 0.0, 3.6, 2.6, 4.2, null).mapIndexed { index, value ->
                DSChartsPoint(days[index], value, value?.let { "${if (it == 0.0) "0" else it} km" }.orEmpty())
            }
        DSChartsKind.band ->
            speeds.mapIndexed { index, ends ->
                DSChartsPoint(
                    days[index],
                    text =
                        ends
                            ?.let { (low, high) ->
                                "$low to $high km/h"
                            }.orEmpty(),
                    low = ends?.first,
                    high = ends?.second,
                )
            }
        DSChartsKind.proportion ->
            listOf("Path" to 9.2, "Street" to 5.1, "Forest" to 2.8, "Beach" to 1.3).map { (label, value) ->
                DSChartsPoint(label, value, "$value km")
            }
        DSChartsKind.strip -> ferries
    }

/** How each of the day's ferries went. The last ones have not been seen. */
private val ferries =
    List(24) { hour ->
        when {
            hour > 20 -> DSChartsPoint("$hour:00", text = "not seen", unknown = true)
            hour == 9 -> DSChartsPoint("$hour:00", 1.0, "cancelled", tone = DSChartsTone.danger)
            hour in 10..12 -> DSChartsPoint("$hour:00", 1.0, "late", tone = DSChartsTone.warning)
            else -> DSChartsPoint("$hour:00", 1.0, "on time", tone = DSChartsTone.success)
        }
    }

/** Bars without labels, some of them not measured. */
private val visits =
    listOf(0, 1, 0, null, null, 3, 0, 2, 0, 1).mapIndexed { index, value ->
        DSChartsPoint("", value?.toDouble(), "${index + 8}:00, ${value ?: "not counted"}", unknown = value == null)
    }

private val depths = listOf(38.0, 52.0, 44.0, null, null, 61.0, null, 58.0, 74.0, 69.0)

@Composable
private fun SampleChart(
    kind: DSChartsKind,
    empty: Boolean = false,
    chosen: Int? = if (kind == DSChartsKind.bar || kind == DSChartsKind.band) 5 else null,
    showValue: Boolean = false,
    points: List<DSChartsPoint> = samplePoints(kind),
    tone: DSChartsTone = DSChartsTone.auto,
    gaps: DSChartsGaps = DSChartsGaps.skip,
    highText: String = if (kind == DSChartsKind.band) "5.9" else "",
) = DSCharts(
    points = if (empty) emptyList() else points,
    accessibilityLabel = listOf("Climb", "Distance by day", "Speed by day", "Ground", "Ferries today")[kind.ordinal],
    kind = kind,
    chosen = chosen,
    showValue = showValue,
    highText = highText,
    lowText = "3.2",
    emptyText = "No walks yet",
    tone = tone,
    gaps = gaps,
)

@Composable
private fun MoreCharts() {
    Block("bar, none chosen") { SampleChart(DSChartsKind.bar, chosen = null) }
    Block("bar, its value shown") { SampleChart(DSChartsKind.bar, showValue = true) }
    Block("bar, many") {
        val many = List(30) { DSChartsPoint("${it + 1}", listOf(3, 0, 5, 2, 4, 1, 6)[it * 3 % 7].toDouble()) }
        SampleChart(DSChartsKind.bar, chosen = 29, points = many)
    }
    Block("proportion, more parts than colours") {
        val six =
            listOf("Path", "Street", "Forest", "Beach", "Bridge", "Steps").mapIndexed { index, label ->
                DSChartsPoint(label, 6.0 - index, "${6 - index} km")
            }
        SampleChart(DSChartsKind.proportion, points = six)
    }
    Block("sparkline, gaps") {
        DSChartsGaps.entries.forEach { gaps ->
            WideSpecimen(gaps.name) { SampleChart(DSChartsKind.sparkline, points = depths.map { DSChartsPoint("", it) }, gaps = gaps) }
        }
    }
    Block("bar, hours not counted") {
        SampleChart(DSChartsKind.bar, chosen = null, points = visits, tone = DSChartsTone.warning, highText = "3")
    }
    Block("empty") { DSChartsKind.entries.forEach { kind -> WideSpecimen(kind.name) { SampleChart(kind, empty = true) } } }
}

@Composable
private fun ChartSettings() {
    listOf(DSChartsKind.sparkline, DSChartsKind.bar, DSChartsKind.band).forEach { kind ->
        SettingSection("charts", "color", hint = kind.name) { SampleChart(kind) }
    }
    val bar = @Composable { SampleChart(DSChartsKind.bar) }
    SettingSection("charts", "restColor", content = bar)
    SettingSection("charts", "radius", values = listOf("none", "xs", "full"), content = bar)
    SettingSection("charts", "barEnds", with = mapOf("radius" to "sm"), content = bar)
    SettingSection("charts", "gap", values = listOf("xxs", "sm", "lg"), content = bar)
    SettingSection("charts", "stroke", values = listOf("thin", "thick")) { SampleChart(DSChartsKind.sparkline) }
    listOf("line", "area", "range").forEach { key -> SettingSection("charts", key) { SampleChart(DSChartsKind.sparkline) } }
    SettingSection("charts", "gapWidth") {
        SampleChart(DSChartsKind.sparkline, points = depths.map { DSChartsPoint("", it) }, gaps = DSChartsGaps.mark)
    }
    listOf("barWidth", "baseline", "zero").forEach { key -> SettingSection("charts", key, content = bar) }
    SettingSection("charts", "labelRoom") { SampleChart(DSChartsKind.bar, chosen = null, points = visits) }
    SettingSection("charts", "highColor") { SampleChart(DSChartsKind.bar, highText = "5.1") }
    listOf("track", "parts").forEach { key -> SettingSection("charts", key) { SampleChart(DSChartsKind.proportion) } }
}

private val shelf =
    listOf(
        DSTreeRowItem(
            "Weekend walks",
            DSGlyph.folder,
            open = true,
            items =
                listOf(
                    DSTreeRowItem("Harbour and back", DSGlyph.pin),
                    DSTreeRowItem(
                        "With the dog",
                        DSGlyph.folder,
                        open = true,
                        items = listOf(DSTreeRowItem("Canal at dusk", DSGlyph.pin), DSTreeRowItem("Lake shore", DSGlyph.pin)),
                    ),
                ),
        ),
        DSTreeRowItem("Rainy days", DSGlyph.folder, items = listOf(DSTreeRowItem("Old town loop", DSGlyph.pin))),
    )

@Composable
private fun Shelf() = DSTreeRow(shelf, "Collections", onTap = {}, placeLabel = ::treePlace)

@Composable
private fun Trees() {
    Block("a tree") { WideSpecimen("try it") { Shelf() } }
    Block("depth") {
        listOf(0, 1, 2, 6).forEach { depth ->
            WideSpecimen("$depth") { DSTreeRow("Harbour and back", {}, glyph = DSGlyph.pin, depth = depth) }
        }
    }
    Block("trailing, long title") {
        DSTreeRow(
            title = "Everything we want to walk before the autumn storms",
            onClick = {},
            kind = DSTreeRowKind.branch,
            glyph = DSGlyph.folder,
            trailing = { DSBadge(kind = DSBadgeKind.count, tone = DSBadgeTone.neutral, count = 3) },
        )
    }
    Block("subtitle, tag, dimmed") {
        PlaceRow()
        DSTreeRow("Old town loop", {}, glyph = DSGlyph.pin, tag = "Closed", dimmed = true)
        DSTreeRow(
            title = "Lake shore",
            onClick = {},
            leading = { DSBadge(accessibilityLabel = "New") },
            tagContent = { DSBadge(kind = DSBadgeKind.count, count = 2) },
        )
    }
    Block("titleCut, subtitleCut") {
        DSCut.entries.forEach { cut -> WideSpecimen(cut.name) { PlaceRow(cut) } }
    }
}

/** A row whose words are too long for a line. */
@Composable
private fun PlaceRow(cut: DSCut = DSCut.end) =
    DSTreeRow(
        title = "From the ferry steps along the harbour to the old lighthouse",
        onClick = {},
        glyph = DSGlyph.pin,
        subtitle = "Collections/Weekend walks/By the water/Longer than an hour",
        titleMaxLines = 1,
        titleCut = cut,
        subtitleMaxLines = 1,
        subtitleCut = cut,
    )

@Composable
private fun TreeSettings() {
    listOf("indicator", "indent", "guide", "chevronColor", "glyphColor").forEach { key -> SettingSection("treeRow", key) { Shelf() } }
    SettingSection("treeRow", "indentLimit") { DSTreeRow("Harbour and back", {}, glyph = DSGlyph.pin, depth = 12) }
    SettingSection("treeRow", "subtitleText", values = listOf("caption", "body")) { PlaceRow() }
    SettingSection("treeRow", "subtitleColor") { PlaceRow() }
    val leaf = @Composable { DSTreeRow("Weekend walks", {}, glyph = DSGlyph.folder, selected = true) }
    SettingSection("treeRow", "selected", content = leaf)
    SettingSection("treeRow", "radius", values = listOf("none", "md", "full"), content = leaf)
}

private val stopNames = listOf("Ferry steps", "Harbour light", "Fish market", "Corner bakery")
private val stopDetails = mapOf("Ferry steps" to "Start here", "Harbour light" to "Ring the bell", "Fish market" to "Closed on Mondays")

@Composable
private fun Stops(
    handleSide: DSReorderableListHandleSide = DSReorderableListHandleSide.end,
    lifted: Int? = null,
    names: List<String> = stopNames,
    row: @Composable (String) -> Unit = { DSListItem(it) },
) {
    var order by rememberSaveable { mutableStateOf(names) }
    DSReorderableList(
        rows = order.map { name -> DSReorderableListRow(name) { row(name) } },
        onReorder = { from, to -> order = order.toMutableList().apply { add(to, removeAt(from)) } },
        accessibilityLabel = "Stops",
        words = reorderWords,
        modifier = Modifier.fillMaxWidth(),
        handleSide = handleSide,
        lifted = lifted,
    )
}

@Composable
private fun TwoLines() =
    Block("rows of two lines, with a leading icon") {
        Stops(names = stopDetails.keys.toList()) { name ->
            DSListItem(
                name,
                subtitle = stopDetails[name],
                lines = DSListItemLines.two,
                leading = DSListItemLeading.icon,
                leadingIcon = DSGlyph.pin,
            )
        }
    }

@Composable
private fun ReorderSettings() {
    listOf("handle", "separator").forEach { key -> SettingSection("reorderableList", key) { Stops() } }
    val lifted = @Composable { Picture("lifted") { Stops(lifted = 1) } }
    listOf("liftFill", "place").forEach { key -> SettingSection("reorderableList", key, content = lifted) }
    SettingSection("reorderableList", "liftElevation", values = listOf("none", "low", "high"), content = lifted)
    SettingSection("reorderableList", "liftStroke", values = listOf("none", "thin", "thick"), content = lifted)
    SettingSection("reorderableList", "liftRadius", values = listOf("none", "md", "xl"), content = lifted)
}

/** A choice as text, since Compare takes plain numbers for places that were scrolled to. */
internal val PickedSaver: Saver<DSDateAndTime, Any> =
    listSaver<DSDateAndTime, String>(
        save = { listOf(it.value.asText(), it.end.asText(), it.time?.run { "$hour:$minute" }.orEmpty()) },
        restore = { (value, end, time) -> DSDateAndTime(value.asDay(), end.asDay(), time.numbers(':')?.let { DSTime(it[0], it[1]) }) },
    )

private fun DSDay?.asText(): String = this?.run { "$year/$month/$day" }.orEmpty()

private fun String.asDay(): DSDay? = numbers('/')?.let { DSDay(it[0], it[1], it[2]) }

private fun String.numbers(between: Char): List<Int>? = takeIf { it.isNotEmpty() }?.split(between)?.map { it.toInt() }

@Composable
private fun SampleDays(
    kind: DSDateAndTimePickerKind = DSDateAndTimePickerKind.date,
    enabled: Boolean = true,
    value: DSDay = DSDay(2025, 6, 14),
    end: DSDay = DSDay(2025, 6, 19),
    min: DSDay? = null,
    max: DSDay? = null,
    locale: Locale = Locale.UK,
) {
    var picked by
        rememberKept(PickedSaver) { DSDateAndTime(value, end.takeIf { kind == DSDateAndTimePickerKind.range }, DSTime(9, 30)) }
    DSDateAndTimePicker(
        accessibilityLabel = "Day",
        onChange = { picked = it },
        kind = kind,
        value = picked.value,
        end = picked.end,
        time = picked.time,
        min = min,
        max = max,
        today = DSDay(2025, 6, 12),
        minuteStep = 5,
        locale = locale,
        enabled = enabled,
    )
}

@Composable
private fun Days() {
    Block("min and max") { SampleDays(min = DSDay(2025, 6, 10), max = DSDay(2025, 6, 26)) }
    Block("range, over two months") { SampleDays(DSDateAndTimePickerKind.range, value = DSDay(2025, 6, 27), end = DSDay(2025, 7, 3)) }
    Block("locale") {
        WideSpecimen("en-US, date") { SampleDays(locale = Locale.US) }
        WideSpecimen("de-DE, date") { SampleDays(locale = Locale.GERMANY) }
        WideSpecimen("en-US, time") { SampleDays(DSDateAndTimePickerKind.time, locale = Locale.US) }
    }
}

/** What the system's picker cannot do is drawn as the system does it, and the caption says so. */
@Composable
private fun DaySettings() {
    val date = @Composable { SampleDays() }
    SettingSection("dateTimePicker", "selection", hint = "Android draws only fill.", values = listOf("fill"), content = date)
    SettingSection("dateTimePicker", "color", content = date)
    SettingSection(
        "dateTimePicker",
        "today",
        hint = "Android draws only outline, around its own today.",
        values = listOf("outline"),
        content = date,
    )
    SettingSection("dateTimePicker", "radius", hint = "Android draws only full.", values = listOf("full"), content = date)
    SettingSection("dateTimePicker", "rangeFill") { SampleDays(DSDateAndTimePickerKind.range) }
}
