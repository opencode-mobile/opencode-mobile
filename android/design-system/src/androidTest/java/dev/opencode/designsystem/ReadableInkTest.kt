package dev.opencode.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.inputs.DSDateAndTimePicker
import dev.opencode.designsystem.components.inputs.DSDateAndTimePickerKind
import dev.opencode.designsystem.components.inputs.DSDay
import dev.opencode.designsystem.components.inputs.DSTextInput
import dev.opencode.designsystem.components.navigation.DSTabBar
import dev.opencode.designsystem.components.navigation.DSTabBarItem
import dev.opencode.designsystem.components.navigation.DSTabBarLabels
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSSurfaceLevel
import dev.opencode.designsystem.draw.contrast
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.WithSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

/** Words and marks as they are drawn, against what is drawn behind them. */
class ReadableInkTest {
    @get:Rule
    val rule = createComposeRule()

    private val library = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext)

    private fun SemanticsNodeInteraction.pixels(): PixelMap = captureToImage().toPixelMap()

    private fun PixelMap.colors(
        across: IntRange = 0 until width,
        down: IntRange = 0 until height,
    ): List<Color> = across.flatMap { x -> down.map { this[x, it] } }

    private fun List<Color>.ground(): Color = groupingBy { it }.eachCount().maxBy { it.value }.key

    /** How well the strongest pixel of what is drawn here can be told from what most of it is. */
    private fun List<Color>.ink(ground: Color = ground()): Float = maxOf { contrast(it, ground) }

    @Test
    fun aPlaceholderCanBeReadOnARaisedSurface() {
        rule.setContent {
            DSTheme(library.style("linear"), dark = true) {
                DSSurface(level = DSSurfaceLevel.raised) {
                    Box(Modifier.width(240.dp).testTag("field")) { DSTextInput("", {}, placeholder = "HHHH", accessibilityLabel = "Name") }
                }
            }
        }
        val map = rule.onNodeWithTag("field").pixels()
        // Inside the line of the field.
        val drawn = map.colors(map.width / 50 until map.width / 2, map.height / 4 until map.height * 3 / 4)
        assertTrue("${drawn.ink()}", drawn.ink() >= 4.5f)
    }

    private val now = LocalDate.now()
    private val today = DSDay(now.year, now.monthValue, now.dayOfMonth)

    /** The middle of the month holds any today and two days round it. */
    private fun day(plus: Long): DSDay = now.plusDays(plus).let { DSDay(it.year, it.monthValue, it.dayOfMonth) }

    @Test
    fun todayAndTheYearCanBeRead() {
        var look by mutableStateOf("wise" to false)
        var kind by mutableStateOf(DSDateAndTimePickerKind.date)
        var from by mutableStateOf<DSDay?>(null)
        var to by mutableStateOf<DSDay?>(null)
        rule.setContent {
            key(look, kind, from, to) {
                DSTheme(library.style(look.first), themeId = if (look.first == "hex") "indigo" else "everyday", dark = look.second) {
                    Box(Modifier.background(DSTheme.colors.surface).testTag("page")) {
                        DSDateAndTimePicker("Day", {}, Modifier.width(360.dp), kind = kind, value = from, end = to, today = today)
                    }
                }
            }
        }

        fun todays() =
            rule
                .onAllNodes(hasText("Today", substring = true) and hasAnyAncestor(hasTestTag("page")) and hasClickAction())
                .onFirst()
                .also { runCatching { it.performScrollTo() } }

        for (each in listOf("wise" to false, "hex" to true)) {
            look = each
            for (state in listOf("unselected", "selected", "in a range")) {
                kind = if (state == "in a range") DSDateAndTimePickerKind.range else DSDateAndTimePickerKind.date
                from =
                    if (state == "selected") {
                        today
                    } else if (state == "in a range") {
                        day(-1)
                    } else {
                        null
                    }
                to = if (state == "in a range") day(1) else null
                rule.waitForIdle()
                val map = todays().pixels()
                val middle = map.colors(map.width / 3 until map.width * 2 / 3, map.height / 3 until map.height * 2 / 3)
                assertTrue("the number, $each, $state: ${middle.ink()}", middle.ink() >= 4.5f)
                if (state == "selected") continue
                // The outline crosses the middle of the row at the start of the day.
                val edge = map.colors(0 until map.width / 4, map.height / 2 - 1..map.height / 2 + 1)
                assertTrue("the outline, $each, $state: ${edge.ink(middle.ground())}", edge.ink(middle.ground()) >= 3f)
            }
            kind = DSDateAndTimePickerKind.date
            to = null
            // Another year is shown, and this one is only the current one.
            from = DSDay(now.year - 1, 6, 14)
            rule.waitForIdle()
            rule
                .onAllNodes(hasText("${now.year - 1}", substring = true) and hasClickAction())
                .onFirst()
                .performSemanticsAction(SemanticsActions.OnClick)
            rule.waitForIdle()
            val map = rule.onAllNodes(hasText("${now.year}", substring = true) and hasClickAction()).onFirst().pixels()
            val middle = map.colors(map.width / 4 until map.width * 3 / 4, map.height / 4 until map.height * 3 / 4)
            assertTrue("the current year, $each: ${middle.ink()}", middle.ink() >= 4.5f)
        }
    }

    @Test
    fun aTabWithoutALabelHasALineOnGlass() {
        var backing by mutableStateOf(Color.White)
        var labels by mutableStateOf(DSTabBarLabels.none)
        var glyph by mutableStateOf(DSGlyph.menu)
        var material by mutableStateOf("glass")
        var indicator by mutableStateOf("none")
        rule.setContent {
            DSTheme(library.style("opencode"), dark = true) {
                WithSettings("tabBar", mapOf("material" to material, "indicator" to indicator, "container" to "floating")) {
                    Box(
                        Modifier
                            .width(360.dp)
                            .background(backing)
                            .padding(8.dp)
                            .testTag("page"),
                    ) {
                        DSTabBar(listOf(DSTabBarItem(glyph, "One"), DSTabBarItem(DSGlyph.home, "Two")), 0, {}, labels = labels)
                    }
                }
            }
        }

        /** The longest run of the colour that is most seen under the glyph, in units, and its contrast to what is round it. */
        fun line(): Pair<Float, Float> {
            rule.waitForIdle()
            val density = rule.density.density
            val item =
                rule
                    .onNode(
                        hasClickAction() and
                            androidx.compose.ui.test
                                .isSelected(),
                    ).pixels()
            val glyphFoot =
                item.height / 2 +
                    (
                        library
                            .style("opencode")
                            .size.iconMd.value / 2 * density
                    ).toInt()
            val rows = glyphFoot..(glyphFoot + (6 * density).toInt()).coerceAtMost(item.height - 1)
            val wash = item[item.width / 4, item.height / 2]
            val row = rows.maxBy { y -> (0 until item.width).count { contrast(item[it, y], wash) >= 3f } }
            val marked = (0 until item.width).filter { contrast(item[it, row], wash) >= 3f }
            if (marked.isEmpty()) return 0f to 1f
            assertEquals("in the middle", item.width / 2f, (marked.first() + marked.last()) / 2f, 1.5f)
            return marked.size / density to contrast(item[item.width / 2, row], wash)
        }
        val wide =
            library
                .style("opencode")
                .size.iconSm.value
        for (behind in listOf(Color.White, Color.Black)) {
            backing = behind
            for (shape in listOf("none", "pill")) {
                indicator = shape
                val (width, ink) = line()
                assertEquals("on $behind, $shape", wide, width, 2.5f)
                assertTrue("$ink on $behind, $shape", ink >= 3f)
            }
            indicator = "none"
        }
        // Not where something else says it.
        glyph = DSGlyph.home
        assertEquals("a solid glyph", 0f, line().first, 0f)
        glyph = DSGlyph.menu
        material = "solid"
        assertEquals("no glass", 0f, line().first, 0f)
        material = "glass"
        indicator = "bar"
        assertEquals("a bar", 0f, line().first, 0f)
    }
}
