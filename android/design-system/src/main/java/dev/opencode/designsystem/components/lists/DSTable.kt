package dev.opencode.designsystem.components.lists

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.node.requireLayoutDirection
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.relocation.BringIntoViewModifierNode
import androidx.compose.ui.relocation.bringIntoView
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import dev.opencode.designsystem.components.data.tabular
import dev.opencode.designsystem.components.layout.LocalDSScreenColor
import dev.opencode.designsystem.draw.AskedRoom
import dev.opencode.designsystem.draw.DSAskedLayout
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.LocalDSKeepsNumbers
import dev.opencode.designsystem.draw.OnFill
import dev.opencode.designsystem.draw.RoomForScroll
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsInsetFocusRing
import dev.opencode.designsystem.draw.focusRingRoom
import dev.opencode.designsystem.draw.ground
import dev.opencode.designsystem.draw.groundOrWash
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.draw.showsFocus
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import dev.opencode.designsystem.theme.dsShape
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class DSTableDensity { regular, compact }

/** `number` stands at the end, in digits of one width, and never wraps. Its unit goes with it in the cell's text. */
enum class DSTableAlign { start, number }

enum class DSTableDirection { ascending, descending }

/** What stands in a cell: a text, or [content] of its own that wraps as text does, with the [text] that a screen reader reads for it. */
@Immutable
class DSTableCell private constructor(
    internal val text: String,
    internal val content: (@Composable () -> Unit)?,
) {
    constructor(text: String) : this(text, null)

    companion object {
        /** A cell with [content] of its own. A link or a button in it stays one by itself; [words] are all of it for a screen reader. */
        fun of(
            words: String,
            content: @Composable () -> Unit,
        ) = DSTableCell(words, content)
    }
}

/**
 * What a screen reader reads for a cell: its row by the first cell in it, its column, and the [value]. The first cell of a row is
 * the row's name itself.
 */
internal fun tableReading(
    row: String?,
    column: String,
    value: String,
): String = listOfNotNull(row, column, value).filter { it.isNotBlank() }.joinToString()

/** A column with its [header]. A tap on the header of a [sortable] one asks for its order. */
class DSTableColumn(
    val header: DSTableCell,
    val align: DSTableAlign = DSTableAlign.start,
    val sortable: Boolean = false,
) {
    constructor(
        label: String,
        align: DSTableAlign = DSTableAlign.start,
        sortable: Boolean = false,
    ) : this(DSTableCell(label), align, sortable)
}

/** The [column] that the rows are sorted by. */
data class DSTableSort(
    val column: Int,
    val direction: DSTableDirection,
)

/** What a tap on the header of [column] asks for: ascending first, and then the other way. */
internal fun DSTableSort?.after(column: Int): DSTableSort {
    val turns = this?.column == column && direction == DSTableDirection.ascending
    return DSTableSort(column, if (turns) DSTableDirection.descending else DSTableDirection.ascending)
}

/**
 * [rows] of cells under [columns] whose header stays at the top while the page scrolls. The first column names its row.
 *
 * Words wrap first. When that is not enough the table scrolls sideways by itself and its first column stays. A tap on a sortable
 * header calls [onSort] with the order it asks for; the caller sorts, and gives the new [rows] and [sort]. [ascendingLabel],
 * [descendingLabel] and [unsortedLabel] say for a screen reader how a sortable column is sorted. It reads each value with its row and
 * its column: "Hill path, Distance, 5.1 km".
 */
@Composable
fun DSTable(
    columns: List<DSTableColumn>,
    rows: List<List<DSTableCell>>,
    accessibilityLabel: String,
    modifier: Modifier = Modifier,
    density: DSTableDensity = DSTableDensity.regular,
    sort: DSTableSort? = null,
    onSort: (DSTableSort) -> Unit = {},
    ascendingLabel: String = "",
    descendingLabel: String = "",
    unsortedLabel: String = "",
) {
    val style = DSTheme.component("table")
    val card = style.option("container") == "card"
    val stroke = style.stroke("stroke")
    val sunken = groundOrWash(DSTheme.colors.surfaceSunken)
    val headerFill = if (style.option("headerFill") == "sunken") sunken else Color.Transparent
    val stripes = style.option("stripes") == "rows"
    val page = LocalDSRowGround.current ?: LocalDSScreenColor.current ?: DSTheme.colors.bg
    val ground = if (card) DSTheme.colors.ground(DSTheme.colors.surface) else page
    // Without a fill of any kind the words stand on the page's own edges.
    val flush = !card && !stripes && headerFill == Color.Transparent
    val padX = DSTheme.space.md
    val padY = if (density == DSTableDensity.regular) DSTheme.space.md else DSTheme.space.xs
    val side = { column: Int ->
        CellSides(
            if (flush &&
                column == 0
            ) {
                0.dp
            } else {
                padX
            },
            if (flush && column == columns.lastIndex) 0.dp else padX,
        )
    }
    val line = CellLine(stroke, DSTheme.colors.border)
    val rowType = style.text("text").tabular()
    val headType = style.text("headerText").tabular()
    val place = remember { TablePlace() }
    val scroll = rememberScrollState()
    val states = mapOf(DSTableDirection.ascending to ascendingLabel, DSTableDirection.descending to descendingLabel, null to unsortedLabel)
    val cells: @Composable () -> Unit = {
        columns.forEachIndexed { index, column ->
            val direction = sort?.takeIf { it.column == index }?.direction
            Cell(
                look = CellLook(ground, headerFill, line, side(index), if (column.sortable) 0.dp else padY, Alignment.BottomStart),
                number = column.align == DSTableAlign.number,
                modifier =
                    Modifier
                        .atTop(
                            place,
                        ).edge(index == 0, place, scroll)
                        .clearOfPinned(place, isHeader = true, isFirst = index == 0)
                        .semantics {
                            heading()
                            collectionItemInfo = CollectionItemInfo(0, 1, index, 1)
                        },
            ) {
                val color = if (direction == null) DSTheme.colors.textMuted else DSTheme.colors.text
                if (column.sortable) {
                    SortButton(column, headType, color, direction, states.getValue(direction)) { onSort(sort.after(index)) }
                } else {
                    Words(column.header, headType, color)
                }
            }
        }
        rows.forEachIndexed { row, values ->
            columns.forEachIndexed { index, column ->
                val tint = if (stripes && row % 2 == 1) sunken else Color.Transparent
                Cell(
                    look = CellLook(ground, tint, line.takeIf { row < rows.lastIndex }, side(index), padY, Alignment.TopStart),
                    number = column.align == DSTableAlign.number,
                    modifier =
                        Modifier
                            .edge(
                                index == 0,
                                place,
                                scroll,
                            ).clearOfPinned(place, isHeader = false, isFirst = index == 0)
                            .semantics(mergeDescendants = true) {
                                val value = values.getOrNull(index)?.text.orEmpty()
                                val name = values.firstOrNull()?.text?.takeIf { index > 0 }
                                contentDescription = tableReading(name, column.header.text, value)
                                collectionItemInfo = CollectionItemInfo(row + 1, 1, index, 1)
                            },
                ) { Words(values.getOrNull(index) ?: DSTableCell(""), rowType, LocalDSContentColor.current) }
            }
        }
    }
    val described =
        modifier.fillMaxWidth().semantics {
            contentDescription = accessibilityLabel
            collectionInfo = CollectionInfo(rows.size + 1, columns.size)
        }
    val table: @Composable () -> Unit = {
        val size = with(LocalDensity.current) { rowType.text.fontSize.toPx() }
        // Its columns make room for the words, and a number in one never wraps.
        CompositionLocalProvider(LocalDSKeepsNumbers provides false) {
            Grid(columns, side, size, place, scroll, if (flush) focusRingRoom() else 0.dp, cells)
        }
    }
    if (card) {
        DSContainer(dsFill("surface", stroke = stroke).asGround(), style.shape("radius"), described, clipContent = true) { table() }
    } else {
        Box(described) { table() }
    }
}

/** Where the table is on the page, and whether it is wider than its place. */
@Stable
private class TablePlace {
    /** How far the page has scrolled over the top of the table, and so how far the header moves down in it. */
    var pull by mutableFloatStateOf(0f)

    /** Whether the table scrolls sideways, and whether its first column stays while it does. */
    var over by mutableStateOf(false)
    var pinned by mutableStateOf(false)
    var most = 0f

    /** How much the first column and the header lie over the other cells. */
    var firstWidth = 0
    var headHeight = 0

    fun follow(table: LayoutCoordinates) {
        val hidden = table.boundsInRoot().top - table.positionInRoot().y
        pull = if (table.isAttached) hidden.coerceIn(0f, most.coerceAtLeast(0f)) else 0f
    }
}

private class CellSides(
    val start: Dp,
    val end: Dp,
)

private class CellLine(
    val stroke: Dp,
    val color: Color,
)

private class CellLook(
    val ground: Color,
    val tint: Color,
    val line: CellLine?,
    val sides: CellSides,
    val padY: Dp,
    val stands: Alignment,
)

/** The header stands at the top of what can be seen of the table. */
private fun Modifier.atTop(place: TablePlace): Modifier = graphicsLayer { translationY = place.pull }

/** A line at the end of the [first] column once something is under it. */
@Composable
private fun Modifier.edge(
    first: Boolean,
    place: TablePlace,
    scroll: ScrollState,
): Modifier {
    if (!first) return this
    val color = DSTheme.colors.border
    val width = DSTheme.stroke.hairline
    return drawWithContent {
        drawContent()
        if (!place.pinned || scroll.value == 0) return@drawWithContent
        val left = if (layoutDirection == LayoutDirection.Rtl) 0f else size.width - width.toPx()
        drawRect(color, Offset(left, 0f), Size(width.toPx(), size.height))
    }
}

/**
 * Brings what has focus in a cell into view clear of what stays: a header with all of its column, and anything else out from under
 * the header and the first column.
 */
private fun Modifier.clearOfPinned(
    place: TablePlace,
    isHeader: Boolean,
    isFirst: Boolean,
): Modifier = this then ClearOfPinnedElement(place, isHeader, isFirst)

private data class ClearOfPinnedElement(
    val place: TablePlace,
    val isHeader: Boolean,
    val isFirst: Boolean,
) : ModifierNodeElement<ClearOfPinnedNode>() {
    override fun create() = ClearOfPinnedNode(place, isHeader, isFirst)

    override fun update(node: ClearOfPinnedNode) {
        node.place = place
        node.isHeader = isHeader
        node.isFirst = isFirst
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "clearOfPinned"
    }
}

private class ClearOfPinnedNode(
    var place: TablePlace,
    var isHeader: Boolean,
    var isFirst: Boolean,
) : Modifier.Node(),
    BringIntoViewModifierNode {
    override suspend fun bringIntoView(
        childCoordinates: LayoutCoordinates,
        boundsProvider: () -> Rect?,
    ) = bringIntoView {
        if (!isAttached || !childCoordinates.isAttached) return@bringIntoView null
        val cell = requireLayoutCoordinates()
        val shape =
            if (isHeader) {
                Rect(Offset.Zero, cell.size.toSize())
            } else {
                boundsProvider()?.translate(cell.localPositionOf(childCoordinates, Offset.Zero)) ?: return@bringIntoView null
            }
        val beside = if (isFirst) 0 else place.firstWidth
        shape.andUnder(beside, if (isHeader) 0 else place.headHeight, requireLayoutDirection() == LayoutDirection.Rtl)
    }
}

/** This shape with the room that a column [beside] wide at its start and a header [above] high take from it. */
internal fun Rect.andUnder(
    beside: Int,
    above: Int,
    rtl: Boolean,
): Rect = Rect(if (rtl) left else left - beside, top - above, if (rtl) right + beside else right, bottom)

/** Opaque, since the header and the first column lie over other cells. */
@Composable
private fun Cell(
    look: CellLook,
    number: Boolean,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val ringRoom = focusRingRoom()
    Box(
        modifier =
            modifier
                .drawBehind {
                    // Also over the ring's room beside it, or other columns would show there as they pass under the first.
                    val beside = if (look.sides.start == 0.dp) ringRoom.toPx() * 2 else 0f
                    val left = if (layoutDirection == LayoutDirection.Ltr) -beside else 0f
                    drawRect(look.ground, Offset(left, 0f), Size(size.width + beside, size.height))
                }.background(look.tint)
                .drawBehind {
                    val line = look.line ?: return@drawBehind
                    val high = line.stroke.toPx()
                    if (high > 0f) drawRect(line.color, Offset(0f, size.height - high), Size(size.width, high))
                }.padding(
                    start = look.sides.start,
                    end = look.sides.end,
                    top = look.padY,
                    bottom = look.padY + (look.line?.stroke ?: 0.dp),
                ),
        contentAlignment =
            when {
                !number -> look.stands
                look.stands == Alignment.TopStart -> Alignment.TopEnd
                else -> Alignment.BottomEnd
            },
    ) { OnFill(DSFill(look.tint, LocalDSContentColor.current)) { content() } }
}

@Composable
private fun Words(
    cell: DSTableCell,
    type: DSTypeRole,
    color: Color,
) {
    val own = cell.content
    if (own == null) {
        DSLabel(cell.text, type, color = color)
    } else {
        CompositionLocalProvider(LocalDSContentColor provides color, LocalDSTableText provides type, content = own)
    }
}

/** The role that content of its own in a cell draws its text in. */
internal val LocalDSTableText = staticCompositionLocalOf<DSTypeRole?> { null }

@Composable
private fun SortButton(
    column: DSTableColumn,
    type: DSTypeRole,
    color: Color,
    direction: DSTableDirection?,
    state: String,
    onClick: () -> Unit,
) {
    // At its sides the ring stands clear of the words, in the cell's own room. Above and below it stays in the header, which can
    // lie right under a bar.
    val room = focusRingRoom()
    DSPressable(
        onClick = onClick,
        fill = DSFill(Color.Transparent, color),
        shape = dsShape(DSTheme.shape.xs),
        modifier = Modifier.outset(start = room, end = room).semantics { if (state.isNotEmpty()) stateDescription = state },
        joined = true,
    ) {
        Row(
            Modifier.heightIn(min = DSTheme.size.touch).padding(room),
            Arrangement.spacedBy(DSTheme.space.xs),
            Alignment.CenterVertically,
        ) {
            val glyph =
                when (direction) {
                    null -> DSGlyph.chevronsUpDown
                    DSTableDirection.ascending -> DSGlyph.chevronUp
                    DSTableDirection.descending -> DSGlyph.chevronDown
                }
            // The glyph is on the side away from the column's edge.
            if (column.align == DSTableAlign.number) DSGlyphMark(glyph, DSTheme.size.iconSm)
            Box(Modifier.weight(1f, fill = false)) { Words(column.header, type, color) }
            if (column.align != DSTableAlign.number) DSGlyphMark(glyph, DSTheme.size.iconSm)
        }
    }
}

@Composable
private fun Grid(
    columns: List<DSTableColumn>,
    side: (Int) -> CellSides,
    textSize: Float,
    place: TablePlace,
    scroll: ScrollState,
    /** Kept free at both sides for the ring round a heading that stands on the table's edge. */
    ringRoom: Dp,
    cells: @Composable () -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val scope = rememberCoroutineScope()
    val way = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val stop =
        if (!place.over) {
            Modifier
        } else {
            Modifier
                .onKeyEvent { event ->
                    val by =
                        when (event.key) {
                            Key.DirectionRight -> way
                            Key.DirectionLeft -> -way
                            else -> return@onKeyEvent false
                        }
                    if (!focused) return@onKeyEvent false
                    if (event.type ==
                        KeyEventType.KeyDown
                    ) {
                        scope.launch { scroll.scrollTo(scroll.value + (by * textSize * KEY_STEP).roundToInt()) }
                    }
                    true
                }.dsInsetFocusRing(focused && keyboard, RectangleShape)
                .focusable(interactionSource = interactions)
        }
    Box(Modifier.fillMaxWidth().then(stop).onGloballyPositioned(place::follow)) {
        val asked = remember { AskedRoom() }
        val wants: Density.(List<IntrinsicMeasurable>) -> List<ColumnWants> = { all ->
            columns.mapIndexed { index, column ->
                val own = all.filterIndexed { cell, _ -> cell % columns.size == index }
                val sides = side(index).let { (it.start + it.end).roundToPx() }
                ColumnWants(
                    natural = own.maxOf { it.maxIntrinsicWidth(Constraints.Infinity) },
                    word = own.maxOf { it.minIntrinsicWidth(Constraints.Infinity) },
                    sides = sides,
                    number = column.align == DSTableAlign.number,
                )
            }
        }
        val rowHeights: (List<IntrinsicMeasurable>, TableWidths) -> List<Int> = { all, fitted ->
            all.chunked(columns.size).map { row ->
                row.withIndex().maxOf { (index, cell) -> cell.minIntrinsicHeight(fitted.each[index]) }
            }
        }
        DSAskedLayout(
            contents = listOf(cells),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(remember { RoomForScroll(asked) })
                    .outset(start = ringRoom, end = ringRoom)
                    .horizontalScroll(scroll, enabled = place.over)
                    .showsFocus(scroll, Orientation.Horizontal, edge = ringRoom)
                    .padding(horizontal = ringRoom),
            // It scrolls sideways. One column has to show.
            narrowest = { (all) -> wants(all).maxOf { it.word } },
            widest = { (all) -> wants(all).sumOf { it.natural } },
            height = { (all), width -> rowHeights(all, tableWidths(wants(all), textSize, asked.width ?: width)).sum() },
        ) { (measurables), constraints, _ ->
            val count = columns.size
            // The scroll takes the width away; the least it has to be is that of the place.
            val room = constraints.minWidth
            val fitted = tableWidths(wants(measurables), textSize, room)
            place.over = fitted.over
            place.pinned = fitted.pinned
            place.firstWidth = if (fitted.pinned) fitted.each[0] else 0
            val heights = rowHeights(measurables, fitted)
            val drawn =
                measurables.mapIndexed { cell, it -> it.measure(Constraints.fixed(fitted.each[cell % count], heights[cell / count])) }
            place.headHeight = heights.first()
            place.most = (heights.sum() - heights.first() - if (heights.size > 1) heights.last() else 0).toFloat()
            layout(fitted.each.sum().coerceAtLeast(room), heights.sum()) {
                var y = 0
                heights.forEachIndexed { row, height ->
                    var x = 0
                    repeat(count) { index ->
                        val first = index == 0 && fitted.pinned
                        // The header lies over the rows, and the first column over the others.
                        val over = (if (row == 0) 2f else 0f) + if (first) 1f else 0f
                        drawn[row * count + index].placeRelative(if (first) scroll.value else x, y, zIndex = over)
                        x += fitted.each[index]
                    }
                    y += height
                }
            }
        }
    }
}

/** What a column would like: all of its longest line, and no less than its longest [word]. Both include its [sides]. */
internal class ColumnWants(
    val natural: Int,
    val word: Int,
    val sides: Int,
    val number: Boolean,
)

internal class TableWidths(
    val each: List<Int>,
    val over: Boolean,
    val pinned: Boolean,
)

/**
 * The widths of columns in [room]. Words give way down to a few times the [textSize], or to their longest word. Where that is still
 * too wide the table scrolls: then words get more, and the first column stays at the start, unless it would leave the others too
 * little.
 */
internal fun tableWidths(
    wants: List<ColumnWants>,
    textSize: Float,
    room: Int,
): TableWidths {
    fun least(
        want: ColumnWants,
        times: Float,
    ): Int = if (want.number) want.natural else maxOf(want.word, minOf(want.natural, (textSize * times).roundToInt() + want.sides))

    val narrow = wants.map { least(it, LEAST_TEXT) }
    val natural = wants.map { it.natural }
    if (narrow.sum() <= room) {
        // What is left goes to the columns that want more, and once all have that, to each by its size.
        val from = if (natural.sum() <= room) natural else narrow
        val shares = if (natural.sum() <= room) natural else natural.mapIndexed { index, it -> it - narrow[index] }
        return TableWidths(from.withShares(shares, room - from.sum()), over = false, pinned = false)
    }
    val wished = least(wants[0], LEAST_TEXT)
    val first = minOf(wished, maxOf((room * MOST_FIRST).roundToInt(), wants[0].word))
    val others = wants.drop(1).map { least(it, ROOMY_TEXT) }
    val pinned = room - first >= textSize * LEAST_BESIDE
    return TableWidths(listOf(if (pinned) first else minOf(wished, room)) + others, over = true, pinned = pinned)
}

/** These widths with [more] given out by [shares], to the last pixel. */
private fun List<Int>.withShares(
    shares: List<Int>,
    more: Int,
): List<Int> {
    val all = shares.sum()
    if (all <= 0) return this
    var given = 0
    var counted = 0L
    return mapIndexed { index, width ->
        counted += shares[index]
        val upTo = (more * counted / all).toInt()
        val own = upTo - given
        given = upTo
        width + own
    }
}

// In times the text size: the least a column of words takes, what it gets once the table scrolls, and what the columns beside one
// that stays need.
private const val LEAST_TEXT = 6f
private const val ROOMY_TEXT = 10f
private const val LEAST_BESIDE = 8f

/** The part of the place that a first column that stays may take. */
private const val MOST_FIRST = 0.45f

/** How far an arrow key scrolls, in times the text size. */
private const val KEY_STEP = 6f
