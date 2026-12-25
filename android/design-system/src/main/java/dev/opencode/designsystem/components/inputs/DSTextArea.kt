package dev.opencode.designsystem.components.inputs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.theme.DSTheme

enum class DSTextAreaGrowth { fixed, auto }

/**
 * Several lines of text. `fixed` scrolls after three lines, `auto` grows with the content. [limit] caps the length
 * and shows a live count; [counter] is text to show in its place.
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
) {
    val style = DSTheme.component("textArea")
    val look = style.inputLook()
    val type = style.text("text")
    val lineHeight = with(LocalDensity.current) { type.text.lineHeight.toDp() }
    // Puts the first line where a one-line field of the same height has it.
    val padY = maxOf(DSTheme.space.xs, (look.height - lineHeight) / 2)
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
        lines = LINES..(if (growth == DSTextAreaGrowth.fixed) LINES else Int.MAX_VALUE),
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

private const val LINES = 3
