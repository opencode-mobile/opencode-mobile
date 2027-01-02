package dev.opencode.designsystem

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher.Companion.keyIsDefined
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.data.DSCharts
import dev.opencode.designsystem.components.data.DSChartsKind
import dev.opencode.designsystem.components.data.DSChartsPoint
import dev.opencode.designsystem.components.data.DSStatTile
import dev.opencode.designsystem.components.data.DSTag
import dev.opencode.designsystem.components.lists.DSKeyValueRow
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** In right-to-left a number still reads before its unit and after its sign. */
class NumberOrderTest {
    @get:Rule val rule = createComposeRule()

    private val library by lazy { DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext) }

    /** One that leaves `unitOrder` as it is written. */
    private val style by lazy { library.style("linear") }

    private fun lines(of: String): List<TextLayoutResult> {
        val nodes = rule.onAllNodes(hasText(of) and keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
        return List(nodes.fetchSemanticsNodes().size) { at ->
            val lines = mutableListOf<TextLayoutResult>()
            nodes[at].performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(lines) }
            lines.single()
        }
    }

    /** The drawn letters of a [text] from the left to the right. */
    private fun drawn(text: TextLayoutResult): String {
        val words = text.layoutInput.text.text
        return words.indices
            .filter { words[it].isLetterOrDigit() || words[it] in ".+%" }
            .sortedBy { text.getBoundingBox(it).center.x }
            .joinToString("") { words[it].toString() }
    }

    @Test
    fun aNumberKeepsItsOrderAmongWordsFromTheRight() {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                DSTheme(style) {
                    Column(Modifier.width(360.dp)) {
                        for (value in listOf("2.8 km", "+6.02%", "2.8 \u05e7")) {
                            DSStatTile(value, "Path")
                            DSKeyValueRow("Path", value)
                            DSListItem("Path", trailing = DSListItemTrailing.value, trailingValue = value)
                            DSTag(value)
                            DSCharts(
                                listOf(DSChartsPoint("Path", 2.8, value), DSChartsPoint("Street", 5.0, "5")),
                                "Paths",
                                kind = DSChartsKind.proportion,
                            )
                        }
                    }
                }
            }
        }
        for ((value, order) in listOf("2.8 km" to "2.8km", "+6.02%" to "+6.02%")) {
            val found = lines(value).map(::drawn)
            assertTrue("$value: $found", found.size >= 5)
            assertEquals(value, List(found.size) { order }, found)
        }
    }

    /** `unitOrder: reading`. */
    @Test
    fun aStyleCanHaveTheUnitOnTheSideWhereReadingEnds() {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                DSTheme(library.style("opencode").withSettings(mapOf("statTile" to mapOf("unitOrder" to "reading")))) { Column(Modifier.width(360.dp)) { DSStatTile("2.8 km", "Path") } }
            }
        }
        assertEquals("km2.8", drawn(lines("2.8 km").single()))
    }
}
