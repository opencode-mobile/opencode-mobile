package dev.opencode.designsystem

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.inputs.DSSlider
import dev.opencode.designsystem.components.inputs.DSSliderKind
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** With `systemTouch` the same finger does the same to Slider as to Material's, in a page that scrolls and takes taps. */
@OptIn(ExperimentalMaterial3Api::class)
class SystemSliderTest {
    @get:Rule
    val rule = createComposeRule()

    private class Gesture(
        val name: String,
        val does: TouchInjectionScope.() -> Unit,
    )

    private var isMaterial by mutableStateOf(true)
    private var value by mutableFloatStateOf(0f)
    private var taps = 0
    private val scroll = ScrollState(0)
    private val told = mutableListOf<Float>()

    @Test
    fun aFingerDoesTheSameAsToMaterials() {
        val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")
        rule.setContent {
            DSTheme(style) {
                Column(Modifier.size(300.dp).verticalScroll(scroll).clickable { taps++ }) {
                    // Tagged from outside: the frame of Material's own node is wider than the slider.
                    Box(Modifier.testTag("slider").size(280.dp, 48.dp)) {
                        if (isMaterial) MaterialSlider(Modifier.fillMaxWidth()) else LibrarySlider(Modifier.height(48.dp))
                    }
                    Box(Modifier.size(1000.dp))
                }
            }
        }
        val gestures =
            listOf(
                Gesture("tap") {
                    down(at(0.7f))
                    up()
                },
                Gesture("down") { down(at(0.7f)) },
                Gesture("short of the distance") {
                    down(at(0.7f))
                    moveBy(Offset(viewConfiguration.touchSlop / 2, 0f))
                    up()
                },
                Gesture("sideways") { drag(at(0.2f), Offset(width * 0.04f, 0f)) },
                Gesture("up") { drag(at(0.7f), Offset(0f, -40f)) },
                Gesture("slanted sideways") { drag(at(0.2f), Offset(width * 0.04f, -width * 0.02f)) },
                Gesture("slanted up") { drag(at(0.2f), Offset(width * 0.02f, -width * 0.04f)) },
            )
        gestures.forEach { assertEquals(it.name, outcome(it, material = true), outcome(it, material = false)) }
    }

    private fun outcome(
        gesture: Gesture,
        material: Boolean,
    ): String {
        isMaterial = material
        value = 0f
        taps = 0
        told.clear()
        rule.waitForIdle()
        val slider = rule.onNodeWithTag("slider", useUnmergedTree = true)
        slider.performTouchInput(gesture.does)
        rule.waitForIdle()
        val result = "values $told, taps $taps, scrolls ${scroll.value > 0}"
        // A finger that is still down must not reach the next, nor a page that has moved.
        if (gesture.name == "down") slider.performTouchInput { cancel() }
        rule.runOnIdle { scroll.dispatchRawDelta(-scroll.value.toFloat()) }
        return result
    }

    private fun TouchInjectionScope.at(share: Float) = Offset(width * share, height / 2f)

    private fun TouchInjectionScope.drag(
        from: Offset,
        step: Offset,
    ) {
        down(from)
        repeat(10) { moveBy(step) }
        up()
    }

    private fun change(next: Float) {
        told += next
        value = next
    }

    @Composable
    private fun MaterialSlider(modifier: Modifier) {
        val state = remember { SliderState(value = value, steps = 3, trackRange = 0f..4f) }
        state.value = value
        Slider(state = state, onValueChange = ::change, modifier = modifier, thumb = { Box(Modifier.size(22.dp)) })
    }

    @Composable
    private fun LibrarySlider(modifier: Modifier) =
        DSSlider(
            value = value,
            onValueChange = ::change,
            accessibilityLabel = "Size",
            modifier = modifier,
            range = 0f..4f,
            kind = DSSliderKind.stepped,
            steps = 5,
            systemTouch = true,
        )
}
