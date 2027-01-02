package dev.opencode.designsystem.components.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSMark
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.inkOnGlass
import dev.opencode.designsystem.draw.lineOf
import dev.opencode.designsystem.draw.lineStep
import dev.opencode.designsystem.draw.scrollsAcross
import dev.opencode.designsystem.draw.tightLines
import dev.opencode.designsystem.spec.DSCodeSnippetLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import dev.opencode.designsystem.theme.dsShape
import kotlinx.coroutines.delay

enum class DSCodeSnippetKind { inline, block }

/** What a line of a block is: added, taken away, or about the others. */
enum class DSCodeSnippetTone { success, danger, muted }

/** Whether code can be copied here. With `none` it is only text. */
enum class DSCodeSnippetCopy { button, none }

/** What a block does with a line that is too long: it scrolls sideways, or goes on to the next line. */
enum class DSCodeSnippetLines { scroll, wrap }

/** A piece of code in a [color] of its own, or without one in that of the rest. */
@Immutable
data class DSCodeRun(
    val text: String,
    val color: Color? = null,
)

/**
 * The ground of a syntax theme, or null for one without, which leaves the style's own, and the colour of what it does not colour. They are
 * the caller's, and no part of the style.
 */
@Immutable
data class DSCodeColors(
    val ground: Color?,
    val text: Color,
)

/**
 * A short piece of code or a command. Inline code copies when pressed; a block has a copy button and scrolls sideways
 * when a line is long. Both show that they copied for a moment, or for as long as [copied] is true.
 *
 * [tones] colours lines of a block by their place; a line with null, or past the end of the list, is plain.
 *
 * [runs] is code in pieces, each with a colour of its own or none, in place of [code], and [codeColors] the ground and the colour of the
 * rest. They are for a syntax theme that a person has chosen. [tones] count for nothing with them.
 *
 * [copyLabel] and [copiedLabel] name the action and its result, such as "Copy" and "Copied". With [copy] `none` nobody hears them.
 */
@Composable
fun DSCodeSnippet(
    code: String,
    copyLabel: String = "",
    copiedLabel: String = "",
    modifier: Modifier = Modifier,
    kind: DSCodeSnippetKind = DSCodeSnippetKind.inline,
    copied: Boolean = false,
    tones: List<DSCodeSnippetTone?> = emptyList(),
    copy: DSCodeSnippetCopy = DSCodeSnippetCopy.button,
    lines: DSCodeSnippetLines = DSCodeSnippetLines.scroll,
    runs: List<DSCodeRun>? = null,
    codeColors: DSCodeColors? = null,
    look: DSCodeSnippetLook? = null,
) {
    val style = DSTheme.component("codeSnippet", look)
    // In a bubble with a colour of its own a block has a ground that can be told from it.
    val ground = if (LocalDSOnBubble.current != null && kind == DSCodeSnippetKind.block) "surface" else style.option("fill")
    val fill =
        dsFill(ground, stroke = style.stroke("stroke")).let {
            if (codeColors == null) it else it.copy(background = codeColors.ground ?: it.background, content = codeColors.text)
        }
    val words = runs?.joinToString("") { it.text } ?: code
    val copying = rememberCopy(words)
    val done = copied || copying.done
    // Code reads left to right in every language.
    val type = DSTheme.type.code.reading(TextDirection.Ltr)
    val button = if (copy == DSCodeSnippetCopy.button) CopyWords(copyLabel, copiedLabel, done, copying::run) else null
    when (kind) {
        DSCodeSnippetKind.inline -> InlineCode(words, runs, type, style, fill, button, modifier)
        DSCodeSnippetKind.block ->
            DSContainer(if (codeColors?.ground == null) fill.asGround() else fill, style.corners(), modifier.fillMaxWidth()) {
                OutOfBubble {
                    if (button == null && lines == DSCodeSnippetLines.wrap) {
                        BlockCode(words, runs, tones, lines, type, style, Modifier.fillMaxWidth())
                    } else {
                        Row(Modifier.dsNaturalWidth()) {
                            val direction = LocalLayoutDirection.current
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                BlockCode(words, runs, tones, lines, type, style, Modifier.weight(1f))
                            }
                            button?.let {
                                CompositionLocalProvider(LocalLayoutDirection provides direction) { CopyButton(style, fill, it) }
                            }
                        }
                    }
                }
            }
    }
}

/** What the copy button is called, whether it has just copied, and what it does. */
private class CopyWords(
    val label: String,
    val copied: String,
    val done: Boolean,
    val run: () -> Unit,
)

private fun DSTypeRole.reading(direction: TextDirection) = DSTypeRole(text.copy(textDirection = direction), family, uppercase)

/** The code of a block. One that wraps is read like other text that is only shown: it starts at the side its first letter asks for. */
@Composable
private fun BlockCode(
    code: String,
    runs: List<DSCodeRun>?,
    tones: List<DSCodeSnippetTone?>,
    lines: DSCodeSnippetLines,
    type: DSTypeRole,
    style: DSComponentStyle,
    modifier: Modifier,
) {
    val padX = style.sizeBetween("padX") ?: DSTheme.space.lg
    val padY = style.sizeBetween("padY") ?: DSTheme.space.md
    val wraps = lines == DSCodeSnippetLines.wrap
    val toned = if (runs == null) tones else emptyList()
    // How many lines each line of the code takes, which only one that wraps has to ask.
    var taken by remember(code) { mutableStateOf<List<Int>?>(null) }
    val asks = wraps && toned.isNotEmpty()
    val drawn = if (wraps) type.reading(TextDirection.ContentOrLtr) else type
    BasicText(
        text = runs?.inColours() ?: colouredLines(code, tones),
        modifier =
            modifier
                .lineGrounds(toned, type, padY) { taken }
                .then(if (wraps) Modifier else Modifier.scrollsAcross(rememberScrollState()))
                .padding(horizontal = padX, vertical = padY)
                .tightLines(type.text),
        style = drawn.text.merge(TextStyle(color = inkOnGlass(LocalDSContentColor.current, DSMark.word))),
        onTextLayout = if (asks) ({ taken = code.linesTaken(it::getLineForOffset) }) else null,
    )
}

/** How many drawn lines each line of this code takes, where [lineAt] says on which one a letter stands. */
internal fun String.linesTaken(lineAt: (offset: Int) -> Int): List<Int> {
    var start = 0
    return split('\n').map { line ->
        val end = start + line.length
        (lineAt(end) - lineAt(start) + 1).also { start = end + 1 }
    }
}

internal fun List<DSCodeRun>.inColours(): AnnotatedString =
    buildAnnotatedString {
        forEach { run -> if (run.color == null) append(run.text) else withStyle(SpanStyle(run.color)) { append(run.text) } }
    }

private fun DSComponentStyle.corners(): Shape = dsShape(sizeBetween("radius") ?: radius("radius"))

@Composable
private fun colouredLines(
    code: String,
    tones: List<DSCodeSnippetTone?>,
): AnnotatedString {
    val colors = DSTheme.colors
    val plain = inkOnGlass(LocalDSContentColor.current, DSMark.word)
    return buildAnnotatedString {
        code.split('\n').forEachIndexed { index, line ->
            if (index > 0) append('\n')
            val color =
                when (tones.getOrNull(index)) {
                    DSCodeSnippetTone.success -> colors.success
                    DSCodeSnippetTone.danger -> colors.dangerText
                    DSCodeSnippetTone.muted -> plain.copy(alpha = plain.alpha * MUTED)
                    null -> null
                }
            if (color == null) append(line) else withStyle(SpanStyle(color)) { append(line) }
        }
    }
}

/** The soft colours behind the lines with a tone, from edge to edge, however far the code is scrolled. */
@Composable
private fun Modifier.lineGrounds(
    tones: List<DSCodeSnippetTone?>,
    type: DSTypeRole,
    top: Dp,
    /** How many drawn lines each line takes, or null where each takes one. */
    taken: () -> List<Int>?,
): Modifier {
    if (tones.isEmpty()) return this
    val success = DSTheme.colors.successSoft
    val danger = DSTheme.colors.dangerSoft
    return drawBehind {
        // A line lies in the middle of its ground, the first one too where the style trims it.
        val line = lineStep(type.text)
        val first = top.toPx() - (line - lineOf(type.text)) / 2
        val each = taken()
        var above = 0
        tones.forEachIndexed { index, tone ->
            val at = above
            val count = each?.getOrNull(index) ?: 1
            above += count
            val ground =
                if (tone ==
                    DSCodeSnippetTone.success
                ) {
                    success
                } else if (tone == DSCodeSnippetTone.danger) {
                    danger
                } else {
                    return@forEachIndexed
                }
            drawRect(ground, Offset(0f, first + line * at), Size(size.width, line * count))
        }
    }
}

@Composable
private fun InlineCode(
    code: String,
    runs: List<DSCodeRun>?,
    type: DSTypeRole,
    style: DSComponentStyle,
    fill: DSFill,
    copy: CopyWords?,
    modifier: Modifier,
) {
    val content = @Composable {
        Row(
            modifier =
                Modifier
                    .dsNaturalWidth()
                    .padding(fill.borderWidth)
                    .padding(horizontal = DSTheme.space.sm, vertical = DSTheme.space.xxs),
            horizontalArrangement = Arrangement.spacedBy(DSTheme.space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val room = Modifier.weight(1f, fill = false)
            if (runs == null) {
                DSLabel(code, type, room)
            } else {
                val ink = inkOnGlass(LocalDSContentColor.current, DSMark.word)
                BasicText(runs.inColours(), room.tightLines(type.text), type.text.merge(TextStyle(color = ink)))
            }
            if (copy?.done == true) DSGlyphMark(DSGlyph.check, DSTheme.size.iconSm)
        }
    }
    if (copy == null) {
        DSContainer(fill, style.corners(), modifier) { content() }
        return
    }
    DSPressable(
        onClick = copy.run,
        fill = fill,
        shape = style.corners(),
        modifier =
            modifier.semantics {
                onClick(label = copy.label, action = null)
                liveRegion = LiveRegionMode.Polite
                if (copy.done) stateDescription = copy.copied
            },
    ) { content() }
}

@Composable
private fun CopyButton(
    style: DSComponentStyle,
    fill: DSFill,
    copy: CopyWords,
) {
    val touch = DSTheme.size.touch
    DSPressable(
        onClick = copy.run,
        fill = dsFill("ghost").copy(content = fill.content),
        shape = style.corners(),
        modifier =
            Modifier.semantics {
                contentDescription = if (copy.done) copy.copied else copy.label
                liveRegion = LiveRegionMode.Polite
            },
    ) {
        Row(
            modifier = Modifier.defaultMinSize(touch, touch).padding(horizontal = DSTheme.space.md),
            horizontalArrangement = Arrangement.spacedBy(DSTheme.space.xs, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DSGlyphMark(if (copy.done) DSGlyph.check else DSGlyph.copy, DSTheme.size.iconSm)
            if (copy.done) DSLabel(copy.copied, DSTheme.type.labelSmall, maxLines = 1)
        }
    }
}

/** Copies [code], and is [done] for a moment after it worked. */
@Stable
private class CopyAction(
    private val context: Context,
    private val code: String,
) {
    var done by mutableStateOf(false)
        private set

    /** Goes up with each copy, so copying again restarts the wait. */
    var copies by mutableIntStateOf(0)
        private set

    fun run() {
        try {
            val clipboard = context.getSystemService(ClipboardManager::class.java)
            clipboard.setPrimaryClip(ClipData.newPlainText(null, code))
        } catch (error: RuntimeException) {
            // Refused by the system or too large. Nothing was copied, so do not say it was.
            Log.w("DesignSystem", "copy failed: ${error.javaClass.simpleName}")
            return
        }
        done = true
        copies++
    }

    fun settle() {
        done = false
    }
}

@Composable
private fun rememberCopy(code: String): CopyAction {
    val context = LocalContext.current
    val action = remember(context, code) { CopyAction(context, code) }
    val hold = DSTheme.motion.slow * HOLD_STEPS
    LaunchedEffect(action, action.copies) {
        if (action.done) {
            delay(hold.toLong())
            action.settle()
        }
    }
    return action
}

private const val MUTED = 0.7f

/** How long the copied state stays, in `motion.slow` steps. */
private const val HOLD_STEPS = 6
