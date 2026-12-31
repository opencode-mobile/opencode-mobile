// The state-based text fields keep their own copy of the text. These inputs show the value their caller holds.
@file:Suppress("DEPRECATION")

package dev.opencode.designsystem.components.inputs

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import dev.opencode.designsystem.components.overlays.entryField
import dev.opencode.designsystem.draw.DSAskedLayout
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSOverTint
import dev.opencode.designsystem.draw.DSPress
import dev.opencode.designsystem.draw.InField
import dev.opencode.designsystem.draw.dsContainer
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsFocusRing
import dev.opencode.designsystem.draw.offGlass
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.spec.DSChipsLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import androidx.compose.runtime.key as keyed

/**
 * A text field that turns what is typed into removable chips, such as the people a message goes to. Return, a comma and leaving
 * the field make a chip of the [value]; a name that is among the [tokens] already adds nothing. [onTokensChange] gets the new
 * list after every change. [removeLabel] is what a screen reader says for a chip's close button. [accessibilityLabel] is not
 * needed inside a `DSFormField`.
 */
@Composable
fun DSInputChips(
    tokens: List<DSChip>,
    onTokensChange: (List<DSChip>) -> Unit,
    value: String,
    onValueChange: (String) -> Unit,
    removeLabel: (String) -> String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    enabled: Boolean = true,
    error: Boolean = false,
    accessibilityLabel: String? = null,
    look: DSChipsLook? = null,
) {
    val style = DSTheme.component("inputChips", look)
    val frame = DSTheme.component("textInput").inputLook().with(fill = style.option("fieldFill"))
    val space = DSTheme.space
    val height = style.size("height")
    val press = rememberInputPress(enabled)
    val form = LocalFormField.current
    val wrong = error || form?.error != null
    val label = accessibilityLabel ?: form?.label
    val hasFocus by press.interactions.collectIsFocusedAsState()
    val field = remember { FocusRequester() }
    val closes = remember { mutableMapOf<String, FocusRequester>() }
    val inputMode = LocalInputModeManager.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // Chosen from the text field, which keeps the cursor and with it the keyboard on the screen.
    var choice by remember { mutableStateOf<Int?>(null) }
    val chosen = choice?.takeIf { hasFocus && it in tokens.indices }
    val touched by press.interactions.collectIsPressedAsState()
    LaunchedEffect(touched, hasFocus) { if (touched || !hasFocus) choice = null }

    fun choose(step: ChipStep): Boolean {
        if (chosen == null && (step == ChipStep.End || tokens.isEmpty())) return false
        if (chosen != null && step == ChipStep.Remove) onTokensChange(tokens - tokens[chosen])
        choice = chipChoice(chosen, tokens.size, step)
        return true
    }

    fun focusOf(index: Int) = tokens.getOrNull(index)?.let { closes.getOrPut(it.label) { FocusRequester() } } ?: field

    fun remove(index: Int) {
        // Before it goes, or the focus would be lost with it. A touch has not moved it here.
        if (inputMode.inputMode == InputMode.Keyboard) focusOf(index + 1).requestFocus()
        onTokensChange(tokens - tokens[index])
    }

    fun add(typed: String): Boolean {
        val new = newTokens(typed, tokens.map { it.label })
        onValueChange("")
        if (new.isNotEmpty()) onTokensChange(tokens + new.map { DSChip(it) })
        return typed.isNotBlank()
    }
    val pad = maxOf(space.xs, (frame.height - height) / 2)
    val sides = if (frame.underlined) 0.dp else frame.padX
    Box(
        modifier
            .fillMaxWidth()
            .dsDisabled(!press.enabled)
            .fieldFrame(frame, press.focused || hasFocus, wrong, isGround = true)
            .defaultMinSize(minHeight = frame.height)
            .semantics {
                label?.let { contentDescription = it }
                collectionInfo = CollectionInfo(rowCount = tokens.size, columnCount = 1)
            }.pointerInput(press.takesInput) { if (press.takesInput) detectTapGestures { field.requestFocus() } }
            .padding(vertical = pad)
            .padding(start = if (tokens.isEmpty()) sides else min(sides, pad.coerceAtLeast(space.xs)), end = sides),
        Alignment.CenterStart,
    ) {
        val (back, onwards) = listOf(Key.DirectionLeft, Key.DirectionRight).let { if (rtl) it.reversed() else it }
        InField {
            ChipLines(style.space("gap"), space.xs, DSTheme.size.touch * LEAST_TEXT_TOUCHES) {
                tokens.forEachIndexed { index, token ->
                    keyed(token.label) {
                        ForcedStateFor(false) {
                            Token(
                                token = token,
                                style = style,
                                removeLabel = removeLabel(token.label),
                                enabled = press.takesInput,
                                chosen = index == chosen,
                                focus = focusOf(index),
                                modifier = Modifier.semantics { collectionItemInfo = CollectionItemInfo(index, 1, 0, 1) },
                                onKey = { key ->
                                    when (key) {
                                        Key.Backspace, Key.Delete -> remove(index)
                                        onwards -> focusOf(index + 1).requestFocus()
                                        back -> if (index > 0) focusOf(index - 1).requestFocus()
                                        else -> return@Token false
                                    }
                                    true
                                },
                            ) { remove(index) }
                        }
                    }
                }
                TypedText(
                    value = value,
                    onValueChange = { if (',' in it) add(it) else onValueChange(it) },
                    placeholder = placeholder,
                    look = frame,
                    press = press,
                    label = label,
                    error = if (wrong) form?.error.orEmpty() else null,
                    modifier =
                        Modifier
                            .entryField()
                            .focusRequester(field)
                            .defaultMinSize(minHeight = height)
                            .padding(start = if (tokens.isEmpty()) 0.dp else space.xs),
                    onDone = { add(value) },
                    onLeave = { if (value.isNotBlank()) add(value) },
                    choice = chosen?.let { removeLabel(tokens[it].label) },
                    onStep = ::choose,
                    onEdit = { choice = null },
                )
            }
        }
    }
}

/** The names [typed] adds to those in [there]: split at its commas, without the spaces round them, and each only once. */
internal fun newTokens(
    typed: String,
    there: List<String>,
): List<String> =
    typed
        .split(',')
        .map { it.trim() }
        .filter { name -> name.isNotEmpty() && there.none { it.equals(name, ignoreCase = true) } }
        .distinctBy { it.lowercase() }

/** What a key asks of the chips: the one towards the start, the one towards the end, or to go. */
internal enum class ChipStep { Start, End, Remove }

/** The chip that is chosen after a [step] from [at] among [count], or null for the text field. The first step only chooses the last. */
internal fun chipChoice(
    at: Int?,
    count: Int,
    step: ChipStep,
): Int? =
    when {
        count == 0 -> null
        at == null -> (count - 1).takeIf { step != ChipStep.End }
        step == ChipStep.Start -> (at - 1).coerceAtLeast(0)
        step == ChipStep.End -> (at + 1).takeIf { it < count }
        else -> at.takeIf { it < count - 1 }
    }

/**
 * The text field after the chips. [onStep] hears the keys for the chips, at the beginning of the text or while there is a
 * [choice], and says whether it used them. A screen reader stays on the field and reads the
 * [choice] out. [onEdit] hears that the person went on in the text.
 */
@Composable
private fun TypedText(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String?,
    look: FieldLook,
    press: DSPress,
    label: String?,
    error: String?,
    modifier: Modifier,
    onDone: () -> Boolean,
    onLeave: () -> Unit,
    choice: String?,
    onStep: (ChipStep) -> Boolean,
    onEdit: () -> Unit,
) {
    val ink = look.ink(DSTheme.colors)
    val type = DSTheme.component("textInput").text("text")
    var held by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    val shown = if (held.text == value) held else TextFieldValue(value, TextRange(value.length))
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val leave by rememberUpdatedState(onLeave)
    var here by remember { mutableStateOf(false) }
    CompositionLocalProvider(LocalTextSelectionColors provides TextSelectionColors(ink.handle, ink.selection)) {
        BasicTextField(
            value = shown,
            onValueChange = {
                if (it.text != value || it.selection != shown.selection) onEdit()
                held = it
                if (it.text != value) onValueChange(it.text)
            },
            modifier =
                modifier
                    .onFocusChanged {
                        if (here && !it.isFocused) leave()
                        here = it.isFocused
                    }.onPreviewKeyEvent {
                        val step =
                            when (it.key) {
                                Key.Backspace -> ChipStep.Remove
                                Key.Delete -> ChipStep.Remove.takeIf { choice != null }
                                Key.DirectionLeft -> if (rtl) ChipStep.End else ChipStep.Start
                                Key.DirectionRight -> if (rtl) ChipStep.Start else ChipStep.End
                                else -> null
                            }
                        val atChips = choice != null || shown.selection == TextRange.Zero
                        when {
                            step == null || !atChips || it.type != KeyEventType.KeyDown -> false
                            // Held down to empty the text, Backspace stops at the chips.
                            step == ChipStep.Remove && it.nativeKeyEvent.repeatCount > 0 -> true
                            else -> onStep(step)
                        }
                    }.semantics {
                        error?.let { error(it) }
                    },
            enabled = press.takesInput,
            textStyle = type.text.merge(TextStyle(color = ink.text)),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (!onDone()) defaultKeyboardAction(ImeAction.Done) }),
            singleLine = true,
            visualTransformation = if (type.uppercase) UpperCase else VisualTransformation.None,
            interactionSource = press.interactions,
            cursorBrush = SolidColor(ink.text),
            decorationBox = { editable ->
                // Compose replaces a text field's own state description, so the choice is read out from here.
                val named =
                    Modifier.semantics {
                        (choice ?: label)?.let { text = AnnotatedString(it) }
                        if (choice != null) liveRegion = LiveRegionMode.Polite
                    }
                Box(named.fillMaxWidth(), Alignment.CenterStart) {
                    if (value.isEmpty() && placeholder != null) DSLabel(placeholder, type, color = ink.placeholder, maxLines = 1)
                    editable()
                }
            },
        )
    }
}

@Composable
private fun Token(
    token: DSChip,
    style: DSComponentStyle,
    removeLabel: String,
    enabled: Boolean,
    chosen: Boolean,
    focus: FocusRequester,
    modifier: Modifier,
    onKey: (Key) -> Boolean,
    onRemove: () -> Unit,
) {
    val space = DSTheme.space
    // Chips' own `ghost` has no shape to close.
    val word = style.option("fill").let { if (it == "ghost") "tonal" else it }
    val shape = style.shape("radius")
    val press = rememberDSPress(busy = !enabled)
    val marked = if (chosen) modifier.dsFocusRing(true, shape) else modifier
    DSContainer(dsFill(word, stroke = style.stroke("stroke")), shape, marked, clipContent = true) {
        Row(
            Modifier
                .width(
                    IntrinsicSize.Max,
                ).height(IntrinsicSize.Min)
                .defaultMinSize(minHeight = style.size("height"))
                .padding(start = space.md),
            Arrangement.spacedBy(space.xs),
            Alignment.CenterVertically,
        ) {
            token.leadingIcon?.let { DSGlyphMark(it, DSTheme.size.iconSm) }
            DSLabel(token.label, style.text("text"), Modifier.weight(1f, fill = false), maxLines = 1)
            Box(
                Modifier
                    .semantics { contentDescription = removeLabel }
                    .focusRequester(focus)
                    .onPreviewKeyEvent { it.type == KeyEventType.KeyDown && onKey(it.key) }
                    .innerPressable(press, onRemove, shape, DSOverTint(shape).offGlass(dsFill("ghost")))
                    .dsContainer(dsFill("ghost"), shape, press = press)
                    .fillMaxHeight()
                    .width(DSTheme.size.iconSm + space.sm * 2),
                Alignment.Center,
            ) { DSGlyphMark(DSGlyph.close, DSTheme.size.iconSm) }
        }
    }
}

/** Chips and then the text field on shared lines. The field takes what its line has left, or a new one when that is less than [least]. */
@Composable
private fun ChipLines(
    gap: Dp,
    lineGap: Dp,
    least: Dp,
    content: @Composable () -> Unit,
) = DSAskedLayout(
    contents = listOf(content),
    modifier = Modifier.fillMaxWidth(),
    narrowest = { least.roundToPx() },
    widest = { (parts) ->
        parts.dropLast(1).sumOf { it.maxIntrinsicWidth(Constraints.Infinity) + gap.roundToPx() } + least.roundToPx()
    },
) { (measurables), constraints, take ->
    val width = constraints.maxWidth
    val between = gap.roundToPx()
    val chips = measurables.dropLast(1).map { take(it, Constraints(maxWidth = width)) }
    val lines = chipLines(chips.map { it.width }, width, between, least.roundToPx())
    val taken = lines.last().sumOf { chips[it].width + between }
    val field = take(measurables.last(), Constraints.fixedWidth((width - taken).coerceAtLeast(0)))
    val rows: List<List<Placeable>> =
        lines.mapIndexed { index, line ->
            line.map(chips::get) +
                listOfNotNull(field.takeIf { index == lines.lastIndex })
        }
    val heights = rows.map { row -> row.maxOf { it.height } }
    layout(width, heights.sum() + lineGap.roundToPx() * (rows.size - 1)) {
        var y = 0
        rows.forEachIndexed { index, row ->
            var x = 0
            row.forEach {
                it.placeRelative(x, y + (heights[index] - it.height) / 2)
                x += it.width + between
            }
            y += heights[index] + lineGap.roundToPx()
        }
    }
}

/** Which chips of these [widths] stand on which line of [room]. The last line, perhaps empty, has at least [least] left for the text. */
internal fun chipLines(
    widths: List<Int>,
    room: Int,
    gap: Int,
    least: Int,
): List<List<Int>> {
    val lines = mutableListOf(mutableListOf<Int>())
    var used = 0
    widths.forEachIndexed { index, width ->
        if (lines.last().isNotEmpty() && used + width > room) {
            lines += mutableListOf<Int>()
            used = 0
        }
        lines.last() += index
        used += width + gap
    }
    if (lines.last().isNotEmpty() && room - used < least) lines += mutableListOf<Int>()
    return lines
}

private const val LEAST_TEXT_TOUCHES = 2.5f
