package dev.opencode.designsystem.draw

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import dev.opencode.designsystem.spec.DSCut
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import dev.opencode.designsystem.theme.LocalDSStrongTitles
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * For an app that moves to the library, as [DSPressHook] is, and no choice of a style. Words with no limit on their lines, in less height
 * than they need: true cuts them off where the room ends, false ends the last line that fits with "…".
 */
val LocalDSCutsAtHeight = staticCompositionLocalOf { false }

/** Hears of the lines of every label inside, which a test cannot ask for where a component has a name of its own. */
internal val LocalDSLabelLines = staticCompositionLocalOf<((label: Any, lines: TextLayoutResult) -> Unit)?> { null }

/** Text inside a component: the role's font and case, by default in the container's content colour. */
@Composable
internal fun DSLabel(
    text: String,
    type: DSTypeRole,
    modifier: Modifier = Modifier,
    color: Color = LocalDSContentColor.current,
    underline: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign = TextAlign.Unspecified,
    /** `Ltr` for a number with its sign, `Content` for words that may be one. Otherwise the layout's own. */
    direction: TextDirection = TextDirection.Unspecified,
    /** How small the words get, as a share of their size, before [maxLines] cuts them. */
    minScale: Float = 1f,
    /** Whether [maxLines] cuts the words without a mark. */
    clips: Boolean = false,
    /** Where a single line is cut. */
    cut: DSCut = DSCut.end,
    /** False keeps the words on one line, so that they are cut or get smaller and never go on to a second. */
    wraps: Boolean = true,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
) {
    val words = type.cased(text)
    val heard = LocalDSLabelLines.current
    val laidOut =
        if (heard == null) {
            onTextLayout
        } else {
            val label = remember { Any() }
            val both = { lines: TextLayoutResult ->
                heard(label, lines)
                onTextLayout?.invoke(lines)
                Unit
            }
            both
        }
    val style =
        type.text.merge(
            TextStyle(
                color = inkOnGlass(titleInk(color, type), DSMark.word),
                textAlign = align,
                textDirection = direction,
                textDecoration = if (underline) TextDecoration.Underline else null,
            ),
        )
    val hasNumbers = words.any { it.isDigit() }
    val ordered = direction == TextDirection.Unspecified
    if (maxLines == Int.MAX_VALUE && hasNumbers) {
        val kept = rememberNumbersKept(ordered)
        val joined = AnnotatedString(kept.joined(words))
        val numbers = rememberNumbers(joined, style, kept) { AnnotatedString(kept.joined(words, it)) }
        BasicText(
            text = joined,
            modifier =
                modifier.readable(text, type.text).tightLines(type.text, numbers?.share).then(
                    numbers?.modifier ?: Modifier.spoken(joined.text),
                ),
            style = numbers?.style ?: style,
            onTextLayout = laidOut,
            autoSize = numbers?.autoSize,
        )
        return
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val drawn = if (hasNumbers && ordered && rtl) remember(words) { numbersInOrder(words) } else words
    BasicText(
        text = drawn,
        modifier = modifier.readable(text, type.text).tightLines(type.text).spoken(drawn),
        style = style,
        maxLines = maxLines,
        overflow = if (clips || maxLines == Int.MAX_VALUE && LocalDSCutsAtHeight.current) TextOverflow.Clip else cut.overflow(maxLines),
        softWrap = wraps,
        onTextLayout = laidOut,
        autoSize = if (minScale < 1f) smaller(type.text, minScale) else null,
    )
}

/** The layout's own direction, for words that are cut: they are drawn as they are given, with no number moved to its unit. */
@Composable
internal fun directionOfLayout(): TextDirection =
    if (LocalLayoutDirection.current == LayoutDirection.Rtl) TextDirection.Rtl else TextDirection.Ltr

/** The direction of words whose setting `unitOrder` is [order]: a line of the interface, or with each number before its unit. */
@Composable
internal fun directionOfUnits(order: String): TextDirection = if (order == "reading") directionOfLayout() else TextDirection.Unspecified

internal fun DSCut.overflow(lines: Int): TextOverflow =
    when (if (lines == 1) this else DSCut.end) {
        DSCut.end -> TextOverflow.Ellipsis
        DSCut.middle -> TextOverflow.MiddleEllipsis
        DSCut.start -> TextOverflow.StartEllipsis
    }

private fun smaller(
    type: TextStyle,
    least: Float,
): TextAutoSize = TextAutoSize.StepBased(minFontSize = type.fontSize * least, maxFontSize = type.fontSize)

/** [color], or `textStrong` for a title that would be in `text`. */
@Composable
internal fun titleInk(
    color: Color,
    type: DSTypeRole,
): Color {
    val colors = DSTheme.colors
    return if (type.isTitle && LocalDSStrongTitles.current && color == colors.text) colors.textStrong else color
}

/**
 * Makes text exactly as high as its lines. Where a role's line height is less than the font's own, Compose adds room above
 * the first line and below the last so that nothing can be cut off, which would push the neighbours away.
 */
internal fun Modifier.tightLines(
    type: TextStyle,
    /** The share of that size that the text has in a room this wide, where a number can make it smaller. */
    share: ((room: Int) -> Float)? = null,
): Modifier {
    // Trimmed text has the font's own height above the first line and below the last, and is as high as that makes it.
    if (type.isTrimmed || type.lineHeight.value >= type.fontSize.value * FONT_LINE) return this
    return layout { measurable, constraints ->
        val part = share?.invoke(constraints.maxWidth) ?: 1f
        val line = lineOf(type) * part
        // A parent that asked for this height gives it back, and the letters would be cut without the room that Compose adds.
        val added = ceil((type.fontSize.toPx() * part * FONT_LINE - line).coerceAtLeast(0f)).toInt()
        val placeable = measurable.measure(constraints.withMoreHeight(added))
        val lines = (placeable.height / line).toInt().coerceAtLeast(1)
        val height = constraints.constrainHeight((lines * line).roundToInt())
        layout(placeable.width, height) { placeable.place(0, (height - placeable.height) / 2) }
    }
}

private fun Constraints.withMoreHeight(more: Int): Constraints = if (hasBoundedHeight) copy(maxHeight = maxHeight + more) else this

/** A line of the system font by itself, as a share of the font size, rounded up. */
private const val FONT_LINE = 1.18f

/**
 * For a row whose label has a weight so it can shorten: in a scrolling parent, which offers endless width, the row
 * takes its natural width instead. Without it the label would get no width at all there.
 */
internal fun Modifier.dsNaturalWidth(): Modifier =
    layout { measurable, constraints ->
        val bounded =
            if (constraints.hasBoundedWidth) {
                constraints
            } else {
                constraints.copy(maxWidth = maxOf(constraints.minWidth, measurable.maxIntrinsicWidth(constraints.maxHeight)))
            }
        val row = measurable.measure(bounded)
        layout(row.width, row.height) { row.place(0, 0) }
    }

/** [text] as the role draws it: upper case in the current locale when the role says so. */
@Composable
internal fun DSTypeRole.cased(text: String): String {
    val locale = LocalConfiguration.current.locales[0]
    return cased(text, locale)
}

internal fun DSTypeRole.cased(
    text: String,
    locale: Locale,
): String = if (uppercase) text.uppercase(locale) else text

/** The height of a text of one line, which grows with the text size. */
@Composable
internal fun DSTypeRole.lineHeight(): Dp = with(LocalDensity.current) { lineOf(text).toDp() }

/** The height of a text of [count] lines. */
@Composable
internal fun DSTypeRole.lineHeights(count: Int): Dp = with(LocalDensity.current) { (lineOf(text) + lineStep(text) * (count - 1)).toDp() }

/**
 * The height of a line in pixels, as Compose draws it: the size of the letters times the role's own proportion. Large text sizes
 * scale small and large numbers differently, so the line height by itself would come out too low.
 */
internal fun Density.lineOf(type: TextStyle): Float = if (type.isTrimmed) fontLine(type) else lineStep(type)

/** From one line to the next in pixels, which is also the height of a line where the style does not trim the first and the last. */
internal fun Density.lineStep(type: TextStyle): Float = type.fontSize.toPx() * type.lineHeight.value / type.fontSize.value

/** Whether the first line has nothing above the font's own height and the last nothing below it: `lines: trimmed` of a style. */
internal val TextStyle.isTrimmed: Boolean get() = lineHeightStyle?.trim == LineHeightStyle.Trim.Both

/** A line as high as the font makes it, in whole pixels as Compose lays it out. */
private fun Density.fontLine(type: TextStyle): Float {
    val paint = Paint()
    paint.textSize = type.fontSize.toPx()
    paint.typeface =
        when (type.fontFamily) {
            FontFamily.Serif -> Typeface.SERIF
            FontFamily.Monospace -> Typeface.MONOSPACE
            else -> Typeface.DEFAULT
        }
    return paint.fontMetricsInt.let { (it.descent - it.ascent).toFloat() }
}
