package dev.opencode.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.inputs.DSPicker
import dev.opencode.designsystem.components.inputs.DSPickerKind
import dev.opencode.designsystem.components.inputs.DSPickerOption
import dev.opencode.designsystem.components.overlays.OverlayColumn
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** "Less room" of the Picker: what a wheel scrolls in decides how many rows it shows, also where the window has room for more. */
@OptIn(ExperimentalTestApi::class)
class WheelRoomTest {
    @get:Rule
    val rule = createComposeRule()

    private val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).styles.first()
    private val names = List(9) { "Option ${it + 1}" }
    private var sheet by mutableStateOf(600.dp)
    private var value by mutableIntStateOf(4)

    private fun show() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        rule.setContent {
            DSTheme(style) {
                Box(Modifier.width(320.dp).height(sheet)) {
                    OverlayColumn(head = { Spacer(Modifier.height(40.dp)) }, foot = { Spacer(Modifier.height(60.dp)) }) {
                        val options = names.map { DSPickerOption(it) }
                        DSPicker(options, value, { value = it }, "Length", Modifier.testTag("picker"), DSPickerKind.wheel)
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private val turns = SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)

    private fun high() = rule.onNodeWithTag("picker").getUnclippedBoundsInRoot().height

    private fun type(key: Key) {
        rule.onNode(isRoot()).performKeyInput { pressKey(key) }
        rule.waitForIdle()
    }

    @After
    fun touchAgain() = InstrumentationRegistry.getInstrumentation().setInTouchMode(true)

    @Test
    fun aWheelInAShortSheetShowsThreeRowsAndThenStandsStill() {
        show()
        val five = high()
        rule.onNode(turns).assertExists()
        sheet = 300.dp
        rule.waitForIdle()
        assertEquals("three rows", five.value * 3 / 5, high().value, 1f)
        rule.onNode(turns).assertExists()
        sheet = 230.dp
        rule.waitForIdle()
        rule.onNode(turns).assertDoesNotExist()
        assertTrue("all rows under each other: ${high()}", high() > five)
        sheet = 600.dp
        rule.waitForIdle()
        assertEquals("and back", five.value, high().value, 1f)
    }

    @Test
    fun theFocusAndTheKeysStayWhenItStopsTurning() {
        show()
        rule.onNode(turns).performSemanticsAction(SemanticsActions.RequestFocus)
        type(Key.DirectionDown)
        assertEquals(5, value)
        sheet = 230.dp
        rule.waitForIdle()
        rule.onNodeWithText("Option 6").assertIsFocused().assertIsDisplayed()
        type(Key.MoveEnd)
        assertEquals(8, value)
        rule.onNodeWithText("Option 9").assertIsFocused().assertIsDisplayed()
        type(Key.PageUp)
        assertEquals(5, value)
        sheet = 600.dp
        rule.waitForIdle()
        rule.onNode(turns).assertIsFocused()
    }
}
