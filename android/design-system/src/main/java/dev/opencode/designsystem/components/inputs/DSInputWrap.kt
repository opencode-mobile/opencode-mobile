package dev.opencode.designsystem.components.inputs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.input.TextFieldValue

/**
 * Stands between what a person types in and the system, for an app that guards what reaches the clipboard or holds back a key. It takes
 * the bare input of a `DSTextInput`, `DSTextArea` or `DSSearchField` and changes nothing that is drawn: the frame, the placeholder and
 * what stands beside the input are the library's.
 */
@Stable
interface DSInputWrap {
    /**
     * For an app whose text comes back late, such as from a model. The field then shows what is typed at once, and a text that the
     * caller sets has the cursor at its end. Without it the field shows only what the caller holds.
     */
    val keepsText: Boolean get() = false

    /**
     * Shows [input] and hands it what hears of each change: [onValueChange], or something that calls it. It may also call it by itself,
     * to put back a text that was cut. [value] is what the field shows now.
     */
    @Composable
    fun Wrap(
        value: TextFieldValue,
        onValueChange: (TextFieldValue) -> Unit,
        input: @Composable (onValueChange: (TextFieldValue) -> Unit) -> Unit,
    )
}

/** Null where nothing stands between. */
val LocalDSInputWrap = staticCompositionLocalOf<DSInputWrap?> { null }

/** The [input] in what the host puts round it. */
@Composable
internal fun WrappedInput(
    typed: FieldTyped,
    input: @Composable (onValueChange: (TextFieldValue) -> Unit) -> Unit,
) {
    val wrap = LocalDSInputWrap.current
    if (wrap == null) input(typed.onChange) else wrap.Wrap(typed.shown, typed.onChange, input)
}
