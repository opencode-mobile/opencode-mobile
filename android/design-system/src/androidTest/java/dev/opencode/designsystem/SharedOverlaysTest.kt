package dev.opencode.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.inputs.DSTextInput
import dev.opencode.designsystem.components.overlays.DSOverlaysWithin
import dev.opencode.designsystem.components.overlays.OverlayWindow
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Two overlays open beside each other, as in Compare: which of their windows the keyboard types into. */
class SharedOverlaysTest {
    @get:Rule
    val rule = createComposeRule()

    private val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).styles.first()

    private inner class Side(
        val area: DpRect,
    ) {
        var open by mutableStateOf(false)
        var typed by mutableStateOf("")
        var hasKeyboard by mutableStateOf(false)

        @Composable
        fun Overlay() =
            DSOverlaysWithin(area, shares = true) {
                OverlayWindow(open, { open = false }) {
                    val focus = remember { FocusRequester() }
                    hasKeyboard = LocalWindowInfo.current.isWindowFocused
                    LaunchedEffect(Unit) { focus.requestFocus() }
                    DSTextInput(typed, { typed = it }, Modifier.focusRequester(focus), accessibilityLabel = "Name")
                }
            }
    }

    private val first = Side(DpRect(0.dp, 0.dp, 180.dp, Dp.Infinity))
    private val second = Side(DpRect(180.dp, 0.dp, 360.dp, Dp.Infinity))

    private fun type(letters: String) {
        rule.waitForIdle()
        InstrumentationRegistry.getInstrumentation().sendStringSync(letters)
        rule.waitForIdle()
    }

    @Test
    fun theKeyboardTypesIntoTheOneThatOpenedLastAndGoesBackWhenItCloses() {
        rule.setContent {
            DSTheme(style) {
                first.Overlay()
                second.Overlay()
            }
        }
        first.open = true
        rule.waitUntil(WAIT) { first.hasKeyboard }
        type("a")
        assertEquals("a" to "", first.typed to second.typed)
        second.open = true
        rule.waitUntil(WAIT) { second.hasKeyboard && !first.hasKeyboard }
        type("b")
        assertEquals("a" to "b", first.typed to second.typed)
        second.open = false
        rule.waitUntil(WAIT) { first.hasKeyboard }
        type("c")
        assertEquals("ac" to "b", first.typed to second.typed)
    }

    private companion object {
        const val WAIT = 10_000L
    }
}
