package dev.opencode.designsystem.components.data

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFixedSize
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSBadgeKind { dot, count, glyph }

enum class DSBadgeTone { danger, accent, neutral, info }

/**
 * A count, a dot or a [glyph] that marks something new. A [count] over 99 shows as 99+.
 *
 * [accessibilityLabel] is what a screen reader says instead of the number. A dot and a glyph without one are decoration, and so is a
 * count on the corner of an Avatar, a Media Tile or an Icon Button.
 */
@Composable
fun DSBadge(
    modifier: Modifier = Modifier,
    kind: DSBadgeKind = DSBadgeKind.dot,
    tone: DSBadgeTone = DSBadgeTone.danger,
    count: Int = 0,
    accessibilityLabel: String? = null,
    glyph: DSGlyph = DSGlyph.plus,
) {
    val style = DSTheme.component("badge")
    val fill = dsFill("solid", DSTone.of(tone.name), style.stroke("stroke"))
    val space = DSTheme.space
    val onCorner = LocalDSCornerRoom.current != null
    val label =
        if (accessibilityLabel == null && !onCorner) {
            Modifier
        } else {
            Modifier.clearAndSetSemantics { accessibilityLabel?.let { contentDescription = it } }
        }
    DSContainer(
        fill = fill,
        shape = if (kind == DSBadgeKind.glyph) dsShape(DSTheme.shape.full) else style.shape("radius"),
        modifier = modifier.then(label),
        contentAlignment = Alignment.Center,
    ) {
        when (kind) {
            // The border goes around the dot, so the dot keeps its size.
            DSBadgeKind.dot -> Spacer(Modifier.padding(fill.borderWidth).size(space.sm))
            // It does not grow with the text.
            DSBadgeKind.glyph ->
                Box(Modifier.size(DSTheme.size.iconSm + space.xxs * 2), contentAlignment = Alignment.Center) {
                    DSGlyphMark(glyph, DSFixedSize.glyph)
                }
            DSBadgeKind.count -> {
                val type = style.text("text").tabular()
                CornerText(type, (space.xxs + fill.borderWidth) * 2) {
                    DSLabel(
                        text = if (count > MOST) "${localNumber(MOST)}+" else localNumber(count),
                        type = type,
                        modifier =
                            Modifier
                                .padding(fill.borderWidth)
                                .padding(horizontal = space.xs, vertical = space.xxs)
                                // At least as wide as it is high, so one digit sits in a circle.
                                .widthIn(min = type.lineHeight() + space.xxs * 2 - space.xs * 2),
                        maxLines = 1,
                        align = TextAlign.Center,
                        direction = TextDirection.Ltr,
                    )
                }
            }
        }
    }
}

private const val MOST = 99
