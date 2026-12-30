// The state-based text fields keep their own copy of the text. These inputs show the value their caller holds.
@file:Suppress("DEPRECATION")

package dev.opencode.designsystem.components.inputs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.data.tabular
import dev.opencode.designsystem.components.feedback.animationsAreOff
import dev.opencode.designsystem.components.overlays.entryField
import dev.opencode.designsystem.draw.DSAskedLayout
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.InField
import dev.opencode.designsystem.draw.RejectsWhen
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape
import kotlinx.coroutines.delay

enum class DSCodeInputLength { six, four }

enum class DSCodeInputKind { digits, secure }

/**
 * A short code of digits, one in a cell, or one dot each in a style that never shows which they are. To the system it is one text field, so a pasted code, one from a message and a password
 * manager fill it at once. [onComplete] gets the code when a person fills the last cell. [accessibilityLabel] is not needed inside
 * a `DSFormField`.
 */
@Composable
fun DSCodeInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    length: DSCodeInputLength = DSCodeInputLength.six,
    kind: DSCodeInputKind = DSCodeInputKind.digits,
    enabled: Boolean = true,
    error: Boolean = false,
    accessibilityLabel: String? = null,
    onComplete: (String) -> Unit = {},
) {
    val count = if (length == DSCodeInputLength.four) 4 else 6
    val secure = kind == DSCodeInputKind.secure
    val press = rememberInputPress(enabled)
    val form = LocalFormField.current
    val wrong = error || form?.error != null
    val message = form?.error.orEmpty()
    RejectsWhen(wrong && press.takesInput)
    val label = accessibilityLabel ?: form?.label
    val hasFocus by press.interactions.collectIsFocusedAsState()
    val clear = TextSelectionColors(Color.Transparent, Color.Transparent)
    CompositionLocalProvider(LocalTextSelectionColors provides clear) {
        BasicTextField(
            // The next digit always goes at the end, wherever the tap was.
            value = TextFieldValue(value, TextRange(value.length)),
            onValueChange = { typed ->
                val code = codeDigits(typed.text, count)
                if (code != value) {
                    onValueChange(code)
                    if (code.length == count) onComplete(code)
                }
            },
            modifier =
                modifier
                    .entryField()
                    .focusShape()
                    .fillMaxWidth()
                    .dsDisabled(!press.enabled)
                    .semantics {
                        contentType = ContentType.SmsOtpCode
                        if (wrong) error(message)
                    },
            enabled = press.takesInput,
            keyboardOptions =
                KeyboardOptions(
                    keyboardType = if (secure) KeyboardType.NumberPassword else KeyboardType.Number,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Done,
                ),
            singleLine = true,
            visualTransformation = if (secure) PasswordVisualTransformation() else VisualTransformation.None,
            interactionSource = press.interactions,
            textStyle = TextStyle(color = Color.Transparent),
            cursorBrush = SolidColor(Color.Transparent),
            decorationBox = { editable ->
                val named = if (label == null) Modifier else Modifier.semantics { text = AnnotatedString(label) }
                Box(named) {
                    Cells(
                        shown = if (secure) DOT.repeat(value.length) else value,
                        count = count,
                        focused = press.focused || hasFocus,
                        blinks = hasFocus,
                        wrong = wrong,
                    )
                    // Under every cell, so holding a finger on any of them offers to paste.
                    Box(Modifier.matchParentSize().alpha(0f), propagateMinConstraints = true) { editable() }
                }
            },
        )
    }
}

/** The first [count] digits in [typed], from any script, written 0 to 9. */
internal fun codeDigits(
    typed: String,
    count: Int,
): String =
    typed
        .filter { it.isDigit() }
        .take(count)
        .map { it.digitToInt().digitToChar() }
        .joinToString("")

@Composable
private fun Cells(
    shown: String,
    count: Int,
    focused: Boolean,
    blinks: Boolean,
    wrong: Boolean,
) {
    val style = DSTheme.component("codeInput")
    val look =
        FieldLook(
            style.option("field"),
            style.radius("radius"),
            style.stroke("stroke"),
            style.stroke("focusStroke"),
            style.size("height"),
            0.dp,
        )
    if (look.field == "dots") return Dots(shown.length, count, focused, wrong, look, style)
    val type = style.text("text").tabular()
    val here = if (focused) shown.length.coerceAtMost(count - 1) else -1
    CellRow(style.space("gap"), if (style.option("split") == "middle") DSTheme.space.md else 0.dp, look.height * WIDEST) {
        repeat(count) { index ->
            Box(
                Modifier
                    .fieldFrame(look, focused = index == here, isError = wrong)
                    .defaultMinSize(minHeight = look.height)
                    .padding(vertical = DSTheme.space.xs),
                Alignment.Center,
            ) {
                val digit = shown.getOrNull(index)
                // An empty one is as tall as the others.
                InField { DSLabel(digit?.toString() ?: " ", type, color = DSTheme.colors.text, maxLines = 1) }
                if (digit == null && index == here) Caret(type.lineHeight(), blinks, shown)
            }
        }
    }
}

/** A disc for every digit, filled once that is typed. It shows how many there are and never which. */
@Composable
private fun Dots(
    typed: Int,
    count: Int,
    focused: Boolean,
    wrong: Boolean,
    look: FieldLook,
    style: DSComponentStyle,
) {
    val colors = DSTheme.colors
    val side = DSTheme.size.iconSm
    val thin = DSTheme.stroke.thin
    val filled = style.dotColor(wrong)
    val split = if (style.option("split") == "middle") DSTheme.space.md else 0.dp
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = DSTheme.size.touch).clearAndSetSemantics {},
            Arrangement.spacedBy(style.space("gap"), Alignment.CenterHorizontally),
            Alignment.CenterVertically,
        ) {
            repeat(count) { index ->
                val here = focused && index == typed
                val line =
                    if (wrong) {
                        colors.danger
                    } else if (here) {
                        look.lineInUse(colors)
                    } else {
                        colors.borderControl
                    }
                val width = if (here) maxOf(look.focusStroke, thin) else maxOf(look.stroke, thin)
                val shape = dsShape(DSTheme.shape.full)
                Box(
                    Modifier
                        .padding(start = if (index == count / 2) split else 0.dp)
                        .size(side)
                        .then(if (index < typed) Modifier.background(filled, shape) else Modifier.border(width, line, shape)),
                )
            }
        }
    }
}

/** The colour of the dot of a typed digit. */
@Composable
internal fun DSComponentStyle.dotColor(wrong: Boolean): Color =
    when {
        wrong -> DSTheme.colors.danger
        option("dotColor") == "success" -> DSTheme.colors.success
        else -> DSTheme.colors.text
    }

/** Stands in the cell of the next digit. It starts anew with every digit [typed], and stays when animations are off. */
@Composable
private fun Caret(
    height: Dp,
    blinks: Boolean,
    typed: String,
) {
    val still = !blinks || animationsAreOff()
    val half = DSTheme.motion.cycle / 2L
    var on by remember { mutableStateOf(true) }
    LaunchedEffect(still, typed) {
        on = true
        while (!still) {
            delay(half)
            on = !on
        }
    }
    val color = DSTheme.colors.focus
    Box(Modifier.size(DSTheme.stroke.thick, height).background(if (on) color else Color.Transparent))
}

/** Cells of one width, at most [widest], from left to right in every language. They stand at the reading start when there is room left. */
@Composable
private fun CellRow(
    gap: Dp,
    split: Dp,
    widest: Dp,
    cells: @Composable () -> Unit,
) = DSAskedLayout(
    contents = listOf(cells),
    modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
    narrowest = { (each) ->
        val cell = each.maxOf { it.minIntrinsicWidth(Constraints.Infinity) }
        (cell + gap.roundToPx()) * each.size - gap.roundToPx() + split.roundToPx()
    },
    widest = { (each) -> (widest + gap).roundToPx() * each.size - gap.roundToPx() + split.roundToPx() },
) { (measurables), constraints, take ->
    val count = measurables.size
    val between = gap.roundToPx()
    val middle = split.roundToPx()
    val taken = between * (count - 1) + middle
    val width = ((constraints.maxWidth - taken) / count).coerceIn(0, widest.roundToPx())
    val placed = measurables.map { take(it, Constraints.fixedWidth(width)) }
    val height = placed.maxOf { it.height }
    val left = if (layoutDirection == LayoutDirection.Rtl) constraints.maxWidth - width * count - taken else 0
    layout(constraints.maxWidth, height) {
        placed.forEachIndexed { index, cell -> cell.place(left + index * (width + between) + if (index >= count / 2) middle else 0, 0) }
    }
}

private const val DOT = "•"

/** The width of a cell, at most, as a share of its height. */
private const val WIDEST = 1.2f
