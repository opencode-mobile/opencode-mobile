package dev.opencode.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** A number keeps to its line when the room for it changes while it shows. */
class NumberWidthTest {
    @get:Rule
    val rule = createComposeRule()

    private val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("wise")
    private var room by mutableStateOf(402.dp)

    private fun drawn(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    /** What is wrong with the lines of [text], or null. [number] stands on one line of it, inside its room. */
    private fun fault(
        text: String,
        number: String,
    ): String? {
        val layout = drawn(text)
        val words = layout.layoutInput.text.text
        val from = words.indexOf(number.first())
        val lines = (0 until layout.lineCount).map { words.substring(layout.getLineStart(it), layout.getLineEnd(it)) }
        val whole = layout.getLineForOffset(from) == layout.getLineForOffset(words.indexOfLast { it == number.last() })
        val widest = (0 until layout.lineCount).maxOf { layout.getLineRight(it) - layout.getLineLeft(it) }
        val most = layout.layoutInput.constraints.maxWidth
        return "$lines, $widest in $most".takeIf { !whole || widest > most + 1 }
    }

    private fun show() {
        rule.setContent {
            DSTheme(style) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    Box {
                        Column(Modifier.width(room)) {
                            DSText(AMOUNT, role = DSTextRole.displayLarge)
                            DSListItem("Rent", trailing = DSListItemTrailing.value, trailingValue = VALUE, onClick = {})
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
    }

    @Test
    fun aNumberFitsInTheFirstFrameOfEveryNewWidth() {
        show()
        val faults = mutableListOf<String>()
        val widths: List<Dp> = listOf(402, 320, 402, 860, 320, 260, 320, 402).map { it.dp }
        widths.forEach { width ->
            rule.runOnUiThread { room = width }
            repeat(FRAMES) { frame ->
                rule.mainClock.advanceTimeByFrame()
                listOf(AMOUNT, VALUE).forEach { text -> fault(text, text)?.let { faults += "$width, frame $frame: $it" } }
            }
        }
        assertEquals(emptyList<String>(), faults)
    }

    /** At this width the amount does not fit even at 100% text, and breaks like a long word. */
    @Test
    fun oneThatHasToBreakIsDrawnTheSameFromTheFirstFrame() {
        show()
        rule.runOnUiThread { room = 200.dp }
        val lines =
            (1..FRAMES).map {
                rule.mainClock.advanceTimeByFrame()
                val layout = drawn(AMOUNT)
                (0 until layout.lineCount).map { layout.getLineEnd(it) }
            }
        assertEquals("frames that differ: $lines", 1, lines.toSet().size)
        assertEquals("lines", 2, lines.first().size)
    }

    /** With its unit it needs more than this width, so the unit goes to a line of its own, which is written into the text. */
    @Test
    fun oneThatPartsFromItsUnitIsDrawnRightInTheFirstFrame() {
        rule.setContent { DSTheme(style) { Box { Column(Modifier.width(room)) { DSText(WITH_UNIT, role = DSTextRole.displayLarge) } } } }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        for (width in listOf(150.dp, 402.dp, 150.dp)) {
            rule.runOnUiThread { room = width }
            val frames =
                (1..FRAMES).map {
                    rule.mainClock.advanceTimeByFrame()
                    val map = rule.onNodeWithText(WITH_UNIT).captureToImage().toPixelMap()
                    map.height to map.buffer.contentHashCode()
                }
            assertEquals("pictures at $width: $frames", 1, frames.toSet().size)
        }
    }

    private companion object {
        const val WITH_UNIT = "12,345.67 EUR"
        const val AMOUNT = "12,345.67"
        const val VALUE = "-4,820.55"
        const val FRAMES = 3
    }
}
