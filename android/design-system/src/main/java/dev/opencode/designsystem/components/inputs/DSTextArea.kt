package dev.opencode.designsystem.components.inputs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.theme.DSTheme

enum class DSTextAreaGrowth { fixed, auto }

/**
 * Several lines of text. `fixed` scrolls after three lines, `auto` grows with the content. [limit] caps the length
 * and shows a live count; [counter] is text to show in its place.
 *
 * [minLines] and [maxLines] come before [growth]: it is at least and at most so tall, grows with its text in between and scrolls above.
 * [maxLength] cuts what is typed or pasted and shows nothing, and no word that is still being composed. Return is a new line, unless
 * [onReturn] takes it from a keyboard of its own; with Shift it still is one. [capitalization] is as in `DSTextInput`.
 */
@Composable
fun DSTextArea(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    growth: DSTextAreaGrowth = DSTextAreaGrowth.fixed,
    limit: Int? = null,
    counter: String? = null,
    enabled: Boolean = true,
    error: Boolean = false,
    accessibilityLabel: String? = null,
    minLines: Int? = null,
    maxLines: Int? = null,
    maxLength: Int? = null,
    onFocusChange: ((Boolean) -> Unit)? = null,
    onReturn: (() -> Unit)? = null,
    onEscape: (() -> Unit)? = null,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Unspecified,
) {
    val style = DSTheme.component("textArea")
    val look = style.inputLook()
    val type = style.text("text")
    // Puts the first line where a one-line field of the same height has it.
    val padY = DSTheme.component("textInput").sizeBetween("areaPadY") ?: maxOf(DSTheme.space.xs, (look.height - type.lineHeight()) / 2)
    val lines = areaLines(growth, minLines, maxLines)
    FieldText(
        value = value,
        onValueChange = { text -> onValueChange(if (limit == null) text else text.take(limit)) },
        placeholder = placeholder,
        type = type,
        look = look,
        press = rememberInputPress(enabled),
        accessibilityLabel = accessibilityLabel,
        modifier = modifier,
        isError = error,
        keyboardOptions = KeyboardOptions(capitalization = capitalization),
        lines = lines,
        maxLength = maxLength,
        placeholderLines = if (style.option("areaPlaceholder") == "one") 1 else lines.last,
        events = FieldEvents(onFocusChange, onEscape, onReturn),
    ) { text ->
        Column(
            modifier = Modifier.padding(horizontal = look.padX, vertical = padY),
            verticalArrangement = Arrangement.spacedBy(DSTheme.space.xs),
        ) {
            text(Modifier.fillMaxWidth())
            (counter ?: limit?.let { "${value.length} / $it" })?.let {
                DSLabel(it, DSTheme.type.caption, Modifier.align(Alignment.End), DSTheme.colors.textMuted)
            }
        }
    }
}

/** How many lines it shows at least and at most. */
internal fun areaLines(
    growth: DSTextAreaGrowth,
    minLines: Int?,
    maxLines: Int?,
): IntRange {
    val least = minLines ?: minOf(LINES, maxLines ?: LINES)
    val most = maxLines ?: if (growth == DSTextAreaGrowth.fixed) LINES else Int.MAX_VALUE
    return least..maxOf(least, most)
}

private const val LINES = 3
