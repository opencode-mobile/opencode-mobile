package dev.opencode.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.data.DSMarkdownBlock
import dev.opencode.designsystem.components.data.DSMarkdownDocument
import dev.opencode.designsystem.components.data.DSMarkdownInline
import dev.opencode.designsystem.components.data.DSRenderedMarkdown
import dev.opencode.designsystem.components.data.LocalDSOnBubble
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Code in a sentence has `xs` of room inside its shape, and beside the shape the words are as far away as from any other word. */
class CodeRoomTest {
    @get:Rule
    val rule = createComposeRule()

    /** A finger selects here, and a phone that was last used with keys starts a test as such. */
    @Before
    fun touch() = InstrumentationRegistry.getInstrumentation().setInTouchMode(true)

    private var code by mutableStateOf<DSMarkdownInline>(DSMarkdownInline.Text("HH"))
    private var own by mutableStateOf<Color?>(null)

    private fun map(
        part: DSMarkdownInline,
        ink: Color? = null,
    ): PixelMap {
        code = part
        own = ink
        rule.waitForIdle()
        return rule.onNodeWithTag("page").captureToImage().toPixelMap()
    }

    private val density =
        InstrumentationRegistry
            .getInstrumentation()
            .targetContext.resources.displayMetrics.density

    private fun show() {
        val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")
        rule.setContent {
            DSTheme(style, dark = false) {
                CompositionLocalProvider(LocalDSOnBubble provides own) {
                    Box(Modifier.background(Color.White).testTag("page")) {
                        val line = listOf(DSMarkdownInline.Text("HH "), code, DSMarkdownInline.Text(" HH"))
                        DSRenderedMarkdown(
                            DSMarkdownDocument(listOf(DSMarkdownBlock.Paragraph(line))),
                            "Image",
                            "Copy",
                            "Copied",
                            "Table",
                            onLink = {},
                        )
                    }
                }
            }
        }
    }

    /** The first word, the shape or the code, the last word, and the gaps between them, in units of the interface. */
    private fun PixelMap.gaps(shape: Boolean): Pair<Float, Float> {
        val white = this[width - 1, 0]
        val ink = { it: Color -> it.luminance() < DARK }
        if (!shape) {
            val columns = (0 until width).filter { ink(this[it, height / 2]) }
            val gaps = columns.zipWithNext { a, b -> b - a - 1 }.sortedDescending()
            // The two gaps between the words are the widest.
            return gaps[0] / density to gaps[1] / density
        }
        val box = (0 until width).filter { this[it, height / 2] != white && !ink(this[it, height / 2]) }
        val filled = box.zipWithNext().filter { (a, b) -> b == a + 1 }.map { it.first }
        val start = filled.first { x -> (x..x + 3).all { this[it, height / 2] == this[x, height / 2] } }
        val end = filled.last { x -> (x - 3..x).all { this[it, height / 2] == this[x, height / 2] } } + 1
        val before = (0 until start).last { ink(this[it, height / 2]) }
        val after = (end until width).first { ink(this[it, height / 2]) }
        return (start - before - 1) / density to (after - end - 1) / density
    }

    @Test
    fun theWordsBesideCodeAreAsFarAwayAsFromAnyWord() {
        show()
        val word = map(DSMarkdownInline.Text("HH")).gaps(shape = false)
        val shape = map(DSMarkdownInline.Code("HH")).gaps(shape = true)
        // An H keeps some room at its sides, and a shape does not.
        assertEquals("before, from $word", word.first - SIDE_OF_H, shape.first, NEAR)
        assertEquals("after, from $word", word.second - SIDE_OF_H, shape.second, NEAR)
        assertEquals("both sides", shape.first, shape.second, 0.5f)
    }

    @Test
    fun codeHasTheSameRoomAtBothEnds() {
        show()
        val map = map(DSMarkdownInline.Code("HH"))
        val row = map.height / 2
        val white = map[map.width - 1, 0]
        val fill =
            (0 until map.width)
                .map { map[it, row] }
                .filter { it != white && it.luminance() > DARK }
                .groupingBy { it }
                .eachCount()
        val shape = fill.maxBy { it.value }.key
        val start = (0 until map.width).first { map[it, row] == shape && map[it + 2, row] == shape }
        val end = (0 until map.width).last { map[it, row] == shape && map[it - 2, row] == shape }
        val letters = (start..end).filter { map[it, row].luminance() < DARK }
        val first = (letters.first() - start) / density
        val last = (end - letters.last()) / density
        assertEquals("room at both ends", first, last, 0.6f)
        assertEquals("xs and what the letter keeps", 4.8f, first, 1.2f)
    }

    @Test
    fun codeWithoutAShapeTakesNoRoom() {
        show()
        val word = map(DSMarkdownInline.Text("HH"), Color.Black).gaps(shape = false)
        val plain = map(DSMarkdownInline.Code("HH"), Color.Black).gaps(shape = false)
        assertEquals("before", word.first, plain.first, 1f)
        assertEquals("after", word.second, plain.second, 1f)
    }

    private var wide by mutableStateOf(200)
    private var line by mutableStateOf<List<DSMarkdownInline>>(emptyList())

    private val clips = mutableListOf<String>()
    private val clipboard =
        object : Clipboard {
            override val nativeClipboard get() = error("not asked for")

            override suspend fun getClipEntry(): ClipEntry? = null

            override suspend fun setClipEntry(clipEntry: ClipEntry?) {
                clipEntry?.let {
                    clips +=
                        it.clipData
                            .getItemAt(0)
                            .text
                            .toString()
                }
            }
        }

    /** [line] in a column [wide], with [MARGIN] on both sides of it. */
    private fun showColumn() {
        val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")
        rule.setContent {
            DSTheme(style, dark = false) {
                CompositionLocalProvider(LocalClipboard provides clipboard) {
                    Box(Modifier.background(Color.White).testTag("page").padding(MARGIN.dp)) {
                        Box(Modifier.width(wide.dp)) {
                            DSRenderedMarkdown(
                                DSMarkdownDocument(listOf(DSMarkdownBlock.Paragraph(line))),
                                "Image",
                                "Copy",
                                "Copied",
                                "Table",
                                onLink = {},
                            )
                        }
                    }
                }
            }
        }
    }

    private fun column(
        width: Int,
        vararg parts: DSMarkdownInline,
    ): PixelMap {
        wide = width
        line = parts.toList()
        rule.waitForIdle()
        return rule.onNodeWithTag("page").captureToImage().toPixelMap()
    }

    /** The columns of the picture in which anything is drawn, in units from the edge of the text. */
    private fun PixelMap.drawn(): Pair<Float, Float> {
        val white = this[0, 0]
        val columns = (0 until width).filter { x -> (0 until height).any { this[x, it] != white } }
        return columns.first() / density - MARGIN to (columns.last() + 1) / density - MARGIN
    }

    @Test
    fun codeThatStartsAParagraphStandsOnTheEdgeOfTheText() {
        showColumn()
        val map = column(200, DSMarkdownInline.Code("HH"), DSMarkdownInline.Text(" HH"))
        assertEquals("where the shape starts", 0f, map.drawn().first, 0.6f)
        val row = map.height / 2
        val letter = (0 until map.width).first { map[it, row].luminance() < DARK } / density - MARGIN
        assertEquals("where the letters start", 4.8f, letter, 1.2f)
    }

    /** All widths in one picture, small enough for the screen to hold them. */
    @Test
    fun theShapeNeverLeavesTheColumn() {
        val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")
        val words = listOf(DSMarkdownInline.Text("HHH HH "), DSMarkdownInline.Code("GroupWalk"), DSMarkdownInline.Text(" HHH"))
        // At some of these widths the code starts a line, at some it ends one, and at the smallest it breaks inside.
        val widths = (40..200 step 4).toList()
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                DSTheme(style, dark = false) {
                    FlowRow(Modifier.fillMaxWidth().background(Color.White).testTag("page")) {
                        widths.forEach { width ->
                            Box(Modifier.testTag("$width").padding(MARGIN.dp).width(width.dp)) {
                                DSRenderedMarkdown(
                                    DSMarkdownDocument(listOf(DSMarkdownBlock.Paragraph(words))),
                                    "Image",
                                    "Copy",
                                    "Copied",
                                    "Table",
                                    onLink = {},
                                )
                            }
                        }
                    }
                }
            }
        }
        val page = rule.onNodeWithTag("page").captureToImage().toPixelMap()
        val origin = rule.onNodeWithTag("page").fetchSemanticsNode().boundsInRoot
        assertEquals("all of the page is in the picture", origin.height, page.height.toFloat(), 1f)
        for (width in widths) {
            val cell = rule.onNodeWithTag("$width").fetchSemanticsNode().boundsInRoot
            val left = (cell.left - origin.left).toInt()
            val rows = (cell.top - origin.top).toInt() until (cell.bottom - origin.top).toInt()
            val white = page[left, rows.first]
            val drawn = (0 until width + 2 * MARGIN).filter { x -> rows.any { page[left + x, it] != white } }
            assertTrue("it starts at ${drawn.first() - MARGIN} in $width", drawn.first() >= MARGIN)
            assertTrue("it ends at ${drawn.last() + 1 - MARGIN} in $width", drawn.last() < MARGIN + width)
        }
    }

    @Test
    fun theRoomIsNotRead() {
        showColumn()
        val link = DSMarkdownInline.Link("https://example.com", listOf(DSMarkdownInline.Code("b"), DSMarkdownInline.Text(" c")))
        column(200, DSMarkdownInline.Code("a"), DSMarkdownInline.Text(" or "), link, DSMarkdownInline.Text(" d"))
        val read =
            rule
                .onNodeWithText("a or b c d")
                .fetchSemanticsNode()
                .config[SemanticsProperties.Text]
                .single()
        assertEquals("a or b c d", read.text)
        // The link is still one for a screen reader.
        assertEquals(listOf("b c"), read.getLinkAnnotations(0, read.length).map { read.text.substring(it.start, it.end) })
    }

    @Test
    fun theRoomIsNotCopied() {
        showColumn()
        column(200, DSMarkdownInline.Code("HH"), DSMarkdownInline.Text(" or "), DSMarkdownInline.Code("GG"))
        val words = rule.onNodeWithText("HH or GG")
        words.performTouchInput {
            down(Offset(8f * density, height / 2f))
            advanceEventTime(1000)
            moveTo(Offset(20f * density, height / 2f))
            moveTo(Offset(width - 1f, height / 2f))
            up()
        }
        rule.waitForIdle()
        words.performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.C) } }
        rule.waitForIdle()
        assertEquals(setOf("HH or GG"), clips.toSet())
    }

    private companion object {
        const val MARGIN = 20
        const val DARK = 0.4f
        const val NEAR = 0.6f
        const val SIDE_OF_H = 1.33f
    }
}
