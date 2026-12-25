package dev.opencode.designsystem.components.feedback

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor

// Parts the messages of this group share.

/** The glyph a message shows when the caller names none. */
internal fun DSTone.messageGlyph(): DSGlyph =
    when (this) {
        DSTone.success -> DSGlyph.success
        DSTone.warning -> DSGlyph.warning
        DSTone.danger -> DSGlyph.error
        DSTone.info -> DSGlyph.info
        else -> DSGlyph.bell
    }

/** Screen readers speak the message when it appears; a danger one interrupts. */
internal fun SemanticsPropertyReceiver.announce(tone: DSTone) {
    liveRegion = if (tone == DSTone.danger) LiveRegionMode.Assertive else LiveRegionMode.Polite
}

/** A compact, see-through close button in the message's own content colour, which `DSIconButton` cannot take. */
@Composable
internal fun DismissButton(
    accessibilityLabel: String,
    onClick: () -> Unit,
) {
    val style = DSTheme.component("iconButton")
    val inset = DSTheme.space.sm
    DSPressable(
        onClick = onClick,
        fill = dsFill("ghost").copy(content = LocalDSContentColor.current),
        shape = style.shape("radius"),
        modifier = Modifier.outset(vertical = inset, end = inset).semantics { contentDescription = accessibilityLabel },
    ) {
        Box(Modifier.size(style.size("sizeCompact")), contentAlignment = Alignment.Center) {
            DSGlyphMark(DSGlyph.close, DSTheme.size.iconSm)
        }
    }
}

/** A compact text button drawn with [fill], for a message whose colours `DSButton` does not know. */
@Composable
internal fun MessageButton(
    label: String,
    onClick: () -> Unit,
    fill: DSFill,
    padX: Dp,
    modifier: Modifier = Modifier,
) {
    val style = DSTheme.component("button")
    DSPressable(onClick = onClick, fill = fill, shape = style.shape("radius"), modifier = modifier) {
        Box(
            modifier =
                Modifier
                    .defaultMinSize(minHeight = style.size("heightCompact"))
                    .padding(horizontal = padX, vertical = DSTheme.space.xs),
            contentAlignment = Alignment.Center,
        ) {
            DSLabel(label, style.text("text"), underline = fill.underline, maxLines = 1)
        }
    }
}

/** Lets the content reach over the parent's padding by these lengths, as a negative margin would. */
internal fun Modifier.outset(
    start: Dp = 0.dp,
    end: Dp = 0.dp,
    vertical: Dp = 0.dp,
): Modifier =
    layout { measurable, constraints ->
        val across = (start + end).roundToPx()
        val down = (vertical * 2).roundToPx()
        val placeable = measurable.measure(constraints.offset(across, down))
        val width = (placeable.width - across).coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = (placeable.height - down).coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(width, height) { placeable.placeRelative(-start.roundToPx(), -vertical.roundToPx()) }
    }

/** Takes only [height] in the layout when the content is no taller than its touch target, which then overlaps. */
@Composable
internal fun Modifier.overlapTouch(height: Dp): Modifier {
    val touch = DSTheme.size.touch
    return layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
        val taken = if (placeable.height > touch.roundToPx()) placeable.height else minOf(height.roundToPx(), placeable.height)
        layout(placeable.width, taken) { placeable.placeRelative(0, (taken - placeable.height) / 2) }
    }
}

/** Runs from 0 to 1 over five times `motion.slow`, for ever. */
@Composable
internal fun rememberSlowTurn(easing: Easing): State<Float> =
    rememberInfiniteTransition(label = "slow turn").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(DSTheme.motion.slow * SLOW_STEPS, easing = easing)),
        label = "slow turn",
    )

/** True when the user turned animations off, so something that would travel for ever has to rest where it is seen. */
@Composable
internal fun animationsAreOff(): Boolean = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f

private const val SLOW_STEPS = 5
