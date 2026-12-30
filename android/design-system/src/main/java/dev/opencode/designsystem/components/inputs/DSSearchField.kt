package dev.opencode.designsystem.components.inputs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.spec.DSColors
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme

enum class DSSearchFieldTone { default, quiet }

enum class DSSearchFieldIcon { search, none }

/**
 * A text input for searching, with a search icon and a clear button. [onSearch] runs from the keyboard's search key,
 * and [clearLabel] is what a screen reader says for the clear button. A `quiet` [tone] is the filled field in every style,
 * with a height of its own. Without an [icon] the text starts at the field's padding.
 * [trailing] is one part at the end inside the field, after the clear button, as in `DSTextInput`.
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
    icon: DSSearchFieldIcon = DSSearchFieldIcon.search,
    trailing: (@Composable () -> Unit)? = null,
) {
    val style = DSTheme.component("searchField")
    val look = style.searchLook(tone)
    val disc = style.option("clear") == "filled"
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
        centred = style.option("align") == "center",
        keyboardActions = if (onSearch == null) KeyboardActions.Default else KeyboardActions { onSearch() },
        trailing =
            trailing?.let {
                val glass = if (icon == DSSearchFieldIcon.search) DSTheme.size.iconMd + DSTheme.space.sm else 0.dp
                FieldTrailing(style.stroke("trailingRule"), look.padX + glass + DSTheme.size.iconLg + DSTheme.space.sm, it)
            },
    ) { text ->
        Row(
            modifier = Modifier.fieldPadding(look.padX),
            horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon == DSSearchFieldIcon.search) DSGlyphMark(DSGlyph.search, DSTheme.size.iconMd, color = glyph)
            text(Modifier.weight(1f))
            FieldClearButton(
                visible = value.isNotEmpty(),
                label = clearLabel,
                enabled = press.takesInput,
                color = if (disc) look.discColor(DSTheme.colors) else glyph,
                modifier = if (disc && trailing == null) Modifier.discPlace(look) else Modifier,
                disc = disc,
            ) { onValueChange("") }
        }
    }
}

/** How a field of this [tone] looks. */
@Composable
internal fun DSComponentStyle.searchLook(tone: DSSearchFieldTone): FieldLook {
    val quiet = tone == DSSearchFieldTone.quiet
    val field = if (quiet) "filled" else option("field")
    return FieldLook(
        field = field,
        radius = radius(if (quiet) "quietRadius" else "radius"),
        stroke = stroke("stroke"),
        focusStroke = DSTheme.stroke.thick,
        height = size(if (quiet) "quietHeight" else "height"),
        padX = if (field == "underlined") DSTheme.space.none else DSTheme.space.md,
        fill = option("fieldFill"),
        line = option("lineColor"),
        placeholder = option("placeholderColor"),
    )
}

/** What the disc of a `filled` clear button draws in. */
internal fun FieldLook.discColor(colors: DSColors): Color =
    if (inverse) colors.textInverse.copy(alpha = colors.textInverse.alpha * INVERSE_DISC) else colors.textMuted

/** Puts the disc, not the larger button around it, `sm` from the field's end, or on the end of an underlined field. */
@Composable
private fun Modifier.discPlace(look: FieldLook): Modifier {
    val aroundDisc = (DSTheme.size.iconLg - DSTheme.size.iconSm) / 2
    return outset(end = aroundDisc + if (look.underlined) DSTheme.space.none else look.padX - DSTheme.space.sm)
}

private const val INVERSE_DISC = 0.7f
