package dev.opencode.designsystem.components.inputs

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.draw.DSPress
import dev.opencode.designsystem.draw.DSRendered
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFocusRing
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.focusRingRoom
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.onGlass
import dev.opencode.designsystem.draw.rememberDSHaptics
import dev.opencode.designsystem.draw.tone
import dev.opencode.designsystem.draw.trackThickness
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape
import kotlin.math.roundToInt

enum class DSSliderKind { continuous, stepped }

/** What a slider renderer draws. While dragging, `press.moved` is 1. */
@Immutable
internal class DSSliderConfig(
    /** Where the value sits, 0 to 1. */
    val fraction: Float,
    /** Positions of the stepped kind, both ends included; 0 for the continuous kind. */
    val steps: Int,
    val press: DSPress,
    val color: Color,
    /** What the part of the track after the value draws in. */
    val trackColor: Color,
    val track: Dp,
    val radius: Dp,
    val stroke: Dp,
    val thumb: String,
    /** The space the thumb's centre keeps from each end is half of this. */
    val thumbWidth: Dp,
    val thumbHeight: Dp,
)

/** Picks a value from a [range] by dragging. The `stepped` kind has [steps] positions, both ends included. */
@Composable
fun DSSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    accessibilityLabel: String?,
    modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    kind: DSSliderKind = DSSliderKind.continuous,
    steps: Int = DEFAULT_STEPS,
    enabled: Boolean = true,
    onValueChangeFinished: () -> Unit = {},
) {
    val style = DSTheme.component("slider")
    val press = rememberInputPress(enabled)
    val stroke = style.stroke("stroke")
    val thumb = style.option("thumb")
    val thumbSize = style.sliderThumbSize()
    val positions = if (kind == DSSliderKind.stepped) steps.coerceAtLeast(2) else 0
    val scale = SliderScale(range, positions)
    val config =
        DSSliderConfig(
            fraction = scale.fraction(value),
            steps = positions,
            press = press,
            color = DSTheme.colors.tone(DSTone.of(style.option("color"))).solid,
            trackColor = style.sliderTrackColor(),
            track = style.trackThickness(),
            radius = style.radius("radius"),
            stroke = stroke,
            thumb = thumb,
            thumbWidth = thumbSize.width,
            thumbHeight = thumbSize.height,
        )
    val touch = DSTheme.size.touch
    val haptics = rememberDSHaptics("slider")
    // The finger can be further than the value the caller has handed back so far.
    val felt = remember { FeltValue() }
    val change by rememberUpdatedState { fraction: Float ->
        val next = scale.value(fraction)
        if (positions > 0 && next != (felt.value ?: value)) haptics.passed()
        felt.value = next
        if (next != value) onValueChange(next)
    }
    val finished by rememberUpdatedState {
        felt.value = null
        onValueChangeFinished()
    }
    val input =
        if (press.takesInput) {
            Modifier
                .sliderKeys(config.fraction, scale.keyStep) {
                    change(it)
                    finished()
                }.focusShape(focusRingRoom())
                .focusable(interactionSource = press.interactions)
                .sliderDrag(config.thumbWidth, press, { felt.value = null }, { change(it) }, { finished() })
        } else {
            Modifier
        }
    Box(
        modifier =
            modifier
                .inputLabel(accessibilityLabel)
                .semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(range), range, (positions - 2).coerceAtLeast(0))
                    if (press.takesInput) {
                        setProgress { target ->
                            change(scale.fraction(target))
                            finished()
                            true
                        }
                    } else {
                        disabled()
                    }
                }.defaultMinSize(minWidth = touch * 3)
                .dsNaturalWidth()
                .fillMaxWidth()
                .height(touch)
                .then(input)
                .dsDisabled(!press.enabled),
        propagateMinConstraints = true,
    ) {
        DSRendered(style, config) { slider, drawn -> DefaultSlider(slider, drawn) }
    }
}

@Composable
internal fun DSComponentStyle.sliderTrackColor(): Color =
    when (option("trackColor")) {
        "border" -> DSTheme.colors.border
        "sunken" -> onGlass(DSTheme.colors.surfaceSunken)
        else -> DSTheme.colors.borderStrong
    }

/** The thumb's box. A bar is as wide as a slim track is thick, plus its lines, in both sizes. */
@Composable
internal fun DSComponentStyle.sliderThumbSize(): DpSize {
    val side = sizeBetween("thumb") ?: if (option("thumbSize") == "small") THUMB_SMALL else DSTheme.size.iconLg
    return DpSize(if (option("thumb") == "bar") TRACK_SLIM + stroke("stroke") * 2 else side, side)
}

/** The gap in the page's colour round a thumb without a line. Round one under the small size it would be nearly as large as the thumb. */
@Composable
internal fun sliderGap(thumb: Dp): Dp = if (thumb < THUMB_SMALL) DSTheme.space.none else DSTheme.space.xxs

/** The value a person last felt a tick for, or null when no finger is on the slider. */
private class FeltValue {
    var value: Float? = null
}

/** Turns values into fractions of the way along the track and back, on the steps when there are any. */
private class SliderScale(
    private val range: ClosedFloatingPointRange<Float>,
    private val steps: Int,
) {
    private val length = range.endInclusive - range.start

    /** How far one arrow key press moves. */
    val keyStep = if (steps > 0) 1f / (steps - 1) else 1f / KEY_STEPS

    fun fraction(value: Float): Float = if (length <= 0f) 0f else snap((value - range.start) / length)

    fun value(fraction: Float): Float = range.start + snap(fraction) * length

    private fun snap(fraction: Float): Float {
        val inside = fraction.coerceIn(0f, 1f)
        return if (steps > 0) (inside * (steps - 1)).roundToInt() / (steps - 1f) else inside
    }
}

@Composable
private fun Modifier.sliderKeys(
    fraction: Float,
    step: Float,
    move: (Float) -> Unit,
): Modifier {
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Rtl) Key.DirectionLeft else Key.DirectionRight
    val back = if (forward == Key.DirectionRight) Key.DirectionLeft else Key.DirectionRight
    return onKeyEvent { event ->
        val target =
            when (event.key) {
                forward -> fraction + step
                back -> fraction - step
                Key.MoveHome -> 0f
                Key.MoveEnd -> 1f
                else -> return@onKeyEvent false
            }
        if (event.type == KeyEventType.KeyDown) move(target.coerceIn(0f, 1f))
        true
    }
}

/** A tap jumps to its place and a sideways drag follows the finger. A vertical drag stays with the page's scrolling. */
@Composable
private fun Modifier.sliderDrag(
    thumbWidth: Dp,
    press: DSPress,
    begin: () -> Unit,
    move: (Float) -> Unit,
    finish: () -> Unit,
): Modifier {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val interactions = press.interactions
    return pointerInput(thumbWidth, rtl, interactions) {
        fun moveTo(x: Float) {
            val thumb = thumbWidth.toPx()
            val along = ((x - thumb / 2) / (size.width - thumb).coerceAtLeast(1f)).coerceIn(0f, 1f)
            move(if (rtl) 1f - along else along)
        }
        awaitEachGesture {
            val down = awaitFirstDown()
            begin()
            val drag =
                awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
            if (drag == null) {
                val up = currentEvent.changes.firstOrNull { it.id == down.id }
                if (up != null && up.changedToUpIgnoreConsumed() && !up.isConsumed) {
                    up.consume()
                    moveTo(up.position.x)
                    finish()
                }
                return@awaitEachGesture
            }
            val held = PressInteraction.Press(drag.position)
            interactions.tryEmit(held)
            try {
                moveTo(drag.position.x)
                horizontalDrag(drag.id) { change ->
                    moveTo(change.position.x)
                    change.consume()
                }
                finish()
            } finally {
                interactions.tryEmit(PressInteraction.Release(held))
            }
        }
    }
}

@Composable
private fun DefaultSlider(
    config: DSSliderConfig,
    modifier: Modifier,
) {
    val colors = DSTheme.colors
    val lined = config.stroke > 0.dp
    val tickWidth = DSTheme.stroke.thick
    val gap = sliderGap(config.thumbHeight)
    val thumbHeight = config.thumbHeight
    val corner =
        when (config.thumb) {
            "square" -> DSTheme.shape.xs
            "bar" -> config.radius
            else -> thumbHeight / 2
        }
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        Spacer(
            Modifier.matchParentSize().drawBehind {
                sliderTrack(config, colors.borderStrong)
                repeat(config.steps) { step ->
                    val x = centerAt(step / (config.steps - 1f), config.thumbWidth)
                    val tick = Size(tickWidth.toPx(), TRACK_SLIM.toPx() * 3)
                    drawRect(colors.textSubtle, Offset(x - tick.width / 2, (size.height - tick.height) / 2), tick)
                }
            },
        )
        Spacer(
            Modifier
                .sliderThumb(config.fraction, config.thumbWidth, thumbHeight)
                .dsFocusRing(config.press.focused, dsShape(corner))
                .drawBehind {
                    val radius = minOf(corner.toPx(), size.minDimension / 2)
                    val held = config.press.moved
                    if (!lined && gap > 0.dp) {
                        // Without a line, a gap in the page colour keeps the thumb apart from its track.
                        val grow = gap.toPx()
                        drawRoundRect(
                            color = colors.bg,
                            topLeft = Offset(-grow, -grow),
                            size = Size(size.width + 2 * grow, size.height + 2 * grow),
                            cornerRadius = CornerRadius(if (radius > 0f) radius + grow else 0f),
                        )
                    }
                    if (held > 0f) {
                        val reach = HALO.toPx() * held
                        drawRoundRect(
                            color = config.color,
                            topLeft = Offset(-reach, -reach),
                            size = Size(size.width + 2 * reach, size.height + 2 * reach),
                            cornerRadius = CornerRadius(radius + reach),
                            alpha = HALO_OPACITY,
                        )
                    }
                    drawRoundRect(config.color, cornerRadius = CornerRadius(radius))
                    if (lined) roundLine(colors.borderStrong, config.stroke.toPx(), Offset.Zero, size, radius)
                },
        )
    }
}

/** The track with the part up to the value in the slider's colour. */
private fun DrawScope.sliderTrack(
    config: DSSliderConfig,
    line: Color,
) {
    val height = config.track.toPx()
    val top = (size.height - height) / 2
    val radius = minOf(config.radius.toPx(), height / 2)
    val shape = Path().apply { addRoundRect(RoundRect(0f, top, size.width, top + height, CornerRadius(radius))) }
    val center = centerAt(config.fraction, config.thumbWidth)
    val rtl = layoutDirection == LayoutDirection.Rtl
    clipPath(shape) {
        drawRect(config.trackColor, Offset(0f, top), Size(size.width, height))
        drawRect(config.color, Offset(if (rtl) center else 0f, top), Size(if (rtl) size.width - center else center, height))
    }
    val stroke = config.stroke.toPx()
    if (stroke > 0f) roundLine(line, stroke, Offset(0f, top), Size(size.width, height), radius)
}

/** A line inside the edge of a rounded box. */
private fun DrawScope.roundLine(
    color: Color,
    width: Float,
    topLeft: Offset,
    box: Size,
    radius: Float,
) = drawRoundRect(
    color = color,
    topLeft = topLeft + Offset(width / 2, width / 2),
    size = Size(box.width - width, box.height - width),
    cornerRadius = CornerRadius((radius - width / 2).coerceAtLeast(0f)),
    style = Stroke(width),
)

/** Where the thumb's centre is for [fraction], from the left in both layout directions. */
private fun DrawScope.centerAt(
    fraction: Float,
    thumbWidth: Dp,
): Float {
    val thumb = thumbWidth.toPx()
    val along = thumb / 2 + fraction * (size.width - thumb)
    return if (layoutDirection == LayoutDirection.Rtl) size.width - along else along
}

/** Sizes the thumb and puts it at [fraction] of the way along the full width. */
private fun Modifier.sliderThumb(
    fraction: Float,
    width: Dp,
    height: Dp,
): Modifier =
    layout { measurable, constraints ->
        val thumb = measurable.measure(Constraints.fixed(width.roundToPx(), height.roundToPx()))
        val full = if (constraints.hasBoundedWidth) constraints.maxWidth else thumb.width
        layout(full, thumb.height) { thumb.placeRelative(((full - thumb.width) * fraction).roundToInt(), 0) }
    }

/** How far the halo of a thumb being dragged reaches past it, and how strongly it draws. */
private val HALO = 8.dp
private const val HALO_OPACITY = 0.16f
private const val DEFAULT_STEPS = 5

/** Arrow key presses from one end of a continuous slider to the other. */
private const val KEY_STEPS = 100

/** A slim track's thickness, which the bar thumb and the ticks are drawn from. */
private val TRACK_SLIM = 4.dp

/** The spec's `small` thumb. */
private val THUMB_SMALL = 14.dp
