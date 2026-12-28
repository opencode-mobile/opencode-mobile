package dev.opencode.mobile.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.opencode.mobile.markdown.MarkdownInline
import dev.opencode.mobile.markdown.plainTextFromMarkdownInlines
import dev.opencode.mobile.theme.openCodeColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Defer only large *inline* attributed builds; fenced code/diff paint spans sync. */
private const val BACKGROUND_ANNOTATION_CHARACTER_THRESHOLD = 2_000

/** Inline code next to the text around it: 14sp in 16sp prose. */
private const val INLINE_CODE_SCALE = 0.875f

/** How far a chip reaches above and below the baseline, in the code's own size. */
private const val CHIP_ASCENT = 1.08f
private const val CHIP_DESCENT = 0.36f
private val ChipPadding = 4.dp
private val ChipRadius = 5.dp
private val LinkUnderlineOffset = 3.dp
private val LinkUnderlineWidth = 1.dp

/** Room for a chip's padding, in the font of the text around it. The line never breaks at it. */
private const val CHIP_SPACE = "\u202F"

private const val CODE_TAG = "markdown-code"
private const val LINK_TAG = "markdown-link"

/** One paragraph's worth of text: styled runs, links, and inline code in chips. */
@Composable
internal fun MarkdownInlineText(
    inlines: List<MarkdownInline>,
    style: TextStyle,
    color: Color,
    onLinkTap: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = markdownTextColors()
    // LinkAnnotation keeps link taps inside the document selection scope.
    val annotated = rememberMarkdownAnnotatedString(inlines, colors, onLinkTap)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = annotated,
        modifier =
            modifier.drawBehind {
                layout?.let { drawCodeChips(it, colors.codeBackground) }
                layout?.let { drawLinkUnderlines(it, colors.linkUnderline) }
            },
        style = style.copy(color = color),
        onTextLayout = { layout = it },
    )
}

/** A rounded chip behind each inline code run; a run that wraps gets a whole chip on each line. */
private fun DrawScope.drawCodeChips(
    layout: TextLayoutResult,
    color: Color,
) {
    val textStyle = layout.layoutInput.style
    val codeSize = textStyle.fontSize.toPx() * INLINE_CODE_SCALE
    val padding = ChipPadding.toPx()
    forEachLineOf(layout, CODE_TAG) { bounds, baseline ->
        drawRoundRect(
            color = color,
            topLeft = Offset(bounds.left - padding, baseline - codeSize * CHIP_ASCENT),
            size = Size(bounds.width + padding * 2, codeSize * (CHIP_ASCENT + CHIP_DESCENT)),
            cornerRadius = CornerRadius(ChipRadius.toPx()),
        )
    }
}

/** Drawn, since a text span's underline always has the text's own color. */
private fun DrawScope.drawLinkUnderlines(
    layout: TextLayoutResult,
    color: Color,
) {
    forEachLineOf(layout, LINK_TAG) { bounds, baseline ->
        drawRect(
            color = color,
            topLeft = Offset(bounds.left, baseline + LinkUnderlineOffset.toPx()),
            size = Size(bounds.width, LinkUnderlineWidth.toPx()),
        )
    }
}

/** Calls [draw] for each line of each run marked [tag], with the run's bounds and baseline there. */
private inline fun forEachLineOf(
    layout: TextLayoutResult,
    tag: String,
    draw: (bounds: Rect, baseline: Float) -> Unit,
) {
    val text = layout.layoutInput.text
    for (run in text.getStringAnnotations(tag, 0, text.length)) {
        if (run.start >= run.end) continue
        for (line in layout.getLineForOffset(run.start)..layout.getLineForOffset(run.end - 1)) {
            val start = maxOf(run.start, layout.getLineStart(line))
            val end = minOf(run.end, layout.getLineEnd(line, visibleEnd = true))
            if (start < end) draw(layout.getPathForRange(start, end).getBounds(), layout.getLineBaseline(line))
        }
    }
}

internal data class MarkdownTextColors(
    val codeText: Color,
    val codeBackground: Color,
    val emphasis: Color,
    val strong: Color,
    val link: Color,
    val linkUnderline: Color,
    val image: Color,
)

@Composable
internal fun markdownTextColors(): MarkdownTextColors =
    MarkdownTextColors(
        codeText = openCodeColor("markdown-code-text"),
        codeBackground = openCodeColor("markdown-code-bg"),
        emphasis = openCodeColor("markdown-em"),
        strong = openCodeColor("markdown-strong"),
        link = openCodeColor("markdown-link-text"),
        linkUnderline = openCodeColor("markdown-link-underline"),
        image = openCodeColor("markdown-image"),
    )

internal fun buildMarkdownAnnotatedString(
    inlines: List<MarkdownInline>,
    colors: MarkdownTextColors,
    onLinkTap: ((String) -> Unit)?,
): AnnotatedString =
    buildAnnotatedString {
        appendInlines(inlines, colors, onLinkTap)
    }

private fun AnnotatedString.Builder.appendInlines(
    inlines: List<MarkdownInline>,
    colors: MarkdownTextColors,
    onLinkTap: ((String) -> Unit)?,
) {
    inlines.forEach { inline ->
        when (inline) {
            is MarkdownInline.Text -> append(inline.text)
            is MarkdownInline.Code -> appendCode(inline.code, colors)
            is MarkdownInline.Emphasis ->
                withStyle(SpanStyle(color = colors.emphasis, fontStyle = FontStyle.Italic)) {
                    appendInlines(inline.children, colors, onLinkTap)
                }
            is MarkdownInline.Strong ->
                withStyle(SpanStyle(color = colors.strong, fontWeight = FontWeight.SemiBold)) {
                    appendInlines(inline.children, colors, onLinkTap)
                }
            is MarkdownInline.Strikethrough ->
                withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                    appendInlines(inline.children, colors, onLinkTap)
                }
            is MarkdownInline.Link -> appendLink(inline, colors, onLinkTap)
            is MarkdownInline.ImageAlt ->
                withStyle(SpanStyle(color = colors.image, fontStyle = FontStyle.Italic)) {
                    append("[image: ${inline.alt}]")
                }
            MarkdownInline.SoftBreak -> append("\n")
            MarkdownInline.HardBreak -> append("\n")
        }
    }
}

private fun AnnotatedString.Builder.appendCode(
    code: String,
    colors: MarkdownTextColors,
) {
    append(CHIP_SPACE)
    pushStringAnnotation(CODE_TAG, "")
    withStyle(SpanStyle(color = colors.codeText, fontFamily = FontFamily.Monospace, fontSize = INLINE_CODE_SCALE.em)) {
        append(code)
    }
    pop()
    append(CHIP_SPACE)
}

private fun AnnotatedString.Builder.appendLink(
    link: MarkdownInline.Link,
    colors: MarkdownTextColors,
    onLinkTap: ((String) -> Unit)?,
) {
    val destination = link.destination
    val openable = destination.startsWith("http://") || destination.startsWith("https://")
    pushStringAnnotation(LINK_TAG, "")
    if (openable) {
        pushLink(
            LinkAnnotation.Url(
                url = destination,
                // Set, or the Text adds its own underline below the drawn one.
                styles = TextLinkStyles(style = SpanStyle()),
                linkInteractionListener = onLinkTap?.let { tap -> LinkInteractionListener { tap(destination) } },
            ),
        )
    }
    withStyle(SpanStyle(color = colors.link)) {
        val start = length
        appendInlines(link.children, colors, onLinkTap)
        if (length == start) append(destination)
    }
    if (openable) pop()
    pop()
}

@Composable
private fun rememberMarkdownAnnotatedString(
    inlines: List<MarkdownInline>,
    colors: MarkdownTextColors,
    onLinkTap: ((String) -> Unit)?,
): AnnotatedString {
    val plainText = remember(inlines) { plainTextFromMarkdownInlines(inlines) }
    if (plainText.length < BACKGROUND_ANNOTATION_CHARACTER_THRESHOLD) {
        return remember(inlines, colors, onLinkTap) {
            buildMarkdownAnnotatedString(inlines, colors, onLinkTap)
        }
    }
    var annotated by remember(inlines, colors, onLinkTap) { mutableStateOf<AnnotatedString?>(null) }
    LaunchedEffect(inlines, colors, onLinkTap) {
        annotated =
            withContext(Dispatchers.Default) {
                buildMarkdownAnnotatedString(inlines, colors, onLinkTap)
            }
    }
    return annotated ?: remember(plainText) { AnnotatedString(plainText) }
}
