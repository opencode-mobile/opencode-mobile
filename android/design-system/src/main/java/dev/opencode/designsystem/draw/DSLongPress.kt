package dev.opencode.designsystem.draw

import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput

/** The second thing a button does, when it is held. [label] is what a screen reader says that holding it does. */
@Immutable
internal data class DSLongPress(
    val label: String?,
    val run: () -> Unit,
)

/** The [action] with its [label], or null when there is none. */
internal fun longPressOf(
    action: (() -> Unit)?,
    label: String?,
): DSLongPress? = action?.let { DSLongPress(label, it) }

/** Calls [run] for a secondary click and for the menu key, which do what holding the control does. */
internal fun Modifier.opensToo(run: () -> Unit): Modifier =
    onPreviewKeyEvent { event ->
        val asks = event.asksForMenu()
        if (asks && event.type == KeyEventType.KeyDown) run()
        asks
    }.pointerInput(run) {
        awaitPointerEventScope {
            while (true) {
                val press = awaitPointerEvent(PointerEventPass.Initial)
                if (press.type != PointerEventType.Press || !press.buttons.isSecondaryPressed) continue
                press.changes.forEach { it.consume() }
                // The rest of the click goes nowhere, so letting go is not a tap.
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
                run()
            }
        }
    }

private fun KeyEvent.asksForMenu(): Boolean = key == Key.Menu || key == Key.F10 && isShiftPressed
