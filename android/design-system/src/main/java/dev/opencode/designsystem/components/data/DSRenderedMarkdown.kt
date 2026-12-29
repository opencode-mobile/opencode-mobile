package dev.opencode.designsystem.components.data

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.opencode.designsystem.components.actions.lineBoxes
import dev.opencode.designsystem.components.actions.linkUnderline
import dev.opencode.designsystem.components.actions.underlined
import dev.opencode.designsystem.components.lists.DSTable
import dev.opencode.designsystem.components.lists.DSTableCell
import dev.opencode.designsystem.components.lists.DSTableColumn
import dev.opencode.designsystem.components.lists.LocalDSTableText
import dev.opencode.designsystem.components.primitives.DSDivider
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSMark
import dev.opencode.designsystem.draw.NumbersKept
import dev.opencode.designsystem.draw.SelectableWords
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.cased
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.focusRingColor
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.inkOnGlass
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.draw.onGlass
import dev.opencode.designsystem.draw.overlayOpacity
import dev.opencode.designsystem.draw.placesOf
import dev.opencode.designsystem.draw.pressOnWords
import dev.opencode.designsystem.draw.readable
import dev.opencode.designsystem.draw.rememberNumbers
import dev.opencode.designsystem.draw.rememberNumbersKept
import dev.opencode.designsystem.draw.spoken
import dev.opencode.designsystem.draw.withoutMarks
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import dev.opencode.designsystem.theme.dsShape

/**
 * Draws a parsed Markdown [document]; an app makes one from what its parser gives. A tap on a link hands its address to [onLink],
 * and nothing is opened or fetched here: a picture is its words, or [imageLabel] when it has none.
 *
 * A document with a direction draws in it, whatever the page's own is. Code is always left to right.
 */
@Composable
fun DSRenderedMarkdown(
    document: DSMarkdownDocument,
    imageLabel: String,
    copyLabel: String,
    copiedLabel: String,
    tableLabel: String,
    onLink: (destination: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val direction =
        when (document.direction) {
            DSMarkdownDirection.ltr -> LayoutDirection.Ltr
            DSMarkdownDirection.rtl -> LayoutDirection.Rtl
            null -> LocalLayoutDirection.current
        }
    val calls = MarkdownCalls(imageLabel, copyLabel, copiedLabel, tableLabel, onLink)
    val style = DSTheme.component("renderedMarkdown")
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        // Selecting takes the focus. On a keyboard only the links and what is in the text are stops.
        val inputs = LocalInputModeManager.current
        SelectableWords(modifier.fillMaxWidth().focusProperties { canFocus = inputs.inputMode == InputMode.Touch }) {
            Column(Modifier.fillMaxWidth()) {
                document.blocks.forEachIndexed { index, block ->
                    if (index > 0) Spacer(Modifier.height(style.gapBetween(document.blocks[index - 1], block)))
                    Block(block, style, calls)
                }
            }
        }
    }
}

private class MarkdownCalls(
    val image: String,
    val copy: String,
    val copied: String,
    val table: String,
    val onLink: (String) -> Unit,
)

@Composable
private fun DSComponentStyle.gapBetween(
    above: DSMarkdownBlock,
    below: DSMarkdownBlock,
): Dp =
    when {
        below is DSMarkdownBlock.Heading || below is DSMarkdownBlock.ThematicBreak || above is DSMarkdownBlock.ThematicBreak ->
            space("headingGap")
        above is DSMarkdownBlock.Heading -> minOf(DSTheme.space.sm, space("gap"))
        else -> space("gap")
    }

@Composable
private fun Block(
    block: DSMarkdownBlock,
    style: DSComponentStyle,
    calls: MarkdownCalls,
) {
    val type = style.text("text")
    when (block) {
        is DSMarkdownBlock.Paragraph -> Words(block.inlines, type, style, calls)
        is DSMarkdownBlock.Heading -> {
            val role =
                style.text(
                    if (block.level <= 1) {
                        "h1Text"
                    } else if (block.level == 2) {
                        "h2Text"
                    } else {
                        "h3Text"
                    },
                )
            Words(block.inlines, role, style, calls, Modifier.semantics { heading() }, isHeading = true)
        }
        is DSMarkdownBlock.BulletList -> Items(block.items, style, calls) { Bullet(style.option("marker") == "dash", type) }
        is DSMarkdownBlock.OrderedList ->
            Items(block.items, style, calls) { DSLabel("${block.start + it}.", type.tabular()) }
        is DSMarkdownBlock.Blockquote -> Quote(block, style, calls)
        is DSMarkdownBlock.CodeBlock -> DSCodeSnippet(block.code, calls.copy, calls.copied, kind = DSCodeSnippetKind.block)
        is DSMarkdownBlock.DiffBlock ->
            DSCodeSnippet(
                code = block.lines.joinToString("\n") { it.text },
                copyLabel = calls.copy,
                copiedLabel = calls.copied,
                kind = DSCodeSnippetKind.block,
                tones = block.lines.map { it.kind.tone },
            )
        is DSMarkdownBlock.Table -> MarkdownTable(block, style, calls)
        DSMarkdownBlock.ThematicBreak -> {
            val own = LocalDSOnBubble.current
            if (own == null) DSDivider() else Spacer(Modifier.fillMaxWidth().height(DSTheme.stroke.hairline).background(own))
        }
        is DSMarkdownBlock.Other -> DSLabel(block.text, type)
    }
}

private val DSMarkdownLineKind.tone: DSCodeSnippetTone?
    get() =
        when (this) {
            DSMarkdownLineKind.Added -> DSCodeSnippetTone.success
            DSMarkdownLineKind.Deleted -> DSCodeSnippetTone.danger
            DSMarkdownLineKind.Header -> DSCodeSnippetTone.muted
            DSMarkdownLineKind.Context -> null
        }

@Composable
private fun Quote(
    block: DSMarkdownBlock.Blockquote,
    style: DSComponentStyle,
    calls: MarkdownCalls,
) {
    val own = LocalDSOnBubble.current
    val color = own ?: style.color("quoteColor")
    val words = @Composable {
        CompositionLocalProvider(LocalDSContentColor provides color) { Words(block.inlines, style.text("text"), style, calls) }
    }
    if (style.option("quote") == "block" && own == null) {
        DSContainer(dsFill("sunken").asGround(), dsShape(DSTheme.shape.sm), Modifier.fillMaxWidth()) {
            Box(Modifier.padding(horizontal = DSTheme.space.lg, vertical = DSTheme.space.md)) { words() }
        }
        return
    }
    val line = own ?: DSTheme.colors.borderStrong
    val width = DSTheme.stroke.thin * 3
    Box(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                val left = if (layoutDirection == LayoutDirection.Rtl) size.width - width.toPx() else 0f
                drawRect(line, Offset(left, 0f), Size(width.toPx(), size.height))
            }.padding(start = width + DSTheme.space.md),
    ) { words() }
}

@Composable
private fun Bullet(
    dash: Boolean,
    type: DSTypeRole,
) {
    if (dash) {
        DSLabel("–", type)
        return
    }
    val size = DSTheme.space.xxs * 3
    val color = LocalDSContentColor.current
    Spacer(
        Modifier.padding(vertical = (type.lineHeight() - size).coerceAtLeast(0.dp) / 2).size(size).drawBehind { drawCircle(color) },
    )
}

/** The markers in one column, which grows with the widest of them, and the items beside it. */
@Composable
private fun Items(
    items: List<DSMarkdownItem>,
    style: DSComponentStyle,
    calls: MarkdownCalls,
    marker: @Composable (Int) -> Unit,
) {
    val indent = style.space("indent")
    val gap = style.space("itemGap")
    val color =
        LocalDSOnBubble.current ?: if (style.option("markerColor") == "accent") DSTheme.colors.accentText else style.color("markerColor")
    val room = DSTheme.space.xs
    Layout(
        content = {
            items.forEachIndexed { index, item ->
                Box(Modifier.padding(end = room)) {
                    CompositionLocalProvider(LocalDSContentColor provides color) { marker(index) }
                }
                Box(Modifier.semantics { collectionItemInfo = CollectionItemInfo(index, 1, 0, 1) }) {
                    Words(item.inlines, style.text("text"), style, calls)
                }
            }
        },
        modifier = Modifier.fillMaxWidth().semantics { collectionInfo = CollectionInfo(items.size, 1) },
    ) { measurables, constraints ->
        val marks = measurables.filterIndexed { index, _ -> index % 2 == 0 }.map { it.measure(Constraints()) }
        val column = maxOf(indent.roundToPx(), marks.maxOfOrNull { it.width } ?: 0)
        val rest = if (constraints.hasBoundedWidth) (constraints.maxWidth - column).coerceAtLeast(0) else Constraints.Infinity
        val words = measurables.filterIndexed { index, _ -> index % 2 == 1 }.map { it.measure(Constraints(maxWidth = rest)) }
        val heights = marks.zip(words) { mark, text -> maxOf(mark.height, text.height) }
        // Asked how wide it would like to be, it is as wide as its words.
        val across = if (constraints.hasBoundedWidth) constraints.maxWidth else column + (words.maxOfOrNull { it.width } ?: 0)
        layout(across, heights.sum() + gap.roundToPx() * (items.size - 1).coerceAtLeast(0)) {
            var y = 0
            heights.forEachIndexed { index, height ->
                marks[index].placeRelative(0, y)
                words[index].placeRelative(column, y)
                y += height + gap.roundToPx()
            }
        }
    }
}

@Composable
private fun MarkdownTable(
    block: DSMarkdownBlock.Table,
    style: DSComponentStyle,
    calls: MarkdownCalls,
) {
    fun cell(cell: DSMarkdownItem) =
        DSTableCell.of(cell.inlines.spoken(calls.image)) {
            Words(cell.inlines, LocalDSTableText.current ?: style.text("text"), style, calls)
        }
    val table: @Composable () -> Unit = {
        DSTable(
            columns = block.header.cells.map { DSTableColumn(cell(it)) },
            rows = block.rows.map { row -> row.cells.map(::cell) },
            accessibilityLabel = calls.table,
        )
    }
    // In a bubble with a colour of its own it stands on a ground that its words can be read on.
    if (LocalDSOnBubble.current == null) {
        table()
    } else {
        DSContainer(
            dsFill("surface").asGround(),
            dsShape(DSTheme.shape.sm),
            Modifier.fillMaxWidth(),
            clipContent = true,
        ) { OutOfBubble(table) }
    }
}

/** Words of one block in [type], where links, code and pictures keep the looks they have in every block. */
@Composable
private fun Words(
    inlines: List<DSMarkdownInline>,
    type: DSTypeRole,
    style: DSComponentStyle,
    calls: MarkdownCalls,
    modifier: Modifier = Modifier,
    isHeading: Boolean = false,
) {
    // The colour of a bubble is no ground for the shape of code.
    val code = if (LocalDSOnBubble.current == null) style.option("inlineCode") else "plain"
    val looks = inlineLooks(type, isHeading, codeHasShape = code != "plain")
    val onLink by rememberUpdatedState(calls.onLink)
    val kept = rememberNumbersKept()
    val text = markdownText(inlines, looks, calls.image, type, kept) { onLink(it) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val sunken = onGlass(DSTheme.colors.surfaceSunken)
    val border = DSTheme.colors.border
    val hairline = DSTheme.stroke.hairline
    val pad = DSTheme.space.xs
    val corner = DSTheme.shape.xs
    val ring = focusRingColor()
    val state = DSTheme.state
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val icon = DSTheme.size.iconSm
    val muted = LocalDSOnBubble.current ?: DSTheme.colors.textMuted
    val pictures =
        with(LocalDensity.current) {
            Placeholder((icon + pad).toSp(), icon.toSp(), PlaceholderVerticalAlign.TextCenter)
        }
    val icons = mapOf(PICTURE to InlineTextContent(pictures) { DSGlyphMark(DSGlyph.image, icon, color = muted) })
    val words = type.text.merge(TextStyle(color = inkOnGlass(LocalDSContentColor.current, DSMark.word)))
    val numbers = rememberNumbers(text, words, kept, text.placesOf(icons))
    BasicText(
        text = text,
        modifier =
            modifier
                .focusShape(isControl = text.hasLinkAnnotations(0, text.length))
                .readable(text.text.withoutMarks(), type.text)
                .drawWithContent {
                    val drawn = layout
                    if (drawn != null && code != "plain") {
                        drawn.layoutInput.text
                            .getStringAnnotations(CODE, 0, drawn.layoutInput.text.length)
                            .flatMap { drawn.codeBoxes(it.start, it.end) }
                            .forEach { line ->
                                val box = Rect(line.left - pad.toPx(), line.top, line.right + pad.toPx(), line.bottom)
                                val round = CornerRadius(corner.toPx())
                                if (code == "tonal") {
                                    drawRoundRect(sunken, box.topLeft, box.size, round)
                                } else {
                                    drawRoundRect(border, box.topLeft, box.size, round, Stroke(hairline.toPx()))
                                }
                            }
                    }
                    drawContent()
                    if (drawn == null || !keyboard) return@drawWithContent
                    val width = state.focusWidth.toPx()
                    val grow = state.focusOffset.toPx() + width / 2
                    val radius = if (corner.value > 0f) corner.toPx() + grow else 0f
                    // The text draws a focused link in a style that shows nothing, which says where the ring goes.
                    drawn.layoutInput.text.spanStyles.filter { it.item.background == FOCUSED }.forEach { span ->
                        drawn.lineBoxes(TextRange(span.start, span.end)).forEach { line ->
                            val box = line.inflate(grow)
                            drawRoundRect(ring, box.topLeft, box.size, CornerRadius(radius), Stroke(width))
                        }
                    }
                }.then(numbers?.modifier ?: Modifier.spoken(text.text)),
        style = numbers?.style ?: words,
        onTextLayout = { layout = it },
        inlineContent = icons,
        autoSize = numbers?.autoSize,
    )
}

/** The words of a line without their looks, as a screen reader reads them. */
internal fun List<DSMarkdownInline>.spoken(imageLabel: String): String =
    joinToString("") { inline ->
        when (inline) {
            is DSMarkdownInline.Text -> inline.text
            is DSMarkdownInline.Emphasis -> inline.children.spoken(imageLabel)
            is DSMarkdownInline.Strong -> inline.children.spoken(imageLabel)
            is DSMarkdownInline.Code -> inline.code
            is DSMarkdownInline.Link -> inline.children.spoken(imageLabel).ifEmpty { inline.destination }
            is DSMarkdownInline.ImageAlt -> "$imageLabel ${inline.alt}".trim()
            DSMarkdownInline.SoftBreak, DSMarkdownInline.HardBreak -> " "
            is DSMarkdownInline.Other -> inline.text
        }
    }

/** How the parts of a sentence draw. */
internal data class InlineLooks(
    val strong: FontWeight?,
    val code: SpanStyle,
    /** What the shape behind code needs at each end, or null where it has none. */
    val codeRoom: TextUnit?,
    val link: TextLinkStyles,
    val muted: SpanStyle,
)

@Composable
private fun inlineLooks(
    type: DSTypeRole,
    isHeading: Boolean,
    codeHasShape: Boolean,
): InlineLooks {
    val link = DSTheme.component("link")
    val colors = DSTheme.colors
    val own = LocalDSOnBubble.current
    val color = own ?: inkOnGlass(if (link.option("color") == "text") colors.text else colors.accentText, DSMark.word)
    val code = DSTheme.type.code.text
    val body = DSTheme.type.body.text
    val weight = type.text.fontWeight ?: FontWeight.Normal
    // Without a colour of its own a link is known by its line.
    val underline = if (own == null) link.linkUnderline() else "always"
    val density = LocalDensity.current
    val pad = with(density) { DSTheme.space.xs.toSp() }
    val rest =
        SpanStyle(
            color = color,
            fontWeight = maxOf(link.text("text").text.fontWeight ?: FontWeight.Normal, weight),
            textDecoration = if (underlined(underline, false)) TextDecoration.Underline else TextDecoration.None,
        )
    val held =
        SpanStyle(
            background = color.copy(alpha = pressOnWords(DSTheme.state.overlayOpacity(DSTheme.elevation.none))),
            textDecoration = if (underlined(underline, true)) TextDecoration.Underline else TextDecoration.None,
        )
    return InlineLooks(
        // A strong part of a heading keeps the heading's weight.
        strong = if (isHeading) null else maxOf(DSTheme.type.bodyStrong.text.fontWeight ?: FontWeight.Bold, weight),
        code =
            SpanStyle(
                fontFamily = code.fontFamily,
                // A share, so that it follows a text that a number makes smaller.
                fontSize =
                    with(density) {
                        (type.text.fontSize * (code.fontSize.value / body.fontSize.value)).toPx() /
                            type.text.fontSize.toPx()
                    }.em,
            ),
        codeRoom = pad.takeIf { codeHasShape },
        link = TextLinkStyles(rest, focusedStyle = SpanStyle(background = FOCUSED), pressedStyle = held),
        muted = SpanStyle(color = own ?: inkOnGlass(colors.textMuted, DSMark.word)),
    )
}

@Composable
private fun markdownText(
    inlines: List<DSMarkdownInline>,
    looks: InlineLooks,
    imageLabel: String,
    type: DSTypeRole,
    kept: NumbersKept,
    onLink: (String) -> Unit,
): AnnotatedString {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val locale = LocalConfiguration.current.locales[0]
    // New only when it says or looks something else, or a link would lose the focus.
    return remember(inlines, looks, imageLabel, rtl, type, locale, kept, kept.parted) {
        buildAnnotatedString {
            inlines(
                inlines,
                looks,
                imageLabel,
                rtl,
                { type.cased(it, locale) },
                onLink,
                kept::joined,
            )
        }.withRoomForCode(looks.codeRoom)
    }
}

internal fun AnnotatedString.Builder.inlines(
    list: List<DSMarkdownInline>,
    looks: InlineLooks,
    imageLabel: String,
    rtl: Boolean,
    cased: (String) -> String,
    onLink: (String) -> Unit,
    /** Holds the numbers of a text together. */
    joined: (String) -> String = { it },
) {
    fun inside(children: List<DSMarkdownInline>) = inlines(children, looks, imageLabel, rtl, cased, onLink, joined)
    list.forEach { inline ->
        when (inline) {
            is DSMarkdownInline.Text -> append(joined(cased(inline.text)))
            is DSMarkdownInline.Emphasis -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { inside(inline.children) }
            is DSMarkdownInline.Strong -> withStyle(SpanStyle(fontWeight = looks.strong)) { inside(inline.children) }
            is DSMarkdownInline.Code -> code(joined(inline.code), looks, rtl)
            is DSMarkdownInline.Link ->
                withLink(LinkAnnotation.Clickable(LINK, looks.link) { onLink(inline.destination) }) {
                    if (inline.children.isEmpty()) append(joined(inline.destination)) else inside(inline.children)
                }
            is DSMarkdownInline.ImageAlt -> {
                // What a screen reader hears for the glyph. Without words of its own the picture is only the label, said once.
                appendInlineContent(PICTURE, if (inline.alt.isEmpty()) " " else "$imageLabel ")
                withStyle(looks.muted) { append(joined(cased(inline.alt.ifEmpty { imageLabel }))) }
            }
            DSMarkdownInline.SoftBreak -> append(' ')
            DSMarkdownInline.HardBreak -> append('\n')
            is DSMarkdownInline.Other -> append(joined(inline.text))
        }
    }
}

/** Code in its own font, with room for the shape behind it, and left to right among words that are not. */
private fun AnnotatedString.Builder.code(
    text: String,
    looks: InlineLooks,
    rtl: Boolean,
) {
    if (text.isEmpty()) return
    if (rtl) append(LEFT_TO_RIGHT)
    val start = length
    withStyle(looks.code) { append(text) }
    addStringAnnotation(CODE, "", start, length)
    if (rtl) append(END_OF_DIRECTION)
}

/**
 * Gives the letters on both sides of code more [room], for the shape behind it. The code's own letters keep theirs, since a system
 * may put half of a letter's room before it. A space takes only what the shape needs: it draws nothing, so the shape may lie on it,
 * and beside the shape it is as wide as any other.
 */
internal fun AnnotatedString.withRoomForCode(room: TextUnit?): AnnotatedString {
    val codes = getStringAnnotations(CODE, 0, length)
    if (codes.isEmpty() || room == null) return this
    val beside =
        codes
            .flatMap { code ->
                listOf(
                    (code.start - 1 downTo 0).firstOrNull { text[it] !in DRAWS_NOTHING },
                    (code.end until length).firstOrNull { text[it] !in DRAWS_NOTHING },
                )
            }.filterNotNull()
            .filter { text[it] != '\n' }
            .groupingBy { it }
            .eachCount()
    return AnnotatedString
        .Builder(this)
        .apply {
            beside.forEach { (at, shapes) -> addStyle(SpanStyle(letterSpacing = room * if (text[at] == ' ') shapes else 2), at, at + 1) }
        }.toAnnotatedString()
}

/**
 * Where the code from [start] to [end] is drawn, line by line. The system counts half the room of a letter to the one after it in the
 * same direction, so the place it names for the code's first letter is that much too early.
 */
private fun TextLayoutResult.codeBoxes(
    start: Int,
    end: Int,
): List<Rect> {
    val boxes = lineBoxes(TextRange(start, end))
    val before = start - 1
    if (boxes.isEmpty() || before < 0 || getLineForOffset(before) != getLineForOffset(start)) return boxes
    val direction = getBidiRunDirection(start)
    if (getBidiRunDirection(before) != direction) return boxes
    val room =
        layoutInput.text.spanStyles
            .filter { before in it.start until it.end && it.item.letterSpacing.isSp }
            .sumOf { with(layoutInput.density) { it.item.letterSpacing.toPx() / 2.0 } }
            .toFloat()
    val first = boxes.first()
    val exact = if (direction == ResolvedTextDirection.Ltr) first.copy(left = first.left + room) else first.copy(right = first.right - room)
    return listOf(exact) + boxes.drop(1)
}

private const val CODE = "code"
private const val LINK = "link"
private const val PICTURE = "picture"
private const val LEFT_TO_RIGHT = '\u2066'
private const val END_OF_DIRECTION = '\u2069'
private const val DRAWS_NOTHING = "\u2060\u2066\u2067\u2068\u2069"

/** See-through, and unlike any colour of a style. */
private val FOCUSED = Color(red = 1, green = 2, blue = 3, alpha = 0)
