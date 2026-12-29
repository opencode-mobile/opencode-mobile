package dev.opencode.designsystem

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.draw.DSForcedState
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.draw.DSPress
import dev.opencode.designsystem.draw.DSThing
import dev.opencode.designsystem.draw.LocalDSThing
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** While its menu is open without a lift, a thing keeps the pressed tint and nothing else of the press. */
class HeldThingTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun aHeldThingIsTintedInItsOwnPlace() {
        val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")
        lateinit var press: DSPress
        var held by mutableStateOf(false)
        rule.setContent {
            DSTheme(style) {
                DSForcedState(DSInteractionState.pressed) {
                    CompositionLocalProvider(LocalDSThing provides DSThing(emptyList(), held = held)) { press = rememberDSPress() }
                }
            }
        }
        rule.waitForIdle()
        assertEquals("pressed", listOf(1f, 1f), listOf(press.fraction, press.moved))
        held = true
        rule.waitForIdle()
        assertEquals("held", listOf(1f, 0f), listOf(press.fraction, press.moved))
    }
}
