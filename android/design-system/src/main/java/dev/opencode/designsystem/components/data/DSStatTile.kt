package dev.opencode.designsystem.components.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

enum class DSStatTileTrend { none, up, down }

/**
 * One number with its label, as wide as its parent allows. [delta] is the change, shown with an arrow when there is a [trend].
 *
 * [deltaAccessibilityLabel] is the change in words, such as "Up 12%", for a screen reader, which does not see the arrow.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DSStatTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    trend: DSStatTileTrend = DSStatTileTrend.none,
    delta: String? = null,
    deltaAccessibilityLabel: String? = null,
) {
    val style = DSTheme.component("statTile")
    DSContainer(
        fill = dsFill("surface", stroke = style.stroke("stroke")),
        shape = style.shape("radius"),
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        elevation = style.elevation("elevation"),
    ) {
        Column(Modifier.padding(style.space("pad")), verticalArrangement = Arrangement.spacedBy(DSTheme.space.xs)) {
            DSLabel(label, style.text("labelText"), color = DSTheme.colors.textMuted)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
                verticalArrangement = Arrangement.spacedBy(DSTheme.space.xs),
            ) {
                // A Grid asks how high the tile will be, and the row answers from its parts' narrowest widths. These do not
                // break before the row does.
                val whole = Modifier.alignByBaseline().width(IntrinsicSize.Max)
                DSLabel(value, style.text("valueText").tabular(), whole)
                if (trend != DSStatTileTrend.none && delta != null) {
                    Delta(trend == DSStatTileTrend.up, delta, deltaAccessibilityLabel, whole)
                }
            }
        }
    }
}

@Composable
private fun Delta(
    up: Boolean,
    text: String,
    accessibilityLabel: String?,
    modifier: Modifier,
) {
    val color = if (up) DSTheme.colors.success else DSTheme.colors.danger
    val label = accessibilityLabel?.let { Modifier.clearAndSetSemantics { contentDescription = it } } ?: Modifier
    Row(modifier.then(label), verticalAlignment = Alignment.CenterVertically) {
        DSGlyphMark(if (up) DSGlyph.chevronUp else DSGlyph.chevronDown, DSTheme.size.iconSm, color = color)
        DSLabel(text, DSTheme.type.labelSmall.tabular(), color = color)
    }
}
