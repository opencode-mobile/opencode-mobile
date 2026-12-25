package dev.opencode.designsystem.components.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

enum class DSTagTone { neutral, accent, success, warning, danger, info }

/** A short label that names a category or state. */
@Composable
fun DSTag(
    label: String,
    modifier: Modifier = Modifier,
    tone: DSTagTone = DSTagTone.neutral,
    leadingIcon: DSGlyph? = null,
) {
    val style = DSTheme.component("tag")
    val fill = dsFill(style.option("fill"), DSTone.of(tone.name), style.stroke("stroke"))
    val type = style.text("text")
    DSContainer(fill, style.shape("radius"), modifier) {
        Row(
            modifier =
                Modifier
                    .dsNaturalWidth()
                    .padding(fill.borderWidth)
                    .padding(horizontal = DSTheme.space.sm, vertical = DSTheme.space.xxs),
            horizontalArrangement = Arrangement.spacedBy(DSTheme.space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // One line high, so a tag is the same height with and without it.
            leadingIcon?.let { DSGlyphMark(it, type.lineHeight()) }
            DSLabel(label, type, Modifier.weight(1f, fill = false))
        }
    }
}
