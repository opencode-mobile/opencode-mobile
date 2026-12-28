package dev.opencode.designsystem

import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.inputs.DSDateAndTime
import dev.opencode.designsystem.components.inputs.DSDateAndTimePicker
import dev.opencode.designsystem.components.inputs.DSDateAndTimePickerKind
import dev.opencode.designsystem.components.inputs.DSDay
import dev.opencode.designsystem.components.inputs.DSTime
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.Locale

class DisabledPickerTest {
    @get:Rule
    val rule = createComposeRule()

    private val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).styles.first()
    private var kind by mutableStateOf(DSDateAndTimePickerKind.date)
    private var enabled by mutableStateOf(false)
    private var width by mutableStateOf(WIDE)
    private var time by mutableStateOf<DSTime?>(DSTime(9, 30))
    private var step by mutableStateOf(1)
    private val reported = mutableListOf<DSDateAndTime>()

    private fun show() =
        rule.setContent {
            DSTheme(style) {
                DSDateAndTimePicker(
                    accessibilityLabel = "Day",
                    onChange = { reported += it },
                    modifier = Modifier.width(width),
                    kind = kind,
                    value = DSDay(2025, 6, 14),
                    end = DSDay(2025, 6, 18),
                    time = time,
                    minuteStep = step,
                    locale = Locale.UK,
                    enabled = enabled,
                )
            }
        }

    /** What a screen reader or a switch is given, which the tree of the test rule is not: that one shows cleared semantics as well. */
    private fun picker(): AccessibilityNodeInfo {
        rule.waitForIdle()
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        var found: AccessibilityNodeInfo? = null
        // Compose tells the system about a change a little later, and the keyboard's window can be in front for a moment.
        rule.waitUntil(WAIT) {
            automation.clearCache()
            found =
                automation.rootInActiveWindow
                    ?.all()
                    ?.singleOrNull { it.contentDescription == "Day" }
                    ?.takeIf { it.isEnabled == enabled }
            found != null
        }
        return requireNotNull(found)
    }

    private fun AccessibilityNodeInfo.all(): List<AccessibilityNodeInfo> =
        listOf(this) + (0 until childCount).mapNotNull { getChild(it) }.flatMap { it.all() }

    /** All but moving the reader's own frame and reading the text, which change nothing. */
    private fun AccessibilityNodeInfo.changes(): List<AccessibilityAction> = actionList.filter { it.id !in READING }

    @Test
    fun aDisabledPickerIsOneElementWithoutActions() {
        show()
        for (form in DSDateAndTimePickerKind.entries) {
            for (place in listOf(WIDE, NARROW)) {
                kind = form
                width = place
                enabled = true
                rule.waitForIdle()
                assertTrue("$form can be changed", picker().all().any { it.changes().isNotEmpty() })
                enabled = false
                rule.waitForIdle()
                val picker = picker()
                assertEquals("$form", emptyList<AccessibilityAction>(), picker.all().flatMap { it.changes() })
                assertEquals("$form is one element", 1, picker.all().size)
                assertFalse("$form", picker.isEnabled)
                val said = picker.stateDescription.toString()
                val hasDay = form != DSDateAndTimePickerKind.time
                val hasTime = form == DSDateAndTimePickerKind.time || form == DSDateAndTimePickerKind.dateTime
                assertEquals("$form: $said", hasDay, "14 June 2025" in said)
                assertEquals("$form: $said", hasTime, "09:30" in said)
                assertEquals("$form: $said", form == DSDateAndTimePickerKind.range, "18 June 2025" in said)
            }
        }
        assertEquals("nothing was chosen by any of this", emptyList<DSDateAndTime>(), reported)
    }

    @Test
    fun aDisabledPickerWithoutATimeSaysTheOneItShows() {
        time = null
        show()
        for (form in DSDateAndTimePickerKind.entries) {
            kind = form
            rule.waitForIdle()
            val hasTime = form == DSDateAndTimePickerKind.time || form == DSDateAndTimePickerKind.dateTime
            // The tree the system gets can be a moment behind.
            rule.waitUntil("$form", WAIT) { hasTime == "00:00" in picker().stateDescription.toString() }
            rule.onAllNodesWithText("00", useUnmergedTree = true).assertCountEquals(if (hasTime) 2 else 0)
        }
        assertEquals("midnight is not chosen by showing it", emptyList<DSDateAndTime>(), reported)
    }

    @Test
    fun whatWasBeingTypedEndsWhenThePickerIsDisabled() {
        kind = DSDateAndTimePickerKind.time
        width = NARROW
        enabled = true
        step = STEP
        show()
        rule.waitForIdle()
        // The step has not been landed on yet when it is disabled.
        rule.mainClock.autoAdvance = false
        val hour = rule.onAllNodes(hasSetTextAction(), useUnmergedTree = true)[0]
        hour.performClick()
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeByFrame()
        hour.performTextReplacement("11")
        enabled = false
        rule.mainClock.advanceTimeBy(LONG)
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        val before = reported.toList()
        assertFalse("still focused", picker().all().any { it.isFocused })
        rule.mainClock.advanceTimeBy(LONG)
        assertEquals(before, reported)
        assertEquals(emptyList<AccessibilityAction>(), picker().all().flatMap { it.changes() })
        enabled = true
        rule.waitForIdle()
        assertTrue("can be changed again", picker().all().any { it.changes().isNotEmpty() })
    }

    private companion object {
        val WIDE = 380.dp
        val NARROW = 240.dp
        const val STEP = 15
        const val WAIT = 5_000L
        val READING =
            setOf(
                AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS,
                AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS,
                AccessibilityNodeInfo.ACTION_NEXT_AT_MOVEMENT_GRANULARITY,
                AccessibilityNodeInfo.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY,
                AccessibilityNodeInfo.ACTION_SET_SELECTION,
                AccessibilityAction.ACTION_SHOW_ON_SCREEN.id,
            )
        const val LONG = 2_000L
    }
}
