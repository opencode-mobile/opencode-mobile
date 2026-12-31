package dev.opencode.designsystem.components.lists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.opencode.designsystem.components.primitives.DividerLine
import dev.opencode.designsystem.components.primitives.separatorColor
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dashes
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.spec.DSElevation
import dev.opencode.designsystem.spec.DSListGroupLook
import dev.opencode.designsystem.theme.DSTheme

/** Collects the rows of a [DSListGroup]. */
class DSListGroupScope internal constructor() {
    internal class Row(
        val id: Any?,
        val content: @Composable () -> Unit,
    )

    internal val rows = mutableListOf<Row>()

    /**
     * Adds one row, usually a [DSListItem] or a [DSKeyValueRow]. The [id] says which row is the same one when rows are put in, taken
     * out or moved, so that what it holds stays with it. No two rows have the same one. Without it a row is known by its place.
     */
    fun row(
        id: Any? = null,
        content: @Composable () -> Unit,
    ) {
        require(id == null || rows.none { it.id == id }) { "Two rows of a List Group have the id $id" }
        rows += Row(id, content)
    }
}

/** Rows shown as one block: `DSListGroup(header = …) { row { DSListItem(…) } }`. */
@Composable
fun DSListGroup(
    modifier: Modifier = Modifier,
    header: String? = null,
    footer: String? = null,
    look: DSListGroupLook? = null,
    /** Whether a screen reader hears how many rows there are, and which one it is on. */
    countsRows: Boolean = true,
    rows: DSListGroupScope.() -> Unit,
) {
    val style = DSTheme.component("listGroup", look)
    val list = DSListGroupScope().apply(rows).rows
    val separator = style.option("separator")
    val container = style.option("container")
    val stroke = style.stroke("stroke")
    val place = if (container == "card" && separator != "gap") style.option("strokePlace") else "beside"
    val block =
        when (container) {
            "card" ->
                Block(
                    dsFill(style.option("fill"), stroke = stroke).asGround(),
                    style.radius("radius"),
                    style.elevation("elevation"),
                    place,
                )
            "inset" -> Block(dsFill("sunken", stroke = stroke).asGround(), style.radius("radius"), DSTheme.elevation.none)
            else -> null
        }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm)) {
        header?.let { DSSectionHeader(it) }
        val counted = Modifier.semantics { collectionInfo = CollectionInfo(rowCount = list.size, columnCount = 1) }
        val listed = if (countsRows) counted else Modifier
        if (separator == "gap") {
            Column(listed, verticalArrangement = Arrangement.spacedBy(DSTheme.space.xs)) {
                list.forEachIndexed { index, row ->
                    key(row.id ?: index) {
                        GroupRow(
                            index,
                            block.corners(first = true, last = true),
                            row,
                            block != null,
                            countsRows,
                        ) { content -> BlockBox(block, content = content) }
                    }
                }
            }
        } else {
            BlockBox(block, listed, if (container == "inset") DSTheme.space.xs else DSTheme.space.none) {
                Column {
                    list.forEachIndexed { index, row ->
                        key(row.id ?: index) {
                            if (separator == "divider" && index > 0) {
                                DividerLine(color = style.separatorColor(), system = style.option("separatorStroke") == "system")
                            }
                            GroupRow(index, block.corners(index == 0, index == list.lastIndex), row, block != null, countsRows) { content -> content() }
                        }
                    }
                }
            }
        }
        footer?.let {
            DSLabel(
                text = it,
                type = DSTheme.type.caption,
                modifier = Modifier.padding(horizontal = DSTheme.component("sectionHeader").space("padX")),
                color = DSTheme.colors.textMuted,
            )
        }
    }
}

/** The shape around all rows, or around each one when a gap separates them. */
private class Block(
    val fill: DSFill,
    val radius: Dp,
    val elevation: DSElevation,
    /** Where the line lies: `beside` the rows, `over` their edge, or half on each side of the block's `edge`. */
    val strokePlace: String = "beside",
) {
    /** The room the line takes from the rows. */
    val lineRoom: Dp get() = if (strokePlace == "beside") fill.borderWidth else 0.dp
}

/** The corners of a row inside the block's line: round only where the row meets the block's own corners. */
private fun Block?.corners(
    first: Boolean,
    last: Boolean,
): RoundedCornerShape {
    val inner = if (this == null) 0.dp else (radius - lineRoom).coerceAtLeast(0.dp)
    val top = if (first) inner else 0.dp
    val bottom = if (last) inner else 0.dp
    return RoundedCornerShape(top, top, bottom, bottom)
}

@Composable
private fun BlockBox(
    block: Block?,
    modifier: Modifier = Modifier,
    padding: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    if (block == null) {
        Box(modifier.fillMaxWidth()) { content() }
    } else {
        val shape = RoundedCornerShape(block.radius)
        val onEdge = block.strokePlace == "edge"
        DSContainer(
            fill = if (onEdge) block.fill.copy(borderWidth = 0.dp) else block.fill,
            shape = shape,
            modifier = modifier.fillMaxWidth().then(if (onEdge) Modifier.lineOnEdge(block.fill, shape) else Modifier),
            elevation = block.elevation,
            // Rows that begin at the edge of the block are cut by its corners, whatever they draw.
            clipContent = block.strokePlace != "beside",
        ) {
            // Beside the line, a selected row's fill does not run under it.
            CompositionLocalProvider(LocalDSRowGround provides block.fill.background) {
                Box(Modifier.padding(block.lineRoom + padding)) { content() }
            }
        }
    }
}

/** The line of [fill] with its middle on the edge of [shape]. */
internal fun Modifier.lineOnEdge(
    fill: DSFill,
    shape: Shape,
): Modifier =
    drawWithContent {
        drawContent()
        val width = fill.borderWidth.toPx()
        if (width > 0f) {
            val stroke = Stroke(width, pathEffect = if (fill.dashed) dashes(width) else null)
            drawOutline(shape.createOutline(size, layoutDirection, this), fill.border, style = stroke)
        }
    }

@Composable
private fun GroupRow(
    index: Int,
    shape: RoundedCornerShape,
    row: DSListGroupScope.Row,
    inBlock: Boolean,
    counted: Boolean,
    box: @Composable (content: @Composable () -> Unit) -> Unit,
) {
    // A focused row goes on top, or the next row would cover its focus ring.
    var focused by remember { mutableStateOf(false) }
    val place = CollectionItemInfo(rowIndex = index, rowSpan = 1, columnIndex = 0, columnSpan = 1)
    Box(
        Modifier
            .fillMaxWidth()
            .zIndex(if (focused) 1f else 0f)
            .onFocusChanged { focused = it.hasFocus }
            .then(if (counted) Modifier.semantics { collectionItemInfo = place } else Modifier),
    ) {
        CompositionLocalProvider(LocalDSRowShape provides shape, LocalDSInListGroup provides true, LocalDSInBlock provides inBlock) {
            box(row.content)
        }
    }
}
