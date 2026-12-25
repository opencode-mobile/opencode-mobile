package dev.opencode.designsystem.components.actions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor

enum class DSActionTileLayout { stacked, inline }

/** A tile with an icon and a label, used in grids of actions. It takes its parent's width. */
@Composable
fun DSActionTile(
    glyph: DSGlyph,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    layout: DSActionTileLayout = DSActionTileLayout.stacked,
    caption: String? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
) {
    val style = DSTheme.component("actionTile")
    val stroke = style.stroke("stroke")
    val fill =
        if (selected) {
            dsFill("tonal", DSTone.accent, stroke).copy(border = DSTheme.colors.accentText)
        } else {
            dsFill(style.option("fill"), DSTone.neutral, stroke)
        }
    DSPressable(
        onClick = onClick,
        fill = fill,
        shape = style.shape("radius"),
        modifier = modifier.fillMaxWidth().then(if (selected) Modifier.semantics { this.selected = true } else Modifier),
        elevation = style.elevation("elevation"),
        press = rememberDSPress(enabled),
        contentAlignment = Alignment.CenterStart,
    ) {
        val inside = Modifier.fillMaxWidth().padding(DSTheme.space.md)
        val gap = Arrangement.spacedBy(DSTheme.space.md)
        when (layout) {
            DSActionTileLayout.stacked ->
                Column(
                    modifier = Modifier.defaultMinSize(minHeight = DSTheme.size.row * STACKED_ROWS).then(inside),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(Modifier.fillMaxWidth().padding(bottom = DSTheme.space.md)) {
                        DSGlyphMark(glyph, DSTheme.size.iconLg)
                        Spacer(Modifier.weight(1f))
                        if (selected) SelectedMark()
                    }
                    Words(label, caption, selected)
                }
            DSActionTileLayout.inline ->
                Row(inside, horizontalArrangement = gap, verticalAlignment = Alignment.CenterVertically) {
                    DSGlyphMark(glyph, DSTheme.size.iconLg)
                    Words(label, caption, selected, Modifier.weight(1f))
                    if (selected) SelectedMark()
                }
        }
    }
}

@Composable
private fun SelectedMark() = DSGlyphMark(DSGlyph.check, DSTheme.size.iconSm)

@Composable
private fun Words(
    label: String,
    caption: String?,
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(DSTheme.space.xxs)) {
        DSLabel(label, DSTheme.type.label)
        caption?.let {
            DSLabel(it, DSTheme.type.caption, color = if (selected) LocalDSContentColor.current else DSTheme.colors.textMuted)
        }
    }
}

/** A stacked tile is at least two rows high. */
private const val STACKED_ROWS = 2
