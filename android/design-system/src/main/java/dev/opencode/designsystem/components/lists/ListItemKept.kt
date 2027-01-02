package dev.opencode.designsystem.components.lists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.directionOfLayout
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSTheme

/** How many lines the title and the subtitle of a row have at most: [kept] ones at every text size, and [whole] ones without an end. */
@Immutable
internal data class RowLines(
    val title: Int,
    val subtitle: Int,
    val kept: Boolean = false,
    val whole: Boolean = false,
)

/**
 * The lines of a row that is given [title] or [subtitle] lines: those, and one where only the other is given. Otherwise all where it
 * [showsWhole] its words, or one for the title and one for the subtitle, two in a [tall] row.
 */
internal fun rowLines(
    title: Int?,
    subtitle: Int?,
    showsWhole: Boolean,
    tall: Boolean,
): RowLines =
    when {
        title != null || subtitle != null -> RowLines(title ?: 1, subtitle ?: 1, kept = true)
        showsWhole -> RowLines(Int.MAX_VALUE, Int.MAX_VALUE, whole = true)
        else -> RowLines(1, if (tall) 2 else 1)
    }

/**
 * The parts of a row that keeps its shape. None of them ever gives way to a long word, so a plain row can hold them and nobody has to ask
 * how wide the words are: a list measures each of its rows once.
 */
@Composable
internal fun KeptRow(
    modifier: Modifier,
    onTop: Boolean,
    /** Words beside a control stand on its middle, also in a row whose parts start at the top. */
    wordsInMiddle: Boolean,
    before: @Composable () -> Unit,
    end: @Composable RowScope.() -> Unit,
    words: @Composable (Modifier) -> Unit,
) = Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(DSTheme.space.md),
    verticalAlignment = if (onTop) Alignment.Top else Alignment.CenterVertically,
) {
    before()
    words(Modifier.weight(1f).then(if (wordsInMiddle) Modifier.align(Alignment.CenterVertically) else Modifier))
    end()
}

/** What the app gave a hooked row to stand at its end. In a row whose parts start at the top a control stands in the middle. */
@Composable
internal fun RowScope.HookedEnd(
    inMiddle: Boolean,
    content: @Composable () -> Unit,
) {
    if (!inMiddle) {
        content()
        return
    }
    Row(
        modifier = Modifier.align(Alignment.CenterVertically),
        horizontalArrangement = Arrangement.spacedBy(DSTheme.space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/** Words of a row that keeps its lines. They are cut as they are given, with no number moved to its unit or held together with it. */
@Composable
internal fun KeptLabel(
    text: String,
    type: DSTypeRole,
    color: Color,
    maxLines: Int,
    modifier: Modifier = Modifier,
    /** An address, which reads left to right also where the row does not. */
    leftToRight: Boolean = false,
) = DSLabel(
    text = text,
    type = type,
    modifier = modifier,
    color = color,
    // A label without any limit holds its numbers together.
    maxLines = maxLines.coerceAtMost(Int.MAX_VALUE - 1),
    align = if (leftToRight) startOfLayout() else TextAlign.Unspecified,
    direction = if (leftToRight) TextDirection.Ltr else directionOfLayout(),
)

@Composable
private fun startOfLayout(): TextAlign = if (LocalLayoutDirection.current == LayoutDirection.Rtl) TextAlign.Right else TextAlign.Left
