package dev.opencode.mobile.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.draw.DSForcedState
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs

/** The keyboard's focus is a ring on every control that the library draws for the app, and nothing of the app cuts it off. */
class OpenCodeLibraryFocusTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val controls: Map<String, @Composable () -> Unit> =
        mapOf(
            "button" to { OpenCodeButton(OpenCodeButtonVariant.CompactText("Run"), onClick = {}) },
            "low button" to { OpenCodeButton(OpenCodeButtonVariant.FullWidthText("Run"), onClick = {}, contrast = OpenCodeButtonContrast.Low) },
            "pill button" to { OpenCodeButton(OpenCodeButtonVariant.PillText("Insert"), onClick = {}, contrast = OpenCodeButtonContrast.Low) },
            "round button" to { OpenCodeButton(OpenCodeButtonVariant.IconCircle(OpenCodeIcons.ArrowUpward, "Send"), onClick = {}) },
            "link" to { OpenCodeButton(OpenCodeButtonVariant.Link("Read more"), onClick = {}) },
            "split button" to { OpenCodeSplitButton("Deny", "More", onClick = {}, onMenu = {}, contrast = OpenCodeButtonContrast.Low) },
            "scroll pill" to { OpenCodeActionPill(OpenCodeActionPillVariant.ScrollToEnd, onClick = {}) },
            "menu chip" to { OpenCodeMenuChip("All projects", onClick = {}) },
            "choice badge" to { OpenCodeChoiceBadge("Idea", selected = false, onClick = {}) },
            "segments" to {
                OpenCodeSegmentedControl(listOf("Off", "All").map { OpenCodeSegmentedControlOption(it, it) }, selection = "Off", onSelect = {})
            },
            // At its start: the filled part has the colour of the ring and lies under it.
            "slider" to { OpenCodeStepSlider(listOf("S", "M", "L"), 0, onSelectedIndexChange = {}, accessibilityLabel = "Size") },
            "header action" to { OpenCodeSectionHeader("Recent", trailing = OpenCodeSectionHeaderTrailing.Action("All") {}) },
            "header title" to { OpenCodeSectionHeader("Recent", value = "24h", onClick = {}) },
            "option card" to { OpenCodeOptionCard("Standard", onClick = {}, subtitle = "Tool cards") },
            "selectable card" to { OpenCodeSelectableCard("Porcelain", "Warm paper", selected = false, onClick = {}) {} },
            "row" to { OpenCodeListItem("Session", subtitle = "Two", onClick = {}) },
            "row with a footer" to { OpenCodeListItem("Session", onClick = {}, footer = { Box(Modifier.padding(20.dp)) }) },
            "card row" to { OpenCodeListItem("Session", style = OpenCodeListItemStyle.Card, onClick = {}) },
            "row that is swiped away" to {
                OpenCodeSwipeToRemove("Remove", onRemove = {}) { OpenCodeListItem("Session", subtitle = "Two", onClick = {}) }
            },
            "bar title" to { OpenCodeTopBar(title = "Session", onTitleClick = {}) },
            "swipe action" to {
                OpenCodeSwipeToReveal("Remove", "Remove it", revealed = true, onRevealedChange = {}, onAction = {}) {
                    Box(Modifier.width(280.dp).padding(vertical = 28.dp))
                }
            },
        )

    @Test
    fun everyControlShowsAWholeRing() {
        var name by mutableStateOf("")
        var focused by mutableStateOf(false)
        var ring = Color.Unspecified
        rule.setContent {
            OpenCodeTheme {
                ring = openCodeColor("interactive")
                Box(Modifier.testTag("page").background(openCodeColor("background-base")).padding(16.dp).width(280.dp)) {
                    DSForcedState(if (focused) DSInteractionState.focused else DSInteractionState.enabled) { controls[name]?.invoke() }
                }
            }
        }

        fun picture(
            of: String,
            focus: Boolean,
        ): PixelMap {
            name = of
            focused = focus
            rule.waitForIdle()
            return rule.onNodeWithTag("page").captureToImage().toPixelMap()
        }
        val stroke = with(rule.density) { 2.dp.toPx() }
        val broken =
            controls.keys.mapNotNull { control ->
                val rest = picture(control, focus = false)
                val focus = picture(control, focus = true)
                val points =
                    (0 until focus.height).flatMap { y ->
                        (0 until focus.width).filter { focus[it, y].isLike(ring) && !rest[it, y].isLike(ring) }.map { it to y }
                    }
                if (points.isEmpty()) return@mapNotNull "$control: none"
                val width = points.maxOf { it.first } - points.minOf { it.first }
                val height = points.maxOf { it.second } - points.minOf { it.second }
                // Round corners take some of the way round, and the soft edges of a line are not in its colour.
                val share = points.size / (2 * (width + height) * stroke)
                if (share < LEAST_SHARE || height < stroke * 4) "$control: $share of a ring of $width x $height" else null
            }
        assertEquals(emptyList<String>(), broken)
    }

    private fun Color.isLike(other: Color) = abs(red - other.red) < NEAR && abs(green - other.green) < NEAR && abs(blue - other.blue) < NEAR

    private companion object {
        const val NEAR = 0.02f
        const val LEAST_SHARE = 0.6f
    }
}
