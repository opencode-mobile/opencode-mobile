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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.LocalDSInMessage
import dev.opencode.designsystem.components.actions.height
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

/** A compact close button drawn with [fill], by default see-through in the message's own content colour. */
@Composable
internal fun DismissButton(
    accessibilityLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fill: DSFill = dsFill("ghost").copy(content = LocalDSContentColor.current),
) {
    val style = DSTheme.component("iconButton")
    DSPressable(
        onClick = onClick,
        fill = fill,
        shape = style.shape("radius"),
        modifier = modifier.semantics { contentDescription = accessibilityLabel },
    ) {
        Box(Modifier.size(style.size("sizeCompact")), contentAlignment = Alignment.Center) {
            DSGlyphMark(DSGlyph.close, DSTheme.size.iconSm)
        }
    }
}

/** The secondary button of an Inline Notice or a Banner. */
@Composable
internal fun MessageAction(
    label: String,
    onClick: () -> Unit,
) = CompositionLocalProvider(LocalDSInMessage provides true) {
    DSButton(label, onClick, emphasis = DSButtonEmphasis.secondary, size = DSButtonSize.compact)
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
                    .defaultMinSize(minHeight = style.height(DSButtonSize.compact))
                    .padding(horizontal = padX, vertical = DSTheme.space.xs),
            contentAlignment = Alignment.Center,
        ) {
            DSLabel(label, style.text("text"), underline = fill.underline, align = TextAlign.Center)
        }
    }
}

/** Runs from 0 to 1 over five times `motion.slow`, for ever. */
@Composable
internal fun rememberSlowTurn(easing: Easing): State<Float> = rememberTurn(DSTheme.motion.slow * SLOW_STEPS, easing)

/** Runs from 0 to 1 in [millis], for ever. */
@Composable
internal fun rememberTurn(
    millis: Int,
    easing: Easing,
): State<Float> =
    rememberInfiniteTransition(label = "slow turn").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(millis, easing = easing)),
        label = "slow turn",
    )

/** True when the user turned animations off, so something that would travel for ever has to rest where it is seen. */
@Composable
internal fun animationsAreOff(): Boolean = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f

private const val SLOW_STEPS = 5
