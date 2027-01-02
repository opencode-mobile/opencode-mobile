package dev.opencode.mobile.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.R
import dev.opencode.mobile.markdown.CodeSpan
import dev.opencode.mobile.markdown.CodeTokenRole
import dev.opencode.mobile.markdown.DiffLine
import dev.opencode.mobile.markdown.DiffLineKind
import dev.opencode.mobile.markdown.MarkdownBlock
import dev.opencode.mobile.markdown.MarkdownCodeLanguage
import dev.opencode.mobile.platform.AppClipboard
import dev.opencode.mobile.theme.CodeTextStyle
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val CodeBlockShape = RoundedCornerShape(8.dp)
private val CodeHeaderHeight = 32.dp
private val CodeFadeWidth = 36.dp
private val CodeVerticalPadding = 10.dp
private const val COPIED_MARK_MILLIS = 1_500L

/**
 * Format-always / color-later: never strip prepared spans while streaming.
 * Structure-only docs already have empty spans; highlight-core colors arrive later.
 */
@Suppress("UNUSED_PARAMETER")
internal fun forcePlainStreamingCode(
    isStreaming: Boolean,
    codeLength: Int,
): Boolean = false

@Composable
internal fun MarkdownCodeBlock(
    block: MarkdownBlock.CodeBlock,
    style: MarkdownStyle,
) {
    val colors = codeColors()
    val annotated =
        rememberCodeAnnotatedString(
            code = block.code,
            spans = block.spans,
            colors = colors,
            forcePlain = forcePlainStreamingCode(style.isStreaming, block.code.length),
        )
    CodeFrame(label = MarkdownCodeLanguage.displayName(block.language), code = block.code, colors = colors, style = style) {
        Text(
            text = annotated,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = CodeVerticalPadding),
            color = colors.plain,
            style = CodeTextStyle,
            softWrap = false,
        )
    }
}

@Composable
internal fun MarkdownDiffBlock(
    block: MarkdownBlock.DiffBlock,
    style: MarkdownStyle,
) {
    val colors = codeColors()
    val annotatedLines = rememberDiffLineAnnotatedStrings(block.lines, colors)
    val code = remember(block.lines) { block.lines.joinToString("\n") { it.text } }
    CodeFrame(label = MarkdownCodeLanguage.displayName("diff"), code = code, colors = colors, style = style) {
        DiffRows(modifier = Modifier.padding(vertical = 8.dp)) {
            block.lines.forEachIndexed { index, line ->
                val background =
                    when (line.kind) {
                        DiffLineKind.Added -> openCodeColor("diff-add").copy(alpha = 0.18f)
                        DiffLineKind.Deleted -> openCodeColor("diff-delete").copy(alpha = 0.16f)
                        DiffLineKind.Header -> openCodeColor("syntax-diff-unknown").copy(alpha = 0.14f)
                        DiffLineKind.Context -> Color.Transparent
                    }
                Text(
                    text = annotatedLines.getOrElse(index) { AnnotatedString(line.text) },
                    modifier = Modifier.background(background).padding(horizontal = 12.dp, vertical = 1.dp),
                    color = colors.plain,
                    style = CodeTextStyle,
                    softWrap = false,
                )
            }
        }
    }
}

/** Lines of a diff, all as wide as the widest one and never narrower than the block. */
@Composable
private fun DiffRows(
    modifier: Modifier = Modifier,
    rows: @Composable () -> Unit,
) {
    Layout(content = rows, modifier = modifier) { measurables, constraints ->
        // The scroll container passes its own width as the minimum.
        val width = maxOf(constraints.minWidth, measurables.maxOfOrNull { it.maxIntrinsicWidth(Constraints.Infinity) } ?: 0)
        val placeables = measurables.map { it.measure(Constraints(minWidth = width, maxWidth = width)) }
        layout(width, placeables.sumOf { it.height }) {
            var y = 0
            placeables.forEach { row ->
                row.place(0, y)
                y += row.height
            }
        }
    }
}

/**
 * The frame of a code block or diff: a header with [label] and a copy button over code that
 * scrolls sideways. With no label there is no header, and the button sits beside the first line.
 */
@Composable
private fun CodeFrame(
    label: String?,
    code: String,
    colors: CodeColors,
    style: MarkdownStyle,
    content: @Composable () -> Unit,
) {
    val surface = colors.surface(style.codeSurface)
    val border = openCodeColor("markdown-code-border")
    val scrollState = rememberScrollState()
    // Code reads left to right regardless of the app's layout direction.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val frame =
            Modifier
                .fillMaxWidth()
                .clip(CodeBlockShape)
                .background(surface)
                .border(1.dp, border, CodeBlockShape)
                .messageCodeBlockTapTarget(code, style.tapGate)
        if (label != null) {
            Column(modifier = frame) {
                DisableSelection {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(CodeHeaderHeight).padding(start = 12.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = label,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            // On a syntax preset's own background the app's gray may not read.
                            color = if (colors.background != null) colors.plain.copy(alpha = 0.7f) else openCodeColor("text-weak"),
                            maxLines = 1,
                        )
                        CopyCodeButton(code, colors, style.tapGate)
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(border))
                CodeScroller(scrollState, surface, Modifier.fillMaxWidth(), content)
            }
        } else {
            Row(modifier = frame) {
                CodeScroller(scrollState, surface, Modifier.weight(1f), content)
                DisableSelection { CopyCodeButton(code, colors, style.tapGate, Modifier.padding(top = 4.dp, end = 2.dp)) }
            }
        }
    }
}

/** Scrolls [content] sideways, with a fade at the right edge while there is more to see. */
@Composable
private fun CodeScroller(
    scrollState: ScrollState,
    surface: Color,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier =
            modifier
                .drawWithContent {
                    drawContent()
                    if (scrollState.canScrollForward) {
                        val width = CodeFadeWidth.toPx()
                        val left = size.width - width
                        drawRect(
                            brush = Brush.horizontalGradient(listOf(surface.copy(alpha = 0f), surface), left, size.width),
                            topLeft = Offset(left, 0f),
                            size = Size(width, size.height),
                        )
                    }
                }.horizontalScroll(scrollState),
        propagateMinConstraints = true,
    ) {
        content()
    }
}

@Composable
private fun CopyCodeButton(
    code: String,
    colors: CodeColors,
    tapGate: MessageTapGate?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val label = stringResource(R.string.session_chat_sheet_message_actions_copy_code_block)
    var copies by remember { mutableIntStateOf(0) }
    var showsCopied by remember { mutableStateOf(false) }
    LaunchedEffect(copies) {
        if (copies == 0) return@LaunchedEffect
        showsCopied = true
        delay(COPIED_MARK_MILLIS)
        showsCopied = false
    }
    Box(
        modifier =
            modifier
                .width(36.dp)
                .height(CodeHeaderHeight)
                .clip(CodeBlockShape)
                .pointerInput(tapGate) {
                    awaitEachGesture {
                        awaitFirstDown(pass = PointerEventPass.Initial, requireUnconsumed = false)
                        tapGate?.onControl = true
                    }
                }.clickable(role = Role.Button) { if (AppClipboard.copyText(context, code, label)) copies += 1 },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (showsCopied) OpenCodeIcons.Check else OpenCodeIcons.ContentCopy,
            contentDescription = label,
            tint = if (colors.background != null) colors.plain.copy(alpha = 0.7f) else openCodeColor("icon-base"),
            modifier = Modifier.size(16.dp),
        )
    }
}

/**
 * Marks a touch that starts on this block so a tap copies the block, and
 * plays the ripple once the message decides the touch was a tap.
 */
@Composable
private fun Modifier.messageCodeBlockTapTarget(
    code: String,
    tapGate: MessageTapGate?,
): Modifier {
    if (tapGate == null) return this
    val interactionSource = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    val currentCode = rememberUpdatedState(code)
    return clip(CodeBlockShape)
        .indication(interactionSource, ripple())
        .pointerInput(tapGate) {
            awaitEachGesture {
                val down = awaitFirstDown(pass = PointerEventPass.Initial, requireUnconsumed = false)
                tapGate.codeBlock = currentCode.value
                tapGate.codeBlockRipple = {
                    scope.launch {
                        val press = PressInteraction.Press(down.position)
                        interactionSource.emit(press)
                        interactionSource.emit(PressInteraction.Release(press))
                    }
                }
            }
        }
}

internal fun buildCodeAnnotatedString(
    code: String,
    spans: List<CodeSpan>,
    colors: CodeColors,
): AnnotatedString =
    buildAnnotatedString {
        append(code)
        spans
            .sortedWith(
                compareBy<CodeSpan> { it.role.stylePriority() }
                    .thenByDescending { it.end - it.start }
                    .thenBy { it.start },
            ).forEach { span ->
                val start = span.start.coerceIn(0, code.length)
                val end = span.end.coerceIn(start, code.length)
                if (start < end) {
                    addStyle(SpanStyle(color = colors.colorFor(span.role)), start, end)
                }
            }
    }

private fun CodeTokenRole.stylePriority(): Int =
    when (this) {
        CodeTokenRole.Punctuation -> 0
        CodeTokenRole.Operator -> 1
        CodeTokenRole.Plain -> 2
        CodeTokenRole.Variable -> 3
        CodeTokenRole.Property -> 4
        CodeTokenRole.Function -> 5
        CodeTokenRole.Number -> 6
        CodeTokenRole.Constant -> 7
        CodeTokenRole.String -> 8
        CodeTokenRole.Comment -> 9
        CodeTokenRole.Keyword -> 10
        CodeTokenRole.Type -> 11
        CodeTokenRole.Tag -> 12
        CodeTokenRole.Attribute -> 13
        CodeTokenRole.Inserted -> 14
        CodeTokenRole.Deleted -> 15
        CodeTokenRole.Warning -> 16
        CodeTokenRole.Critical -> 17
    }

@Composable
private fun rememberCodeAnnotatedString(
    code: String,
    spans: List<CodeSpan>,
    colors: CodeColors,
    forcePlain: Boolean,
): AnnotatedString {
    // Spans are prepared in the pipeline — paint on first frame.
    // Format-always: forcePlain is unused (always false).
    if (forcePlain) return remember(code) { AnnotatedString(code) }
    return remember(code, spans, colors) { buildCodeAnnotatedString(code, spans, colors) }
}

@Composable
private fun rememberDiffLineAnnotatedStrings(
    lines: List<DiffLine>,
    colors: CodeColors,
): List<AnnotatedString> =
    remember(lines, colors) {
        lines.map { line -> buildCodeAnnotatedString(line.text, line.spans, colors) }
    }
