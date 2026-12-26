package dev.opencode.designsystem.components.lists

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.relocation.BringIntoViewModifierNode
import androidx.compose.ui.relocation.bringIntoView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import dev.opencode.designsystem.components.actions.DSRowButtons
import dev.opencode.designsystem.theme.DSTheme

/**
 * A row's [text] with what stands at its [end]. The end takes at most half of the row, [rowWidth] wide. A Button with a label
 * takes all it needs instead, and goes below the text when that would leave the text less than [LEAST_TEXT].
 */
@Composable
internal fun TextAndEnd(
    buttons: DSRowButtons,
    rowWidth: () -> Int,
    top: Boolean,
    modifier: Modifier,
    text: @Composable () -> Unit,
    end: @Composable () -> Unit,
) {
    val between = DSTheme.space.md
    val under = DSTheme.space.sm
    Layout(contents = listOf(text, end), modifier = modifier) { (texts, ends), constraints ->
        val gap = between.roundToPx()
        val words = texts.first()
        val side = ends.firstOrNull()
        val width = constraints.maxWidth
        val natural = side?.maxIntrinsicWidth(Constraints.Infinity) ?: 0
        val below = side != null && buttons.any && constraints.hasBoundedWidth && goesBelow(width, natural, gap, LEAST_TEXT.roundToPx())
        val most =
            when {
                !constraints.hasBoundedWidth || below || buttons.any -> width
                else -> minOf(width, if (rowWidth() == Constraints.Infinity) width / 2 else rowWidth() / 2)
            }
        val last = side?.measure(Constraints(maxWidth = most))
        val taken = if (last == null || below) 0 else last.width + gap
        val first =
            if (constraints.hasBoundedWidth) {
                words.measure(Constraints.fixedWidth((width - taken).coerceAtLeast(0)))
            } else {
                words.measure(Constraints())
            }
        val all = if (constraints.hasBoundedWidth) width else first.width + taken
        val height = if (below && last != null) first.height + under.roundToPx() + last.height else maxOf(first.height, last?.height ?: 0)
        layout(all, height) {
            if (below) {
                first.placeRelative(0, 0)
                last?.placeRelative(0, height - last.height)
            } else {
                first.placeRelative(0, if (top) 0 else (height - first.height) / 2)
                last?.placeRelative(all - last.width, if (top) 0 else (height - last.height) / 2)
            }
        }
    }
}

/** Whether a Button this wide would leave the text of a row [width] wide less than [least]. */
internal fun goesBelow(
    width: Int,
    button: Int,
    gap: Int,
    least: Int,
): Boolean = width - button - gap < least

private val LEAST_TEXT = 96.dp

/** When something inside, such as a button that got focus, asks to be scrolled into view, the whole row comes. */
internal fun Modifier.bringsWholeRow(): Modifier = this then WholeRowElement

private data object WholeRowElement : ModifierNodeElement<WholeRowNode>() {
    override fun create() = WholeRowNode()

    override fun update(node: WholeRowNode) = Unit

    override fun InspectorInfo.inspectableProperties() {
        name = "bringsWholeRow"
    }
}

private class WholeRowNode :
    Modifier.Node(),
    BringIntoViewModifierNode {
    override suspend fun bringIntoView(
        childCoordinates: LayoutCoordinates,
        boundsProvider: () -> Rect?,
    ) {
        bringIntoView { if (isAttached) Rect(Offset.Zero, requireLayoutCoordinates().size.toSize()) else null }
    }
}
