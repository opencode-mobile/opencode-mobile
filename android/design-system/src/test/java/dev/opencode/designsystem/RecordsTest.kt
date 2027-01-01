package dev.opencode.designsystem

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.data.ChartSlots
import dev.opencode.designsystem.components.data.DSChartsPoint
import dev.opencode.designsystem.components.data.DSMarkdownBlock
import dev.opencode.designsystem.components.data.DSMarkdownInline
import dev.opencode.designsystem.components.data.DSMarkdownSamples
import dev.opencode.designsystem.components.data.ShareBars
import dev.opencode.designsystem.components.data.chartLabels
import dev.opencode.designsystem.components.data.chartRange
import dev.opencode.designsystem.components.data.chartRuns
import dev.opencode.designsystem.components.data.partWidths
import dev.opencode.designsystem.components.data.shares
import dev.opencode.designsystem.components.data.slopes
import dev.opencode.designsystem.components.data.sparkDots
import dev.opencode.designsystem.components.data.spoken
import dev.opencode.designsystem.components.data.stripWidth
import dev.opencode.designsystem.components.data.valuePlace
import dev.opencode.designsystem.components.inputs.DSDay
import dev.opencode.designsystem.components.inputs.dialScale
import dev.opencode.designsystem.components.inputs.onStep
import dev.opencode.designsystem.components.inputs.toDay
import dev.opencode.designsystem.components.inputs.toMillis
import dev.opencode.designsystem.components.layout.adaptiveColumns
import dev.opencode.designsystem.components.layout.fittingColumns
import dev.opencode.designsystem.components.layout.sharedWidths
import dev.opencode.designsystem.components.layout.veil
import dev.opencode.designsystem.components.layout.within
import dev.opencode.designsystem.components.lists.ColumnWants
import dev.opencode.designsystem.components.lists.DSTableDirection
import dev.opencode.designsystem.components.lists.DSTableSort
import dev.opencode.designsystem.components.lists.DSTreeRowItem
import dev.opencode.designsystem.components.lists.RowCarry
import dev.opencode.designsystem.components.lists.RowDrag
import dev.opencode.designsystem.components.lists.TreeState
import dev.opencode.designsystem.components.lists.after
import dev.opencode.designsystem.components.lists.edgeSpeed
import dev.opencode.designsystem.components.lists.tableReading
import dev.opencode.designsystem.components.lists.tableWidths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

/** The rules behind the chart, table, tree, list, date and Markdown components. */
class RecordsTest {
    // Charts

    @Test
    fun `a value in a table is read with its row and its column`() {
        assertEquals("Hill path, Distance, 5.1 km", tableReading("Hill path", "Distance", "5.1 km"))
        assertEquals("Walk, Hill path", tableReading(null, "Walk", "Hill path"))
        assertEquals("Hill path, Notes", tableReading("Hill path", "Notes", ""))
    }

    @Test
    fun `a rich cell is read by all of its words`() {
        val link =
            DSMarkdownInline.Link(
                "https://example.com",
                listOf(DSMarkdownInline.Strong(listOf(DSMarkdownInline.Text("tide table")))),
            )
        val words = listOf(DSMarkdownInline.Text("See the "), link, DSMarkdownInline.SoftBreak, DSMarkdownInline.Code("06:40"))
        assertEquals("See the tide table 06:40", words.spoken("Picture"))
    }

    @Test
    fun `bars begin at zero and bands at the lowest low`() {
        val bars = shares(listOf(DSChartsPoint("a", 4.0), DSChartsPoint("b", 0.0), DSChartsPoint("c")), band = false)
        assertEquals(listOf(0f to 1f, 0f to 0f, null), bars)
        val bands = shares(listOf(DSChartsPoint("a", low = 2.0, high = 4.0), DSChartsPoint("b", low = 3.0, high = 6.0)), band = true)
        assertEquals(listOf(0f to 0.5f, 0.25f to 1f), bands)
    }

    @Test
    fun `a gap between many bars is at most half of a bar and its gap`() {
        val few = ChartSlots.of(100f, 4, 8f)
        assertEquals(19f, few.width, 0.01f)
        val many = ChartSlots.of(100f, 50, 8f)
        assertEquals(1f, many.pitch - many.width, 0.03f)
    }

    @Test
    fun `labels are left out evenly from the chosen one`() {
        val slots = ChartSlots.of(100f, 10, 0f)
        assertEquals((0..9).toList(), chartLabels(List(10) { 6f }, slots, 100f, 4, 2f).map { it.first })
        assertEquals(listOf(0, 2, 4, 6, 8), chartLabels(List(10) { 12f }, slots, 100f, 4, 2f).map { it.first })
        assertEquals(listOf(1, 3, 5, 7, 9), chartLabels(List(10) { 12f }, slots, 100f, -1, 2f).map { it.first })
    }

    @Test
    fun `an outer label moves in and gives way to the next unless it is the chosen one`() {
        val slots = ChartSlots.of(100f, 5, 0f)
        val widths = listOf(39f, 10f, 10f, 10f, 10f)
        val tight = ChartSlots(20f, 50f)
        assertEquals(listOf(1), chartLabels(listOf(40f, 48f), tight, 70f, 1, 1f).map { it.first })
        assertEquals(listOf(0), chartLabels(listOf(40f, 48f), tight, 70f, 0, 1f).map { it.first })
        val shown = chartLabels(widths, slots, 100f, 0, 1f)
        assertEquals(19.5f, shown.first().second, 0.01f)
    }

    @Test
    fun `the words over a bar stand above every bar they reach over`() {
        val slots = ChartSlots(20f, 20f)
        val place = valuePlace(44f, slots, 1, 16f, 100f, listOf(80f, 30f, 10f, 90f))
        assertEquals(Offset(30f, 80f), place)
        assertEquals(30f, valuePlace(10f, slots, 1, 16f, 100f, listOf(80f, 30f, 10f, 90f)).y, 0f)
    }

    @Test
    fun `a line runs from its lowest point to its highest and past none of them`() {
        val dots = sparkDots(listOf(1.0, 3.0, 2.0), Size(100f, 10f))
        assertEquals(listOf(Offset(0f, 10f), Offset(50f, 0f), Offset(100f, 5f)), dots)
        assertEquals(listOf(0f, 0f, 0f), slopes(dots))
        assertEquals(listOf(Offset(50f, 5f)), sparkDots(listOf(4.0), Size(100f, 10f)))
    }

    @Test
    fun `a small part of a whole can still be seen`() {
        val widths = partWidths(listOf(98.0, 1.0, 0.0, 1.0), 100f, 2f, 4f)
        assertEquals(listOf(88f, 4f, 0f, 4f), widths)
    }

    @Test
    fun `bars that are all zero stay at the foot, and so does a chart that was not measured`() {
        assertEquals(listOf(0f to 0f, 0f to 0f), shares(listOf(DSChartsPoint("a", 0.0), DSChartsPoint("b", 0.0)), band = false))
        assertEquals(listOf(null), shares(listOf(DSChartsPoint("a", unknown = true)), band = false))
    }

    @Test
    fun `a sparkline stands for more than its values where the style says so`() {
        assertEquals(20.0 to 60.0, chartRange("full", listOf(20.0, 60.0)))
        assertEquals(14.0 to 66.0, chartRange("padded", listOf(20.0, 60.0)))
        assertEquals(10.0 to 66.0, chartRange("lifted", listOf(20.0, 60.0)))
        // At least 1 more, and never below zero.
        assertEquals(4.0 to 6.0, chartRange("padded", listOf(5.0)))
        assertEquals(0.0 to 3.0, chartRange("padded", listOf(0.0, 2.0)))
        assertEquals(0.0 to 5.0, chartRange("lifted", listOf(4.0)))
        assertEquals(0.0 to 1.0, chartRange("lifted", listOf(0.0)))
    }

    @Test
    fun `a line ends before a gap and begins again after it`() {
        assertEquals(listOf(listOf(1, 2), listOf(4)), chartRuns(listOf(null, 1.0, 2.0, null, 3.0, null)))
        assertEquals(listOf(listOf(0)), chartRuns(listOf(1.0)))
        assertEquals(emptyList<List<Int>>(), chartRuns(listOf(null, null)))
    }

    @Test
    fun `what was not measured is read only when it has words`() {
        assertFalse(DSChartsPoint("a").heard)
        assertFalse(DSChartsPoint("a", text = "none").heard)
        assertFalse(DSChartsPoint("a", unknown = true).heard)
        assertTrue(DSChartsPoint("a", text = "closed", unknown = true).heard)
        assertTrue(DSChartsPoint("a", 0.0).heard)
    }

    @Test
    fun `the parts of a strip share the width and can always be seen`() {
        assertEquals(24.25f, stripWidth(100f, 4, 1f), 0.001f)
        assertEquals(0.5f, stripWidth(100f, 200, 0.5f), 0f)
    }

    @Test
    fun `a bar of a share keeps clear of the words over it and of the line it stands on`() {
        val points = listOf(4.0, 1.0, 0.0, null, 0.0625).map { DSChartsPoint("", it) }

        fun heights(
            baseline: String,
            zero: Color?,
        ): List<Float?> {
            val bars =
                ShareBars(points, points.map { Color.Black }, Color.Black, zero, 2.dp, baseline, Color.Black, 1.dp, 2.dp, top = 14.dp)
            return points.map { bars.height(it, 54f, Density(1f)) }
        }
        assertEquals(listOf(40f, 10f, null, null, 0.625f), heights("under", zero = null))
        assertEquals(listOf(39f, 9.75f, 2f, null, 1.5f), heights("on", zero = Color.Black))
        assertEquals(listOf(40f, 10f, 2f, null, 2f), heights("none", zero = Color.Black))
    }

    // Table

    private fun words(
        natural: Int,
        word: Int = 20,
    ) = ColumnWants(natural, word, sides = 10, number = false)

    private fun number(natural: Int) = ColumnWants(natural, natural, sides = 10, number = true)

    @Test
    fun `columns that fit share what is left`() {
        val fitted = tableWidths(listOf(words(100), number(50)), 10f, 300)
        assertEquals(listOf(200, 100), fitted.each)
        assertFalse(fitted.over)
    }

    @Test
    fun `words wrap before a table scrolls`() {
        val fitted = tableWidths(listOf(words(200), number(50), words(300)), 10f, 300)
        assertFalse(fitted.over)
        assertEquals(300, fitted.each.sum())
        assertEquals(50, fitted.each[1])
        assertTrue(fitted.each[2] > fitted.each[0])
    }

    @Test
    fun `a table that scrolls keeps its first column and gives words more room`() {
        val fitted = tableWidths(listOf(words(200), number(90), number(90), words(300)), 10f, 200)
        assertTrue(fitted.over && fitted.pinned)
        assertEquals(listOf(70, 90, 90, 110), fitted.each)
    }

    @Test
    fun `a first column that leaves the others too little scrolls too`() {
        val fitted = tableWidths(listOf(words(200, word = 90), number(90)), 20f, 160)
        assertTrue(fitted.over)
        assertFalse(fitted.pinned)
    }

    @Test
    fun `a header asks for ascending first and then the other way`() {
        val none: DSTableSort? = null
        assertEquals(DSTableSort(2, DSTableDirection.ascending), none.after(2))
        assertEquals(DSTableSort(2, DSTableDirection.descending), none.after(2).after(2))
        assertEquals(DSTableSort(1, DSTableDirection.ascending), none.after(2).after(1))
    }

    // Tree Row

    private val tree =
        listOf(
            DSTreeRowItem(
                "One",
                items = listOf(DSTreeRowItem("Two"), DSTreeRowItem("Three", items = listOf(DSTreeRowItem("Four")))),
                open = true,
            ),
            DSTreeRowItem("Twelve"),
        )

    private fun TreeState.titles() = shown(tree).map { it.item.title }

    @Test
    fun `the arrows open and close a branch and go in and out of it`() {
        val state = TreeState()
        assertEquals(listOf("One", "Two", "Three", "Twelve"), state.titles())
        val three = state.inward(state.shown(tree), 2)
        assertEquals("Three", three.item.title)
        assertEquals(listOf("One", "Two", "Three", "Four", "Twelve"), state.titles())
        assertEquals("Four", state.inward(state.shown(tree), 2).item.title)
        assertEquals("Three", state.outward(state.shown(tree), 3).item.title)
        assertEquals("Three", state.outward(state.shown(tree), 2).item.title)
        assertEquals(listOf("One", "Two", "Three", "Twelve"), state.titles())
        assertEquals("One", state.outward(state.shown(tree), 1).item.title)
    }

    @Test
    fun `the stop of the keyboard moves out of a branch that closes`() {
        val state = TreeState()
        val list = state.shown(tree)
        state.current = list[1].path
        state.set(list[0].path, false)
        assertEquals(list[0].path, state.current)
    }

    @Test
    fun `typing goes to the next title that starts so`() {
        val state = TreeState()
        val list = state.shown(tree)
        assertEquals("Two", state.type("t", list, 0, 1000).item.title)
        assertEquals("Three", state.type("h", list, 1, 1100).item.title)
        assertEquals("Twelve", state.type("t", list, 2, 5000).item.title)
        assertEquals("Two", state.type("t", list, 3, 9000).item.title)
    }

    // Reorderable List

    private fun drag(from: Int) = RowDrag(from, listOf(0f, 50f, 100f, 150f), listOf(50f, 50f, 50f, 50f), 0f)

    @Test
    fun `a row takes a place once it covers more than half of it`() {
        val drag = drag(1)
        assertFalse(drag.follow(20f))
        assertTrue(drag.follow(30f))
        assertEquals(2, drag.to)
        assertEquals(listOf(0f, 0f, -50f, 0f), (0..3).map(drag::shift))
        assertEquals(100f, drag.landing, 0f)
        assertTrue(drag.follow(-500f))
        assertEquals(0, drag.to)
        assertEquals(-50f, drag.by, 0f)
        assertEquals(50f, drag.shift(0), 0f)
    }

    @Test
    fun `a keyboard moves a row in the order it shows`() {
        assertEquals(listOf(1, 2, 0, 3), RowCarry(0, 2).order(4))
        assertEquals(listOf(3, 0, 1, 2), RowCarry(3, 0).order(4))
    }

    @Test
    fun `the page moves only towards what is hidden and faster nearer the edge`() {
        assertEquals(0f, edgeSpeed(10f, null, 500f, 64f), 0f)
        assertEquals(-0.5f, edgeSpeed(132f, 100f, 500f, 64f), 0.001f)
        assertEquals(1f, edgeSpeed(520f, 100f, 500f, 64f), 0f)
        assertEquals(0f, edgeSpeed(300f, 100f, 500f, 64f), 0f)
    }

    // Date and Time Picker

    @Test
    fun `days count as the calendar does`() {
        val calendar = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply { clear() }
        listOf(DSDay(1970, 1, 1), DSDay(2000, 2, 29), DSDay(2024, 12, 31), DSDay(2025, 6, 14), DSDay(1950, 3, 1)).forEach { day ->
            calendar.set(day.year, day.month - 1, day.day)
            assertEquals(calendar.timeInMillis, day.toMillis())
            assertEquals(day, day.toMillis().toDay())
        }
        calendar.set(2025, Calendar.JUNE, 14, 23, 59)
        assertEquals(DSDay(2025, 6, 14), calendar.timeInMillis.toDay())
        assertTrue(DSDay(2025, 6, 14) < DSDay(2025, 7, 1))
    }

    @Test
    fun `minutes land on the step and stay in the hour`() {
        assertEquals(listOf(0, 5, 55, 55), listOf(2, 3, 57, 59).map { it.onStep(5) })
        assertEquals(17, 17.onStep(1))
    }

    // Grid

    @Test
    fun `a grid has fewer columns when a word is wider than one`() {
        assertEquals(3, fittingColumns(3, 300, 0, 100))
        assertEquals(2, fittingColumns(3, 300, 0, 101))
        assertEquals(1, fittingColumns(2, 300, 10, 200))
    }

    @Test
    fun `an adaptive grid has the columns that fit, within its bounds`() {
        assertEquals(2, adaptiveColumns(width = 330, gap = 10, least = 160))
        assertEquals(1, adaptiveColumns(width = 329, gap = 10, least = 160))
        assertEquals("Never none", 1, adaptiveColumns(width = 100, gap = 10, least = 160))
        assertEquals(listOf(2, 3, 4), listOf(1, 3, 6).map { it.within(2, 4) })
        assertEquals(6, 6.within(null, null))
        assertEquals("The lower bound comes first", 3, 5.within(3, 2))
    }

    @Test
    fun `a bounded grid shares its width to the pixel, as a row of equal weights does`() {
        assertEquals(listOf(100, 100), sharedWidths(2, 210, 10))
        assertEquals("Half a pixel is rounded up and the first gives it back", listOf(100, 101), sharedWidths(2, 211, 10))
        assertEquals(listOf(101, 100, 100), sharedWidths(3, 321, 10))
        assertEquals(listOf(100, 101, 101), sharedWidths(3, 322, 10))
        (1..4).forEach { count -> (200..260).forEach { assertEquals(it, sharedWidths(count, it, 10).sum() + 10 * (count - 1)) } }
        assertEquals("No room", listOf(0, 0), sharedWidths(2, 5, 10))
    }

    // Bottom Fade

    @Test
    fun `a veil has its full strength half way down`() {
        assertEquals(listOf(0f to 0f, 0.5f to 0.7f, 1f to 0.7f), veil)
    }

    // Rendered Markdown

    private val samples = DSMarkdownSamples.parse(File("src/main/assets/design-system/samples/markdown.json").readText())

    @Test
    fun `every sample is a document this library knows`() {
        assertTrue("guide" in samples && "default" in samples)
        samples.forEach { (name, document) ->
            assertTrue(name, document.blocks.isNotEmpty())
            assertTrue(name, document.blocks.none { it is DSMarkdownBlock.Other })
        }
    }

    @Test
    fun `a block or an inline from a newer parser keeps its text`() {
        val text =
            """{ "blocks": [{ "type": "footnote", "text": "one" },
            { "type": "paragraph", "inlines": [{ "type": "math", "text": "x" }] }] }"""
        val document = DSMarkdownSamples.parse("""{ "new": { "markdown": "", "document": $text } }""").getValue("new")
        assertNull(document.direction)
        assertEquals("one", (document.blocks[0] as DSMarkdownBlock.Other).text)
        assertEquals("x", ((document.blocks[1] as DSMarkdownBlock.Paragraph).inlines[0] as DSMarkdownInline.Other).text)
    }

    @Test
    fun `a dial grows with the text, and gives way to fields where it has no room`() {
        assertEquals(1f, dialScale(room = 1.2f, text = 1f))
        assertEquals(0.97f, dialScale(room = 0.97f, text = 1f))
        assertEquals(1.5f, dialScale(room = 2f, text = 1.95f)!!, 0.001f)
        assertEquals(null, dialScale(room = 0.89f, text = 1f))
        assertEquals(null, dialScale(room = 1.4f, text = 2f))
    }
}
