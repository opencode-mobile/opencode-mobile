package dev.opencode.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.actions.BarLabels
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.navigation.DSTopBarSize
import dev.opencode.designsystem.components.navigation.TopBarRow
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

/** `titleContent` and `titleOpen` of a Top Bar: the cases every platform shares, and the whole bar in every style. */
class TopBarTitleTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val library = DSLibrary.load(context)

    private fun bounds(tag: String): Rect = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    /** Where [inside] starts in [around], from the side a reader starts at. */
    private fun startOf(
        inside: Rect,
        around: Rect,
        direction: LayoutDirection,
    ) = (if (direction == LayoutDirection.Ltr) inside.left - around.left else around.right - inside.right) / DENSITY

    @Composable
    private fun Page(
        style: String,
        direction: LayoutDirection,
        content: @Composable () -> Unit,
    ) = DSTheme(library.style(style)) {
        CompositionLocalProvider(LocalDensity provides Density(DENSITY, 1f), LocalLayoutDirection provides direction) {
            Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)) { content() }
        }
    }

    @Test
    fun theRowPutsItWhereTheSharedCasesSay() {
        val samples =
            Json
                .parseToJsonElement(
                    context.assets
                        .open("design-system/samples/topBar.json")
                        .bufferedReader()
                        .use { it.readText() },
                ).jsonObject
        val defaults = samples.getValue("defaults").jsonObject
        val cases =
            samples.getValue("cases").jsonArray.map { JsonObject(defaults + it.jsonObject) }.flatMap { case ->
                LayoutDirection.entries.flatMap { direction -> listOf(false, true).map { cuts -> Triple(case, direction, cuts) } }
            }
        var shown by mutableStateOf(cases.first())
        rule.setContent {
            key(shown) {
                val (case, direction, cuts) = shown

                fun of(name: String) = case.number(name).dp
                val content = case.getValue("content").jsonObject
                Page("opencode", direction) {
                    Box(Modifier.testTag("row").width(of("width"))) {
                        TopBarRow(
                            centered = case.word("align") == "center",
                            pageEdge = 0.dp,
                            minHeight = of("least"),
                            cuts = cuts,
                            // A bar with a content is never fixed: `aFixedRowGrowsWithIt`.
                            fixed = false,
                            labels = BarLabels(),
                            titleRoom = null,
                            titleFills = false,
                            gap = 0.dp,
                            leading = { Spacer(Modifier.size(of("start"), of("sides"))) },
                            title = {
                                Box(Modifier.testTag("content").size(content.number("width").dp, content.number("height").dp)) {
                                    content["shown"]?.let { Spacer(Modifier.requiredHeight(it.jsonPrimitive.float.dp)) }
                                }
                            },
                            actions = { Spacer(Modifier.size(of("end"), of("sides"))) },
                        )
                    }
                }
            }
        }
        val wrong = mutableListOf<String>()
        for (next in cases) {
            rule.runOnIdle { shown = next }
            rule.waitForIdle()
            val (case, direction) = next
            val row = bounds("row")
            val content = bounds("content")
            val asked = case.getValue("content").jsonObject
            val want =
                listOf(
                    case.number("x"),
                    minOf(asked.number("width"), case.number("room")),
                    asked.number("height"),
                    (case.number("row") - asked.number("height")) / 2,
                    case.number("row"),
                )
            val got =
                listOf(
                    startOf(content, row, direction),
                    content.width / DENSITY,
                    content.height / DENSITY,
                    (content.top - row.top) / DENSITY,
                    row.height / DENSITY,
                )
            if (want.zip(got).any { (a, b) -> abs(a - b) > NEAR }) wrong += "${case.word("name")}, $direction, cuts ${next.third}: $got, not $want"
        }
        assertEquals("", wrong.joinToString("\n"))
        assertEquals(40, cases.size)
    }

    private data class Bar(
        val style: String,
        val direction: LayoutDirection,
        val leading: DSTopBarLeading,
    )

    private val bars =
        library.styles.map { it.id }.flatMap { style ->
            LayoutDirection.entries.flatMap { direction ->
                listOf(DSTopBarLeading.none, DSTopBarLeading.back).map { Bar(style, direction, it) }
            }
        }

    @Test
    fun itStartsWhereATitleDoesInEveryStyle() {
        var bar by mutableStateOf(bars.first())
        rule.setContent {
            key(bar) {
                Page(bar.style, bar.direction) {
                    Column(Modifier.width(360.dp)) {
                        Box(Modifier.testTag("titled")) { Shown(bar.leading, title = "Trip") }
                        Box(Modifier.testTag("own")) { Shown(bar.leading) { Spacer(Modifier.testTag("content").size(20.dp)) } }
                        Box(Modifier.testTag("tall")) { Shown(bar.leading) { Spacer(Modifier.testTag("high").size(20.dp, 96.dp)) } }
                        Box(Modifier.testTag("empty")) { Shown(bar.leading) { Spacer(Modifier.size(20.dp, 0.dp)) } }
                    }
                }
            }
        }
        val wrong = mutableListOf<String>()
        for (next in bars) {
            rule.runOnIdle { bar = next }
            rule.waitForIdle()
            val title = rule.onNodeWithText("Trip", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val want = startOf(title, bounds("titled"), next.direction)
            val got = startOf(bounds("content"), bounds("own"), next.direction)
            if (abs(want - got) > NEAR) wrong += "$next: it starts at $got, a title at $want"
            if (abs(bounds("titled").height - bounds("own").height) > NEAR * DENSITY) wrong += "$next: the bar is not as tall as with a title"
            val grown = (bounds("tall").height - bounds("high").height) / DENSITY
            if (abs(bounds("high").height / DENSITY - 96) > NEAR || grown < 0) wrong += "$next: the row does not grow with it"
        }
        assertEquals("", wrong.joinToString("\n"))
        assertEquals(library.styles.size * 4, bars.size)
    }

    @Composable
    private fun Shown(
        leading: DSTopBarLeading,
        title: String? = null,
        content: (@Composable () -> Unit)? = null,
    ) = DSTopBar(
        title = title,
        leading = leading,
        leadingLabel = "Back",
        actions = listOf(DSBarAction(DSGlyph.share, "Share") {}),
        titleContent = content,
        windowInsets = WindowInsets(0, 0, 0, 0),
    )

    @Test
    fun aFixedRowGrowsWithIt() {
        val fixed = openCodeOver(context, """{ "components": { "topBar": { "rowHeight": "fixed" } } }""")
        rule.setContent {
            DSTheme(fixed) {
                Box(Modifier.testTag("bar").width(360.dp)) { Shown(DSTopBarLeading.none) { Spacer(Modifier.testTag("high").size(20.dp, 96.dp)) } }
            }
        }
        assertTrue(bounds("bar").height >= bounds("high").height)
        assertEquals(bounds("bar").center.y, bounds("high").center.y, 2f)
    }

    @Test
    fun theBarAddsNothingToWhatIsHeard() {
        var size by mutableStateOf(DSTopBarSize.regular)
        var searches by mutableStateOf(false)
        rule.setContent {
            DSTheme(library.style("opencode")) {
                DSTopBar(
                    title = "Trip",
                    modifier = Modifier.testTag("bar"),
                    subtitle = "Three stops",
                    size = size,
                    search = if (searches) ({ Spacer(Modifier.testTag("search").size(40.dp)) }) else null,
                    titleAction = {},
                    titleOpen = true,
                    accessibilityLabel = "Said",
                    titleContent = { Spacer(Modifier.testTag("content").size(20.dp)) },
                )
            }
        }

        fun count(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size
        var node = rule.onNodeWithTag("content", useUnmergedTree = true).fetchSemanticsNode()
        assertEquals("only its own tag", listOf("TestTag"), node.config.map { it.key.name })
        while (true) {
            node = node.parent ?: break
            assertNull(node.config.getOrNull(SemanticsProperties.Heading))
            assertNull(node.config.getOrNull(SemanticsActions.OnClick))
            assertNull(node.config.getOrNull(SemanticsProperties.ContentDescription))
        }
        assertEquals("no title beside it", 0, rule.onAllNodesWithText("Trip", useUnmergedTree = true).fetchSemanticsNodes().size)
        size = DSTopBarSize.large
        rule.waitForIdle()
        assertEquals("not in a large bar", 0, count("content"))
        size = DSTopBarSize.regular
        searches = true
        rule.waitForIdle()
        assertEquals("a search wins", listOf(0, 1), listOf(count("content"), count("search")))
    }

    @Test
    fun aTitleSaysWhetherWhatItOpensIsOpenAndItsMarkTurns() {
        var open by mutableStateOf<Boolean?>(null)
        var pressed = 0
        rule.setContent {
            DSTheme(library.style("opencode")) {
                Box(Modifier.testTag("bar").width(200.dp)) {
                    DSTopBar("Trip", titleAction = { pressed++ }, titleOpen = open, windowInsets = WindowInsets(0, 0, 0, 0))
                }
            }
        }
        val said = mutableListOf<List<Boolean>>()
        val points = mutableListOf<Boolean>()
        for (next in listOf(null, false, true)) {
            rule.runOnIdle { open = next }
            rule.waitForIdle()
            val config = rule.onNodeWithText("Trip").fetchSemanticsNode().config
            val expand = config.getOrNull(SemanticsActions.Expand)
            val collapse = config.getOrNull(SemanticsActions.Collapse)
            said += listOf(expand != null, collapse != null)
            rule.runOnIdle { (expand ?: collapse)?.action?.invoke() }
            points += pointsDown()
        }
        assertEquals(listOf(listOf(false, false), listOf(true, false), listOf(false, true)), said)
        assertEquals(listOf(true, true, false), points)
        assertEquals(2, pressed)
    }

    /** Whether the mark after the title is widest at its top. */
    private fun pointsDown(): Boolean {
        val bar = bounds("bar")
        val words = rule.onNodeWithText("Trip", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val pixels = rule.onNodeWithTag("bar").captureToImage().toPixelMap()
        val ground = pixels[pixels.width - 2, pixels.height / 2]
        val from = (words.right - bar.left).toInt() + 1
        val rows = (words.top - bar.top).toInt() until (words.bottom - bar.top).toInt()
        val drawn = rows.map { y -> (from until pixels.width).filter { pixels[it, y] differs ground } }.filter { it.isNotEmpty() }
        assertFalse("no mark", drawn.isEmpty())
        val quarter = drawn.size / 4

        fun span(part: List<List<Int>>) = part.maxOf { it.last() - it.first() }
        return span(drawn.take(quarter + 1)) > span(drawn.takeLast(quarter + 1))
    }

    private infix fun Color.differs(other: Color) = abs(red - other.red) + abs(green - other.green) + abs(blue - other.blue) > 0.2f

    private fun JsonObject.number(name: String) = getValue(name).jsonPrimitive.float

    private fun JsonObject.word(name: String) = getValue(name).jsonPrimitive.content

    private companion object {
        const val DENSITY = 2f

        /** A pixel. */
        const val NEAR = 0.5f
    }
}
