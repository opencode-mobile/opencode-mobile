package dev.opencode.mobile.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.tooling.preview.Preview
import dev.opencode.designsystem.components.data.DSCodeColors
import dev.opencode.designsystem.components.data.DSCodeRun
import dev.opencode.designsystem.components.data.DSCodeSnippet
import dev.opencode.designsystem.components.data.DSCodeSnippetCopy
import dev.opencode.designsystem.components.data.DSCodeSnippetKind
import dev.opencode.designsystem.components.data.DSCodeSnippetLines
import dev.opencode.mobile.theme.OpenCodeTheme

/** What a snippet stands on. The style has one plate for both, so it changes nothing now; the screens still say it. */
enum class OpenCodeCodeSnippetSurface {
    /** On the page background. */
    Raised,

    /** On a raised card. */
    Base,
}

/** Monospace command or code block. The Design System library draws it. */
@Composable
fun OpenCodeCodeSnippet(
    code: String,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") surface: OpenCodeCodeSnippetSurface = OpenCodeCodeSnippetSurface.Raised,
) {
    LibraryCodeSnippet(code = AnnotatedString(code), modifier = modifier, colors = null)
}

/** Monospace block for syntax-colored text. Unspanned runs use text-strong. */
@Composable
fun OpenCodeCodeSnippet(
    code: AnnotatedString,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") surface: OpenCodeCodeSnippetSurface = OpenCodeCodeSnippetSurface.Base,
) {
    LibraryCodeSnippet(code = code, modifier = modifier, colors = null)
}

/**
 * Monospace block for highlighted code drawn with [colors]: unspanned runs use the code text color,
 * and a syntax preset's editor background replaces the style's own.
 */
@Composable
internal fun OpenCodeCodeSnippet(
    code: AnnotatedString,
    colors: CodeColors,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") surface: OpenCodeCodeSnippetSurface = OpenCodeCodeSnippetSurface.Base,
) {
    LibraryCodeSnippet(
        code = code,
        modifier = modifier,
        colors = DSCodeColors(ground = colors.background, text = colors.plain),
    )
}

@Composable
private fun LibraryCodeSnippet(
    code: AnnotatedString,
    modifier: Modifier,
    colors: DSCodeColors?,
) {
    require(code.text.isNotBlank()) { "Code Snippet requires non-blank text" }
    DSCodeSnippet(
        code = code.text,
        modifier = modifier,
        kind = DSCodeSnippetKind.block,
        copy = DSCodeSnippetCopy.none,
        lines = DSCodeSnippetLines.wrap,
        runs = if (code.spanStyles.isEmpty()) null else code.colorRuns(),
        codeColors = colors,
    )
}

/** The code in pieces of one color each. Of two spans over the same letters the later one counts. */
private fun AnnotatedString.colorRuns(): List<DSCodeRun> {
    val edges = (spanStyles.flatMap { listOf(it.start, it.end) } + listOf(0, length)).distinct().sorted()
    return edges.zipWithNext { start, end -> DSCodeRun(text.substring(start, end), colorAt(start)) }
}

private fun AnnotatedString.colorAt(index: Int): Color? =
    spanStyles.lastOrNull { index in it.start until it.end && it.item.color.isSpecified }?.item?.color

@Preview(showBackground = true)
@Composable
private fun OpenCodeCodeSnippetPreview() {
    OpenCodeTheme {
        OpenCodeCodeSnippet(code = "opencode serve")
    }
}
