package dev.opencode.designsystem.components.inputs

import android.view.KeyEvent.FLAG_SOFT_KEYBOARD
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction

/** What the caller of a field hears besides the text. */
@Immutable
internal class FieldEvents(
    val onFocusChange: ((Boolean) -> Unit)? = null,
    /** Escape on a keyboard of its own. Without it the key goes on to whoever takes it. */
    val onEscape: (() -> Unit)? = null,
    /** Return on a keyboard of its own, without Shift, in place of a new line. */
    val onReturn: (() -> Unit)? = null,
) {
    /** What [event] asks for, or null for a key that is the field's. */
    fun answerTo(event: KeyEvent): (() -> Unit)? =
        when (event.key) {
            Key.Escape -> onEscape
            Key.Enter, Key.NumPadEnter -> onReturn.takeUnless { event.isShiftPressed || event.isFromScreen }
            else -> null
        }

    companion object {
        val None = FieldEvents()
    }
}

private val KeyEvent.isFromScreen: Boolean get() = nativeKeyEvent.flags and FLAG_SOFT_KEYBOARD != 0

/** Tells the caller of [events]. A field that never had the focus does not say that it has none. */
@Composable
internal fun Modifier.hears(events: FieldEvents): Modifier {
    val had = remember { booleanArrayOf(false) }
    val told =
        onFocusChanged { state ->
            if (state.isFocused == had[0]) return@onFocusChanged
            had[0] = state.isFocused
            events.onFocusChange?.invoke(state.isFocused)
        }
    if (events.onEscape == null && events.onReturn == null) return told
    return told.onPreviewKeyEvent { event ->
        val answer = events.answerTo(event) ?: return@onPreviewKeyEvent false
        if (event.type == KeyEventType.KeyDown) answer()
        true
    }
}

/** The word on the keyboard's Return key, and what the key does. */
@Immutable
internal class FieldSubmit(
    val key: ImeAction,
    val actions: KeyboardActions,
)

/** The Return key by the field's `submit`. With `auto` it is [usual], and [onUsual] takes the place of what the platform does then. */
@Composable
internal fun fieldSubmit(
    submit: DSTextInputSubmit,
    onSubmit: (() -> Unit)?,
    usual: ImeAction,
    onUsual: (() -> Unit)?,
): FieldSubmit {
    val focus = LocalFocusManager.current
    return when (submit) {
        DSTextInputSubmit.auto -> usualSubmit(onSubmit, usual, onUsual)
        DSTextInputSubmit.next ->
            FieldSubmit(
                ImeAction.Next,
                KeyboardActions {
                    focus.moveFocus(FocusDirection.Next)
                    onSubmit?.invoke()
                },
            )
        DSTextInputSubmit.done ->
            FieldSubmit(
                ImeAction.Done,
                KeyboardActions {
                    focus.clearFocus()
                    onSubmit?.invoke()
                },
            )
        DSTextInputSubmit.go -> FieldSubmit(ImeAction.Go, KeyboardActions { onSubmit?.invoke() })
    }
}

private fun usualSubmit(
    onSubmit: (() -> Unit)?,
    usual: ImeAction,
    onUsual: (() -> Unit)?,
): FieldSubmit {
    if (onSubmit == null) return FieldSubmit(usual, if (onUsual == null) KeyboardActions.Default else KeyboardActions { onUsual() })
    // The system tells of no Return that has no action.
    val key = if (usual == ImeAction.Default) ImeAction.Done else usual
    return FieldSubmit(
        key,
        KeyboardActions {
            if (onUsual == null) defaultKeyboardAction(key) else onUsual()
            onSubmit()
        },
    )
}
