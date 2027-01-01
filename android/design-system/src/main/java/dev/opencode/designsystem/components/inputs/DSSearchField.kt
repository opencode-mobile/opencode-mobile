package dev.opencode.designsystem.components.inputs

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.feedback.SizedSpinner
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.spec.DSColors
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor

enum class DSSearchFieldTone { default, quiet }

enum class DSSearchFieldIcon { search, none }

/**
 * A text input for searching, with a search icon and a clear button. [onSearch] runs from the keyboard's search key,
 * and [clearLabel] is what a screen reader says for the clear button. A `quiet` [tone] is the filled field in every style,
 * with a height of its own. Without an [icon] the text starts at the field's padding.
 * [trailing] is one part at the end inside the field, after the clear button, as in `DSTextInput`.
 *
 * While it is [busy] with what was typed, a Spinner stands in the place of the clear button. [busyLabel] is its name for a screen
 * reader, which skips it without one. [submit], [onSubmit] and [onEscape] are those of `DSTextInput`; with `auto` the Return key is the
 * one for a search. With [corrects] false the keyboard leaves what is typed as it is.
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
    busy: Boolean = false,
    busyLabel: String? = null,
    submit: DSTextInputSubmit = DSTextInputSubmit.auto,
    onSubmit: (() -> Unit)? = null,
    onFocusChange: ((Boolean) -> Unit)? = null,
    onEscape: (() -> Unit)? = null,
    corrects: Boolean = true,
) {
    val style = DSTheme.component("searchField")
    val look = style.searchLook(tone)
    val parts = style.searchParts(look)
    val press = rememberInputPress(enabled)
    val key = fieldSubmit(submit, onSubmit, usual = ImeAction.Search, onUsual = onSearch)
    FieldText(
        value = value,
        onValueChange = onValueChange,
        placeholder = placeholder,
        type = DSTheme.type.body,
        look = look,
        press = press,
        accessibilityLabel = accessibilityLabel,
        modifier = modifier,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = if (corrects) null else false, imeAction = key.key),
        centred = style.option("align") == "center",
        keyboardActions = key.actions,
        events = FieldEvents(onFocusChange, onEscape),
        trailing =
            trailing?.let {
                val glass = if (icon == DSSearchFieldIcon.search) parts.mark + DSTheme.space.sm else 0.dp
                FieldTrailing(style.stroke("trailingRule"), look.padX + glass + parts.clear.place + parts.clearGap, it)
            },
    ) { text ->
        Row(Modifier.fieldPadding(look.padX), verticalAlignment = Alignment.CenterVertically) {
            if (icon == DSSearchFieldIcon.search) {
                DSGlyphMark(DSGlyph.search, parts.mark, color = parts.markColor)
                Spacer(Modifier.width(DSTheme.space.sm))
            }
            text(Modifier.weight(1f))
            when {
                busy -> BusyMark(parts, busyLabel)
                parts.givesRoom && (value.isEmpty() || !press.takesInput) -> Unit
                else -> {
                    Spacer(Modifier.width(parts.clearGap))
                    FieldClearButton(
                        visible = value.isNotEmpty(),
                        label = clearLabel,
                        enabled = press.takesInput,
                        look = parts.clear,
                        modifier = if (parts.endsAtDisc && trailing == null) Modifier.discPlace(look) else Modifier,
                    ) { onValueChange("") }
                }
            }
        }
    }
}

/** What stands round the text of a Search Field. */
@Immutable
internal class SearchParts(
    val mark: Dp,
    val markColor: Color,
    val clear: ClearLook,
    val clearGap: Dp,
    /** The disc stands near the field's end, and not in the middle of a place that ends at the padding. */
    val endsAtDisc: Boolean,
    /** An empty field, and one that takes no input, has no place for the clear button. */
    val givesRoom: Boolean,
    val spinner: Dp,
    val spinnerPlace: Dp,
)

@Composable
internal fun DSComponentStyle.searchParts(look: FieldLook): SearchParts {
    val colors = DSTheme.colors
    val size = DSTheme.size
    val place = sizeBetween("clearPlace")
    val spinner = sizeBetween("spinner")
    val disc = if (option("clear") == "filled") sizeBetween("clearDisc") ?: size.iconSm else null
    val markColor = if (look.inverse) colors.textInverse else color("markColor")
    val clearColor = if (disc == null && look.inverse) colors.textInverse else look.discColor(colors, color("clearColor"))
    return SearchParts(
        mark = sizeBetween("mark") ?: size.iconMd,
        markColor = markColor,
        clear =
            ClearLook(
                place = place ?: size.iconLg,
                glyph = sizeBetween("clearGlyph") ?: disc ?: size.iconSm,
                color = clearColor,
                disc = disc,
                cross = colors.bg.takeIf { option("clearCross") == "bg" && !look.inverse },
            ),
        clearGap = sizeBetween("clearGap") ?: DSTheme.space.sm,
        endsAtDisc = disc != null && place == null,
        givesRoom = option("clearRoom") == "give",
        spinner = spinner ?: size.iconSm,
        spinnerPlace = spinner ?: place ?: size.iconLg,
    )
}

/** The Spinner of a busy field, `sm` after the text. */
@Composable
private fun BusyMark(
    parts: SearchParts,
    label: String?,
) {
    Spacer(Modifier.width(DSTheme.space.sm))
    Box(
        Modifier.size(parts.spinnerPlace).then(if (label == null) Modifier.clearAndSetSemantics {} else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalDSContentColor provides parts.markColor) {
            SizedSpinner(parts.spinner, accessibilityLabel = label)
        }
    }
}

/** How a field of this [tone] looks. */
@Composable
internal fun DSComponentStyle.searchLook(tone: DSSearchFieldTone): FieldLook {
    val quiet = tone == DSSearchFieldTone.quiet
    val field = if (quiet) "filled" else option("field")
    // The cursor and how the line moves are those of Text Input.
    val input = DSTheme.component("textInput")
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
        onEdge = option("strokePlace") == "edge",
        caret = input.option("caretColor"),
        disabled = sizeBetween("disabled")?.value,
        focusMove = input.focusMove(),
    )
}

/** What the disc of a `filled` clear button draws in: [usual], or part of the text colour on an `inverse` field. */
internal fun FieldLook.discColor(
    colors: DSColors,
    usual: Color = colors.textMuted,
): Color = if (inverse) colors.textInverse.copy(alpha = colors.textInverse.alpha * INVERSE_DISC) else usual

/** Puts the disc, not the larger button around it, `sm` from the field's end, or on the end of an underlined field. */
@Composable
private fun Modifier.discPlace(look: FieldLook): Modifier {
    val aroundDisc = (DSTheme.size.iconLg - DSTheme.size.iconSm) / 2
    return outset(end = aroundDisc + if (look.underlined) DSTheme.space.none else look.padX - DSTheme.space.sm)
}

private const val INVERSE_DISC = 0.7f
