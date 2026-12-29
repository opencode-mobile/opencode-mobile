package dev.opencode.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.data.DSMarkdownBlock
import dev.opencode.designsystem.components.data.DSMarkdownDocument
import dev.opencode.designsystem.components.data.DSMarkdownInline
import dev.opencode.designsystem.components.data.DSRenderedMarkdown
import dev.opencode.designsystem.components.data.LocalDSOnBubble
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Code in a sentence has `xs` of room inside its shape, and beside the shape the words are as far away as from any other word. */
class CodeRoomTest {
    @get:Rule
    val rule = createComposeRule()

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
            DSTheme(style) {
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

    private companion object {
        const val DARK = 0.4f
        const val NEAR = 0.6f
        const val SIDE_OF_H = 1.33f
    }
}
