package dev.opencode.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.markdown.MarkdownBlock
import dev.opencode.mobile.markdown.MarkdownDocument
import dev.opencode.mobile.markdown.MarkdownInline
import dev.opencode.mobile.markdown.MarkdownListItem
import dev.opencode.mobile.markdown.MarkdownTableAlignment
import dev.opencode.mobile.markdown.MarkdownTableColumnLayout
import dev.opencode.mobile.markdown.MarkdownTableRow
import dev.opencode.mobile.markdown.OpenCodeMarkdownDetector
import dev.opencode.mobile.markdown.isLikelyExpandable
import dev.opencode.mobile.platform.ExternalTarget
import dev.opencode.mobile.platform.LocalExternalOpener
import dev.opencode.mobile.theme.ProseTextStyle
import dev.opencode.mobile.theme.ProseTextStyles
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import kotlin.math.roundToInt

enum class OpenCodeRenderedMarkdownVariant(
    val wireName: String,
) {
    AssistantMessage("assistantMessage"),
    OutgoingMessage("outgoingMessage"),
    Standalone("standalone"),
}

object OpenCodeRenderedMarkdownDetector {
    fun shouldRender(text: String): Boolean = OpenCodeMarkdownDetector.shouldRender(text)
}

@Composable
fun OpenCodeRenderedMarkdown(
    document: MarkdownDocument,
    variant: OpenCodeRenderedMarkdownVariant,
    modifier: Modifier = Modifier,
    isStreaming: Boolean = false,
    initialHeight: Dp = 1.dp,
    collapsedMaxHeight: Dp? = null,
    expanded: Boolean = true,
    onLinkTap: ((String) -> Unit)? = null,
    onTextTap: ((OpenCodeMessageTapTarget) -> Unit)? = null,
    onExpandableChange: (Boolean) -> Unit = {},
    onContentHeightChange: (Dp) -> Unit = {},
    /** Whether the document sits on the app background, where code blocks need the raised fill. */
    onAppBackground: Boolean = variant == OpenCodeRenderedMarkdownVariant.Standalone,
) {
    val density = LocalDensity.current
    val externalOpener = LocalExternalOpener.current
    val tapGate = remember { MessageTapGate() }
    tapGate.onLinkTap = onLinkTap
    tapGate.fallbackOpen = { url -> externalOpener.open(ExternalTarget.Web(url)) }
    val trackLinkTaps = onTextTap != null && variant != OpenCodeRenderedMarkdownVariant.OutgoingMessage
    tapGate.track = trackLinkTaps
    val linkTap = remember { { url: String -> tapGate.onLink(url) } }
    val isExpandable = collapsedMaxHeight != null && document.isLikelyExpandable()
    val visibleModifier =
        if (!expanded && collapsedMaxHeight != null && isExpandable) {
            modifier.heightIn(max = collapsedMaxHeight).clipToBounds()
        } else {
            modifier
        }

    LaunchedEffect(document, collapsedMaxHeight, isExpandable) {
        onExpandableChange(isExpandable)
    }

    // A message reads in its own direction: an English reply left to right in a right-to-left
    // app, an Arabic one right to left in a left-to-right app.
    val messageDirection =
        when (document.direction) {
            "rtl" -> LayoutDirection.Rtl
            "ltr" -> LayoutDirection.Ltr
            else -> LocalLayoutDirection.current
        }
    val blocks = @Composable {
        Column(
            modifier =
                visibleModifier.onSizeChanged { size ->
                    val height = with(density) { size.height.toDp() }
                    if (height.value.roundToInt() > 0) {
                        onContentHeightChange(height)
                    }
                },
            // The column itself keeps the app's direction, so place narrow blocks (a heading)
            // on the message's start side explicitly.
            horizontalAlignment =
                if (messageDirection == LayoutDirection.Rtl) AbsoluteAlignment.Right else AbsoluteAlignment.Left,
        ) {
            // Only the blocks take the message's direction; the caller's modifier keeps the app's.
            CompositionLocalProvider(LocalLayoutDirection provides messageDirection) {
                MarkdownBlocks(
                    blocks = document.blocks,
                    style =
                        MarkdownStyle(
                            textColor = MaterialTheme.colorScheme.onSurface,
                            codeSurface = openCodeColor(if (onAppBackground) "surface-raised-base" else "background-base"),
                            isStreaming = isStreaming,
                            // Always the gate: with no listener, Compose opens a link through the platform
                            // handler of whichever window the text is in, past the external opener (#1229).
                            onLinkTap = linkTap,
                            tapGate = tapGate.takeIf { trackLinkTaps },
                        ),
                )
            }
        }
    }
    if (variant == OpenCodeRenderedMarkdownVariant.OutgoingMessage) {
        blocks()
    } else {
        OpenCodeSelectionContainer(
            modifier = Modifier.opensMessageActionsOnTextTap(onTextTap, tapGate),
        ) {
            blocks()
        }
    }
}

/** What every block of one document is drawn with. */
@Immutable
internal data class MarkdownStyle(
    val textColor: Color,
    /** The fill of code blocks when the syntax preset has none of its own. */
    val codeSurface: Color,
    val isStreaming: Boolean,
    val onLinkTap: ((String) -> Unit)?,
    val tapGate: MessageTapGate?,
)

private val BlockGap = 12.dp
private val SectionGap = 22.dp
private val HeadingGap = 8.dp
private val DividerGap = 20.dp
private val ItemGap = 6.dp

/** The space above [block]: more before a heading than after it, so a heading joins its text. */
internal fun markdownBlockGap(
    previous: MarkdownBlock?,
    block: MarkdownBlock,
): Dp =
    when {
        previous == null -> 0.dp
        previous == MarkdownBlock.ThematicBreak || block == MarkdownBlock.ThematicBreak -> DividerGap
        previous.opensSection() -> HeadingGap
        block.opensSection() -> SectionGap
        else -> BlockGap
    }

/** A heading, or a paragraph that is all bold: agents often write headings that way. */
private fun MarkdownBlock.opensSection(): Boolean =
    when (this) {
        is MarkdownBlock.Heading -> true
        is MarkdownBlock.Paragraph ->
            inlines.firstOrNull() is MarkdownInline.Strong &&
                inlines.drop(1).all { it is MarkdownInline.Text && it.text.trim() in setOf("", ":") }
        else -> false
    }

@Composable
private fun MarkdownBlocks(
    blocks: List<MarkdownBlock>,
    style: MarkdownStyle,
) {
    blocks.forEachIndexed { index, block ->
        val gap = markdownBlockGap(blocks.getOrNull(index - 1), block)
        if (gap > 0.dp) Spacer(Modifier.height(gap))
        MarkdownBlockView(block, style)
    }
}

@Composable
private fun MarkdownBlockView(
    block: MarkdownBlock,
    style: MarkdownStyle,
) {
    when (block) {
        is MarkdownBlock.Paragraph -> MarkdownInlineText(block.inlines, ProseTextStyle, style.textColor, style.onLinkTap)
        is MarkdownBlock.Heading ->
            MarkdownInlineText(block.inlines, ProseTextStyles.heading(block.level), headingColor(block.level), style.onLinkTap)
        is MarkdownBlock.BlockQuote -> QuoteView(block, style)
        is MarkdownBlock.BulletList -> MarkdownList(items = block.items, start = null, style = style)
        is MarkdownBlock.OrderedList -> MarkdownList(items = block.items, start = block.start, style = style)
        is MarkdownBlock.CodeBlock -> MarkdownCodeBlock(block, style)
        is MarkdownBlock.DiffBlock -> MarkdownDiffBlock(block, style)
        is MarkdownBlock.Table -> TableView(block, style)
        MarkdownBlock.ThematicBreak ->
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(openCodeColor("markdown-hr")),
            )
    }
}

private val QuoteBarWidth = 3.dp

@Composable
private fun QuoteView(
    block: MarkdownBlock.BlockQuote,
    style: MarkdownStyle,
) {
    val bar = openCodeColor("markdown-quote-bar")
    // The bar is drawn, not laid out: a height match would ask code and tables inside for
    // intrinsic sizes, which they do not have.
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .drawBehind {
                    val width = QuoteBarWidth.toPx()
                    val x = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
                    drawRoundRect(bar, Offset(x, 0f), Size(width, size.height), CornerRadius(width / 2))
                }.padding(start = QuoteBarWidth + 12.dp),
    ) {
        MarkdownBlocks(block.blocks, style.copy(textColor = openCodeColor("markdown-quote-text")))
    }
}

private val ListMarkerMinWidth = 18.dp

/** A bullet list, or an ordered one counting from [start]. */
@Composable
private fun MarkdownList(
    items: List<MarkdownListItem>,
    start: Int?,
    style: MarkdownStyle,
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val markerWidth =
        remember(items.size, start, density) {
            if (start == null) {
                ListMarkerMinWidth
            } else {
                val widest = items.indices.maxOfOrNull { textMeasurer.measure("${start + it}.", ProseTextStyle).size.width } ?: 0
                with(density) { widest.toDp() }.coerceAtLeast(ListMarkerMinWidth)
            }
        }
    Column(verticalArrangement = Arrangement.spacedBy(ItemGap)) {
        items.forEachIndexed { index, item ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                val checked = item.checked
                if (checked != null) {
                    TaskMark(checked, Modifier.width(markerWidth))
                } else {
                    Text(
                        text = if (start == null) "•" else "${start + index}.",
                        style = ProseTextStyle,
                        color = openCodeColor("markdown-list-marker"),
                        textAlign = TextAlign.End,
                        softWrap = false,
                        modifier = Modifier.width(markerWidth),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    ListItemContent(item, style)
                }
            }
        }
    }
}

@Composable
private fun ListItemContent(
    item: MarkdownListItem,
    style: MarkdownStyle,
) {
    val hasText = item.inlines.isNotEmpty() || item.blocks.isEmpty()
    if (hasText) MarkdownInlineText(item.inlines, ProseTextStyle, style.textColor, style.onLinkTap)
    item.blocks.forEachIndexed { index, block ->
        if (hasText || index > 0) {
            val isList = block is MarkdownBlock.BulletList || block is MarkdownBlock.OrderedList
            Spacer(Modifier.height(if (isList) ItemGap else HeadingGap))
        }
        MarkdownBlockView(block, style)
    }
}

/** The box of a task item, centered on the item's first line. It shows a state; it is not a control. */
@Composable
private fun TaskMark(
    checked: Boolean,
    modifier: Modifier = Modifier,
) {
    val line = with(LocalDensity.current) { ProseTextStyle.lineHeight.toDp() }
    val outline = openCodeColor("markdown-list-marker")
    val fill = openCodeColor("icon-strong-base")
    val mark = openCodeColor("icon-invert-base")
    Box(modifier = modifier.height(line), contentAlignment = Alignment.CenterEnd) {
        Box(
            modifier =
                Modifier
                    .size(17.dp)
                    .semantics {
                        role = Role.Checkbox
                        toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
                        disabled()
                    }.clip(RoundedCornerShape(4.dp))
                    .then(if (checked) Modifier.background(fill) else Modifier.border(1.5.dp, outline, RoundedCornerShape(4.dp))),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(imageVector = OpenCodeIcons.Check, contentDescription = null, tint = mark, modifier = Modifier.size(13.dp))
            }
        }
    }
}

@Composable
private fun headingColor(level: Int): Color =
    when (level) {
        1 -> openCodeColor("markdown-h1")
        2 -> openCodeColor("markdown-h2")
        else -> openCodeColor("markdown-h3")
    }

private val TableCellHalfGutter = (MarkdownTableColumnLayout.CELL_GUTTER / 2).toFloat().dp
private val TableEdgeInset = MarkdownTableColumnLayout.EDGE_INSET.toFloat().dp
private val TableCellVerticalPadding = 10.dp
private val TableShape = RoundedCornerShape(8.dp)

/** One column's width bounds in dp, padding included: widest word and widest one-line cell. */
private class TableColumnBounds(
    val minWidths: List<Double>,
    val maxWidths: List<Double>,
)

@Composable
private fun TableView(
    block: MarkdownBlock.Table,
    style: MarkdownStyle,
) {
    val allRows = remember(block) { listOf(block.header) + block.rows }
    val columnCount = remember(allRows) { allRows.maxOfOrNull { it.cells.size } ?: 0 }
    val bodyStyle = MaterialTheme.typography.bodyMedium
    val headerStyle = bodyStyle.copy(fontWeight = FontWeight.Medium)
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val colors = markdownTextColors()
    val bounds =
        remember(allRows, columnCount, bodyStyle, density, colors) {
            // One dp of slack so px-to-dp rounding never breaks a word that measured as fitting.
            val paddingDp = MarkdownTableColumnLayout.CELL_GUTTER + 1.0
            val mins = MutableList(columnCount) { 0.0 }
            val maxes = MutableList(columnCount) { 0.0 }

            fun Float.pxToDp(): Double = with(density) { toDp().value.toDouble() }
            allRows.forEachIndexed { rowIndex, row ->
                val textStyle = if (rowIndex == 0) headerStyle else bodyStyle
                row.cells.take(columnCount).forEachIndexed { column, cell ->
                    if (cell.inlines.isEmpty()) return@forEachIndexed
                    // The cell laid out once on one line exactly as rendered (bold, italic, links,
                    // inline code in its own font), so every word is measured in its own styling.
                    val text = buildMarkdownAnnotatedString(cell.inlines, colors, null)
                    val layout = textMeasurer.measure(text, style = textStyle, softWrap = false)
                    val boundaries = MarkdownTableColumnLayout.wordBoundaries(text.text)
                    var widestWord = 0f
                    for (pair in boundaries.indices step 2) {
                        val start = layout.getHorizontalPosition(boundaries[pair], usePrimaryDirection = true)
                        val end = layout.getHorizontalPosition(boundaries[pair + 1], usePrimaryDirection = true)
                        widestWord = maxOf(widestWord, kotlin.math.abs(end - start))
                    }
                    maxes[column] = maxOf(maxes[column], layout.size.width.toFloat().pxToDp() + paddingDp)
                    mins[column] = maxOf(mins[column], widestWord.pxToDp() + paddingDp)
                }
            }
            TableColumnBounds(mins, maxes)
        }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val available = maxWidth
        val columnWidths =
            remember(bounds, available) {
                MarkdownTableColumnLayout
                    .columnWidths(bounds.minWidths, bounds.maxWidths, available.value.toDouble())
                    .map { it.toFloat().dp }
            }
        val needsScroll = columnWidths.fold(0.dp) { acc, width -> acc + width } > available + 0.5.dp
        val scrollState = rememberScrollState()
        // The outer border reads stronger than the row dividers inside it.
        val border = openCodeColor("markdown-code-border")
        val divider = openCodeColor("border-weak-base")
        // Avoid IntrinsicSize here: nested intrinsic measurement inside LazyList is
        // far more expensive than a one-row equal-height Layout during streaming.
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(TableShape)
                    .border(1.dp, border, TableShape),
        ) {
            Column(
                modifier = if (needsScroll) Modifier.horizontalScroll(scrollState) else Modifier.fillMaxWidth(),
            ) {
                TableRowView(block.header, columnWidths, block.alignments, isHeader = true, markdownStyle = style)
                block.rows.forEach { row ->
                    Box(
                        modifier =
                            Modifier
                                .width(columnWidths.fold(0.dp) { acc, width -> acc + width })
                                .height(1.dp)
                                .background(divider),
                    )
                    TableRowView(row, columnWidths, block.alignments, isHeader = false, markdownStyle = style)
                }
            }
        }
    }
}

@Composable
private fun TableRowView(
    row: MarkdownTableRow,
    columnWidths: List<Dp>,
    alignments: List<MarkdownTableAlignment>,
    isHeader: Boolean,
    markdownStyle: MarkdownStyle,
) {
    val bodyStyle = MaterialTheme.typography.bodyMedium
    val style = if (isHeader) bodyStyle.copy(fontWeight = FontWeight.Medium) else bodyStyle
    val color = if (isHeader) openCodeColor("text-weak") else markdownStyle.textColor
    EqualHeightRow {
        columnWidths.forEachIndexed { index, width ->
            val inlines =
                row.cells
                    .getOrNull(index)
                    ?.inlines
                    .orEmpty()
            Box(
                modifier =
                    Modifier
                        .width(width)
                        .padding(
                            start = TableCellHalfGutter + if (index == 0) TableEdgeInset else 0.dp,
                            end = TableCellHalfGutter + if (index == columnWidths.lastIndex) TableEdgeInset else 0.dp,
                            top = TableCellVerticalPadding,
                            bottom = TableCellVerticalPadding,
                        ),
            ) {
                val alignment =
                    when (alignments.getOrNull(index)) {
                        MarkdownTableAlignment.Center -> TextAlign.Center
                        MarkdownTableAlignment.End -> TextAlign.End
                        MarkdownTableAlignment.Start, null -> TextAlign.Start
                    }
                MarkdownInlineText(
                    inlines = inlines,
                    style = style.copy(textAlign = alignment),
                    color = color,
                    onLinkTap = markdownStyle.onLinkTap,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Equal-height cells without [IntrinsicSize] (costly in LazyList) and without
 * measuring the same [Measurable] twice (illegal in Compose Layout).
 * Two [SubcomposeLayout] slots: probe natural heights, then remasure to max.
 */
@Composable
private fun EqualHeightRow(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    androidx.compose.ui.layout.SubcomposeLayout(modifier = modifier) { constraints ->
        val loose = constraints.copy(minHeight = 0)
        val firstPass =
            subcompose(EqualHeightRowSlot.Probe) { content() }.map { it.measure(loose) }
        val rowHeight =
            firstPass
                .maxOfOrNull { it.height }
                ?.coerceIn(constraints.minHeight, constraints.maxHeight)
                ?: 0
        val placeables =
            subcompose(EqualHeightRowSlot.Final) { content() }.mapIndexed { index, measurable ->
                val first = firstPass[index]
                measurable.measure(
                    androidx.compose.ui.unit.Constraints.fixed(
                        width = first.width,
                        height = rowHeight,
                    ),
                )
            }
        val width =
            placeables
                .sumOf { it.width }
                .coerceIn(constraints.minWidth, constraints.maxWidth)
        layout(width, rowHeight) {
            var x = 0
            placeables.forEach { placeable ->
                placeable.placeRelative(x, 0)
                x += placeable.width
            }
        }
    }
}

/** What a tap on assistant text landed on. */
sealed interface OpenCodeMessageTapTarget {
    data object Text : OpenCodeMessageTapTarget

    data class CodeBlock(
        val code: String,
    ) : OpenCodeMessageTapTarget
}

/**
 * Whether the user is dragging or flinging the list that holds the message.
 * A touch that lands then only stops the scroll, so it never opens message
 * actions.
 */
val LocalOpenCodeUserScrollInProgress = staticCompositionLocalOf<() -> Boolean> { { false } }

/**
 * Decides, one finished touch at a time, whether a touch on message text is a
 * tap that opens message actions. Long-press belongs to text selection, and
 * the first tap after a selection only dismisses it. A mouse click is never a
 * tap: like on a desktop it places, clears or (double-click) extends a
 * selection, and a right-click opens message actions instead. A touch the
 * system took over, such as the back gesture starting at the screen edge, is
 * never a tap and leaves any selection as it was.
 */
internal class MessageTextTapClassifier {
    private var selectionActive = false

    fun isTap(
        released: Boolean,
        moved: Boolean,
        linkHandled: Boolean,
        startedDuringScroll: Boolean,
        mouse: Boolean = false,
        canceled: Boolean = false,
    ): Boolean {
        if (canceled) return false
        if (linkHandled) {
            selectionActive = false
            return false
        }
        if (mouse) return false
        if (moved) return false
        if (!released) {
            selectionActive = true
            return false
        }
        if (selectionActive) {
            selectionActive = false
            return false
        }
        return !startedDuringScroll
    }
}

internal class MessageTapGate {
    var onLinkTap: ((String) -> Unit)? = null
    var fallbackOpen: ((String) -> Unit)? = null
    var track: Boolean = false
    var handled: Boolean = false

    /** Set by the code block the current touch started on. */
    var codeBlock: String? = null
    var codeBlockRipple: (() -> Unit)? = null

    /** Set when the current touch started on a button in the message, which handles it itself. */
    var onControl: Boolean = false

    fun onLink(url: String) {
        if (track) handled = true
        val custom = onLinkTap
        if (custom != null) custom(url) else fallbackOpen?.invoke(url)
    }
}

/**
 * A short tap opens message actions. The pointer is not consumed, so a
 * long-press still starts text selection and a drag still scrolls. A touch
 * that moves past touch slop or lands while the list is scrolling is not a
 * tap. A link marks
 * [MessageTapGate.handled] and a code block sets [MessageTapGate.codeBlock]
 * before this sees the release.
 */
@Composable
internal fun Modifier.opensMessageActionsOnTextTap(onTextTap: ((OpenCodeMessageTapTarget) -> Unit)?): Modifier =
    opensMessageActionsOnTextTap(onTextTap, tapGate = null)

@Composable
private fun Modifier.opensMessageActionsOnTextTap(
    onTextTap: ((OpenCodeMessageTapTarget) -> Unit)?,
    tapGate: MessageTapGate?,
): Modifier {
    // Read `.value` inside the gesture. `by` would capture a stale local, and
    // keying pointerInput on the lambda restarts it whenever streaming recomposes.
    val onTextTapState = rememberUpdatedState(onTextTap)
    val userScrollInProgress = rememberUpdatedState(LocalOpenCodeUserScrollInProgress.current)
    if (onTextTap == null) return this
    // A secondary click opens the same message actions, with the code block it landed on; it
    // consumes its gesture, so the tap detector below skips it.
    return openCodeSecondaryClick {
        val code = tapGate?.codeBlock
        onTextTapState.value?.invoke(
            if (code != null) OpenCodeMessageTapTarget.CodeBlock(code) else OpenCodeMessageTapTarget.Text,
        )
    }.pointerInput(Unit) {
        val classifier = MessageTextTapClassifier()
        awaitEachGesture {
            val down = awaitFirstDown(pass = PointerEventPass.Initial, requireUnconsumed = false)
            // The parent sees Initial first, so this clears before a code block sets it. Also
            // for a secondary click (already consumed), which reads the block on release.
            tapGate?.codeBlock = null
            tapGate?.codeBlockRipple = null
            tapGate?.onControl = false
            if (down.isConsumed) return@awaitEachGesture
            val startedDuringScroll = userScrollInProgress.value()
            val slop = viewConfiguration.touchSlop
            val slopSquared = slop * slop
            val timeout = viewConfiguration.longPressTimeoutMillis
            val start = System.nanoTime()
            var moved = false
            var released = false
            var canceled = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Final)
                if ((System.nanoTime() - start) / 1_000_000 >= timeout) break
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                val dx = change.position.x - down.position.x
                val dy = change.position.y - down.position.y
                // A scroll only takes movement past this same slop, and positions are
                // local, so a list or code block scroll also shows up here.
                if (dx * dx + dy * dy > slopSquared) {
                    moved = true
                    break
                }
                if (!change.pressed) {
                    released = true
                    canceled = change.isSyntheticCancel()
                    break
                }
            }
            val linkHandled = tapGate?.handled == true || tapGate?.onControl == true
            tapGate?.handled = false
            val isTap =
                classifier.isTap(
                    released = released,
                    moved = moved,
                    linkHandled = linkHandled,
                    startedDuringScroll = startedDuringScroll,
                    mouse = down.type == PointerType.Mouse,
                    canceled = canceled,
                )
            if (!isTap) return@awaitEachGesture
            val code = tapGate?.codeBlock
            if (code != null) {
                tapGate.codeBlockRipple?.invoke()
                onTextTapState.value?.invoke(OpenCodeMessageTapTarget.CodeBlock(code))
            } else {
                onTextTapState.value?.invoke(OpenCodeMessageTapTarget.Text)
            }
        }
    }
}

/**
 * True for the lift Compose makes up when the system cancels a touch, for
 * example when the edge back gesture takes it over. That lift arrives already
 * consumed and repeats the previous event's time; a real lift is a new event.
 */
internal fun PointerInputChange.isSyntheticCancel(): Boolean =
    !pressed && previousPressed && isConsumed && uptimeMillis == previousUptimeMillis

private enum class EqualHeightRowSlot {
    Probe,
    Final,
}
