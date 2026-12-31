package dev.opencode.designsystem.components.actions

import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.components.primitives.ink
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSMark
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.LocalDSOnSolid
import dev.opencode.designsystem.draw.cased
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.focusRingColor
import dev.opencode.designsystem.draw.focusRingRoom
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.hoverOnWords
import dev.opencode.designsystem.draw.hoverOpacity
import dev.opencode.designsystem.draw.inkOnGlass
import dev.opencode.designsystem.draw.losesItsInk
import dev.opencode.designsystem.draw.overlayOpacity
import dev.opencode.designsystem.draw.placesOf
import dev.opencode.designsystem.draw.pressOnWords
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.draw.rememberNumbers
import dev.opencode.designsystem.draw.rememberNumbersKept
import dev.opencode.designsystem.draw.spoken
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLinkLook
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.spec.weighted
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSLinkPlacement { inline, standalone }

/** `quiet` is for a link beside the main thing: muted, small and, except on glass, never underlined. */
enum class DSLinkEmphasis { default, quiet }

/**
 * Text that goes somewhere when pressed. A `standalone` link is a control of its own. An `inline` one is part of the
 * sentence [before] + [label] + [after], which wraps as one text in the [sentenceRole]; the link keeps the sentence's
 * font and size. [sentenceTone] colours the words around it only: the link keeps the colour of its own.
 */
@Composable
fun DSLink(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    placement: DSLinkPlacement = DSLinkPlacement.standalone,
    emphasis: DSLinkEmphasis = DSLinkEmphasis.default,
    before: String = "",
    after: String = "",
    sentenceRole: DSTextRole = DSTextRole.body,
    sentenceTone: DSTextTone = DSTextTone.default,
    trailingIcon: DSGlyph? = null,
    enabled: Boolean = true,
    visited: Boolean = false,
    look: DSLinkLook? = null,
) {
    LocalDSRowButtons.current?.NoteLink()
    val style = DSTheme.component("link", look)
    val quiet = emphasis == DSLinkEmphasis.quiet
    val onSolid = LocalDSOnSolid.current
    // A disabled link that keeps its strength.
    val plain = !enabled && style.option("disabledLook") == "plain"
    val own =
        when {
            onSolid != null -> onSolid
            plain -> DSTheme.colors.textMuted
            visited || quiet -> DSTheme.colors.textMuted
            style.option("color") == "text" -> DSTheme.colors.text
            else -> DSTheme.colors.accentText
        }
    val color = inkOnGlass(own, DSMark.word)
    when (placement) {
        DSLinkPlacement.standalone -> {
            val type = if (quiet) DSTheme.type.caption else style.linkText()
            StandaloneLink(style, label, onClick, modifier, color, type, quiet, trailingIcon, enabled, fades = !plain)
        }
        DSLinkPlacement.inline ->
            InlineLink(
                style = style,
                label = label,
                onClick = onClick,
                modifier = modifier,
                color = color,
                quiet = quiet,
                before = before,
                after = after,
                sentenceRole = sentenceRole,
                sentenceTone = sentenceTone,
                trailingIcon = trailingIcon,
                enabled = enabled,
                fades = !plain,
            )
    }
}

/** A standalone link in words of another [type], for a part that has a size of its own for it. */
@Composable
internal fun SizedLink(
    label: String,
    onClick: () -> Unit,
    type: DSTypeRole,
) {
    LocalDSRowButtons.current?.NoteLink()
    val style = DSTheme.component("link")
    val own = LocalDSOnSolid.current ?: if (style.option("color") == "text") DSTheme.colors.text else DSTheme.colors.accentText
    StandaloneLink(style, label, onClick, Modifier, inkOnGlass(own, DSMark.word), type, false, null, enabled = true)
}

/** The words of a link in the weight that the style gives them. */
internal fun DSComponentStyle.linkText(): DSTypeRole = text("text").weighted(option("weight"))

@Composable
private fun StandaloneLink(
    style: DSComponentStyle,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
    color: Color,
    type: DSTypeRole,
    quiet: Boolean,
    trailingIcon: DSGlyph?,
    enabled: Boolean,
    fades: Boolean = true,
) {
    val press = rememberDSPress(enabled)
    DSPressable(
        onClick = onClick,
        fill = DSFill(background = Color.Transparent, content = color),
        shape = dsShape(DSTheme.shape.xs),
        modifier = modifier,
        press = press,
        fades = fades,
    ) {
        Row(
            modifier = Modifier.dsNaturalWidth(),
            horizontalArrangement = Arrangement.spacedBy(DSTheme.space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DSLabel(
                text = label,
                type = type,
                modifier = Modifier.weight(1f, fill = false),
                underline = underlined(style.linkUnderline(quiet), press.pressed || press.hovered),
            )
            trailingIcon?.let { DSGlyphMark(it, DSTheme.size.iconSm) }
        }
    }
}

/** When a link is underlined. On glass it always is, since its colour is gone. */
@Composable
internal fun DSComponentStyle.linkUnderline(quiet: Boolean = false): String =
    when {
        losesItsInk() -> "always"
        quiet -> "none"
        else -> option("underline")
    }

/** The platform's text link does input and semantics; the focus ring is drawn around its lines here. */
@Composable
private fun InlineLink(
    style: DSComponentStyle,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
    color: Color,
    quiet: Boolean,
    before: String,
    after: String,
    sentenceRole: DSTextRole,
    sentenceTone: DSTextTone,
    trailingIcon: DSGlyph?,
    enabled: Boolean,
    fades: Boolean,
) {
    val state = DSTheme.state
    val type = DSTheme.type[sentenceRole.name] ?: DSTheme.type.body
    val underline = style.linkUnderline(quiet)
    // For forced states, and to show a quick tap long enough: a real press or focus belongs to the text link.
    val press = rememberDSPress(enabled)
    val click by rememberUpdatedState(onClick)
    val listener =
        remember {
            LinkInteractionListener {
                val tap = PressInteraction.Press(Offset.Unspecified)
                press.interactions.tryEmit(tap)
                press.interactions.tryEmit(PressInteraction.Release(tap))
                click()
            }
        }

    val rest =
        SpanStyle(
            color = if (enabled || !fades) color else color.copy(alpha = color.alpha * state.disabledOpacity),
            fontWeight = if (quiet) null else style.linkText().text.fontWeight,
            textDecoration = if (underlined(underline, false)) TextDecoration.Underline else TextDecoration.None,
        )
    val held =
        rest.copy(
            background = color.copy(alpha = pressOnWords(state.overlayOpacity(DSTheme.elevation.none))),
            textDecoration = if (underlined(underline, true)) TextDecoration.Underline else TextDecoration.None,
        )
    val hovered = held.copy(background = color.copy(alpha = hoverOnWords(state.hoverOpacity())))
    val shown = if (press.pressed) held else rest
    val kept = rememberNumbersKept()
    val words = kept.joined(type.cased(label))
    val lead = kept.joined(type.cased(before))
    val rear = kept.joined(type.cased(after))
    val text =
        buildAnnotatedString {
            append(lead)
            val link: () -> Unit = {
                append(words)
                if (trailingIcon != null) appendInlineContent(ICON, alternateText = " ")
            }
            if (enabled) {
                withLink(
                    LinkAnnotation.Clickable(ICON, TextLinkStyles(shown, hoveredStyle = hovered, pressedStyle = held), listener),
                ) { link() }
            } else {
                withStyle(shown) { link() }
            }
            append(rear)
        }
    val range = TextRange(lead.length, text.length - rear.length)

    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var hasFocus by remember { mutableStateOf(false) }
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val focused = press.focused || enabled && hasFocus && keyboard
    val ring = focusRingColor()
    val corner = DSTheme.shape.xs
    val icons = trailingIcon?.let { glyph -> mapOf(ICON to linkIcon(glyph, shown.color)) }.orEmpty()
    val sentence = type.text.merge(TextStyle(color = inkOnGlass(sentenceTone.ink(), DSMark.word)))
    val numbers = rememberNumbers(text, sentence, kept, text.placesOf(icons))
    BasicText(
        text = text,
        modifier =
            modifier
                .focusShape(focusRingRoom(), isControl = enabled)
                .onFocusChanged { hasFocus = it.hasFocus }
                .drawWithContent {
                    drawContent()
                    if (!focused) return@drawWithContent
                    val width = state.focusWidth.toPx()
                    val grow = state.focusOffset.toPx() + width / 2
                    val radius = if (corner.value > 0f) corner.toPx() + grow else 0f
                    layout?.lineBoxes(range)?.forEach { line ->
                        val box = line.inflate(grow)
                        drawRoundRect(ring, box.topLeft, box.size, CornerRadius(radius), Stroke(width))
                    }
                }.then(numbers?.modifier ?: Modifier.spoken(text.text)),
        style = numbers?.style ?: sentence,
        onTextLayout = { layout = it },
        inlineContent = icons,
        autoSize = numbers?.autoSize,
    )
}

/** The icon as a character of the sentence, with the gap before it. */
@Composable
private fun linkIcon(
    glyph: DSGlyph,
    color: Color,
): InlineTextContent {
    val size = DSTheme.size.iconSm
    val gap = DSTheme.space.xs
    val place =
        with(LocalDensity.current) {
            Placeholder((size + gap).toSp(), size.toSp(), PlaceholderVerticalAlign.TextCenter)
        }
    return InlineTextContent(place) { DSGlyphMark(glyph, size, Modifier.padding(start = gap), color) }
}

/** One box per line that [range] touches. */
internal fun TextLayoutResult.lineBoxes(range: TextRange): List<Rect> {
    val length = layoutInput.text.length
    if (range.collapsed || range.end > length) return emptyList()
    return (getLineForOffset(range.start)..getLineForOffset(range.end - 1)).mapNotNull { line ->
        val start = maxOf(range.start, getLineStart(line))
        val end = minOf(range.end, getLineEnd(line, visibleEnd = true))
        if (start < end) getPathForRange(start, end).getBounds() else null
    }
}

internal fun underlined(
    setting: String,
    pressed: Boolean,
): Boolean = setting == "always" || setting == "pressed" && pressed

private const val ICON = "link"
