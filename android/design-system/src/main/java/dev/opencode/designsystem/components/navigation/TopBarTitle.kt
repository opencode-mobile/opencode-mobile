package dev.opencode.designsystem.components.navigation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.directionOfLayout
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import dev.opencode.designsystem.theme.LocalDSStrongTitles
import dev.opencode.designsystem.theme.dsShape

/** What stands round the words of a bar's title and subtitle, and what is heard in their place. */
@Immutable
internal class TitleSlots(
    val action: (() -> Unit)?,
    val leading: (@Composable RowScope.() -> Unit)?,
    val trailing: (@Composable RowScope.() -> Unit)?,
    val spoken: String?,
    val isHeading: Boolean = true,
    /** Whether what [action] opens is open. Null where the caller does not say. */
    val open: Boolean? = null,
) {
    /** One sentence for all of the block, unless the title is a button: that one then says it, and the rest is silent. */
    fun heard(block: Modifier): Modifier =
        if (spoken == null || action != null) {
            block
        } else {
            block.clearAndSetSemantics {
                contentDescription = spoken
                if (isHeading) heading()
            }
        }

    companion object {
        val none = TitleSlots(null, null, null, null)
    }
}

/** The block of the title where the style or the caller gives it a place of its own: [start] further in, with [modifier] round it. */
@Composable
internal fun TitlePlace(
    start: Dp,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    if (start <= 0.dp && modifier === Modifier) {
        content()
    } else {
        Box(Modifier.padding(start = start).then(modifier), contentAlignment = Alignment.CenterStart) { content() }
    }
}

/** Words that a bar cuts are drawn as they are given. Where the bar makes room for them, a number stays with its unit. */
@Composable
internal fun cutDirection(): TextDirection =
    if (DSTheme.component("topBar").option("overflow") == "cut") directionOfLayout() else TextDirection.Unspecified

/** The title, which with an action is a button with a mark after its words. */
@Composable
internal fun TitleTarget(
    slots: TitleSlots,
    words: @Composable () -> Unit,
) {
    val action = slots.action
    if (action == null) {
        words()
        return
    }
    val style = DSTheme.component("topBar")
    val wide = style.option("titleTarget") == "row"
    val gap = DSTheme.space.xs
    // It is still the title of the page, and no word on a button.
    val strong = LocalDSStrongTitles.current
    val ink = LocalDSContentColor.current
    val said =
        slots.spoken?.let { sentence ->
            Modifier.semantics {
                contentDescription = sentence
                if (slots.isHeading) heading()
            }
        } ?: Modifier
    val turn = animateFloatAsState(if (slots.open == true) 180f else 0f, DSTheme.motion.standardSpec(), label = "titleMark")
    DSPressable(
        onClick = action,
        fill = dsFill("ghost"),
        shape = dsShape(DSTheme.shape.sm),
        modifier = said.saysOpen(slots.open, action),
        press = rememberDSPress(),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = (if (wide) Modifier.fillMaxWidth() else Modifier).padding(end = gap),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val silent = if (slots.spoken == null) Modifier else Modifier.clearAndSetSemantics {}
            CompositionLocalProvider(LocalDSStrongTitles provides strong, LocalDSContentColor provides ink) {
                Box(Modifier.weight(1f, fill = false).then(silent)) { words() }
            }
            DSGlyphMark(
                DSGlyph.chevronDown,
                style.sizeBetween("titleMark") ?: DSTheme.size.iconSm,
                Modifier.graphicsLayer { rotationZ = turn.value },
                DSTheme.colors.textMuted,
            )
        }
    }
}

/** Has a screen reader say whether what [act] opens is open, in the words of the platform. */
private fun Modifier.saysOpen(
    open: Boolean?,
    act: () -> Unit,
): Modifier =
    if (open == null) {
        this
    } else {
        semantics {
            val does = {
                act()
                true
            }
            if (open) collapse(action = does) else expand(action = does)
        }
    }

/**
 * The subtitle with its slots, or the slot after it alone. [words] draws the subtitle with the modifier it is given. Which of the words
 * and the last slot stays whole in a short line is the style's `subtitleKeeps`.
 */
@Composable
internal fun SubtitleLine(
    subtitle: String?,
    slots: TitleSlots,
    modifier: Modifier,
    words: @Composable (Modifier) -> Unit,
) {
    if (slots.leading == null && slots.trailing == null) {
        words(modifier)
        return
    }
    val style = DSTheme.component("topBar")
    val silent = if (slots.spoken != null && slots.action != null) Modifier.clearAndSetSemantics {} else Modifier
    val keepsWords = style.option("subtitleKeeps") == "words"
    val most = style.sizeBetween("subtitleWidth") ?: Dp.Unspecified
    if (subtitle == null && slots.trailing == null) return
    Row(
        modifier = modifier.then(silent),
        horizontalArrangement = Arrangement.spacedBy(style.sizeBetween("subtitleGap") ?: DSTheme.space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (subtitle != null) {
            slots.leading?.invoke(this)
            val share = if (keepsWords) Modifier else Modifier.weight(1f, fill = false)
            words(share.then(if (slots.trailing == null) Modifier else Modifier.widthIn(max = most)))
        }
        if (keepsWords && slots.trailing != null) {
            Row(
                modifier = Modifier.weight(1f, fill = false),
                horizontalArrangement = Arrangement.spacedBy(style.sizeBetween("subtitleGap") ?: DSTheme.space.xs),
                verticalAlignment = Alignment.CenterVertically,
                content = slots.trailing,
            )
        } else {
            slots.trailing?.invoke(this)
        }
    }
}

/**
 * The row of a bar with `overflow: cut`: all on one line, and the title takes what the two sides leave. [gap] is the room that the actions
 * keep towards a title, which is theirs when there is none left for it.
 */
@Composable
internal fun CutRow(
    centered: Boolean,
    minHeight: Dp,
    fixed: Boolean,
    titleFills: Boolean,
    gap: Dp,
    leading: @Composable () -> Unit,
    title: @Composable () -> Unit,
    actions: @Composable () -> Unit,
) = Layout(
    content = {
        Box { leading() }
        Box(propagateMinConstraints = true) { title() }
        Box { actions() }
    },
    measurePolicy = CutRowPolicy(centered, minHeight, fixed, titleFills, gap),
)

/** Equal to another with the same values, so that a bar that is composed again and has not changed is not measured again. */
internal data class CutRowPolicy(
    val centered: Boolean,
    val minHeight: Dp,
    val fixed: Boolean,
    val titleFills: Boolean,
    val gap: Dp,
) : MeasurePolicy {
    override fun MeasureScope.measure(
        measurables: List<Measurable>,
        constraints: Constraints,
    ): MeasureResult {
        val (leading, title, actions) = measurables
        val bounded = constraints.hasBoundedWidth
        val start = leading.measure(Constraints(maxWidth = constraints.maxWidth))
        val forActions = if (bounded) (constraints.maxWidth - start.width + gap.roundToPx()).coerceAtLeast(0) else Constraints.Infinity
        val end = actions.measure(Constraints(maxWidth = forActions))
        val room = if (bounded) (constraints.maxWidth - start.width - end.width).coerceAtLeast(0) else Constraints.Infinity
        val middle = title.measure(Constraints(minWidth = if (titleFills && bounded) room else 0, maxWidth = room))
        val width = if (bounded) constraints.maxWidth else start.width + middle.width + end.width
        val least = minHeight.roundToPx()
        val height = if (fixed) least else maxOf(least, start.height, middle.height, end.height)
        val last = (width - end.width - middle.width).coerceAtLeast(start.width)
        val at = if (centered) ((width - middle.width) / 2).coerceIn(start.width, last) else start.width
        return layout(width, height) {
            start.placeRelative(0, Alignment.CenterVertically.align(start.height, height))
            middle.placeRelative(at, Alignment.CenterVertically.align(middle.height, height))
            end.placeRelative(width - end.width, Alignment.CenterVertically.align(end.height, height))
        }
    }
}
