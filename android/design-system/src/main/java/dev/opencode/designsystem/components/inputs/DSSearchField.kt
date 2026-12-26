package dev.opencode.designsystem.components.inputs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

enum class DSSearchFieldTone { default, quiet }

/**
 * A text input for searching, with a search icon and a clear button. [onSearch] runs from the keyboard's search key,
 * and [clearLabel] is what a screen reader says for the clear button. A `quiet` [tone] is the filled field in every style.
 */
@Composable
fun DSSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    clearLabel: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    onSearch: (() -> Unit)? = null,
    enabled: Boolean = true,
    accessibilityLabel: String? = placeholder,
    tone: DSSearchFieldTone = DSSearchFieldTone.default,
) {
    val style = DSTheme.component("searchField")
    val quiet = tone == DSSearchFieldTone.quiet
    val field = if (quiet) "filled" else style.option("field")
    val look =
        FieldLook(
            field = field,
            radius = style.radius(if (quiet) "quietRadius" else "radius"),
            stroke = style.stroke("stroke"),
            focusStroke = DSTheme.stroke.thick,
            height = style.size("height"),
            padX = if (field == "underlined") DSTheme.space.none else DSTheme.space.md,
        )
    val glyph = look.ink(DSTheme.colors).glyph
    val press = rememberInputPress(enabled)
    FieldText(
        value = value,
        onValueChange = onValueChange,
        placeholder = placeholder,
        type = DSTheme.type.body,
        look = look,
        press = press,
        accessibilityLabel = accessibilityLabel,
        modifier = modifier,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = if (onSearch == null) KeyboardActions.Default else KeyboardActions { onSearch() },
    ) { text ->
        Row(
            modifier = Modifier.padding(horizontal = look.padX),
            horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DSGlyphMark(DSGlyph.search, DSTheme.size.iconMd, color = glyph)
            text(Modifier.weight(1f))
            FieldClearButton(value.isNotEmpty(), clearLabel, press.takesInput, glyph) { onValueChange("") }
        }
    }
}
