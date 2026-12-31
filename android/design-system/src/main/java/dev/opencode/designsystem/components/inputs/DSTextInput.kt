// The state-based text fields keep their own copy of the text. These inputs show the value their caller holds.
@file:Suppress("DEPRECATION")

package dev.opencode.designsystem.components.inputs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTextInputLook
import dev.opencode.designsystem.theme.DSTheme

/** `url`, `username` and `filter` are taken as they are typed, without correction. `username` offers what the system has saved. */
enum class DSTextInputKind { plain, secure, number, email, url, username, filter }

enum class DSTextInputAdornment { none, leadingIcon, trailingIcon, clear }

/** The keyboard's Return key: on to the next field, out of the field, or neither, as to open what is typed. `auto` is the platform's. */
enum class DSTextInputSubmit { auto, next, done, go }

/**
 * One line of text the user types. [adornment] says what sits next to the text; without a [leadingIcon] or
 * [trailingIcon] it is the usual icon for the [kind]. [accessibilityLabel] is not needed inside a `DSFormField`. Always
 * pass a [clearLabel] with the `clear` adornment: it is what a screen reader says for that button.
 *
 * [trailing] is one part at the end inside the field: a `DSIconButton`, a compact or `mini` `DSButton`, or a `DSIcon`. It is pressed by
 * itself, and is not disabled with the field. A Button shows its glyph alone when the text would get too narrow.
 *
 * [onSubmit] runs after what [submit] does. [imeAction] and [onImeAction] are for a key that [submit] has no word for, and count
 * with `auto`.
 * [maxLength] cuts what is typed or pasted, but no word that is still being composed; nothing says that there is a limit, so the caller
 * writes it. [onEscape] takes the key of a keyboard of its own.
 *
 * [capitalization] is what the keyboard begins with a capital by itself, and nothing when it is left out.
 *
 * [look] is for a field that differs from the others, such as a `quiet` one in a panel.
 */
@Composable
fun DSTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    kind: DSTextInputKind = DSTextInputKind.plain,
    adornment: DSTextInputAdornment = DSTextInputAdornment.none,
    leadingIcon: DSGlyph? = null,
    trailingIcon: DSGlyph? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    error: Boolean = false,
    accessibilityLabel: String? = null,
    clearLabel: String? = null,
    imeAction: ImeAction = ImeAction.Default,
    onImeAction: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    look: DSTextInputLook? = null,
    submit: DSTextInputSubmit = DSTextInputSubmit.auto,
    onSubmit: (() -> Unit)? = null,
    maxLength: Int? = null,
    onFocusChange: ((Boolean) -> Unit)? = null,
    onEscape: (() -> Unit)? = null,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Unspecified,
) {
    val row = LocalFieldRow.current
    val style = row?.style ?: DSTheme.component("textInput", look)
    val look = row?.look ?: style.inputLook()
    val press = rememberInputPress(enabled)
    val space = DSTheme.space
    val size = DSTheme.size
    val beside =
        when (adornment) {
            DSTextInputAdornment.none -> 0.dp
            DSTextInputAdornment.leadingIcon, DSTextInputAdornment.trailingIcon -> size.iconMd + space.sm
            DSTextInputAdornment.clear -> size.iconLg + space.sm
        }
    val secure = kind == DSTextInputKind.secure
    val key = fieldSubmit(submit, onSubmit, usual = imeAction, onUsual = onImeAction)
    FieldText(
        value = value,
        onValueChange = onValueChange,
        placeholder = placeholder,
        type = style.text("text"),
        look = look,
        press = press,
        accessibilityLabel = accessibilityLabel,
        modifier = if (kind == DSTextInputKind.username) modifier.semantics { contentType = ContentType.Username } else modifier,
        isError = error,
        readOnly = readOnly,
        keyboardOptions =
            KeyboardOptions(
                capitalization = capitalization,
                keyboardType = kind.keyboard,
                autoCorrectEnabled = kind == DSTextInputKind.plain,
                imeAction = key.key,
            ),
        keyboardActions = key.actions,
        transformation = if (secure) PasswordVisualTransformation() else VisualTransformation.None,
        trailing = trailing?.let { FieldTrailing(style.stroke("trailingRule"), look.padX + beside, it) },
        maxLength = maxLength,
        events = FieldEvents(onFocusChange, onEscape),
    ) { text ->
        Row(
            modifier = Modifier.fieldPadding(look.padX),
            horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val muted = DSTheme.colors.textMuted
            if (adornment == DSTextInputAdornment.leadingIcon) {
                DSGlyphMark(leadingIcon ?: kind.glyph, DSTheme.size.iconMd, color = muted)
            }
            text(Modifier.weight(1f))
            when (adornment) {
                DSTextInputAdornment.trailingIcon -> DSGlyphMark(trailingIcon ?: kind.glyph, DSTheme.size.iconMd, color = muted)
                DSTextInputAdornment.clear ->
                    FieldClearButton(value.isNotEmpty() && !readOnly, clearLabel, press.takesInput) { onValueChange("") }
                else -> Unit
            }
        }
    }
}

private val DSTextInputKind.keyboard: KeyboardType
    get() =
        when (this) {
            DSTextInputKind.plain -> KeyboardType.Text
            DSTextInputKind.secure -> KeyboardType.Password
            DSTextInputKind.number -> KeyboardType.Decimal
            DSTextInputKind.email -> KeyboardType.Email
            // With the keyboard for addresses an empty field no longer offers to paste.
            DSTextInputKind.url -> KeyboardType.Ascii
            DSTextInputKind.username, DSTextInputKind.filter -> KeyboardType.Text
        }

private val DSTextInputKind.glyph: DSGlyph
    get() =
        when (this) {
            DSTextInputKind.plain -> DSGlyph.edit
            DSTextInputKind.secure -> DSGlyph.lock
            DSTextInputKind.number -> DSGlyph.card
            DSTextInputKind.email -> DSGlyph.mail
            DSTextInputKind.url -> DSGlyph.link
            DSTextInputKind.username -> DSGlyph.user
            DSTextInputKind.filter -> DSGlyph.filter
        }
