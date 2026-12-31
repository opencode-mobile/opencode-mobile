package dev.opencode.designsystem.components.feedback

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.draw.DSMark
import dev.opencode.designsystem.draw.DSRendered
import dev.opencode.designsystem.draw.inkOnGlass
import dev.opencode.designsystem.spec.DSSpinnerLook
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import kotlin.math.PI
import kotlin.math.sin

enum class DSSpinnerSize { small, medium, large, xl }

enum class DSSpinnerTone { default, accent, inverse, muted }

/** What a spinner renderer draws: a [size] square in [color], over a whole circle in [track]. [kind] and [stroke] are the component's settings. */
@Immutable
internal class DSSpinnerConfig(
    val size: Dp,
    val color: Color,
    val kind: String,
    val stroke: Dp,
    val track: Color = Color.Transparent,
)

/** Shows that work is going on, with no known length. */
@Composable
fun DSSpinner(
    modifier: Modifier = Modifier,
    size: DSSpinnerSize = DSSpinnerSize.medium,
    tone: DSSpinnerTone = DSSpinnerTone.default,
    accessibilityLabel: String? = null,
    look: DSSpinnerLook? = null,
) = SizedSpinner(
    side =
        when (size) {
            DSSpinnerSize.small -> DSTheme.size.iconSm
            DSSpinnerSize.medium -> DSTheme.size.iconMd
            DSSpinnerSize.large -> DSTheme.size.iconLg
            DSSpinnerSize.xl -> XL
        },
    modifier = modifier,
    tone = tone,
    accessibilityLabel = accessibilityLabel,
    look = look,
)

/** A spinner [side] wide, such as in a button, where it is as large as the glyph. */
@Composable
internal fun SizedSpinner(
    side: Dp,
    modifier: Modifier = Modifier,
    tone: DSSpinnerTone = DSSpinnerTone.default,
    accessibilityLabel: String? = null,
    look: DSSpinnerLook? = null,
) {
    val style = DSTheme.component("spinner", look)
    val ownStroke = if (side == XL) style.sizeBetween("strokeXl") else null
    val config =
        DSSpinnerConfig(
            size = side,
            color =
                inkOnGlass(
                    when (tone) {
                        DSSpinnerTone.default -> LocalDSContentColor.current
                        DSSpinnerTone.accent -> DSTheme.colors.accentText
                        DSSpinnerTone.inverse -> DSTheme.colors.textInverse
                        DSSpinnerTone.muted -> DSTheme.colors.textMuted
                    },
                    DSMark.glyph,
                ),
            kind = style.option("kind"),
            stroke = ownStroke ?: style.stroke("stroke"),
            track = if (style.option("track") == "none") Color.Transparent else style.color("track"),
        )
    val semantics =
        Modifier.semantics {
            progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
            accessibilityLabel?.let { contentDescription = it }
        }
    DSRendered(style, config, modifier.then(semantics)) { spinner, drawn -> DefaultSpinner(spinner, drawn) }
}

@Composable
private fun DefaultSpinner(
    config: DSSpinnerConfig,
    modifier: Modifier,
) {
    val still = LocalDSStillSpinner.current
    if (config.kind == "system") {
        SystemSpinner(config, still, modifier)
        return
    }
    val turn = if (still) STILL else rememberTurn()
    Spacer(
        modifier.size(config.size).drawBehind {
            when (config.kind) {
                "dots" -> dots(config.color, turn.value)
                "bars" -> bars(config.color, turn.value)
                else -> ring(config.color, config.track, maxOf(config.stroke, 1.dp).toPx(), turn.value)
            }
        },
    )
}

/** The platform's own indicator. How it moves is the platform's too. */
@Composable
private fun SystemSpinner(
    config: DSSpinnerConfig,
    still: Boolean,
    modifier: Modifier,
) {
    val sized = modifier.size(config.size)
    if (still) {
        CircularProgressIndicator({ RING }, sized, config.color, config.stroke, config.track)
    } else {
        CircularProgressIndicator(sized, config.color, config.stroke, config.track)
    }
}

/** True where a spinner waits for the work to start, such as under a page that is being pulled down. */
internal val LocalDSStillSpinner = staticCompositionLocalOf { false }

private val STILL: State<Float> = mutableFloatStateOf(0f)

/** Runs from 0 to 1 once per motion cycle, for ever. */
@Composable
private fun rememberTurn(): State<Float> =
    rememberInfiniteTransition(label = "turn").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(DSTheme.motion.cycle, easing = LinearEasing)),
        label = "turn",
    )

private fun DrawScope.ring(
    color: Color,
    track: Color,
    stroke: Float,
    turn: Float,
) {
    if (track.alpha > 0f) drawCircle(track, (size.minDimension - stroke) / 2, style = Stroke(stroke))
    drawArc(
        color = color,
        startAngle = 360f * turn,
        sweepAngle = 360f * RING,
        useCenter = false,
        topLeft = Offset(stroke / 2, stroke / 2),
        size = Size(size.width - stroke, size.height - stroke),
        style = Stroke(stroke, cap = StrokeCap.Round),
    )
}

/** How much of the circle turns. */
private const val RING = 0.75f

/** The side of `size: xl`, in every style. */
private val XL = 32.dp

/** Three dots that swell one after the other. */
private fun DrawScope.dots(
    color: Color,
    turn: Float,
) {
    val slot = size.width / PARTS
    repeat(PARTS) { index ->
        val radius = slot / 2 * (0.45f + 0.45f * wave(turn, index))
        drawCircle(color, radius, Offset(slot * (index + 0.5f), size.height / 2))
    }
}

/** Three bars that stretch one after the other. */
private fun DrawScope.bars(
    color: Color,
    turn: Float,
) {
    val slot = size.width / PARTS
    val width = slot * 0.6f
    repeat(PARTS) { index ->
        val height = size.height * (0.35f + 0.65f * wave(turn, index))
        drawRoundRect(
            color = color,
            topLeft = Offset(slot * index + (slot - width) / 2, (size.height - height) / 2),
            size = Size(width, height),
            cornerRadius = CornerRadius.Zero,
        )
    }
}

/** 0 to 1 and back over one turn, each part a sixth of a turn behind the one before. */
private fun wave(
    turn: Float,
    index: Int,
): Float = (1 + sin(2 * PI * (turn - index / 6f)).toFloat()) / 2

private const val PARTS = 3
