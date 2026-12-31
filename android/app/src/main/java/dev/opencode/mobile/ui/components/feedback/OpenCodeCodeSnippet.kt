package dev.opencode.mobile.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.data.DSCodeColors
import dev.opencode.designsystem.components.data.DSCodeRun
import dev.opencode.designsystem.components.data.DSCodeSnippet
import dev.opencode.designsystem.components.data.DSCodeSnippetCopy
import dev.opencode.designsystem.components.data.DSCodeSnippetKind
import dev.opencode.designsystem.components.data.DSCodeSnippetLines
import dev.opencode.designsystem.spec.DSCodeSnippetLook
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor

enum class OpenCodeCodeSnippetSurface {
    /** Raised fill for a snippet sitting on the page background. */
    Raised,

    /** Base fill for a snippet sitting on a raised card. */
    Base,
}

/** Monospace command or code block. The Design System library draws it. */
@Composable
fun OpenCodeCodeSnippet(
    code: String,
    modifier: Modifier = Modifier,
    surface: OpenCodeCodeSnippetSurface = OpenCodeCodeSnippetSurface.Raised,
) {
    OpenCodeCodeSnippet(code = AnnotatedString(code), modifier = modifier, surface = surface)
}

/** Monospace block for syntax-colored text. Unspanned runs use text-strong. */
@Composable
fun OpenCodeCodeSnippet(
    code: AnnotatedString,
    modifier: Modifier = Modifier,
    surface: OpenCodeCodeSnippetSurface = OpenCodeCodeSnippetSurface.Base,
) {
    LibraryCodeSnippet(code = code, modifier = modifier, surface = surface, colors = null)
}

/**
 * Monospace block for highlighted code drawn with [colors]: unspanned runs use the code text color,
 * and a syntax preset's editor background replaces the [surface] fill.
 */
@Composable
internal fun OpenCodeCodeSnippet(
    code: AnnotatedString,
    colors: CodeColors,
    modifier: Modifier = Modifier,
    surface: OpenCodeCodeSnippetSurface = OpenCodeCodeSnippetSurface.Base,
) {
    val fill =
        when (surface) {
            OpenCodeCodeSnippetSurface.Raised -> openCodeColor("surface-raised-base")
            OpenCodeCodeSnippetSurface.Base -> openCodeColor("surface-base")
        }
    LibraryCodeSnippet(
        code = code,
        modifier = modifier,
        surface = surface,
        colors = DSCodeColors(ground = colors.surface(fill), text = colors.plain),
    )
}

@Composable
private fun LibraryCodeSnippet(
    code: AnnotatedString,
    modifier: Modifier,
    surface: OpenCodeCodeSnippetSurface,
    colors: DSCodeColors?,
) {
    require(code.text.isNotBlank()) { "Code Snippet requires non-blank text" }
    DSCodeSnippet(
        code = code.text,
        // Cut out as well as filled, which the round corners show.
        modifier = modifier.clip(SnippetShape),
        kind = DSCodeSnippetKind.block,
        copy = DSCodeSnippetCopy.none,
        lines = DSCodeSnippetLines.wrap,
        runs = if (code.spanStyles.isEmpty()) null else code.colorRuns(),
        codeColors = colors,
        look = if (surface == OpenCodeCodeSnippetSurface.Base) QuietLook else null,
    )
}

/** The code in pieces of one color each. Of two spans over the same letters the later one counts. */
private fun AnnotatedString.colorRuns(): List<DSCodeRun> {
    val edges = (spanStyles.flatMap { listOf(it.start, it.end) } + listOf(0, length)).distinct().sorted()
    return edges.zipWithNext { start, end -> DSCodeRun(text.substring(start, end), colorAt(start)) }
}

private fun AnnotatedString.colorAt(index: Int): Color? =
    spanStyles.lastOrNull { index in it.start until it.end && it.item.color.isSpecified }?.item?.color

private val SnippetShape = RoundedCornerShape(10.dp)

private val QuietLook = DSCodeSnippetLook.own("opencode.quiet")

@Preview(showBackground = true)
@Composable
private fun OpenCodeCodeSnippetPreview() {
    OpenCodeTheme {
        OpenCodeCodeSnippet(code = "opencode serve")
    }
}
