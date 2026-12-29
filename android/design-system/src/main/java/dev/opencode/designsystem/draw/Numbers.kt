package dev.opencode.designsystem.draw

import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import kotlin.math.roundToInt

// "A number never breaks in the middle", in the spec's README.

private const val SPACE = """\u0020\u00A0\u2009\u202F\t\n\r"""
private const val TIGHT = """[\u00A0\u2009\u202F]?"""
private const val SIGN = """[+\-−±~≈<>≤≥]?"""
private const val CLOSE = """[)\]}"'”’».,;:!?…]*"""
private const val UNITS =
    """\p{Sc}|%|‰|[A-Z]{3}|°[CF]?|(?:mm|cm|km|m)[²³]?|km/h|m/s|mph|ft|yd|mi|ml|cl|dl|l|L|mg|kg|g|oz|lb|ms|sec|min|hrs?|h|s""" +
        """|kB|KB|MB|GB|TB|Mbit/s|Mbps|kWh|Wh|kW|MW|W|mAh|kHz|MHz|GHz|Hz|kcal|cal|kJ|bpm"""
private const val DIGITS =
    """(?:\p{Nd}{1,3}(?:[\u0020\u00A0\u2009\u202F]\p{Nd}{3})+(?!\p{Nd})|\p{Nd}+)(?:[.,'’:/\-–−·٫٬]\p{Nd}+)*"""
private const val CORE =
    """$SIGN(?:(?:[A-Z]{0,3}\p{Sc}|[A-Z]{3})$TIGHT)?$SIGN$DIGITS(?:$TIGHT(?:\p{Sc}|[\p{L}°%‰′″²³/]{1,5}))?"""

/** The pattern of `samples/numbers.json`. Group 1 is the number without a unit that a space parts from it. */
internal const val NUMBER_PATTERN =
    """(?<![^$SPACE(\[\{"'“‘«„])(?:(?:[A-Z]{0,3}\p{Sc}|[A-Z]{3})[\u0020\u00A0])?($CORE)""" +
        """(?:[\u0020\u00A0](?:$UNITS)(?![\p{L}\p{N}])$CLOSE|$CLOSE)(?![^$SPACE])"""

private val number by lazy { Regex(NUMBER_PATTERN) }

/** Where a number stands in a text: the [whole] of it with its unit, and the [digits] without a unit that a space parts from them. */
internal data class NumberPlace(
    val whole: IntRange,
    val digits: IntRange,
)

internal fun numbersIn(text: String): List<NumberPlace> {
    if (text.none { it.isDigit() }) return emptyList()
    return number.findAll(text).map { NumberPlace(it.range, checkNotNull(it.groups[1]).range) }.toList()
}

/** How much of a number stays on one line. */
internal enum class NumberKeep { whole, digits, none }

/** No break is taken on either side of it, not even beside a space, and it draws nothing. */
internal const val JOINER = '\u2060'

internal const val NARROW_SPACE = '\u202F'

/** The room inside the shape behind code. The [JOINER] tells it from a space that was written, and keeps it with the code. */
internal const val ROOM_BEFORE = "$NARROW_SPACE$JOINER"
internal const val ROOM_AFTER = "$JOINER$NARROW_SPACE"

private val room by lazy { Regex("$ROOM_BEFORE|$ROOM_AFTER") }

/** [text] where every number is held together as far as [keep] says, which is asked with the whole number. */
internal fun joined(
    text: String,
    keep: (String) -> NumberKeep,
): String {
    val marks = numbersIn(text).flatMap { place -> joints(text, place, keep(text.substring(place.whole))) }.toSet()
    if (marks.isEmpty()) return text
    return buildString {
        text.forEachIndexed { index, letter ->
            if (index in marks) append(JOINER)
            append(letter)
        }
    }
}

/** The letters of a number that a line could start with: those after a space, and after a mark that may end one. */
private fun joints(
    text: String,
    place: NumberPlace,
    keep: NumberKeep,
): List<Int> {
    val kept =
        when (keep) {
            NumberKeep.whole -> place.whole
            NumberKeep.digits -> place.digits
            NumberKeep.none -> return emptyList()
        }
    return kept.drop(1).filter { text[it - 1] in MAY_END_A_LINE }
}

private const val MAY_END_A_LINE = " \u2009/-–"

/** Starts a part that is set apart from the text round it and reads as its first letter does, up to [END_APART]. It draws nothing. */
private const val APART = '\u2068'
private const val END_APART = '\u2069'

/**
 * "A unit belongs to its number", in the spec's README: a number with a sign or a unit keeps its order among words that read from the
 * right. [text] may be joined already.
 */
internal fun numbersInOrder(text: String): String {
    val parts =
        numbersInJoined(text).mapNotNull { (whole) ->
            val end = whole.last { text[it] !in MAY_END_A_NUMBER }
            (whole.first..end).takeIf { part -> part.any { !text[it].isDigit() && text[it] !in INSIDE_A_NUMBER } }
        }
    if (parts.isEmpty()) return text
    val starts = parts.map { it.first }.toSet()
    val ends = parts.map { it.last }.toSet()
    return buildString {
        text.forEachIndexed { index, letter ->
            if (index in starts) append(APART)
            append(letter)
            if (index in ends) append(END_APART)
        }
    }
}

private const val MAY_END_A_NUMBER = ")]}\"'”’».,;:!?…"
private const val INSIDE_A_NUMBER = ".,:'’/$JOINER"

/** Where the marks stand in [text] that were put into it to draw it. Another part that is set apart, such as code, keeps its own. */
internal fun marksIn(text: CharSequence): Set<Int> {
    if (JOINER !in text && APART !in text) return emptySet()
    val open = ArrayDeque<Boolean>()
    return text.indices
        .filter { index ->
            when (text[index]) {
                JOINER -> true
                APART -> true.also { open.addLast(true) }
                in OTHER_PARTS -> false.also { open.addLast(false) }
                END_APART -> open.removeLastOrNull() ?: false
                else -> false
            }
        }.toSet() + room.findAll(text).flatMap { it.range }
}

private const val OTHER_PARTS = "\u2066\u2067"

/** The words of [text] at [part] as they were written. A part may have one of two marks that belong together. */
internal fun writtenIn(
    text: String,
    part: IntRange,
): String {
    val marks = marksIn(text)
    return part.filter { it !in marks }.map(text::get).joinToString("")
}

/** The words as they were written. */
internal fun String.withoutMarks(): String {
    val marks = marksIn(this)
    return if (marks.isEmpty()) this else filterIndexed { index, _ -> index !in marks }
}

/** How a text with numbers draws in a room: in letters [size] pixels high, with the numbers of [parted] not kept whole. */
internal data class NumberFit(
    val size: Float,
    val parted: Map<String, NumberKeep> = emptyMap(),
)

/** A number and how wide it is, with its unit and without, in letters of a size. */
internal class NumberWidths(
    val text: String,
    val whole: (size: Float) -> Float,
    val digits: (size: Float) -> Float,
)

/**
 * The largest size from [least] to [own] at which every one of [numbers] that can be kept fits a line of [room]. Each is measured at the
 * size itself: a font is not equally wide at all of them.
 */
internal fun fitNumbers(
    numbers: List<NumberWidths>,
    own: Float,
    least: Float,
    room: Float,
): NumberFit {
    val smallest = minOf(own, least)
    val parted = mutableMapOf<String, NumberKeep>()
    val kept =
        numbers.mapNotNull { number ->
            when {
                number.whole(smallest) <= room -> number.whole
                number.digits(smallest) <= room -> number.digits.also { parted[number.text] = NumberKeep.digits }
                else -> null.also { parted[number.text] = NumberKeep.none }
            }
        }
    var size = own
    repeat(TRIES) {
        val widest = kept.maxOfOrNull { it(size) } ?: 0f
        if (widest <= room) return NumberFit(size, parted)
        size = (size * room / widest).coerceIn(smallest, size - STEP.coerceAtMost(size - smallest))
    }
    return NumberFit(if (kept.all { it(size) <= room }) size else smallest, parted)
}

private const val TRIES = 12

/** In pixels. A width is counted in whole ones, so a size could be tried twice. */
private const val STEP = 0.25f

/** Whether numbers in here are kept on one line. Not where a word never breaks inside, which has a rule of its own. */
internal val LocalDSKeepsNumbers = staticCompositionLocalOf { true }

/** Which numbers of a text are not kept whole. A text learns it when it is laid out, and is written anew. */
internal class NumbersKept(
    /** False where no number is held together at all. */
    val keeps: Boolean,
    /** Whether they are among words that read from the right. */
    private val rtl: Boolean = false,
) {
    var parted: Map<String, NumberKeep> by mutableStateOf(emptyMap())

    fun joined(
        text: String,
        parted: Map<String, NumberKeep> = this.parted,
    ): String {
        val whole = if (keeps) joined(text) { parted[it] ?: NumberKeep.whole } else text
        return if (rtl) numbersInOrder(whole) else whole
    }
}

@Composable
internal fun rememberNumbersKept(
    /** False for a text with a direction of its own. */
    ordered: Boolean = true,
): NumbersKept {
    val keeps = LocalDSKeepsNumbers.current
    val rtl = ordered && LocalLayoutDirection.current == LayoutDirection.Rtl
    return remember(keeps, rtl) { NumbersKept(keeps, rtl) }
}

/** How a text with numbers is drawn: see [rememberNumbers]. */
internal class NumberText(
    val style: TextStyle,
    val autoSize: TextAutoSize,
    /** Goes right before the text, after everything that has to know its size. */
    val modifier: Modifier,
    /** The share of its own size that the text has in a room this wide. */
    val share: (room: Int) -> Float,
)

/**
 * What makes [text] smaller where a number does not fit its line. [kept] is what [text] was joined with, and [placeholders] are for
 * its icons. Null when it has no number. [written] is [text] with other numbers not kept whole. With it, a text that learns while it
 * is measured which of them do not fit is drawn right at once, and not only when it has been composed again.
 */
@Composable
internal fun rememberNumbers(
    text: AnnotatedString,
    style: TextStyle,
    kept: NumbersKept,
    placeholders: List<AnnotatedString.Range<Placeholder>> = emptyList(),
    written: ((parted: Map<String, NumberKeep>) -> AnnotatedString)? = null,
): NumberText? {
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val measurer = rememberTextMeasurer()
    if (!kept.keeps) return null
    val scaled = if (density.fontScale > 1f) style.inShares() else style
    // Not made anew for each step of a colour that changes.
    val measured = scaled.copy(color = Color.Unspecified)
    val sizer =
        remember(text, measured, kept, placeholders, density, direction, measurer) {
            if (numbersInJoined(text.text).isEmpty()) return@remember null
            NumberSizer(text.withLinkStyles(), measured, kept, placeholders, density, direction, measurer)
        } ?: return null
    return NumberText(scaled, sizer, Modifier.spoken(text) then NumberElement(sizer, style.color, written)) {
        sizer.at(it).size /
            sizer.own
    }
}

/** A screen reader hears the text as it was written. */
internal fun Modifier.spoken(words: String): Modifier {
    val written = words.withoutMarks()
    return if (written == words) this else semantics { text = AnnotatedString(written) }
}

/** The same for words with links, which stay links for it. */
internal fun Modifier.spoken(words: AnnotatedString): Modifier {
    val marks = marksIn(words.text)
    if (marks.isEmpty()) return this
    val before = IntArray(words.length + 1)
    words.text.indices.forEach { before[it + 1] = before[it] + if (it in marks) 1 else 0 }
    val written =
        buildAnnotatedString {
            append(words.text.withoutMarks())
            words.getLinkAnnotations(0, words.length).forEach { link ->
                val start = link.start - before[link.start]
                val end = link.end - before[link.end]
                when (val item = link.item) {
                    is LinkAnnotation.Clickable -> addLink(item, start, end)
                    is LinkAnnotation.Url -> addLink(item, start, end)
                }
            }
        }
    return semantics { text = written }
}

/** With a line height that follows the size of the letters, which is as high at their own size. */
private fun TextStyle.inShares(): TextStyle = if (lineHeight.isSp) copy(lineHeight = (lineHeight.value / fontSize.value).em) else this

/** A measurer draws links as plain words, so they get the look here that they have on the page. */
private fun AnnotatedString.withLinkStyles(): AnnotatedString {
    val links = getLinkAnnotations(0, length).filter { it.item.styles?.style != null }
    if (links.isEmpty()) return this
    return buildAnnotatedString {
        append(this@withLinkStyles)
        links.forEach { link ->
            link.item.styles
                ?.style
                ?.let { addStyle(it, link.start, link.end) }
        }
    }
}

private class NumberSizer(
    private val text: AnnotatedString,
    private val style: TextStyle,
    private val kept: NumbersKept,
    private val placeholders: List<AnnotatedString.Range<Placeholder>>,
    private val density: Density,
    private val direction: LayoutDirection,
    private val measurer: TextMeasurer,
) : TextAutoSize {
    val own = with(density) { style.fontSize.toPx() }

    /** The size at 100% text. */
    private val least = style.fontSize.value * density.density

    private val marks = marksIn(text.text)

    private val numbers =
        numbersInJoined(text.text).map { place ->
            NumberWidths(
                text = writtenIn(text.text, place.whole),
                whole = { wide(place.whole, it) },
                digits = { wide(place.digits, it) },
            )
        }
    private val known = mutableMapOf<Int, NumberFit>()

    private fun wide(
        part: IntRange,
        size: Float,
    ): Float {
        // With the room at the ends of code, which stays on the line with it.
        var start = part.first
        var end = part.last + 1
        while (start - 1 in marks) start--
        while (end in marks) end++
        val words = text.subSequence(start, end)
        return measurer
            .measure(
                words,
                style.copy(fontSize = size.asSize()),
                softWrap = false,
                maxLines = 1,
                density = density,
                layoutDirection = direction,
            ).size.width
            .toFloat()
    }

    private fun Float.asSize(): TextUnit = if (this == own) style.fontSize else with(density) { this@asSize.toSp() }

    fun at(room: Int): NumberFit =
        if (room == Constraints.Infinity) NumberFit(own) else known.getOrPut(room) { fitNumbers(numbers, own, least, room.toFloat()) }

    override fun TextAutoSizeLayoutScope.getFontSize(
        constraints: Constraints,
        text: AnnotatedString,
    ): TextUnit {
        val fit = at(constraints.maxWidth)
        // The words are written anew for it, and measured once more.
        if (kept.parted != fit.parted) kept.parted = fit.parted
        // The text takes over what was laid out last, and keeps its own size for what it is asked next.
        return fit.size.asSize().also { performLayout(constraints, text, it) }
    }

    /** The widest number, which is one word for whatever makes room for the words. */
    val word: Int by lazy { numbers.maxOf { it.whole(own) }.toInt() }

    /** How tall the text is in a room this wide, or null when it has its own size there. */
    fun tall(room: Int): Int? {
        val size = at(room).size
        if (size == own) return null
        return measurer
            .measure(
                text = text,
                style = style.copy(fontSize = size.asSize()),
                constraints = Constraints(maxWidth = room),
                placeholders = placeholders,
                density = density,
                layoutDirection = direction,
            ).size.height
    }

    /** The text as [written] in a room like this, or null when that is what it already says. */
    fun rewritten(
        constraints: Constraints,
        written: (Map<String, NumberKeep>) -> AnnotatedString,
    ): TextLayoutResult? {
        val fit = at(constraints.maxWidth)
        if (fit.parted.isEmpty() && kept.parted.isEmpty()) return null
        val right = written(fit.parted)
        if (right == text) return null
        return measurer.measure(
            text = right,
            style = style.copy(fontSize = fit.size.asSize()),
            constraints = constraints,
            density = density,
            layoutDirection = direction,
        )
    }

    override fun equals(other: Any?): Boolean = this === other

    override fun hashCode(): Int = System.identityHashCode(this)
}

/** The numbers of a [text] that is joined already, with the places they have in it. */
internal fun numbersInJoined(text: String): List<NumberPlace> {
    val marks = marksIn(text)
    if (marks.isEmpty()) return numbersIn(text)
    val places = text.indices.filter { it !in marks }

    fun IntRange.there() = places[first]..places[last]
    return numbersIn(text.withoutMarks()).map { NumberPlace(it.whole.there(), it.digits.there()) }
}

/** Says how tall a text is that gets smaller, and how wide its longest word is, to a parent that asks before it measures. */
private class NumberElement(
    val sizer: NumberSizer,
    val color: Color,
    val written: ((Map<String, NumberKeep>) -> AnnotatedString)?,
) : ModifierNodeElement<NumberNode>() {
    override fun create() = NumberNode(sizer, color, written)

    override fun update(node: NumberNode) {
        node.sizer = sizer
        node.color = color
        node.written = written
    }

    // What is written follows from the sizer, which is new with every text.
    override fun equals(other: Any?): Boolean = other is NumberElement && other.sizer == sizer && other.color == color

    override fun hashCode(): Int = 31 * sizer.hashCode() + color.hashCode()

    override fun InspectorInfo.inspectableProperties() {
        name = "numbers"
    }
}

private class NumberNode(
    var sizer: NumberSizer,
    var color: Color,
    var written: ((Map<String, NumberKeep>) -> AnnotatedString)?,
) : Modifier.Node(),
    LayoutModifierNode,
    DrawModifierNode {
    /** The text with the numbers that do fit, until it is composed with them. */
    private var early: TextLayoutResult? = null

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val right = written?.let { sizer.rewritten(constraints, it) }
        if (right != null || early != null) invalidateDraw()
        early = right
        val text = measurable.measure(constraints)
        if (right == null) return layout(text.width, text.height) { text.place(0, 0) }
        val lines =
            mapOf<AlignmentLine, Int>(
                FirstBaseline to right.firstBaseline.roundToInt(),
                LastBaseline to right.lastBaseline.roundToInt(),
            )
        return layout(right.size.width, right.size.height, lines) { text.place(0, 0) }
    }

    override fun ContentDrawScope.draw() {
        early?.let { drawText(it, color) } ?: drawContent()
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurable: IntrinsicMeasurable,
        height: Int,
    ): Int = maxOf(measurable.minIntrinsicWidth(height), sizer.word)

    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurable: IntrinsicMeasurable,
        width: Int,
    ): Int = sizer.tall(width) ?: measurable.minIntrinsicHeight(width)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurable: IntrinsicMeasurable,
        width: Int,
    ): Int = sizer.tall(width) ?: measurable.maxIntrinsicHeight(width)
}

/** Where the icons of an [inline] content stand in the text. */
internal fun AnnotatedString.placesOf(inline: Map<String, InlineTextContent>): List<AnnotatedString.Range<Placeholder>> =
    if (inline.isEmpty()) {
        emptyList()
    } else {
        getStringAnnotations(INLINE_CONTENT, 0, length).mapNotNull { at ->
            inline[at.item]?.let { AnnotatedString.Range(it.placeholder, at.start, at.end) }
        }
    }

/** The tag of `appendInlineContent`. */
private const val INLINE_CONTENT = "androidx.compose.foundation.text.inlineContent"
