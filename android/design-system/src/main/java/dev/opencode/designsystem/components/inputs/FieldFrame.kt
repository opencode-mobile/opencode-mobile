// The state-based text fields keep their own copy of the text. These inputs show the value their caller holds.
@file:Suppress("DEPRECATION")

package dev.opencode.designsystem.components.inputs

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import dev.opencode.designsystem.components.layout.FillsRow
import dev.opencode.designsystem.components.overlays.entryField
import dev.opencode.designsystem.draw.DSGlyphDisc
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSOverTint
import dev.opencode.designsystem.draw.DSPress
import dev.opencode.designsystem.draw.InField
import dev.opencode.designsystem.draw.dsContainer
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsFocusRing
import dev.opencode.designsystem.draw.dsPressTint
import dev.opencode.designsystem.draw.focusRingRoom
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.ground
import dev.opencode.designsystem.draw.hoverOpacity
import dev.opencode.designsystem.draw.offGlass
import dev.opencode.designsystem.draw.onOwnGround
import dev.opencode.designsystem.draw.overlayOpacity
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.spec.DSColors
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

/** The settings the four fields share: Text Input, Text Area, Search Field and Select. */
@Immutable
internal class FieldLook(
    val field: String,
    radius: Dp,
    val stroke: Dp,
    val focusStroke: Dp,
    val height: Dp,
    val padX: Dp,
    /** What a `filled` or `outlined` field has for a ground: `auto` is its own. */
    val fill: String = "auto",
    /** The line of a field in use: `focus` or `accent`. The keyboard's ring round anything else stays in `focus`. */
    val focusColor: String = "focus",
    /** The line of a `filled` field at rest, `border` or `borderSoft`. */
    val line: String = "border",
    /** `textMuted` or `textFaint`. An `inverse` field has its own. */
    val placeholder: String = "textMuted",
    /** The line of a field with something wrong, never thinner than [stroke]. */
    val errorStroke: Dp = 0.dp,
    /** The line stands half outside the field's edge, and not inside of it. */
    val onEdge: Boolean = false,
    /** The cursor: `auto` or `onAccentSoft`. */
    val caret: String = "auto",
    /** How strong a disabled field is, or null for the style's usual share. */
    val disabled: Float? = null,
    /** How the line of a field in use comes and goes, or null for at once. */
    val focusMove: FiniteAnimationSpec<Float>? = null,
) {
    val underlined = field == "underlined"
    val inverse = field == "inverse"

    /** An underline runs the whole width, so it has no corners. */
    val radius = if (underlined) radius * 0 else radius
    val shape = dsShape(this.radius)

    /** This look with some of it changed. */
    fun with(
        radius: Dp = this.radius,
        padX: Dp = this.padX,
        fill: String = this.fill,
    ) = FieldLook(
        field = field,
        radius = radius,
        stroke = stroke,
        focusStroke = focusStroke,
        height = height,
        padX = padX,
        fill = fill,
        focusColor = focusColor,
        line = line,
        placeholder = placeholder,
        errorStroke = errorStroke,
        onEdge = onEdge,
        caret = caret,
        disabled = disabled,
        focusMove = focusMove,
    )
}

internal fun FieldLook.background(colors: DSColors): Color =
    when {
        underlined -> Color.Transparent
        inverse -> usualBackground(colors)
        fill == "surface" -> colors.surface
        fill == "bg" -> colors.bg
        fill == "deep" -> colors.bgDeep
        else -> usualBackground(colors)
    }

private fun FieldLook.usualBackground(colors: DSColors): Color =
    when (field) {
        "filled" -> colors.surfaceSunken
        "inverse" -> colors.surfaceInverse
        else -> colors.surface
    }

/** How thick the line of a field at rest is. */
internal fun FieldLook.restingLine(thin: Dp): Dp =
    when (field) {
        "filled" -> stroke
        "inverse" -> stroke * 0
        else -> maxOf(stroke, thin)
    }

/** How thick the line is of a field that is not in use. */
internal fun FieldLook.restingWidth(
    thin: Dp,
    isError: Boolean,
    readOnly: Boolean,
): Dp =
    when {
        readOnly -> thin
        isError -> maxOf(errorStroke, stroke, thin)
        else -> restingLine(thin)
    }

/** What is drawn on a field's background. [selection] lies behind selected text. */
@Immutable
internal class FieldInk(
    val text: Color,
    val placeholder: Color,
    val glyph: Color,
    val handle: Color,
    val selection: Color,
    val caret: Color = text,
)

internal fun FieldLook.ink(colors: DSColors): FieldInk =
    if (inverse) {
        val ink = colors.textInverse
        FieldInk(ink, ink.copy(alpha = ink.alpha * INVERSE_PLACEHOLDER), ink, ink, ink.copy(alpha = ink.alpha * INVERSE_SELECTION))
    } else {
        FieldInk(
            text = colors.text,
            placeholder = if (placeholder == "textFaint") colors.textFaint else colors.textMuted,
            glyph = colors.textMuted,
            handle = colors.accentText,
            selection = colors.accentSoft,
            caret = if (caret == "onAccentSoft") colors.onAccentSoft else colors.text,
        )
    }

/** The line of a field nothing is wrong with and nobody is in. Without a fill it is all there is of the field. */
internal fun FieldLook.restingLineColor(colors: DSColors): Color =
    when {
        field != "filled" -> colors.borderControl
        line == "borderSoft" -> colors.borderSoft
        else -> colors.border
    }

/** The line of a field that is in use. */
internal fun FieldLook.lineInUse(colors: DSColors): Color = if (focusColor == "accent") colors.accent else colors.focus

/** The line of a field. One with something wrong keeps the danger line while it is in use. */
internal fun FieldLook.lineColor(
    colors: DSColors,
    focused: Boolean,
    isError: Boolean,
    readOnly: Boolean = false,
): Color =
    when {
        isError -> colors.danger
        focused -> lineInUse(colors)
        readOnly -> colors.textSubtle
        else -> restingLineColor(colors)
    }

/** The look of `textInput` and the components that extend it. */
@Composable
internal fun DSComponentStyle.inputLook(): FieldLook {
    // A size between two steps does not go on to what extends the component.
    val input = if (id == "textInput") this else DSTheme.component("textInput")
    return FieldLook(
        field = option("field"),
        radius = radius("radius"),
        stroke = stroke("stroke"),
        focusStroke = stroke("focusStroke"),
        height = size("height"),
        padX = space("padX"),
        fill = option("fieldFill"),
        focusColor = option("focusColor"),
        line = option("lineColor"),
        placeholder = option("placeholderColor"),
        errorStroke = stroke("errorStroke"),
        onEdge = option("strokePlace") == "edge",
        caret = option("caretColor"),
        disabled = input.sizeBetween("disabled")?.value,
        focusMove = input.focusMove(),
    )
}

/** How the line of a field in use moves by the settings of `textInput`. Null is at once, which it also is without a word of the style. */
internal fun DSComponentStyle.focusMove(): FiniteAnimationSpec<Float>? = move<Float>("focus", snap()).takeUnless { it is SnapSpec<*> }

/** The line round a field, or under it. */
@Immutable
private class FieldLine(
    val color: Color,
    val width: Dp,
)

/** From the line of a field at rest, at 0, to that of one in use, at 1. */
@Composable
private fun shareInUse(
    focused: Boolean,
    move: FiniteAnimationSpec<Float>?,
): () -> Float {
    val target = if (focused) 1f else 0f
    if (move == null) return { target }
    val share = animateFloatAsState(target, move, label = "field in use")
    return { share.value }
}

/** Background and line of a field. The line is drawn over the edge, so a thicker one on focus does not move the text. */
@Composable
internal fun Modifier.fieldFrame(
    look: FieldLook,
    focused: Boolean,
    isError: Boolean,
    readOnly: Boolean = false,
    press: DSPress? = null,
    /** Other components stand in it, so nothing shows through its fill. */
    isGround: Boolean = false,
): Modifier {
    val colors = DSTheme.colors
    val thin = DSTheme.stroke.thin
    val own = if (readOnly) Color.Transparent else look.background(colors)
    val background = onOwnGround(if (isGround) colors.ground(own) else own)
    val rest = FieldLine(look.lineColor(colors, focused = false, isError, readOnly), look.restingWidth(thin, isError, readOnly))
    val inUse = FieldLine(look.lineColor(colors, focused = true, isError, readOnly), maxOf(look.focusStroke, thin))
    val share = shareInUse(focused, look.focusMove)
    val tint = colors.text
    val state = DSTheme.state
    val tinted =
        if (press == null) {
            Modifier
        } else {
            Modifier.dsPressTint(press, look.shape, tint, state.overlayOpacity(DSTheme.elevation.none), state.hoverOpacity())
        }
    return drawBehind {
        drawRoundRect(background, cornerRadius = CornerRadius(minOf(look.radius.toPx(), size.minDimension / 2)))
    }.then(tinted).drawBehind {
        val line = rest.towards(inUse, share())
        val dash = if (readOnly) PathEffect.dashPathEffect(floatArrayOf(line.width.toPx() * DASH, line.width.toPx() * DASH)) else null
        drawFieldLine(look, line, dash)
    }
}

private fun FieldLine.towards(
    other: FieldLine,
    share: Float,
): FieldLine =
    when {
        share <= 0f -> this
        share >= 1f -> other
        else -> FieldLine(lerp(color, other.color, share), lerp(width, other.width, share))
    }

private fun DrawScope.drawFieldLine(
    look: FieldLook,
    line: FieldLine,
    dash: PathEffect?,
) {
    val stroke = line.width.toPx()
    if (stroke <= 0f) return
    if (look.underlined) {
        val y = size.height - stroke / 2
        drawLine(line.color, Offset(0f, y), Offset(size.width, y), stroke, pathEffect = dash)
        return
    }
    val inset = if (look.onEdge) 0f else stroke / 2
    val radius = minOf(look.radius.toPx(), size.minDimension / 2)
    drawRoundRect(
        color = line.color,
        topLeft = Offset(inset, inset),
        size = Size(size.width - inset * 2, size.height - inset * 2),
        cornerRadius = CornerRadius((radius - inset).coerceAtLeast(0f)),
        style = Stroke(stroke, pathEffect = dash),
    )
}

/**
 * The editable text of a field inside its frame. [arrange] lays out the text it is given, with any icons and
 * padding; the whole frame takes a tap.
 */
@Composable
internal fun FieldText(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String?,
    type: DSTypeRole,
    look: FieldLook,
    press: DSPress,
    accessibilityLabel: String?,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    readOnly: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    transformation: VisualTransformation = VisualTransformation.None,
    /** The lines of a field that takes several; null for one line. */
    lines: IntRange? = null,
    /** What stands at the end inside the field, a target of its own. */
    trailing: FieldTrailing? = null,
    /** Puts the placeholder, and the cursor beside it, in the middle. What is typed starts at the start. */
    centred: Boolean = false,
    /** Cuts what is typed or pasted, but no word that is still being composed. */
    maxLength: Int? = null,
    /** Cuts a placeholder that is longer. */
    placeholderLines: Int = lines?.last ?: 1,
    events: FieldEvents = FieldEvents.None,
    arrange: @Composable (text: @Composable (Modifier) -> Unit) -> Unit,
) {
    val colors = DSTheme.colors
    val ink = look.ink(colors)
    val form = LocalFormField.current
    val wrong = isError || form?.error != null
    val message = form?.error.orEmpty()
    val label = accessibilityLabel ?: form?.label
    val hasFocus by press.interactions.collectIsFocusedAsState()
    val focused = press.focused || hasFocus
    val row = LocalFieldRow.current
    row?.Tells(isInUse = focused, isWrong = wrong)
    val focus = LocalFocusManager.current
    val typed = rememberFieldTyped(value, onValueChange, maxLength)
    val isEmpty = typed.shown.text.isEmpty()
    val align = if (centred && isEmpty) TextAlign.Center else TextAlign.Unspecified
    val strength = look.disabled ?: DSTheme.state.disabledOpacity
    // Merged into the field, the way a label inside it would be; a content description would hide the value.
    val named = if (label == null) Modifier else Modifier.semantics { text = AnnotatedString(label) }
    // Without a frame of its own a field needs room for text larger than its height.
    val room = if (row == null) Modifier else Modifier.padding(vertical = DSTheme.space.sm)
    CompositionLocalProvider(LocalTextSelectionColors provides TextSelectionColors(ink.handle, ink.selection)) {
        WrappedInput(typed) { onTyped ->
            BasicTextField(
                value = typed.shown,
                onValueChange = onTyped,
                modifier =
                    modifier
                        .then(FillsRow)
                        .entryField()
                        .focusShape(if (look.inverse) focusRingRoom() else 0.dp)
                        .fillMaxWidth()
                        // What stands at the end is not disabled with the field.
                        .dsDisabled(!press.enabled && trailing == null, strength)
                        .then(if (lines == null) Modifier else Modifier.tabMovesOn(focus))
                        .hears(events)
                        .semantics { if (wrong) error(message) },
                enabled = press.takesInput,
                readOnly = readOnly,
                textStyle = type.text.merge(TextStyle(color = ink.text, textAlign = align)),
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                singleLine = lines == null,
                minLines = lines?.first ?: 1,
                maxLines = lines?.last ?: 1,
                visualTransformation = if (type.uppercase && transformation == VisualTransformation.None) UpperCase else transformation,
                interactionSource = press.interactions,
                cursorBrush = SolidColor(ink.caret),
                decorationBox = { editable ->
                    val field: @Composable () -> Unit = {
                        Box(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .dsDisabled(!press.enabled && trailing != null, strength)
                                    // `focus` can match the inverse fill, so that field shows the ring outside itself instead of a line.
                                    .dsFocusRing(focused && look.inverse, look.shape)
                                    .then(
                                        if (row == null) {
                                            Modifier.fieldFrame(look, focused && !look.inverse, wrong, readOnly)
                                        } else {
                                            Modifier.rowFrame(row, ring = readOnly && press.focused)
                                        },
                                    ).defaultMinSize(minHeight = look.height),
                            contentAlignment = Alignment.CenterStart,
                            propagateMinConstraints = true,
                        ) {
                            InField {
                                arrange { place ->
                                    Box(
                                        place.then(named).then(room),
                                        contentAlignment = if (lines == null) Alignment.CenterStart else Alignment.TopStart,
                                    ) {
                                        if (isEmpty && placeholder != null) {
                                            DSLabel(
                                                placeholder,
                                                type,
                                                if (centred) Modifier.fillMaxWidth() else Modifier,
                                                color = ink.placeholder,
                                                maxLines = placeholderLines,
                                                align = align,
                                            )
                                        }
                                        editable()
                                    }
                                }
                            }
                        }
                    }
                    if (trailing == null) field() else TrailingInField(trailing, look, press, field)
                },
            )
        }
    }
}

/** Tab leaves a field of several lines as it does any other, or a keyboard could never get out of it. */
private fun Modifier.tabMovesOn(focus: FocusManager): Modifier =
    onPreviewKeyEvent { event ->
        if (event.key != Key.Tab || event.isCtrlPressed || event.isAltPressed) return@onPreviewKeyEvent false
        if (event.type == KeyEventType.KeyDown) focus.moveFocus(if (event.isShiftPressed) FocusDirection.Previous else FocusDirection.Next)
        true
    }

/** How a clear button looks: a cross, or with [disc] a filled circle that has the cross cut out of it, or in [cross] on it. */
@Immutable
internal class ClearLook(
    /** The width of the place it stands in the middle of. */
    val place: Dp,
    val glyph: Dp,
    val color: Color,
    val disc: Dp? = null,
    val cross: Color? = null,
)

@Composable
private fun usualClear() = ClearLook(DSTheme.size.iconLg, DSTheme.size.iconSm, DSTheme.colors.textMuted)

/**
 * Empties a field. It keeps its place while [visible] is false, so the text does not jump. With [enabled] false it is
 * drawn but takes no taps; the field dims it.
 */
@Composable
internal fun FieldClearButton(
    visible: Boolean,
    label: String?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    look: ClearLook = usualClear(),
    onClear: () -> Unit,
) {
    if (!visible) {
        Box(modifier.size(look.place).alpha(0f))
        return
    }
    // A field held in the focused state does not hold its button in it too.
    ForcedStateFor(false) { ClearMark(label, enabled, look, onClear, modifier) }
}

@Composable
private fun ClearMark(
    label: String?,
    enabled: Boolean,
    look: ClearLook,
    onClear: () -> Unit,
    modifier: Modifier,
) {
    val press = rememberDSPress(busy = !enabled)
    val shape = dsShape(DSTheme.shape.full)
    val fill = dsFill("ghost").copy(content = look.color)
    Box(
        modifier =
            modifier
                .semantics { label?.let { contentDescription = it } }
                .innerPressable(press, onClear, shape, DSOverTint(shape).offGlass(fill))
                .dsContainer(fill, shape, press = press)
                .size(look.place),
        contentAlignment = Alignment.Center,
    ) {
        if (look.disc == null) {
            DSGlyphMark(DSGlyph.close, look.glyph, color = look.color)
        } else {
            DSGlyphDisc(DSGlyph.close, look.disc, look.color, cross = look.glyph, crossColor = look.cross)
        }
    }
}

/** Upper case one character at a time, so the cursor's place stays the same. */
internal object UpperCase : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val upper = String(CharArray(text.length) { text[it].uppercaseChar() })
        return TransformedText(AnnotatedString(upper), OffsetMapping.Identity)
    }
}

/** Length of a read-only line's dashes, in line widths. */
private const val DASH = 3f

// How strongly an inverse field's text colour draws its placeholder and its selection.
private const val INVERSE_PLACEHOLDER = 0.7f
private const val INVERSE_SELECTION = 0.3f
