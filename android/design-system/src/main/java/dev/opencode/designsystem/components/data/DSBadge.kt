package dev.opencode.designsystem.components.data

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
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.theme.DSTheme

enum class DSBadgeKind { dot, count }

enum class DSBadgeTone { danger, accent, neutral, info }

/**
 * A count or a dot that marks something new. A [count] over 99 shows as 99+.
 *
 * [accessibilityLabel] is what a screen reader says instead of the number. A dot without one is decoration.
 */
@Composable
fun DSBadge(
    modifier: Modifier = Modifier,
    kind: DSBadgeKind = DSBadgeKind.dot,
    tone: DSBadgeTone = DSBadgeTone.danger,
    count: Int = 0,
    accessibilityLabel: String? = null,
) {
    val style = DSTheme.component("badge")
    val fill = dsFill("solid", DSTone.of(tone.name), style.stroke("stroke"))
    val space = DSTheme.space
    val label = accessibilityLabel?.let { Modifier.clearAndSetSemantics { contentDescription = it } } ?: Modifier
    DSContainer(
        fill = fill,
        shape = style.shape("radius"),
        modifier = modifier.then(label),
        contentAlignment = Alignment.Center,
    ) {
        when (kind) {
            // The border goes around the dot, so the dot keeps its size.
            DSBadgeKind.dot -> Spacer(Modifier.padding(fill.borderWidth).size(space.sm))
            DSBadgeKind.count -> {
                val type = style.text("text").tabular()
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

private const val MOST = 99
