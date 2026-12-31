package dev.opencode.designsystem.components.inputs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/** What a field shows, with its cursor and the word that is being composed, and what hears of a change to it. */
@Immutable
internal class FieldTyped(
    val shown: TextFieldValue,
    val onChange: (TextFieldValue) -> Unit,
)

@Composable
internal fun rememberFieldTyped(
    value: String,
    onValueChange: (String) -> Unit,
    maxLength: Int?,
): FieldTyped =
    if (LocalDSInputWrap.current?.keepsText == true) {
        ownText(value, onValueChange, maxLength)
    } else {
        callersText(value, onValueChange, maxLength)
    }

/** The field shows the caller's [value], and holds only the cursor. This is what Compose's own field for a `String` does. */
@Composable
private fun callersText(
    value: String,
    onValueChange: (String) -> Unit,
    maxLength: Int?,
): FieldTyped {
    var held by remember { mutableStateOf(TextFieldValue(value)) }
    val shown = if (isCutOf(value, held, maxLength)) held else held.copy(text = value)
    SideEffect { if (shown.selection != held.selection || shown.composition != held.composition) held = shown }
    var told by remember(value) { mutableStateOf(value) }
    return FieldTyped(shown) { typed ->
        val next = typed.cutTo(maxLength)
        held = next
        val text = next.text.cutTo(maxLength)
        val isNew = told != text
        told = text
        if (isNew) onValueChange(text)
    }
}

/** The field shows what is typed before the caller hands it back, and takes a [value] only when that changes to something else. */
@Composable
private fun ownText(
    value: String,
    onValueChange: (String) -> Unit,
    maxLength: Int?,
): FieldTyped {
    var held by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    LaunchedEffect(value) {
        if (value != held.text && !isCutOf(value, held, maxLength)) held = TextFieldValue(value, TextRange(value.length))
    }
    return FieldTyped(held) { typed ->
        val next = typed.cutTo(maxLength)
        held = next
        val text = next.text.cutTo(maxLength)
        if (text != value) onValueChange(text)
    }
}

internal fun String.cutTo(maxLength: Int?): String = if (maxLength == null) this else take(maxLength)

/** The first [maxLength] characters, with the cursor inside them. A word that is still being composed stays whole until it is done. */
internal fun TextFieldValue.cutTo(maxLength: Int?): TextFieldValue {
    if (maxLength == null || text.length <= maxLength || composition != null) return this
    val cursor = TextRange(selection.start.coerceAtMost(maxLength), selection.end.coerceAtMost(maxLength))
    return TextFieldValue(text.take(maxLength), cursor)
}

/** Whether [value] is what the caller was told of a text that is too long only because a word in it is being composed. */
internal fun isCutOf(
    value: String,
    held: TextFieldValue,
    maxLength: Int?,
): Boolean = maxLength != null && held.composition != null && held.text.length > maxLength && held.text.take(maxLength) == value
