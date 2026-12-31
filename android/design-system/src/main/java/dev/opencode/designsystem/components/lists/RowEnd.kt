package dev.opencode.designsystem.components.lists

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.draw.DSAskedLayout
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSTheme

/** What the middle of a row's end is on: the title's first line, or the middle of the row. */
internal enum class RowEndAlign { title, center }

/**
 * A row's [text] with what stands [before] it and at its [end]. "No word of a title breaks" in the spec's README: when the text
 * [showsWhole], these give way until its longest word fits, as [rowPlaces] says. A Button with a label or a link
 * goes first, and stands below at the start of the text and not at the end edge. [leastBesideButton] says that the end is one, and
 * how much it leaves the text at the least.
 *
 * What stands before the text or after it takes at most [mostEnd] of the row, a Button all it needs. [endAlign] places the end beside the
 * text by its middle: on that of the title's first line, [titleLine] tall, or on that of the row. It goes at most [endReach] past the row's content.
 */
@Composable
internal fun TitleRow(
    modifier: Modifier = Modifier,
    showsWhole: Boolean = true,
    leastBesideButton: () -> Dp? = { null },
    mostEnd: Float = 1f,
    beforeOnTop: Boolean = false,
    textOnTop: Boolean = false,
    endOnTop: Boolean = false,
    endAlign: RowEndAlign? = null,
    titleLine: Dp = 0.dp,
    endReach: Dp = 0.dp,
    /** After what stands before the text, where that differs from the rest. */
    leadGap: Dp? = null,
    /** Between the text and what stands beside it, where that is not `md`. */
    besideGap: Dp? = null,
    before: @Composable () -> Unit = {},
    end: @Composable () -> Unit = {},
    text: @Composable () -> Unit,
) {
    val between = besideGap ?: DSTheme.space.md
    val under = DSTheme.space.sm
    DSAskedLayout(contents = listOf(before, text, end), modifier = modifier) { (befores, texts, ends), constraints, take ->
        val gap = between.roundToPx()
        val afterLead = (leadGap ?: between).roundToPx()
        val apart = under.roundToPx()
        val leastText = leastBesideButton()
        val button = leastText != null
        val bounded = constraints.hasBoundedWidth
        val width = constraints.maxWidth
        val most = if (bounded) (width * mostEnd).toInt() else width
        val words = texts.first()
        val side = ends.firstOrNull()
        val lead = befores.firstOrNull()?.let { take(it, Constraints(maxWidth = most)) }
        val natural = side?.maxIntrinsicWidth(Constraints.Infinity)?.coerceAtMost(if (button) width else most) ?: 0
        val places =
            if (bounded) {
                rowPlaces(
                    width = width,
                    before = lead?.width ?: 0,
                    end = natural,
                    gap = gap,
                    leadGap = afterLead,
                    word = if (showsWhole) words.minIntrinsicWidth(Constraints.Infinity) else 0,
                    leastBesideButton = leastText?.roundToPx(),
                    buttonBelow = if (showsWhole) natural else 0,
                )
            } else {
                RowPlaces()
            }
        val startX = if (lead == null || places.beforeIsAbove) 0 else lead.width + afterLead
        val last =
            side?.let {
                take(
                    it,
                    Constraints(
                        maxWidth =
                            if (places.endIsBelow) {
                                width - startX
                            } else if (button) {
                                width
                            } else {
                                most
                            },
                    ),
                )
            }
        val taken = if (last == null || places.endIsBelow) 0 else last.width + gap
        val body = take(words, if (bounded) Constraints.fixedWidth((width - startX - taken).coerceAtLeast(0)) else Constraints())
        val all = if (bounded) width else startX + body.width + taken

        val head = if (lead != null && places.beforeIsAbove) lead.height + apart else 0
        val foot = if (last != null && places.endIsBelow) apart + last.height else 0
        val besideEnd = if (last == null || places.endIsBelow) 0 else last.height
        val line = maxOf(body.height, besideEnd)
        val height = maxOf(head + line + foot, if (places.beforeIsAbove) 0 else lead?.height ?: 0)
        // What is left when only the thing before the text is tall.
        val top = if (textOnTop) 0 else (height - head - line - foot) / 2

        fun middle(
            own: Int,
            room: Int,
            onTop: Boolean,
        ) = if (onTop) 0 else (room - own) / 2
        val bodyTop = head + top + middle(body.height, line, textOnTop)
        // A row that is taller than its content still has its end in the middle.
        val room = if (endAlign == RowEndAlign.center && textOnTop) maxOf(height, constraints.minHeight) else height
        layout(all, room) {
            lead?.placeRelative(0, if (places.beforeIsAbove) 0 else middle(lead.height, height, beforeOnTop))
            body.placeRelative(startX, bodyTop)
            last?.let {
                if (places.endIsBelow) {
                    it.placeRelative(if (button) startX else all - it.width, head + top + line + apart)
                } else {
                    val y =
                        when (endAlign) {
                            RowEndAlign.title -> besideTitle(bodyTop, titleLine.roundToPx(), it.height, room, endReach.roundToPx())
                            RowEndAlign.center -> (room - it.height) / 2
                            null -> head + top + middle(it.height, line, endOnTop)
                        }
                    it.placeRelative(all - it.width, y)
                }
            }
        }
    }
}

/** Where something [own] tall starts so that its middle is on that of a line [title] tall at [top], and at most [reach] outside of the [row]. */
internal fun besideTitle(
    top: Int,
    title: Int,
    own: Int,
    row: Int,
    reach: Int,
): Int = (top + (title - own) / 2).coerceAtMost(row + reach - own).coerceAtLeast(-reach)

/** What has given way to the words of a row. */
internal data class RowPlaces(
    val beforeIsAbove: Boolean = false,
    val endIsBelow: Boolean = false,
)

/**
 * What gives way in a row [width] wide so that its longest [word] fits: first a Button with a label or a link, for which
 * [leastBesideButton] is given and which needs [buttonBelow] under the text to stay on one line, then what stands [before] the text, last whatever else is at its [end].
 */
internal fun rowPlaces(
    width: Int,
    before: Int,
    end: Int,
    gap: Int,
    word: Int,
    leastBesideButton: Int? = null,
    buttonBelow: Int = 0,
    leadGap: Int = gap,
): RowPlaces {
    val lead = if (before > 0) before + leadGap else 0
    val last = if (end > 0) end + gap else 0
    val buttonGoes = leastBesideButton != null && end > 0 && width - lead - last < maxOf(word, leastBesideButton)
    val beside = if (buttonGoes) 0 else last
    val leadGoes = before > 0 && width - lead - beside < if (buttonGoes) maxOf(word, buttonBelow) else word
    val endGoes = buttonGoes || end > 0 && width - (if (leadGoes) 0 else lead) - beside < word
    return RowPlaces(leadGoes, endGoes)
}

/** Whether a Button this wide would leave the text of a row [width] wide less than [least]. */
internal fun goesBelow(
    width: Int,
    button: Int,
    gap: Int,
    least: Int,
): Boolean = width - button - gap < least

/**
 * An address in these words may break after its marks, so that it counts as several words. A sign without width goes after each
 * that a letter follows.
 */
internal fun String.breakingAddresses(): String = replace(addressMark, "$1\u200B")

private val addressMark = Regex("([@./_])(?=\\p{L})")

/** Text whose [words] may break inside an address, and which a screen reader and a test still know by the words themselves. */
@Composable
internal fun AddressLabel(
    words: String,
    type: DSTypeRole,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val breaking = remember(words) { words.breakingAddresses() }
    val spoken = if (breaking == words) modifier else modifier.clearAndSetSemantics { text = AnnotatedString(words) }
    DSLabel(breaking, type, spoken, color)
}

/** What a Button with a label leaves the text of a List Item. */
internal val TEXT_BESIDE_BUTTON = 96.dp
