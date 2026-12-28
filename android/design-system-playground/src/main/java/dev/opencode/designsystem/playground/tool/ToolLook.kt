package dev.opencode.designsystem.playground.tool

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.opencode.designsystem.components.layout.dsReadable

// "The tool's own look" in shared/design-system/playground.md. Nothing in this package reads the selected style.

/** The tool's colours, by the names of the spec's table. */
@Immutable
internal data class ToolColors(
    val page: Color,
    val raised: Color,
    val text: Color,
    val muted: Color,
    val faint: Color,
    val line: Color,
    val edge: Color,
    val hover: Color,
    val fill: Color,
    val focus: Color,
    val danger: Color,
) {
    companion object {
        val Light =
            ToolColors(
                page = Color(0xFFFFFFFF),
                raised = Color(0xFFFFFFFF),
                text = Color(0xFF111113),
                muted = Color(0xFF52525B),
                faint = Color(0xFF6B6B74),
                line = Color(0x14000000),
                edge = Color(0x24000000),
                hover = Color(0x0A000000),
                fill = Color(0x12000000),
                focus = Color(0xFF7C3AED),
                danger = Color(0xFFB42318),
            )
        val Dark =
            ToolColors(
                page = Color(0xFF0C0C0D),
                raised = Color(0xFF38383D),
                text = Color(0xFFEDEDEF),
                muted = Color(0xFFA1A1AA),
                faint = Color(0xFF85858F),
                line = Color(0x14FFFFFF),
                edge = Color(0x2EFFFFFF),
                hover = Color(0x0DFFFFFF),
                fill = Color(0x17FFFFFF),
                focus = Color(0xFFA78BFA),
                danger = Color(0xFFFF9B93),
            )

        fun of(dark: Boolean): ToolColors = if (dark) Dark else Light
    }
}

/** The tool's text, by the names of the spec's table. */
internal object ToolType {
    val display = style(24, 32, 600)
    val title = style(20, 28, 600)
    val heading = style(16, 24, 600)
    val body = style(14, 20, 400)
    val ui = style(13, 20, 400)
    val strong = style(13, 20, 500)
    val caption = style(12, 16, 400)
    val label = style(12, 16, 500)
    val code = style(12, 16, 400).copy(fontFamily = FontFamily.Monospace)

    private fun style(
        size: Int,
        line: Int,
        weight: Int,
    ) = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight))
}

private val LocalToolColors = staticCompositionLocalOf<ToolColors> { error("No ToolTheme") }
private val LocalWindowWidth = compositionLocalOf<Dp> { error("No ToolTheme") }

/** What the tool is drawn with. */
internal object Tool {
    val colors: ToolColors
        @Composable @ReadOnlyComposable
        get() = LocalToolColors.current

    /** Whether the window has room for a theme inside its style's pill, and for a stage that does not reach the sides. */
    val isWide: Boolean
        @Composable @ReadOnlyComposable
        get() = LocalWindowWidth.current >= WIDE

    /** The sides of a page. */
    val margin: Dp
        @Composable @ReadOnlyComposable
        get() = if (isWide) 40.dp else 16.dp

    val pageTitle: TextStyle
        @Composable @ReadOnlyComposable
        get() = if (LocalWindowWidth.current >= ROOMY) ToolType.display else ToolType.title

    /** Whether text is so large that what usually stands side by side no longer does. */
    val hasLargeText: Boolean
        @Composable @ReadOnlyComposable
        get() = LocalDensity.current.fontScale > LARGE_TEXT

    private val WIDE = 700.dp
    private val ROOMY = 900.dp
    private const val LARGE_TEXT = 1.3f
}

@Composable
internal fun ToolTheme(
    dark: Boolean,
    content: @Composable () -> Unit,
) {
    val width =
        with(LocalDensity.current) {
            LocalWindowInfo.current.containerSize.width
                .toDp()
        }
    CompositionLocalProvider(LocalToolColors provides ToolColors.of(dark), LocalWindowWidth provides width, content = content)
}

/** All text of the tool. */
@Composable
internal fun ToolText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = ToolType.ui,
    color: Color = Tool.colors.text,
    isHeading: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
) = BasicText(
    text = text,
    modifier = (if (isHeading) modifier.semantics { heading() } else modifier).dsReadable(text),
    style = style.copy(color = color),
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
)
