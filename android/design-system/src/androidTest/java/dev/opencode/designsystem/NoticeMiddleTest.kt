package dev.opencode.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.feedback.DSInlineNotice
import dev.opencode.designsystem.components.feedback.DSInlineNoticeEmphasis
import dev.opencode.designsystem.components.feedback.DSInlineNoticeTone
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

/** The picture of a notice without a title and the first line of its words share one middle, in every style. */
class NoticeMiddleTest {
    @get:Rule
    val rule = createComposeRule()

    private val library = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext)

    private val action: @Composable () -> Unit = { Spacer(Modifier.size(40.dp, 24.dp)) }

    private data class Case(
        val style: String,
        val lines: Int,
        val button: Boolean,
        val emphasis: DSInlineNoticeEmphasis,
        val textSize: Float,
    )

    @Test
    fun thePictureAndTheFirstLineShareOneMiddle() {
        val cases =
            library.styles.map { it.id }.flatMap { style ->
                listOf(1, 3).flatMap { lines ->
                    listOf(false, true).flatMap { button ->
                        listOf(DSInlineNoticeEmphasis.plain, DSInlineNoticeEmphasis.soft).flatMap { emphasis ->
                            listOf(1f, 2f).map { Case(style, lines, button, emphasis, it) }
                        }
                    }
                }
            }
        var case by mutableStateOf(cases.first())
        rule.setContent {
            key(case) {
                DSTheme(library.style(case.style).withSettings(mapOf("inlineNotice" to mapOf("accent" to "icon")))) {
                    CompositionLocalProvider(LocalDensity provides Density(DENSITY, case.textSize)) {
                        // Room around it: the picture may be taller than the words.
                        Box(Modifier.testTag("around").width(360.dp).padding(16.dp)) {
                            DSInlineNotice(
                                title = null,
                                modifier = Modifier.testTag("notice"),
                                body = words(case.lines),
                                tone = DSInlineNoticeTone.danger,
                                emphasis = case.emphasis,
                                actionContent = if (case.button) action else null,
                            )
                        }
                    }
                }
            }
        }
        val wrong = mutableListOf<String>()
        var checked = 0
        for (next in cases) {
            rule.runOnIdle { case = next }
            rule.waitForIdle()
            val (picture, line, plate) = middles(next)
            if (abs(picture - line) > NEAR) wrong += "$next: the picture at $picture, the line at $line"
            val alone = next.lines == 1 && !next.button
            if (alone && abs(plate - line) > NEAR) wrong += "$next: the plate at $plate, the line at $line"
            checked++
        }
        assertEquals("", wrong.joinToString("\n"))
        assertEquals(library.styles.size * 16, checked)
    }

    /** From the top of the box around the notice, in units: the middles of the picture as drawn, of the first line, and of the notice. */
    private fun middles(case: Case): Triple<Float, Float, Float> {
        val around = rule.onNodeWithTag("around").fetchSemanticsNode().boundsInRoot
        val notice = rule.onNodeWithTag("notice").fetchSemanticsNode().boundsInRoot
        val text = rule.onNodeWithText(words(case.lines), useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        rule.runOnIdle { text.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results) }
        val laidOut = results.single()
        assertEquals("$case", case.lines, laidOut.lineCount)
        val line = text.boundsInRoot.top + (laidOut.getLineTop(0) + laidOut.getLineBottom(0)) / 2

        val pixels = rule.onNodeWithTag("around").captureToImage().toPixelMap()
        // The picture is 20 wide and 12 from the words.
        val end = (text.boundsInRoot.left - around.left).toInt() - (11 * DENSITY).toInt()
        val columns = end - (22 * DENSITY).toInt() until end
        val edge = (2 * DENSITY).toInt()
        val rows =
            if (case.emphasis == DSInlineNoticeEmphasis.plain) {
                0 until pixels.height
            } else {
                (notice.top - around.top).toInt() + edge until (notice.bottom - around.top).toInt() - edge
            }
        val ground = pixels[end + (5 * DENSITY).toInt(), ((notice.top + notice.bottom) / 2 - around.top).toInt()]
        val drawn = rows.filter { y -> columns.any { x -> pixels[x, y] differs ground } }
        val picture = (drawn.first() + drawn.last() + 1) / 2f
        return Triple(picture / DENSITY, (line - around.top) / DENSITY, ((notice.top + notice.bottom) / 2 - around.top) / DENSITY)
    }

    private infix fun Color.differs(other: Color) = abs(red - other.red) + abs(green - other.green) + abs(blue - other.blue) > 0.2f

    private fun words(lines: Int) = List(lines) { "Saved" }.joinToString("\n")

    private companion object {
        const val DENSITY = 2f

        /** A pixel, and the half of one the text is rounded by. */
        const val NEAR = 0.8f
    }
}
