package dev.opencode.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSReorderableList
import dev.opencode.designsystem.components.lists.DSReorderableListRow
import dev.opencode.designsystem.components.lists.DSReorderableListWords
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The row of a Reorderable List is no taller than the List Item in it, at rest and lifted, and the list rests after a change. */
class OneLineRowTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun aRowWithOneLineIsAsTallAsTheStylesRow() {
        val library = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext)
        var id by mutableStateOf("linear")
        var lifted by mutableStateOf<Int?>(null)
        var least = 0.dp
        val rows = listOf(DSReorderableListRow("Bread") { DSListItem("Bread") })
        rule.setContent {
            DSTheme(remember(id) { library.style(id) }) {
                least = DSTheme.size.row
                Box(Modifier.width(360.dp).testTag("list")) {
                    DSReorderableList(rows, { _, _ -> }, "Shopping", WORDS, lifted = lifted)
                }
            }
        }
        for (style in listOf("linear", "opencode", "hex")) {
            for (row in listOf(null, 0)) {
                id = style
                lifted = row
                rule.waitForIdle()
                val tall: Dp = rule.onNodeWithTag("list").getUnclippedBoundsInRoot().height
                assertEquals("$style, lifted $row", least.value, tall.value, 0.6f)
            }
        }
    }

    private companion object {
        val WORDS =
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
    }
}
