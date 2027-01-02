package dev.opencode.designsystem.components.actions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.opencode.designsystem.components.feedback.SizedSpinner
import dev.opencode.designsystem.components.layout.FillsRow
import dev.opencode.designsystem.draw.DSDot
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSFixedSize
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSLongPress
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.LocalDSOnSolid
import dev.opencode.designsystem.draw.directionOfLayout
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.filledOverPage
import dev.opencode.designsystem.draw.here
import dev.opencode.designsystem.draw.longPressOf
import dev.opencode.designsystem.draw.onPicture
import dev.opencode.designsystem.draw.roundOneLine
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape
import kotlin.math.roundToInt

enum class DSButtonEmphasis { primary, secondary, tertiary, danger, accent }

enum class DSButtonSize { regular, compact, medium, mini }

enum class DSButtonWidth { hug, fill }

enum class DSButtonWords { shown, hidden }

/** `pill` has round ends and, where the style says so, a room and a least width of its own. */
enum class DSButtonShape { auto, pill }

/**
 * True for the action of an Inline Notice or a Banner. A `soft` button would clash with the message's own colour, so it is
 * `tonal` there.
 */
internal val LocalDSInMessage = staticCompositionLocalOf { false }

/** The fill word of a secondary button, [inMessage] or on the page. */
internal fun DSComponentStyle.secondaryButtonFill(inMessage: Boolean): String =
    option("secondaryFill").let { if (inMessage && it == "soft") "tonal" else it }

/**
 * The colour of the words of a button that has none of its own, from its [setting]. On a message the surroundings colour it.
 */
@Composable
internal fun DSComponentStyle.buttonInk(setting: String): Color? =
    when (option(setting).takeUnless { LocalDSInMessage.current || LocalDSOnSolid.current != null }) {
        "textMuted" -> DSTheme.colors.textMuted
        "accent" -> DSTheme.colors.accentText
        else -> null
    }

/** This fill of an outlined `secondary` button with its line in the [color] that `outlineColor` names, in place of `borderStrong`. */
@Composable
internal fun DSFill.outlinedIn(color: String): DSFill =
    when (color) {
        "faint" -> copy(border = DSTheme.colors.border)
        "control" -> copy(border = DSTheme.colors.borderControl)
        "label" -> copy(border = content)
        else -> this
    }

/** What a button of the [emphasis] is filled with. `soft` has a colour of its own, the other fills take the style's. */
@Composable
internal fun DSComponentStyle.buttonFill(emphasis: DSButtonEmphasis): DSFill {
    val stroke = stroke("stroke")
    return when (emphasis) {
        DSButtonEmphasis.primary -> dsFill(option("primaryFill"), DSTone.of(option("primaryColor")), stroke)
        DSButtonEmphasis.secondary -> {
            val word = secondaryButtonFill(LocalDSInMessage.current)
            if (word == "wash") return buttonWash()
            val fill = dsFill(word, DSTone.neutral, stroke)
            when (word) {
                "soft" -> fill
                "outline" -> fill.copy(content = buttonInk("secondaryColor") ?: fill.content).outlinedIn(option("outlineColor"))
                else -> fill.copy(content = buttonInk("secondaryColor") ?: fill.content).linedAs(word)
            }
        }
        DSButtonEmphasis.tertiary -> {
            val fill = dsFill(option("tertiaryFill"), DSTone.neutral, stroke)
            fill.copy(content = buttonInk("tertiaryColor") ?: fill.content)
        }
        DSButtonEmphasis.danger -> dsFill(option("dangerFill"), DSTone.danger, stroke).copy(destructive = true)
        DSButtonEmphasis.accent -> dsFill("solid", DSTone.accent, stroke)
    }
}

@Composable
private fun DSComponentStyle.kindOf(emphasis: DSButtonEmphasis): ButtonKind =
    when (emphasis) {
        DSButtonEmphasis.accent -> ButtonKind.accent
        DSButtonEmphasis.tertiary -> ButtonKind.bare
        DSButtonEmphasis.secondary -> if (secondaryButtonFill(LocalDSInMessage.current) == "wash") ButtonKind.wash else ButtonKind.filled
        else -> ButtonKind.filled
    }

/**
 * Starts an action. A long [label] takes more lines, broken between words. While [loading] it keeps its width, shows a spinner and takes no
 * input. With [words] `hidden` its [leadingIcon] stands alone and the label is what a screen reader says; it is for a button that stands
 * with others. [leadingDot] is a dot of a colour of its own in place of the [leadingIcon], for a label that has one. [maxLines] cuts the
 * label, after it got smaller down to [minScale] of its size. [longPress] is a second thing the button does when it is held, on a secondary
 * click and on the menu key, and [longPressLabel] what a screen reader says that it does.
 */
@Composable
fun DSButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasis: DSButtonEmphasis = DSButtonEmphasis.primary,
    size: DSButtonSize = DSButtonSize.regular,
    width: DSButtonWidth = DSButtonWidth.hug,
    leadingIcon: DSGlyph? = null,
    trailingIcon: DSGlyph? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    look: DSButtonLook? = null,
    words: DSButtonWords = DSButtonWords.shown,
    leadingDot: Color? = null,
    shape: DSButtonShape = DSButtonShape.auto,
    maxLines: Int = Int.MAX_VALUE,
    minScale: Float = 1f,
    longPress: (() -> Unit)? = null,
    longPressLabel: String? = null,
) {
    val pill = shape == DSButtonShape.pill
    ButtonBody(
        label = label,
        onClick = onClick,
        shape = if (pill) dsShape(DSTheme.shape.full) else DSTheme.component("button", look.here()).shape("radius"),
        modifier = modifier,
        emphasis = emphasis,
        size = size,
        width = width,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        enabled = enabled,
        loading = loading,
        look = look,
        words = words,
        leadingDot = leadingDot,
        pill = pill,
        maxLines = maxLines,
        minScale = minScale,
        longPress = longPressOf(longPress, longPressLabel),
    )
}

/**
 * [DSButton] in a given [shape], for a Button Group that joins its buttons. A [joined] button touches its
 * neighbours. [tight] gives up side padding before it shortens the label. [ownHeight] is the least
 * height in place of the size's own. A [pill] has a room at its sides and a least width of its own.
 */
@Composable
internal fun ButtonBody(
    label: String,
    onClick: () -> Unit,
    shape: RoundedCornerShape,
    modifier: Modifier,
    emphasis: DSButtonEmphasis,
    size: DSButtonSize,
    width: DSButtonWidth,
    leadingIcon: DSGlyph?,
    trailingIcon: DSGlyph?,
    enabled: Boolean,
    loading: Boolean,
    joined: Boolean = false,
    tight: Boolean = false,
    ownHeight: Dp? = null,
    look: DSButtonLook? = null,
    words: DSButtonWords = DSButtonWords.shown,
    leadingDot: Color? = null,
    pill: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
    minScale: Float = 1f,
    longPress: DSLongPress? = null,
) {
    val style = DSTheme.component("button", look.here())
    val spot = LocalDSBarSpot.current
    LocalDSRowButtons.current?.Note()
    val give = LocalDSRowGive.current
    val own = style.buttonFill(emphasis)
    val grounded = if (emphasis == DSButtonEmphasis.secondary) own.filledOverPage() else own
    val inPrimary = emphasis == DSButtonEmphasis.primary && style.option("primaryColor") == "primary"
    val resting = grounded.onPicture(style.stroke("stroke")).inField(inPrimary)
    val press = style.rememberButtonPress(enabled, loading)
    val isSecondary = emphasis == DSButtonEmphasis.secondary
    val inSurface = isSecondary && style.option("secondaryFill") == "surface"
    val now = style.rememberButtonFace(resting, style.kindOf(emphasis), style.stroke("stroke"), press, inSurface, isSecondary)
    val fill = now.fill
    // A bar has no room for a target under a target.
    val shown = if (size == DSButtonSize.mini && (spot?.isField == false || LocalDSOnBar.current)) DSButtonSize.compact else size
    val mini = shown == DSButtonSize.mini
    val small = mini || shown == DSButtonSize.compact
    val space = DSTheme.space
    val iconSize =
        when {
            mini -> style.miniGlyph()
            small -> DSTheme.size.iconSm
            else -> DSTheme.size.iconMd
        }
    val tileMost = LocalDSTileEnd.current
    val height = (spot?.height ?: ownHeight ?: style.height(shown)).atMost(spot?.most ?: tileMost)
    val inField = spot?.isField == true
    // In a field or a tile the words, or the glyph alone, may have to line up with the field's own.
    val room =
        if (inField ||
            tileMost != null
        ) {
            GlyphRoom(if (mini) space.sm else style.buttonSides(pill), fill.isBare, (height - iconSize) / 2)
        } else {
            Modifier
        }
    val side = if (mini) space.sm else style.buttonSides(pill)
    give?.Note(side)
    val glyphAlone = words == DSButtonWords.hidden && leadingIcon != null && leadingDot == null
    val named = if (glyphAlone) Modifier.semantics { contentDescription = label } else Modifier
    val type = if (mini) style.textBetween("textMini") ?: DSTheme.type.labelSmall else style.text("text")
    val above =
        when {
            inField -> space.none
            mini -> space.xxs
            else -> style.sizeBetween("padY") ?: space.xs
        }
    val least = if (pill && !mini) Modifier.defaultMinSize(minWidth = style.pillWidth()) else Modifier
    val apart = if (mini) space.xs else space.sm
    val besideLabel =
        listOfNotNull(
            if (leadingDot != null) DSFixedSize.dot else iconSize.takeIf { leadingIcon != null },
            iconSize.takeIf { trailingIcon != null },
        ).flatMap { listOf(it, apart) }.let { if (glyphAlone) it.dropLast(1) else it }
    val fillWidth =
        when {
            width == DSButtonWidth.fill -> FillsRow.fillMaxWidth()
            // The row says how wide it is, also through a box that the caller puts round it.
            give != null -> Modifier.fillMaxWidth()
            else -> Modifier
        }

    DSPressable(
        onClick = onClick,
        fill = fill,
        shape = shape.roundOneLine(height, type, above),
        modifier = modifier.then(fillWidth).then(least).then(room).then(now.modifier).then(named),
        elevation = style.elevation("elevation"),
        press = press,
        joined = joined || inField,
        fades = now.fades,
        longPress = longPress,
        tints = now.tints,
    ) {
        val face: @Composable () -> Unit = {
            Row(
                modifier =
                    Modifier
                        .dsNaturalWidth()
                        .defaultMinSize(minHeight = height)
                        .then(
                            if (give == null) {
                                Modifier.sidePadding(side, least = if (tight) space.sm else side)
                            } else {
                                RowSides(side, give.leastOf(side), besideLabel)
                            },
                        )
                        .padding(vertical = above)
                        .alpha(if (loading) 0f else 1f),
                horizontalArrangement = Arrangement.spacedBy(apart, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (leadingDot != null) DSDot(leadingDot) else leadingIcon?.let { DSGlyphMark(it, iconSize) }
                if (!glyphAlone) {
                    DSLabel(
                        text = label,
                        type = type,
                        modifier = Modifier.weight(1f, fill = false),
                        underline = fill.underline,
                        align = style.labelAlign(pill),
                        maxLines = maxLines,
                        direction = if (maxLines == Int.MAX_VALUE) TextDirection.Unspecified else directionOfLayout(),
                        minScale = minScale,
                        clips = !pill && style.option("labelCut") == "clip",
                        wraps = !(pill && maxLines == 1),
                    )
                }
                trailingIcon?.let { DSGlyphMark(it, iconSize) }
            }
        }
        if (spot != null) {
            GivingWay(
                if (inField) spot.copy(glyphSize = iconSize) else spot,
                leadingIcon ?: trailingIcon,
                height,
                primary =
                    emphasis == DSButtonEmphasis.primary,
                content = face,
            )
        } else {
            face()
        }
        if (loading) SizedSpinner(iconSize)
    }
}

/** Where the lines of a label start that takes more than one. That of a [pill] has one line, in the middle. */
internal fun DSComponentStyle.labelAlign(pill: Boolean = false): TextAlign =
    if (!pill && option("labelAlign") == "start") TextAlign.Start else TextAlign.Center

/** The least height of a button of this [size]. */
internal fun DSComponentStyle.height(size: DSButtonSize): Dp =
    sizeBetween("heightCompact").takeIf { size == DSButtonSize.compact } ?: size(size.heightSetting)

/** The glyph of a `mini` button, which grows with words that a style makes larger. */
@Composable
internal fun DSComponentStyle.miniGlyph(): Dp {
    val words = textBetween("textMini") ?: return DSFixedSize.glyph
    val usual = DSTheme.type.labelSmall
    return DSFixedSize.glyph.value
        .times(words.text.fontSize.value / usual.text.fontSize.value)
        .roundToInt()
        .dp
}

private val DSButtonSize.heightSetting: String
    get() =
        when (this) {
            DSButtonSize.regular -> "height"
            DSButtonSize.compact -> "heightCompact"
            DSButtonSize.medium -> "heightMedium"
            DSButtonSize.mini -> "heightMini"
        }

/** [full] padding at both sides, down to [least] when the content would not fit otherwise. */
private fun Modifier.sidePadding(
    full: Dp,
    least: Dp,
): Modifier =
    layout { measurable, constraints ->
        val side =
            if (constraints.hasBoundedWidth) {
                val room = constraints.maxWidth - measurable.maxIntrinsicWidth(Constraints.Infinity)
                (room / 2).coerceIn(least.roundToPx(), full.roundToPx())
            } else {
                full.roundToPx()
            }
        val content = measurable.measure(constraints.offset(horizontal = -2 * side))
        layout(constraints.constrainWidth(content.width + 2 * side), content.height) { content.placeRelative(side, 0) }
    }

/** A little of the text colour, without a line: `secondaryFill: wash`. Split Button has it from Button. */
@Composable
internal fun DSComponentStyle.buttonWash(): DSFill {
    val text = DSTheme.colors.text
    // The size is Button's alone, and sizes are not inherited.
    val strength = (if (id == "button") this else DSTheme.component("button")).sizeBetween("wash")
    return DSFill(text.copy(alpha = strength?.value ?: USUAL_WASH), text)
}

/** How strong a wash is where the style does not say. */
private const val USUAL_WASH = 0.08f
