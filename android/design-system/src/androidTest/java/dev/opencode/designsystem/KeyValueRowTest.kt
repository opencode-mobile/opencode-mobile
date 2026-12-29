package dev.opencode.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.lists.DSKeyValueRow
import dev.opencode.designsystem.components.lists.DSKeyValueRowLayout
import dev.opencode.designsystem.draw.LocalDSLabelLines
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** No word of a key or a value breaks, and no number gets smaller, while the value can go under its key. */
class KeyValueRowTest {
    @get:Rule
    val rule = createComposeRule()

    private val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")
    private var wide by mutableStateOf(360.dp)
    private var text by mutableStateOf(1f)
    private var layout by mutableStateOf(DSKeyValueRowLayout.inline)
    private val drawn = mutableMapOf<String, TextLayoutResult>()

    private fun show() =
        rule.setContent {
            DSTheme(style) {
                CompositionLocalProvider(
                    LocalDensity provides Density(1f, text),
                    LocalDSLabelLines provides { _, lines ->
                        drawn[
                            lines.layoutInput.text.text
                                .filter { it.isLetterOrDigit() },
                        ] = lines
                    },
                ) {
                    Box(Modifier.width(wide)) { DSKeyValueRow("Neighbourhood", "4 km", Modifier.testTag("row"), layout) }
                }
            }
        }

    private fun height(): Float {
        rule.waitForIdle()
        return rule
            .onNodeWithTag("row")
            .getUnclippedBoundsInRoot()
            .height.value
    }

    @Test
    fun wordsStayWholeAtEveryWidth() {
        show()
        for (scale in listOf(1f, 2f)) {
            text = scale
            layout = DSKeyValueRowLayout.stacked
            wide = 400.dp
            val under = height()
            val number =
                drawn
                    .getValue("4km")
                    .layoutInput.style.fontSize
            layout = DSKeyValueRowLayout.inline
            val seen = mutableSetOf<Boolean>()
            for (width in 400 downTo 220 step 10) {
                wide = width.dp
                seen += height() == under
                val what = "$width wide at text $scale"
                drawn.forEach { (words, lines) -> assertEquals("$words, $what", 1, lines.lineCount) }
                assertEquals(
                    what,
                    number,
                    drawn
                        .getValue("4km")
                        .layoutInput.style.fontSize,
                )
                assertTrue(what, height() == under || height() < under)
            }
            // It goes under at large text only.
            assertEquals("at text $scale", if (scale == 1f) setOf(false) else setOf(false, true), seen)
        }
    }

    @Test
    fun aScreenReaderHearsTheValueOnce() {
        show()
        rule.waitForIdle()
        val heard =
            rule
                .onNodeWithTag("row")
                .fetchSemanticsNode()
                .config
                .getOrNull(SemanticsProperties.Text)
        assertEquals(2, heard?.size)
    }
}
