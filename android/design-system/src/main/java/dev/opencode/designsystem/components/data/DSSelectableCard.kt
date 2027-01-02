package dev.opencode.designsystem.components.data

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.lists.AddressLabel
import dev.opencode.designsystem.components.lists.TitleRow
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPress
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.LocalDSThing
import dev.opencode.designsystem.draw.LocalForcedState
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.directionOfLayout
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.draw.rememberDSHaptics
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSSelectableCardLook
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.spec.weighted
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import dev.opencode.designsystem.theme.dsShape

/**
 * A card that is one of several choices. Put the choices in one parent with `Modifier.selectableGroup()`, so a screen
 * reader says how many there are.
 *
 * [tag] is a small Tag after the title, or under it when both do not fit, and [tagContent] a slot in its place. [preview] is a picture of
 * what the choice looks like. A screen reader hears title, body and tag, or [accessibilityLabel], and that it is a radio button. An app
 * whose cards are heard as something else gives a [role], and [markLabel] is what the mark of a chosen one says, where the words end.
 */
@Composable
fun DSSelectableCard(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    body: String? = null,
    glyph: DSGlyph? = null,
    enabled: Boolean = true,
    tag: String? = null,
    tagTone: DSTagTone = DSTagTone.neutral,
    tagContent: (@Composable () -> Unit)? = null,
    titleMaxLines: Int = Int.MAX_VALUE,
    bodyMaxLines: Int = Int.MAX_VALUE,
    accessibilityLabel: String? = null,
    role: Role = Role.RadioButton,
    markLabel: String? = null,
    look: DSSelectableCardLook? = null,
    preview: (@Composable () -> Unit)? = null,
) {
    val style = DSTheme.component("selectableCard", look)
    val fill = style.cardFill(selected)
    val haptics = rememberDSHaptics("selectableCard")
    val words =
        CardWords(
            title = title,
            body = body,
            tag = tagContent ?: tag?.let { { DSTag(it, tone = tagTone, size = DSTagSize.small) } },
            titleMaxLines = titleMaxLines,
            bodyMaxLines = bodyMaxLines,
            filled = selected && style.option("selected") == "fill",
            silent = accessibilityLabel != null,
        )
    val ownStrength = style.sizeBetween("disabled")?.value
    val press = rememberDSPress(enabled, move = style.move("press", DSTheme.motion.quickSpec()))

    DSPressable(
        onClick = {
            if (!selected) haptics.ticked()
            onClick()
        },
        fill = fill,
        shape = style.sizeBetween("radius")?.let(::dsShape) ?: style.shape("radius"),
        modifier =
            modifier
                .fillMaxWidth()
                .then(style.shrinks(press))
                .semantics {
                    this.selected = selected
                    accessibilityLabel?.let { contentDescription = it }
                }.then(if (enabled || ownStrength == null) Modifier else Modifier.alpha(ownStrength)),
        elevation = style.elevation("elevation"),
        press = press,
        role = role,
        contentAlignment = Alignment.TopStart,
        fades = ownStrength == null,
    ) {
        val room =
            Modifier
                .dsNaturalWidth()
                .defaultMinSize(minHeight = style.sizeBetween("minHeight") ?: DSTheme.size.touch)
                .padding(style.space("pad"))
        if (style.option("mark") == "auto" && preview == null) {
            CardLine(style, words, glyph, selected, room)
        } else {
            PicturedCard(style, words, glyph, selected, markLabel, preview, room)
        }
    }
}

/**
 * `pressScale`: all of a pressed card gets that small, its line, its focus ring and what `press` draws included. It follows the finger
 * itself, as a row of List Item does, and not the longer time for which a tint is shown. One that is only held while its menu is open
 * keeps its size. Without the size, or with `press: system`, nothing is added.
 */
@Composable
private fun DSComponentStyle.shrinks(press: DSPress): Modifier {
    val smallest = pressedSize() ?: return Modifier
    val touched by press.interactions.collectIsPressedAsState()
    val held = LocalDSThing.current?.held == true
    val forced = LocalForcedState.current == DSInteractionState.pressed
    val size by animateFloatAsState(
        targetValue = if (press.enabled && !held && (touched || forced)) smallest else 1f,
        animationSpec = move("press", DSTheme.motion.quickSpec()),
        label = "card press",
    )
    return Modifier.scale(size)
}

/** The size a card shrinks to by a setting of its own, or null when only `press` counts. */
@Composable
internal fun DSComponentStyle.pressedSize(): Float? = if (option("press") == "system") null else sizeBetween("pressScale")?.value

@Composable
internal fun DSComponentStyle.cardTitle(): DSTypeRole = text("titleText").weighted(option("titleWeight"))

/** What a card says, and in how many lines. */
private class CardWords(
    val title: String,
    val body: String?,
    val tag: (@Composable () -> Unit)?,
    val titleMaxLines: Int,
    val bodyMaxLines: Int,
    /** On a fill of its own, whose colour the body then has too. */
    val filled: Boolean,
    /** The card has a label of its own that says it. */
    val silent: Boolean,
)

/** The ground of a card, with the line of a chosen one. */
@Composable
internal fun DSComponentStyle.cardFill(selected: Boolean): DSFill {
    val look = option("selected")
    val stroke = stroke("stroke")
    val selectedStroke = stroke("selectedStroke")
    val base =
        when {
            selected && look == "fill" -> dsFill("tonal", DSTone.accent, stroke)
            // The colour of a chosen one, on which the words keep theirs.
            selected && look == "wash" -> dsFill("soft", stroke = stroke).copy(content = DSTheme.colors.text)
            else -> dsFill("surface", stroke = stroke)
        }.asGround()
    val ringed = selected && look != "check" && selectedStroke > 0.dp
    return if (ringed) base.copy(border = DSTheme.colors.accentText, borderWidth = selectedStroke) else base
}

/** Glyph, words and the mark of `selected: check`. The last and then the first give way to a long word. */
@Composable
private fun CardLine(
    style: DSComponentStyle,
    words: CardWords,
    glyph: DSGlyph?,
    selected: Boolean,
    modifier: Modifier,
) {
    val gap = style.space("gap")
    TitleRow(
        modifier = modifier,
        beforeOnTop = true,
        textOnTop = true,
        besideGap = gap,
        before = { glyph?.let { TitleGlyph(style, it) } },
        end = { if (style.option("selected") == "check") CheckMark(selected, style.stroke("selectedStroke")) },
    ) { Words(style, words, breaksAddresses = true) }
}

/** A card with a [preview], or with a `mark` of its own: words and marks stand in the middle of the height, and a mark keeps its place. */
@Composable
private fun PicturedCard(
    style: DSComponentStyle,
    words: CardWords,
    glyph: DSGlyph?,
    selected: Boolean,
    markLabel: String?,
    preview: (@Composable () -> Unit)?,
    modifier: Modifier,
) {
    val below = preview != null && style.option("previewPlace") == "below"
    val line = @Composable { room: Modifier ->
        Row(room, horizontalArrangement = Arrangement.spacedBy(style.space("gap")), verticalAlignment = Alignment.CenterVertically) {
            val mark = style.option("mark")
            if (mark == "radio") RadioMark(selected, style.color("ringColor"))
            Box(Modifier.weight(1f)) {
                if (glyph == null) {
                    Words(style, words)
                } else {
                    TitleRow(besideGap = style.space("gap"), before = { TitleGlyph(style, glyph) }) {
                        Words(style, words, breaksAddresses = true)
                    }
                }
            }
            if (mark == "check" && selected) {
                Box(if (markLabel == null) Modifier else Modifier.semantics { contentDescription = markLabel }) {
                    DSGlyphMark(DSGlyph.check, style.sizeBetween("check") ?: DSTheme.size.iconMd, color = DSTheme.colors.accentText)
                }
            } else if (mark == "auto" && style.option("selected") == "check") {
                CheckMark(selected, style.stroke("selectedStroke"))
            }
            if (!below) preview?.invoke()
        }
    }
    if (below) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(style.sizeBetween("previewGap") ?: DSTheme.space.md)) {
            line(Modifier)
            preview?.invoke()
        }
    } else {
        line(modifier)
    }
}

/** The card's glyph, centred on the title's first line. */
@Composable
private fun TitleGlyph(
    style: DSComponentStyle,
    glyph: DSGlyph,
) = Box(Modifier.height(style.cardTitle().lineHeight()), contentAlignment = Alignment.Center) {
    DSGlyphMark(glyph, DSTheme.size.iconMd)
}

@Composable
private fun Words(
    style: DSComponentStyle,
    words: CardWords,
    /** Whether an address may break after its marks, which matters where something gives way to a long word. */
    breaksAddresses: Boolean = false,
) {
    val color = if (words.filled) LocalDSContentColor.current else style.color("bodyColor")
    Column(
        if (words.silent) Modifier.clearAndSetSemantics {} else Modifier,
        verticalArrangement = Arrangement.spacedBy(DSTheme.space.xxs),
    ) {
        if (words.tag == null) {
            DSLabel(words.title, style.cardTitle(), maxLines = words.titleMaxLines, direction = cutDirection(words.titleMaxLines))
        } else {
            TaggedTitle(style, words, words.tag)
        }
        words.body?.let {
            if (breaksAddresses && words.bodyMaxLines == Int.MAX_VALUE) {
                AddressLabel(it, style.text("bodyText"), color)
            } else {
                DSLabel(
                    text = it,
                    type = style.text("bodyText"),
                    color = color,
                    maxLines = words.bodyMaxLines,
                    direction = cutDirection(words.bodyMaxLines),
                )
            }
        }
    }
}

/** Words that are cut after so many [lines] are drawn as they are given, with no number moved to its unit. */
@Composable
private fun cutDirection(lines: Int): TextDirection = if (lines == Int.MAX_VALUE) TextDirection.Unspecified else directionOfLayout()

/** The title does not break to make room for the tag, which goes under it when both do not fit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaggedTitle(
    style: DSComponentStyle,
    words: CardWords,
    tag: @Composable () -> Unit,
) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(TAG_GAP),
    verticalArrangement = Arrangement.spacedBy(style.space("tagGap")),
) {
    DSLabel(
        text = words.title,
        type = style.cardTitle(),
        modifier = Modifier.align(Alignment.CenterVertically),
        maxLines = words.titleMaxLines,
        direction = cutDirection(words.titleMaxLines),
    )
    Box(Modifier.align(Alignment.CenterVertically)) { tag() }
}

/** `mark: radio`: a ring, with a dot half as wide once the card is chosen. */
@Composable
private fun RadioMark(
    selected: Boolean,
    ring: Color,
) {
    val chosen = DSTheme.colors.accentText
    val side = DSTheme.size.iconMd
    Box(
        Modifier.size(side).border(DSTheme.stroke.thick, if (selected) chosen else ring, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(side / 2).background(chosen, CircleShape))
    }
}

/** A round mark, empty until the card is selected. */
@Composable
private fun CheckMark(
    selected: Boolean,
    stroke: Dp,
) {
    val colors = DSTheme.colors
    val fill =
        if (selected) {
            DSFill(colors.accent, colors.onAccent, colors.accent, stroke)
        } else {
            dsFill("outline", stroke = stroke).copy(border = colors.borderControl, borderWidth = stroke)
        }
    DSContainer(
        fill = fill,
        shape = dsShape(DSTheme.shape.full),
        modifier = Modifier.size(DSTheme.size.iconMd + DSTheme.space.sm),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) DSGlyphMark(DSGlyph.check, DSTheme.size.iconSm)
    }
}

/** Between a title and the tag beside it. */
private val TAG_GAP = 6.dp
