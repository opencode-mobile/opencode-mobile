package dev.opencode.designsystem.playground

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.playground.tool.Spread
import dev.opencode.designsystem.playground.tool.StyleTrack
import dev.opencode.designsystem.playground.tool.TOOL_BUTTON_PAD
import dev.opencode.designsystem.playground.tool.Tool
import dev.opencode.designsystem.playground.tool.ToolButton
import dev.opencode.designsystem.playground.tool.ToolGlyph
import dev.opencode.designsystem.playground.tool.ToolLine
import dev.opencode.designsystem.playground.tool.ToolRow
import dev.opencode.designsystem.playground.tool.ToolText
import dev.opencode.designsystem.playground.tool.ToolType
import dev.opencode.designsystem.playground.tool.TrackStyle
import dev.opencode.designsystem.playground.tool.comesIntoView
import dev.opencode.designsystem.playground.tool.saysInstead
import dev.opencode.designsystem.playground.tool.toolControl
import dev.opencode.designsystem.playground.tool.toolEdge
import dev.opencode.designsystem.playground.tool.toolSides
import dev.opencode.designsystem.spec.DSColorTheme
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.spec.DSStyle

// The playground's own bars and rows, in the tool's look.

/** The style, theme and mode the playground draws in, and what its controls do with them. */
internal class PlaygroundLook(
    val library: DSLibrary,
    val screens: ScreenFile,
    val style: DSStyle,
    private val themes: ThemeMemory,
    val dark: Boolean,
    val onStyle: (String) -> Unit,
    /** Takes a style and one of its themes, and leaves the style that is selected. */
    val onTheme: (style: String, theme: String) -> Unit,
    val onDark: (Boolean) -> Unit,
) {
    /** The theme that a style was last shown in. */
    fun theme(of: DSStyle): DSColorTheme = themes.of(of)

    /** Changes when anything about the look does. */
    val key: String = "${style.id} ${theme(style).id} $dark"
}

/** [styles] on one track, each with the theme it was last shown in. */
@Composable
internal fun LookTrack(
    label: String,
    look: PlaygroundLook,
    styles: List<DSStyle>,
    chosen: Int,
    onChoose: (Int) -> Unit,
    modifier: Modifier = Modifier,
    themeBelow: Boolean = !Tool.isWide || Tool.hasLargeText,
    fills: Boolean = true,
) = StyleTrack(
    label = label,
    styles = styles.map { style -> TrackStyle(style.name, style.themes.map { it.name }, style.themes.indexOf(look.theme(style))) },
    chosen = chosen,
    onChoose = onChoose,
    onTheme = { look.onTheme(styles[chosen].id, styles[chosen].themes[it].id) },
    themeBelow = themeBelow,
    fills = fills,
    modifier = modifier,
)

/**
 * The playground's own bar: the page's [title], under its [eyebrow], or the way back to [backTo]; the mode; below them the styles, the
 * chosen one with its theme. A sample screen has the [BubbleControls] in its place.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlaygroundTopBar(
    title: String?,
    look: PlaygroundLook,
    onBack: (() -> Unit)?,
    eyebrow: String? = null,
    backTo: String = "Back",
) {
    val margin = Tool.margin
    Column(Modifier.background(Tool.colors.page).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))) {
        FlowRow(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = margin - TOOL_BUTTON_PAD),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.Center,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            ToolRow(gap = 4.dp) {
                onBack?.let { ToolButton(backTo, it, glyph = DSGlyph.chevronLeft, color = Tool.colors.muted, contentDescription = "Back") }
                Column(Modifier.padding(horizontal = TOOL_BUTTON_PAD)) {
                    eyebrow?.let { ToolText(it, style = ToolType.caption, color = Tool.colors.muted) }
                    title?.let { ToolText(it, style = Tool.pageTitle, isHeading = true) }
                }
            }
            ModeButton(look)
        }
        StyleControl(
            look = look,
            fills = !Tool.isWide,
            modifier =
                Modifier
                    .padding(
                        horizontal = margin,
                    ).padding(top = 2.dp, bottom = 12.dp)
                    .then(if (Tool.isWide) Modifier else Modifier.fillMaxWidth()),
        )
        ToolLine()
    }
}

@Composable
private fun ModeButton(
    look: PlaygroundLook,
    modifier: Modifier = Modifier,
) = ToolButton(
    if (look.dark) "Dark" else "Light",
    { look.onDark(!look.dark) },
    modifier,
    glyph = if (look.dark) DSGlyph.moon else DSGlyph.sun,
)

/** The library's styles on a track. */
@Composable
private fun StyleControl(
    look: PlaygroundLook,
    fills: Boolean,
    modifier: Modifier = Modifier,
    themeBelow: Boolean = !Tool.isWide || Tool.hasLargeText,
) {
    val styles = look.library.styles
    LookTrack(
        label = "Style",
        look = look,
        styles = styles,
        chosen = styles.indexOfFirst { it.id == look.style.id },
        onChoose = { look.onStyle(styles[it].id) },
        themeBelow = themeBelow,
        fills = fills,
        modifier = modifier,
    )
}

/** What the bubble of a sample screen opens: the screen's [name], the way back, the style with its theme, the mode and Reset. */
@Composable
internal fun ColumnScope.BubbleControls(
    name: String,
    look: PlaygroundLook,
    onBack: () -> Unit,
    onReset: () -> Unit,
) {
    val row = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ToolText(name, Modifier.padding(horizontal = TOOL_BUTTON_PAD, vertical = 8.dp), ToolType.heading, isHeading = true, maxLines = 1)
    ToolButton(PlaygroundArea.Screens.title, onBack, row, DSGlyph.chevronLeft, contentDescription = "Back to the playground")
    StyleControl(look, fills = true, Modifier.fillMaxWidth().padding(vertical = 4.dp), themeBelow = true)
    ModeButton(look, row)
    ToolButton("Reset", onReset, row, DSGlyph.refresh)
}

@Composable
internal fun AreaBar(
    current: PlaygroundArea,
    onArea: (PlaygroundArea) -> Unit,
) {
    val colors = Tool.colors
    Column(Modifier.background(colors.page).windowInsetsPadding(WindowInsets.navigationBars)) {
        ToolLine()
        // With the largest text the bar scrolls, and the current area is in view.
        Spread("Areas", Modifier.fillMaxWidth(), even = true) {
            PlaygroundArea.entries.forEach { area ->
                val isCurrent = area == current
                Column(
                    Modifier
                        .comesIntoView(isCurrent)
                        .toolControl(
                            { onArea(area) },
                            role = Role.Tab,
                            inside = true,
                            semantics = Modifier.semantics { selected = isCurrent },
                        ).heightIn(min = 56.dp)
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                    Alignment.CenterHorizontally,
                ) {
                    val color = if (isCurrent) colors.text else colors.muted
                    ToolGlyph(area.glyph, size = 18.dp, color = color)
                    ToolText(area.title, style = if (isCurrent) ToolType.label else ToolType.caption, color = color, maxLines = 1)
                }
            }
        }
    }
}

private val PlaygroundArea.glyph: DSGlyph
    get() =
        when (this) {
            PlaygroundArea.Foundations -> DSGlyph.palette
            PlaygroundArea.Components -> DSGlyph.grid
            PlaygroundArea.Screens -> DSGlyph.image
            PlaygroundArea.Compare -> DSGlyph.sliders
        }

/** The name of a group in a list. */
@Composable
internal fun GroupLabel(title: String) =
    ToolText(title, Modifier.toolSides().padding(top = 24.dp, bottom = 4.dp), ToolType.label, Tool.colors.faint, isHeading = true)

/** A row that opens a page, with a line under it. A row of a choice is marked while it [isChosen], and can end with a [count]. */
@Composable
internal fun LinkRow(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    tag: String? = null,
    count: Int? = null,
    isChosen: Boolean = false,
    spoken: String = title,
    onClick: () -> Unit,
) {
    val margin = Tool.margin
    val colors = Tool.colors
    val ground = if (isChosen) colors.fill else Color.Transparent
    val says = Modifier.semantics { if (isChosen) selected = true }.saysInstead(title, spoken)
    Column(modifier.toolControl(onClick, radius = 0.dp, inside = true, ground = ground, semantics = says).padding(horizontal = margin)) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 10.dp),
            Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            ToolRow(gap = 8.dp) {
                ToolText(
                    title,
                    Modifier.weight(1f, fill = count != null),
                    if (summary == null &&
                        !isChosen
                    ) {
                        ToolType.ui
                    } else {
                        ToolType.strong
                    },
                )
                count?.let { ToolText("$it", color = colors.faint) }
                tag?.let {
                    val shape = RoundedCornerShape(4.dp)
                    ToolText(it, Modifier.toolEdge(shape).padding(horizontal = 6.dp, vertical = 1.dp), ToolType.caption, Tool.colors.muted)
                }
            }
            summary?.let { ToolText(it, style = ToolType.caption, color = Tool.colors.muted) }
        }
        ToolLine()
    }
}

/** A name on the left and its value on the right, with a line under them. */
@Composable
internal fun Fact(
    name: String,
    value: String,
    note: String? = null,
    /** A line under both. */
    below: String? = null,
    leading: @Composable () -> Unit = {},
) = Column(Modifier.toolSides()) {
    ToolRow(Modifier.fillMaxWidth().padding(vertical = 10.dp), gap = 12.dp) {
        ToolText(name, Modifier.weight(1f), ToolType.code, Tool.colors.muted)
        ToolRow(Modifier.weight(1.4f), gap = 8.dp) {
            leading()
            Column {
                ToolText(value, style = ToolType.code)
                note?.let { ToolText(it, style = ToolType.caption, color = Tool.colors.muted) }
            }
        }
    }
    below?.let { ToolText(it, Modifier.padding(bottom = 10.dp), ToolType.caption, Tool.colors.muted) }
    ToolLine()
}
