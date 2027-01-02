package dev.opencode.designsystem.draw

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.text.TextStyle
import kotlin.math.roundToInt

// "What they were reading stays at the top", rule 4 of "Keyboard focus" in the spec's README. The scroll of a page counts pixels, which
// are other words after a change of size, so a page that scrolls remembers the words at its top.

internal data object WordsKey

/** Marks a piece of text that a page can hold on to. [words] find it again when the page is laid out anew. */
internal fun Modifier.readable(
    words: String,
    /** Which it is drawn in, for one who has to know its lines. */
    type: TextStyle? = null,
): Modifier = this then ReadableElement(words, type)

private data class ReadableElement(
    val words: String,
    val type: TextStyle?,
) : ModifierNodeElement<ReadableNode>() {
    override fun create() = ReadableNode(words, type)

    override fun update(node: ReadableNode) {
        node.words = words
        node.type = type
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "readable"
    }
}

internal class ReadableNode(
    var words: String,
    var type: TextStyle?,
) : Modifier.Node(),
    TraversableNode {
    override val traverseKey: Any = WordsKey

    /** Where it is in the content of [page], or null when it has no place. */
    fun linesIn(page: LayoutCoordinates): Lines? {
        if (!isAttached) return null
        val own = requireLayoutCoordinates()
        if (!own.isAttached || own.size.height == 0) return null
        val top = page.localPositionOf(own, Offset.Zero).y
        return Lines(top, top + own.size.height)
    }

    /** The same, line by line. Without a [type] it counts as one. */
    fun eachLineIn(page: LayoutCoordinates): List<Lines>? {
        val all = linesIn(page) ?: return null
        val line = type?.let { requireDensity().lineStep(it) } ?: return listOf(all)
        return all.inLines(line)
    }
}

/** The room that a piece of text takes, from top to bottom. */
internal data class Lines(
    val top: Float,
    val bottom: Float,
)

/** The lines in this room, where each is about [line] high. */
internal fun Lines.inLines(line: Float): List<Lines> {
    val count = ((bottom - top) / line).roundToInt().coerceAtLeast(1)
    val each = (bottom - top) / count
    return List(count) { Lines(top + it * each, top + (it + 1) * each) }
}

/** A piece of text near the top of a page and where it stood: its [lines], from the top of what shows. */
internal class ReadMark(
    val node: ReadableNode,
    val words: String,
    val lines: Lines,
)

/** The first pieces of [all] that show in a page scrolled to [top], as many as it takes to find one again. */
internal fun <T> readAt(
    all: List<Pair<T, Lines>>,
    top: Float,
): List<Pair<T, Lines>> =
    all
        .filter { it.second.bottom > top }
        .sortedBy { it.second.top }
        .take(MARKS)
        .map { (piece, lines) -> piece to Lines(lines.top - top, lines.bottom - top) }

/** How far to scroll so that text which stood at [was] from the top and now has the place [now] is there again, by its share when cut. */
internal fun scrollBackTo(
    was: Lines,
    now: Lines,
): Int {
    if (was.top >= 0) return (now.top - was.top).roundToInt()
    val share = -was.top / (was.bottom - was.top)
    return (now.top + share * (now.bottom - now.top)).roundToInt()
}

private const val MARKS = 8
