package dev.opencode.designsystem.components.data

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.draw.overPicture
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTagLook
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme

enum class DSTagTone { neutral, accent, success, warning, danger, info }

/** A short label that names a category or state. */
@Composable
fun DSTag(
    label: String,
    modifier: Modifier = Modifier,
    tone: DSTagTone = DSTagTone.neutral,
    leadingIcon: DSGlyph? = null,
    look: DSTagLook? = null,
) {
    val style = DSTheme.component("tag", look)
    val fill = style.tagFill(tone)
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

/** A tag that is only an [icon], as tall and as wide as a tag with text is tall. [accessibilityLabel] says what it means. */
@Composable
fun DSTag(
    icon: DSGlyph,
    accessibilityLabel: String,
    modifier: Modifier = Modifier,
    tone: DSTagTone = DSTagTone.neutral,
    look: DSTagLook? = null,
) {
    val style = DSTheme.component("tag", look)
    val line = style.text("text").lineHeight()
    DSContainer(
        fill = style.tagFill(tone),
        shape = style.shape("radius"),
        modifier =
            modifier.semantics {
                contentDescription = accessibilityLabel
                role = Role.Image
            },
    ) {
        Box(Modifier.size(line + DSTheme.space.xxs * 2), contentAlignment = Alignment.Center) { DSGlyphMark(icon, line) }
    }
}

@Composable
private fun DSComponentStyle.tagFill(tone: DSTagTone): DSFill = dsFill(option("fill"), DSTone.of(tone.name), stroke("stroke")).overPicture()
