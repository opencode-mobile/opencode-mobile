package dev.opencode.designsystem.components.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.coroutines.delay

enum class DSCodeSnippetKind { inline, block }

/**
 * A short piece of code or a command. Inline code copies when pressed; a block has a copy button and scrolls sideways
 * when a line is long. Both show that they copied for a moment, or for as long as [copied] is true.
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
) {
    val style = DSTheme.component("codeSnippet")
    val fill = dsFill(style.option("fill"), stroke = style.stroke("stroke"))
    val copy = rememberCopy(code)
    val done = copied || copy.done
    // Code reads left to right in every language.
    val type = DSTheme.type.code.let { DSTypeRole(it.text.copy(textDirection = TextDirection.Ltr), it.family, it.uppercase) }
    when (kind) {
        DSCodeSnippetKind.inline -> InlineCode(code, type, style, fill, done, copyLabel, copiedLabel, copy::run, modifier)
        DSCodeSnippetKind.block ->
            DSContainer(fill, style.shape("radius"), modifier.fillMaxWidth()) {
                Row(Modifier.dsNaturalWidth()) {
                    val direction = LocalLayoutDirection.current
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        DSLabel(
                            text = code,
                            type = type,
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = DSTheme.space.lg, vertical = DSTheme.space.md),
                        )
                    }
                    CompositionLocalProvider(LocalLayoutDirection provides direction) {
                        CopyButton(style, fill, done, copyLabel, copiedLabel, copy::run)
                    }
                }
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
        shape = style.shape("radius"),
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
        shape = style.shape("radius"),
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

/** How long the copied state stays, in `motion.slow` steps. */
private const val HOLD_STEPS = 6
