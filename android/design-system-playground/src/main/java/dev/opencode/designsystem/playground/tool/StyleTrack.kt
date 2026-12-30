package dev.opencode.designsystem.playground.tool

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.spec.DSGlyph

/** One style on a track, with the names of its [themes] and which one it is shown in. */
internal class TrackStyle(
    val name: String,
    val themes: List<String>,
    val theme: Int,
)

/**
 * The styles on one track, the chosen one a raised pill. Its theme belongs to it: by name inside the pill, or, with [themeBelow],
 * in a second row on the same track. A style with one theme shows its name only.
 */
@Composable
internal fun StyleTrack(
    label: String,
    styles: List<TrackStyle>,
    chosen: Int,
    onChoose: (Int) -> Unit,
    onTheme: (Int) -> Unit,
    themeBelow: Boolean,
    modifier: Modifier = Modifier,
    fills: Boolean = true,
) {
    val style = styles[chosen]
    Column(modifier.background(Tool.colors.fill, RoundedCornerShape(ToolRadius.track)).padding(3.dp)) {
        Spread(label, if (fills) Modifier.fillMaxWidth() else Modifier) {
            styles.forEachIndexed { index, each ->
                val isChosen = index == chosen
                if (isChosen && !themeBelow && each.themes.size > 1) {
                    ToolMenuAnchor("${each.name} theme", each.themes, each.theme, onTheme) { open ->
                        Pill(each.name, true, open, themed = each.themes[each.theme])
                    }
                } else {
                    Pill(each.name, isChosen, { onChoose(index) })
                }
            }
        }
        if (themeBelow && style.themes.size > 1) ThemeRow(style, onTheme)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeRow(
    style: TrackStyle,
    onTheme: (Int) -> Unit,
) = FlowRow(
    Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    itemVerticalAlignment = Alignment.CenterVertically,
) {
    ToolText("${style.name} theme", Modifier.padding(horizontal = 10.dp, vertical = 6.dp), color = Tool.colors.muted)
    ToolMenu("${style.name} theme", style.themes, style.theme, onTheme, Modifier.padding(end = 2.dp))
}

@Composable
private fun Pill(
    name: String,
    isChosen: Boolean,
    onClick: () -> Unit,
    themed: String? = null,
) {
    val colors = Tool.colors
    val shape = RoundedCornerShape(ToolRadius.control)
    Row(
        Modifier
            .comesIntoView(isChosen)
            .then(if (isChosen) Modifier.shadow(1.dp, shape) else Modifier)
            .toolControl(
                onClick,
                role = if (themed == null) Role.RadioButton else Role.DropdownList,
                inside = true,
                ground = if (isChosen) colors.raised else Color.Transparent,
                semantics = Modifier.semantics(mergeDescendants = true) { selected = isChosen },
            ).heightIn(min = 32.dp)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
    ) {
        ToolText(
            name,
            style = if (isChosen) ToolType.strong else ToolType.ui,
            color = if (isChosen) colors.text else colors.muted,
            maxLines = 1,
        )
        if (themed != null) {
            ToolText("·", color = colors.faint)
            ToolText(themed, Modifier.widthIn(max = 160.dp), color = colors.muted, maxLines = 1)
            ToolGlyph(DSGlyph.chevronDown, size = 12.dp)
        }
    }
}

/** Scrolls what this is in to it once it [isChosen]. */
@Composable
internal fun Modifier.comesIntoView(isChosen: Boolean): Modifier {
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(isChosen) { if (isChosen) view.bringIntoView() }
    return bringIntoViewRequester(view)
}

/** Fills its width with parts that share what their words leave, or scrolls sideways when they need more. */
@Composable
internal fun Spread(
    label: String,
    modifier: Modifier = Modifier,
    even: Boolean = false,
    content: @Composable () -> Unit,
) = Layout(
    content = content,
    modifier =
        modifier
            .clip(RoundedCornerShape(ToolRadius.control))
            .horizontalScroll(rememberScrollState())
            .selectableGroup()
            .semantics { contentDescription = label },
) { parts, constraints ->
    val words = parts.map { it.maxIntrinsicWidth(Constraints.Infinity) }
    // As wide as each other where that is wide enough for all.
    val equal = constraints.minWidth / parts.size
    val own = if (even && words.all { it <= equal }) parts.map { equal } else words
    val extra = (constraints.minWidth - own.sum()).coerceAtLeast(0)
    val placed =
        parts
            .mapIndexed { index, part ->
                // The first ones take what does not divide evenly.
                val share = extra / parts.size + if (index < extra % parts.size) 1 else 0
                own[index] + share
            }.let { widths ->
                val high = parts.indices.maxOf { parts[it].minIntrinsicHeight(widths[it]) }
                parts.mapIndexed { index, part -> part.measure(Constraints.fixed(widths[index], high)) }
            }
    layout(placed.sumOf { it.width }, placed.maxOf { it.height }) {
        var x = 0
        placed.forEach {
            it.placeRelative(x, 0)
            x += it.width
        }
    }
}
