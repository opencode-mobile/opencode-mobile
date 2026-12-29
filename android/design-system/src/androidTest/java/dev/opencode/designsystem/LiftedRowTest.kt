package dev.opencode.designsystem

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.lists.DSReorderableList
import dev.opencode.designsystem.components.lists.DSReorderableListRow
import dev.opencode.designsystem.components.lists.DSReorderableListWords
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

/** The colours of the row a Reorderable List has lifted. */
class LiftedRowTest {
    @get:Rule
    val rule = createComposeRule()

    private val style =
        DSLibrary
            .load(InstrumentationRegistry.getInstrumentation().targetContext)
            .style("opencode")
            .withSettings(mapOf("reorderableList" to mapOf("liftFill" to "tonal")))

    private val words =
        DSReorderableListWords(
            handle = { it },
            lifted = { name, _, _ -> name },
            moved = { place, _ -> "$place" },
            dropped = { name, _, _ -> name },
            cancelled = { name, _, _ -> name },
            moveUp = "Up",
            moveDown = "Down",
            moveToTop = "Top",
            moveToBottom = "Bottom",
        )

    private fun PixelMap.count(
        color: Color,
        columns: IntRange,
    ) = columns.sumOf { x -> (0 until height).count { y -> this[x, y].isNear(color) } }

    private fun Color.isNear(other: Color) = abs(red - other.red) + abs(green - other.green) + abs(blue - other.blue) < 0.02f

    @Test
    fun theWordsAndTheHandleOfATonalRowAreInTheColourOfItsFill() {
        var ink = Color.Unspecified
        var text = Color.Unspecified
        var muted = Color.Unspecified
        rule.setContent {
            DSTheme(style) {
                ink = dsFill("soft").content
                text = DSTheme.colors.text
                muted = DSTheme.colors.textMuted
                DSReorderableList(
                    listOf(
                        DSReorderableListRow("Boathouse") {
                            DSListItem(
                                "Boathouse",
                                subtitle = "Twelve boats",
                                lines = DSListItemLines.two,
                                leading = DSListItemLeading.icon,
                                trailing = DSListItemTrailing.chevron,
                                leadingIcon = DSGlyph.home,
                            )
                        },
                    ),
                    { _, _ -> },
                    "Places",
                    words,
                    Modifier.width(300.dp).testTag("list"),
                    lifted = 0,
                )
            }
        }
        val pixels = rule.onNodeWithTag("list").captureToImage().toPixelMap()
        val half = pixels.width / 2
        assertNotEquals("the two colours differ in this style", text, ink)
        assertNotEquals("the words", 0, pixels.count(ink, 0 until half))
        assertNotEquals("the handle", 0, pixels.count(ink, half until pixels.width))
        assertEquals("the usual colour", 0, pixels.count(text, 0 until pixels.width))
        assertEquals("the quiet colour", 0, pixels.count(muted, 0 until pixels.width))
    }
}
