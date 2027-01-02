package dev.opencode.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.data.DSSelectableCard
import dev.opencode.designsystem.components.inputs.DSCheckbox
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSChipsSelection
import dev.opencode.designsystem.components.inputs.DSCodeInput
import dev.opencode.designsystem.components.inputs.DSPicker
import dev.opencode.designsystem.components.inputs.DSPickerKind
import dev.opencode.designsystem.components.inputs.DSPickerOption
import dev.opencode.designsystem.components.inputs.DSPickerSection
import dev.opencode.designsystem.components.inputs.DSRadioGroup
import dev.opencode.designsystem.components.inputs.DSSegment
import dev.opencode.designsystem.components.inputs.DSSegmentedControl
import dev.opencode.designsystem.components.inputs.DSSlider
import dev.opencode.designsystem.components.inputs.DSSliderKind
import dev.opencode.designsystem.components.inputs.DSStepper
import dev.opencode.designsystem.components.inputs.DSSwitch
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.navigation.DSTabBar
import dev.opencode.designsystem.components.navigation.DSTabBarItem
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import androidx.compose.ui.hapticfeedback.HapticFeedbackType.Companion.SegmentFrequentTick as Passed
import androidx.compose.ui.hapticfeedback.HapticFeedbackType.Companion.SegmentTick as Tick
import androidx.compose.ui.hapticfeedback.HapticFeedbackType.Companion.ToggleOff as Off
import androidx.compose.ui.hapticfeedback.HapticFeedbackType.Companion.ToggleOn as On

/** Which haptic each control asks the system for. What a hand feels, no test here can say. */
class HapticsTest {
    @get:Rule
    val rule = createComposeRule()

    private val asked = mutableListOf<HapticFeedbackType>()
    private var on by mutableStateOf(false)
    private var at by mutableIntStateOf(0)
    private var set by mutableStateOf(setOf<Int>())
    private var along by mutableFloatStateOf(0f)
    private var code by mutableStateOf("")
    private var wrong by mutableStateOf(false)

    private val controls: Map<String, @Composable () -> Unit> =
        mapOf(
            "switch" to { DSSwitch(on, { on = it }, "It") },
            "checkbox" to { DSCheckbox(on, { on = it }, label = "It") },
            "row" to { DSListItem("It", checked = on, onClick = { on = !on }) },
            "off" to { DSSwitch(on, { on = it }, "It", enabled = false) },
            "radio" to { DSRadioGroup(listOf("A", "B"), at, { at = it }) },
            "segments" to { DSSegmentedControl(listOf(DSSegment("A"), DSSegment("B")), at, { at = it }) },
            "one chip" to { DSChips(chips, selected = set, onSelectedChange = { set = it }) },
            "chips" to { DSChips(chips, selected = set, onSelectedChange = { set = it }, selection = DSChipsSelection.multiple) },
            "plain chips" to { DSChips(chips, selection = DSChipsSelection.none) },
            "card" to { DSSelectableCard("A", on, { on = true }) },
            "stepper" to { DSStepper(at, { at = it }, 0..1, "It", "Less", "More") },
            "list" to { DSPicker(at, { at = it }, "It", sections = listOf(DSPickerSection(null, options))) },
            "button" to { DSButton("A", {}) },
            "plain row" to { DSListItem("A", onClick = {}) },
            "tab bar" to { DSTabBar(listOf(DSTabBarItem(DSGlyph.home, "A"), DSTabBarItem(DSGlyph.menu, "B")), at, { at = it }) },
            "slider" to { DSSlider(along, { along = it }, "It", Modifier.testTag("it"), kind = DSSliderKind.stepped, steps = 5) },
            "smooth" to { DSSlider(along, { along = it }, "It", Modifier.testTag("it")) },
            "wheel" to
                { DSPicker(at, { at = it }, "It", Modifier.testTag("it"), listOf(DSPickerSection(null, options)), DSPickerKind.wheel) },
            "code" to { DSCodeInput(code, { code = it }, error = wrong, accessibilityLabel = "Code") },
        )

    private var shown by mutableStateOf("switch")
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private var style = DSLibrary.load(context).style("linear")

    private fun start() =
        rule.setContent {
            val hand =
                object : HapticFeedback {
                    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                        asked += hapticFeedbackType
                    }
                }
            CompositionLocalProvider(LocalHapticFeedback provides hand) {
                DSTheme(style) {
                    Column(Modifier.width(320.dp)) { key(shown) { Box { controls.getValue(shown)() } } }
                }
            }
        }

    private fun show(name: String) {
        shown = name
        on = false
        at = 0
        set = emptySet()
        along = 0f
        rule.waitForIdle()
        asked.clear()
    }

    private fun felt(
        name: String,
        expected: List<HapticFeedbackType> = emptyList(),
    ) {
        rule.waitForIdle()
        assertEquals("$name in $shown", expected, asked.toList())
        asked.clear()
    }

    private fun word(text: String): SemanticsNodeInteraction =
        rule.onNode(
            (hasText(text) or hasContentDescription(text)) and hasClickAction(),
        )

    private fun SemanticsNodeInteraction.tap() = performTouchInput { click() }

    @Test
    fun turningOnAndOff() {
        start()
        for (name in listOf("switch", "checkbox", "row")) {
            show(name)
            rule.onNode(isToggleable()).tap()
            felt("on", listOf(On))
            rule.onNode(isToggleable()).tap()
            felt("off", listOf(Off))
            on = true
            felt("by the app")
        }
        show("chips")
        word("B").tap()
        felt("on", listOf(On))
        word("B").tap()
        felt("off", listOf(Off))
        show("off")
        rule.onNode(isToggleable()).tap()
        felt("disabled")
    }

    @Test
    fun choosingOneAndSteps() {
        start()
        for (name in listOf("radio", "segments", "one chip", "list")) {
            show(name)
            word("B").tap()
            felt("another", listOf(Tick))
            word("B").tap()
            felt("the same")
            at = 0
            set = setOf(0)
            felt("by the app")
        }
        show("card")
        word("A").tap()
        felt("chosen", listOf(Tick))
        word("A").tap()
        felt("the same")
        show("stepper")
        word("More").tap()
        felt("a step", listOf(Tick))
        rule.onNode(hasContentDescription("More")).tap()
        felt("at its end")
        word("Less").tap()
        felt("back", listOf(Tick))
    }

    @Test
    fun whatDoesNotChangeAValueIsSilent() {
        start()
        for (name in listOf("button", "plain row", "plain chips")) {
            show(name)
            word("A").tap()
            felt("pressed")
        }
        show("tab bar")
        word("B").tap()
        felt("pressed")
    }

    @Test
    fun eachStepUnderTheFinger() {
        start()
        show("slider")
        val it = rule.onNodeWithTag("it")
        it.performTouchInput {
            down(Offset(2f, centerY))
            // Many moves in one frame, as a fast finger does.
            repeat(100) { moveTo(Offset(2f + (width - 4f) * it / 99, centerY), 1) }
            up()
        }
        felt("from end to end", listOf(Passed, Passed, Passed, Passed))
        along = 0f
        felt("by the app")
        show("smooth")
        it.performTouchInput { click(Offset(width * .7f, centerY)) }
        felt("without steps")

        show("wheel")
        rule.onNodeWithTag("it").performTouchInput {
            down(center)
            repeat(30) { moveBy(Offset(0f, -height / 5f * 2.2f / 30), 16) }
            // At rest before it is let go, so that it is not flung on.
            repeat(10) { move(30) }
            up()
        }
        rule.waitForIdle()
        assertTrue("turned to $at", at > 0)
        assertEquals("one for each option passed", List(at) { Passed }, asked.toList())
        asked.clear()
        at = 0
        felt("turned by the app")
    }

    /** OpenCode says nothing about haptics, so it has those of every control. */
    @Test
    fun openCodeHasThemAll() {
        style = DSLibrary.load(context).style("opencode")
        start()
        for (name in listOf("switch", "checkbox", "row")) {
            show(name)
            rule.onNode(isToggleable()).tap()
            felt("on", listOf(On))
        }
        for (name in listOf("radio", "segments", "one chip", "list")) {
            show(name)
            word("B").tap()
            felt("another", listOf(Tick))
        }
        show("chips")
        word("B").tap()
        felt("on", listOf(On))
        show("card")
        word("A").tap()
        felt("chosen", listOf(Tick))
    }

    @Test
    fun aStyleThatAsksForNoneHasNone() {
        style = openCodeWithoutHaptics()
        start()
        for (name in listOf("switch", "checkbox", "row")) {
            show(name)
            rule.onNode(isToggleable()).tap()
            felt("on")
        }
        for (name in listOf("radio", "segments", "one chip", "chips", "list")) {
            show(name)
            word("B").tap()
            felt("another")
        }
        show("code")
        wrong = true
        felt("a wrong code is no change of a value", listOf(HapticFeedbackType.Reject))
    }

    @Test
    fun aCodeThatTurnsOutWrong() {
        start()
        show("code")
        code = "123456"
        felt("full")
        wrong = true
        felt("wrong", listOf(HapticFeedbackType.Reject))
        wrong = false
        felt("right again")
    }

    /** OpenCode's style with an empty list in its `state.haptics`. */
    private fun openCodeWithoutHaptics() =
        DSLibrary
            .parse { path ->
                val text = context.assets.open("design-system/$path").bufferedReader().use { it.readText() }
                if (path != "styles/opencode.json") return@parse text
                val file = Json.parseToJsonElement(text).jsonObject
                val state = JsonObject(file.getValue("state").jsonObject + ("haptics" to JsonArray(emptyList())))
                JsonObject(file + ("state" to state)).toString()
            }.style("opencode")

    private companion object {
        val chips = listOf(DSChip("A"), DSChip("B"))
        val options = listOf("A", "B", "C", "D", "E", "F", "G").map { DSPickerOption(it) }
    }
}
