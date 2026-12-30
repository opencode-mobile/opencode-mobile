package dev.opencode.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.navigation.DSTabs
import dev.opencode.designsystem.components.navigation.DSTabsItem
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The chosen item of a row that scrolls is still in view after its width changes, unless a person has scrolled away from it. */
class ChosenStaysTest {
    @get:Rule val rule = createComposeRule()

    private val labels = listOf("Quiet", "Near water", "Garden", "Workshop", "Late", "Under trees")
    private var width by mutableStateOf(380.dp)
    private var text by mutableStateOf(1f)
    private var case by mutableStateOf(0 to LayoutDirection.Ltr)

    // The lists are made anew each time, as an app does.
    private val rows =
        listOf<@Composable () -> Unit>(
            { DSTabs(labels.map { DSTabsItem(it) }, 2, {}) },
            { DSChips(labels.map { DSChip(it) }, selected = setOf(2)) },
            { DSChips(labels.map { DSChip(it) }, selected = setOf(2), leading = { Box(Modifier.width(30.dp)) }) },
        )

    private fun inView(): Boolean {
        rule.waitForIdle()
        val row = rule.onNodeWithTag("row").fetchSemanticsNode().boundsInRoot
        rule.onAllNodes(isSelected()).assertCountEquals(1)
        val item = rule.onNode(isSelected()).fetchSemanticsNode()
        val at = Rect(item.positionInRoot, Size(item.size.width.toFloat(), 1f))
        return at.left > row.left - 2 && at.right < row.right + 2
    }

    @Test
    fun theChosenItemStaysInViewUnlessItWasScrolledAwayFrom() {
        val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")
        val again = StateRestorationTester(rule)
        again.setContent {
            val (row, direction) = case
            key(case) {
                CompositionLocalProvider(
                    LocalDensity provides Density(LocalDensity.current.density, text),
                    LocalLayoutDirection provides direction,
                ) {
                    DSTheme(style) { Box(Modifier.testTag("row").width(width)) { rows[row]() } }
                }
            }
        }
        for (row in rows.indices) {
            for (direction in LayoutDirection.entries) {
                width = 380.dp
                text = 1f
                case = row to direction
                val seen = mutableListOf(inView())
                width = 170.dp
                seen += inView()
                text = 1.5f
                seen += inView()
                // A new screen, as after a turn of the phone.
                text = 1f
                again.emulateSavedInstanceStateRestore()
                seen += inView()
                repeat(4) {
                    rule.onNode(hasScrollAction()).performTouchInput { if (direction == LayoutDirection.Ltr) swipeLeft() else swipeRight() }
                }
                seen += inView()
                width = 200.dp
                seen += inView()
                again.emulateSavedInstanceStateRestore()
                seen += inView()
                assertEquals("row $row, $direction", listOf(true, true, true, true, false, false, false), seen)
            }
        }
    }
}
