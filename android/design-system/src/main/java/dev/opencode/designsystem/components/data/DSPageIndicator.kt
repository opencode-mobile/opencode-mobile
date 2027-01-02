package dev.opencode.designsystem.components.data

import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.theme.DSTheme

/**
 * Shows which page of a few is current. [current] counts from 1.
 *
 * [accessibilityLabel] says the position in words, such as "Page 2 of 5"; without it a screen reader says "2 / 5".
 */
@Composable
fun DSPageIndicator(
    count: Int,
    current: Int,
    modifier: Modifier = Modifier,
    accessibilityLabel: String? = null,
) {
    val style = DSTheme.component("pageIndicator")
    val space = DSTheme.space
    val colors = DSTheme.colors
    val on = if (style.option("color") == "accent") colors.accentText else colors.text
    val marks = style.option("shape")
    val page = localNumber(current)
    val pages = localNumber(count)
    val described = accessibilityLabel ?: "$page / $pages"
    val gap =
        when (marks) {
            "dot" -> space.sm
            "pill" -> style.sizeBetween("gap") ?: space.sm
            else -> space.xs
        }
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = described },
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (marks == "number") {
            val type = DSTheme.type.label.tabular()
            DSLabel(page, type, color = on)
            DSLabel("/", type, color = colors.textMuted)
            DSLabel(pages, type, color = colors.textMuted)
        } else if (marks == "pill") {
            val dot = style.sizeBetween("dot") ?: space.sm
            val wide = style.sizeBetween("wide") ?: space.xl
            repeat(count) { index ->
                val isCurrent = index + 1 == current
                val moving = style.move("mark", DSTheme.motion.standardSpec<Dp>(), Dp.VisibilityThreshold)
                val width by animateDpAsState(if (isCurrent) wide else dot, moving, label = "page")
                // Cut out and not filled as a shape, which smooths the edge of so small a mark another way.
                Spacer(Modifier.size(width, dot).clip(style.shape("radius")).background(if (isCurrent) on else colors.textDisabled))
            }
        } else {
            val mark = if (marks == "bar") Modifier.size(space.xl, BAR) else Modifier.size(space.sm)
            repeat(count) { index ->
                Spacer(mark.background(if (index + 1 == current) on else colors.textDisabled, style.shape("radius")))
            }
        }
    }
}

/** The spec's `slim` track. */
private val BAR = 4.dp
