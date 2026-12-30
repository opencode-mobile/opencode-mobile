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

/**
 * A short piece of code or a command. Inline code copies when pressed; a block has a copy button and scrolls sideways
 * when a line is long. Both show that they copied for a moment, or for as long as [copied] is true.
 *
 * [tones] colours lines of a block by their place; a line with null, or past the end of the list, is plain.
 *
 * [copyLabel] and [copiedLabel] name the action and its result, such as "Copy" and "Copied".
 */
@Composable
fun DSCodeSnippet(
    code: String,
    copyLabel: String,
    copiedLabel: String,
    modifier: Modifier = Modifier,
    kind: DSCodeSnippetKind = DSCodeSnippetKind.inline,
    copied: Boolean = false,
    tones: List<DSCodeSnippetTone?> = emptyList(),
) {
    val style = DSTheme.component("codeSnippet")
    // In a bubble with a colour of its own a block has a ground that can be told from it.
    val ground = if (LocalDSOnBubble.current != null && kind == DSCodeSnippetKind.block) "surface" else style.option("fill")
    val fill = dsFill(ground, stroke = style.stroke("stroke"))
    val copy = rememberCopy(code)
    val done = copied || copy.done
    // Code reads left to right in every language.
    val type = DSTheme.type.code.let { DSTypeRole(it.text.copy(textDirection = TextDirection.Ltr), it.family, it.uppercase) }
    when (kind) {
        DSCodeSnippetKind.inline -> InlineCode(code, type, style, fill, done, copyLabel, copiedLabel, copy::run, modifier)
        DSCodeSnippetKind.block ->
            DSContainer(fill.asGround(), style.corners(), modifier.fillMaxWidth()) {
                OutOfBubble {
                    Row(Modifier.dsNaturalWidth()) {
                        val direction = LocalLayoutDirection.current
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            val tops = DSTheme.space.md
                            BasicText(
                                text = colouredLines(code, tones),
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .lineGrounds(tones, type, tops)
                                        .scrollsAcross(rememberScrollState())
                                        .padding(horizontal = DSTheme.space.lg, vertical = tops)
                                        .tightLines(type.text),
                                style = type.text.merge(TextStyle(color = inkOnGlass(LocalDSContentColor.current, DSMark.word))),
                            )
                        }
                        CompositionLocalProvider(LocalLayoutDirection provides direction) {
                            CopyButton(style, fill, done, copyLabel, copiedLabel, copy::run)
                        }
                    }
                }
            }
    }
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
): Modifier {
    if (tones.isEmpty()) return this
    val success = DSTheme.colors.successSoft
    val danger = DSTheme.colors.dangerSoft
    return drawBehind {
        // A line lies in the middle of its ground, the first one too where the style trims it.
        val line = lineStep(type.text)
        val first = top.toPx() - (line - lineOf(type.text)) / 2
        tones.forEachIndexed { index, tone ->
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
            drawRect(ground, Offset(0f, first + line * index), Size(size.width, line))
        }
    }
}

@Composable
private fun InlineCode(
    code: String,
    type: DSTypeRole,
    style: DSComponentStyle,
    fill: DSFill,
    done: Boolean,
    copyLabel: String,
    copiedLabel: String,
    onCopy: () -> Unit,
    modifier: Modifier,
) {
    DSPressable(
        onClick = onCopy,
        fill = fill,
        shape = style.corners(),
        modifier =
            modifier.semantics {
                onClick(label = copyLabel, action = null)
                liveRegion = LiveRegionMode.Polite
                if (done) stateDescription = copiedLabel
            },
    ) {
        Row(
            modifier =
                Modifier
                    .dsNaturalWidth()
                    .padding(fill.borderWidth)
                    .padding(horizontal = DSTheme.space.sm, vertical = DSTheme.space.xxs),
            horizontalArrangement = Arrangement.spacedBy(DSTheme.space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DSLabel(code, type, Modifier.weight(1f, fill = false))
            if (done) DSGlyphMark(DSGlyph.check, DSTheme.size.iconSm)
        }
    }
}

@Composable
private fun CopyButton(
    style: DSComponentStyle,
    fill: DSFill,
    done: Boolean,
    copyLabel: String,
    copiedLabel: String,
    onCopy: () -> Unit,
) {
    val touch = DSTheme.size.touch
    DSPressable(
        onClick = onCopy,
        fill = dsFill("ghost").copy(content = fill.content),
        shape = style.corners(),
        modifier =
            Modifier.semantics {
                contentDescription = if (done) copiedLabel else copyLabel
                liveRegion = LiveRegionMode.Polite
            },
    ) {
        Row(
            modifier = Modifier.defaultMinSize(touch, touch).padding(horizontal = DSTheme.space.md),
            horizontalArrangement = Arrangement.spacedBy(DSTheme.space.xs, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DSGlyphMark(if (done) DSGlyph.check else DSGlyph.copy, DSTheme.size.iconSm)
            if (done) DSLabel(copiedLabel, DSTheme.type.labelSmall, maxLines = 1)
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
