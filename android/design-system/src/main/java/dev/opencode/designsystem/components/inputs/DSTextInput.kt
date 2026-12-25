// The state-based text fields keep their own copy of the text. These inputs show the value their caller holds.
@file:Suppress("DEPRECATION")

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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

enum class DSTextInputKind { plain, secure, number, email }

enum class DSTextInputAdornment { none, leadingIcon, trailingIcon, clear }

/**
 * One line of text the user types. [adornment] says what sits next to the text; without a [leadingIcon] or
 * [trailingIcon] it is the usual icon for the [kind]. [accessibilityLabel] is not needed inside a `DSFormField`. Always
 * pass a [clearLabel] with the `clear` adornment: it is what a screen reader says for that button.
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
) {
    val style = DSTheme.component("textInput")
    val look = style.inputLook()
    val press = rememberInputPress(enabled)
    val secure = kind == DSTextInputKind.secure
    FieldText(
        value = value,
        onValueChange = onValueChange,
        placeholder = placeholder,
        type = style.text("text"),
        look = look,
        press = press,
        accessibilityLabel = accessibilityLabel,
        modifier = modifier,
        isError = error,
        readOnly = readOnly,
        keyboardOptions =
            KeyboardOptions(
                keyboardType = kind.keyboard,
                autoCorrectEnabled = kind == DSTextInputKind.plain,
                imeAction = imeAction,
            ),
        keyboardActions = if (onImeAction == null) KeyboardActions.Default else KeyboardActions { onImeAction() },
        transformation = if (secure) PasswordVisualTransformation() else VisualTransformation.None,
    ) { text ->
        Row(
            modifier = Modifier.padding(horizontal = look.padX),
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
                    FieldClearButton(value.isNotEmpty() && press.takesInput && !readOnly, clearLabel) { onValueChange("") }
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
        }

private val DSTextInputKind.glyph: DSGlyph
    get() =
        when (this) {
            DSTextInputKind.plain -> DSGlyph.edit
            DSTextInputKind.secure -> DSGlyph.lock
            DSTextInputKind.number -> DSGlyph.card
            DSTextInputKind.email -> DSGlyph.mail
        }
