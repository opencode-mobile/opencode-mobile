package dev.opencode.designsystem.components.inputs

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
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
import dev.opencode.designsystem.draw.dsShadow
import dev.opencode.designsystem.draw.focusRingRoom
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.onGlass
import dev.opencode.designsystem.draw.rememberDSHaptics
import dev.opencode.designsystem.draw.tone
import dev.opencode.designsystem.draw.trackThickness
import dev.opencode.designsystem.spec.DSElevation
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
    /** What an app's slider has of its own, or null for the library's usual one. */
    val marks: SliderMarks? = null,
)

/** How a slider draws whose track ends under its thumb, whose steps are dots, or whose thumb has a ground of its own. */
@Immutable
internal data class SliderMarks(
    /** The track ends under the middle of a thumb at either end. */
    val endsUnderThumb: Boolean,
    /** Null where the steps are lines. */
    val dots: SliderDots?,
    /** Null where the thumb is in the slider's colour, with its gap and its halo. */
    val face: SliderFace?,
)

@Immutable
internal data class SliderDots(
    val size: Dp,
    val color: Color,
    /** That of the steps up to the thumb. */
    val passed: Color,
    /** The step that is marked, counted from 0. */
    val marked: Int?,
    val markedSize: Dp,
    /** Null where the marked step is told by its size alone. */
    val markedColor: Color?,
) {
    fun sizeOf(step: Int): Dp = if (step == marked) markedSize else size

    fun colorOf(
        step: Int,
        isPassed: Boolean,
    ): Color = markedColor.takeIf { step == marked } ?: if (isPassed) passed else color
}

@Immutable
internal data class SliderFace(
    val color: Color,
    val line: Color,
    val lineWidth: Dp,
    val shadow: DSElevation,
    /** How high the thumb is raised where the shadow is the platform's own, which takes the place of [shadow]. */
    val raised: Dp? = null,
)

/**
 * Picks a value from a [range] by dragging. The `stepped` kind has [steps] positions, both ends included. [stepLabels] names each of
 * them for a screen reader and is not shown. [defaultStep] is the one to mark, counted from 0, where the style draws steps as dots.
 * [systemTouch] is for an app that comes from Material's slider: a finger then does what it does there, and a screen reader is told when
 * nothing changed.
 */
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
    stepLabels: List<String> = emptyList(),
    defaultStep: Int? = null,
    systemTouch: Boolean = false,
) {
    val style = DSTheme.component("slider")
    val press = rememberInputPress(enabled)
    val stroke = style.stroke("stroke")
    val thumb = style.option("thumb")
    val thumbSize = style.sliderThumbSize()
    val positions = if (kind == DSSliderKind.stepped) steps.coerceAtLeast(2) else 0
    val scale = SliderScale(range, positions)
    val fraction = scale.fraction(value)
    val name = if (positions > 0) stepLabels.getOrNull((fraction * (positions - 1)).roundToInt()) else null
    val config =
        DSSliderConfig(
            fraction = if (positions > 0) style.sliderPlace(fraction) else fraction,
            steps = positions,
            press = press,
            color = style.sliderColor(),
            trackColor = style.sliderTrackColor(),
            track = style.sizeBetween("track") ?: style.trackThickness(),
            radius = style.radius("radius"),
            stroke = stroke,
            thumb = thumb,
            thumbWidth = thumbSize.width,
            thumbHeight = thumbSize.height,
            marks = style.sliderMarks(defaultStep),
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
    val begin = { felt.value = null }
    val input =
        if (press.takesInput) {
            Modifier
                .sliderKeys(fraction, scale.keyStep) {
                    change(it)
                    finished()
                }.focusShape(focusRingRoom())
                .focusable(interactionSource = press.interactions)
                .then(
                    if (systemTouch) {
                        Modifier.systemSliderDrag(config.thumbWidth, press.interactions, begin, { change(it) }, { finished() })
                    } else {
                        Modifier.sliderDrag(config.thumbWidth, press, begin, { change(it) }, { finished() })
                    },
                )
        } else {
            Modifier
        }
    Box(
        modifier =
            modifier
                .inputLabel(accessibilityLabel)
                .semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(range), range, (positions - 2).coerceAtLeast(0))
                    if (name != null) stateDescription = name
                    if (press.takesInput) {
                        setProgress { target ->
                            val to = scale.fraction(target)
                            val changes = !systemTouch || to != scale.fraction(value)
                            if (changes) {
                                change(to)
                                finished()
                            }
                            changes
                        }
                    } else {
                        disabled()
                    }
                }.defaultMinSize(minWidth = touch * 3)
                .dsNaturalWidth()
                .fillMaxWidth()
                .height(touch)
                .then(input)
                .dsDisabled(!press.enabled && style.option("disabledLook") != "plain"),
        propagateMinConstraints = true,
    ) {
        DSRendered(style, config) { slider, drawn -> DefaultSlider(slider, drawn) }
    }
}

@Composable
internal fun DSComponentStyle.sliderColor(): Color =
    when (val word = option("color")) {
        "text" -> DSTheme.colors.text
        else -> DSTheme.colors.tone(DSTone.of(word)).solid
    }

/** Where the thumb is on its way to the step at [fraction]: there at once, unless the style says how it moves. */
@Composable
private fun DSComponentStyle.sliderPlace(fraction: Float): Float {
    val way = move("thumb", snap<Float>())
    return if (way is SnapSpec<*>) fraction else animateFloatAsState(fraction, way, label = "thumb").value
}

/** Null where every one of these settings is the usual one. */
@Composable
internal fun DSComponentStyle.sliderMarks(defaultStep: Int?): SliderMarks? {
    val endsUnderThumb = option("trackEnds") == "thumb"
    val dots = if (option("tick") == "dot") sliderDots(defaultStep) else null
    val face = sliderFace()
    return if (endsUnderThumb || dots != null || face != null) SliderMarks(endsUnderThumb, dots, face) else null
}

@Composable
private fun DSComponentStyle.sliderDots(defaultStep: Int?): SliderDots {
    val colors = DSTheme.colors
    val size = sizeBetween("tick") ?: DSTheme.space.sm
    val isLarge = option("defaultMark") == "large"
    return SliderDots(
        size = size,
        color = colors.border,
        passed = if (option("tickPassed") == "color") sliderColor() else colors.border,
        marked = defaultStep,
        markedSize = if (isLarge) sizeBetween("tickDefault") ?: DSTheme.space.md else size,
        markedColor =
            when {
                isLarge -> null
                option("defaultMarkColor") == "textFaint" -> colors.textFaint
                else -> colors["glyphFaint"] ?: colors.borderStrong
            },
    )
}

/** The ground of the thumb would be lost on a dark page, so there it is `text`. */
@Composable
private fun DSComponentStyle.sliderFace(): SliderFace? {
    val colors = DSTheme.colors
    val ground =
        when (option("thumbFill")) {
            "bg" -> colors.bg
            "surface" -> colors.surface
            else -> return null
        }
    val line = DSTheme.stroke.hairline
    val blur = sizeBetween("shadow") ?: DSTheme.elevation.low.blur
    return SliderFace(
        color = if (DSTheme.isDark) colors.text else ground,
        line = colors.border,
        lineWidth = line,
        shadow =
            DSElevation(
                x = 0.dp,
                y = line,
                blur = blur,
                opacity = sizeBetween("shadowStrength")?.value ?: FACE_SHADOW,
            ),
        raised = if (option("thumbShadow") == "system") blur / 2 else null,
    )
}

@Composable
internal fun DSComponentStyle.sliderTrackColor(): Color =
    when (option("trackColor")) {
        "border" -> DSTheme.colors.border
        "borderSoft" -> DSTheme.colors.borderSoft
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

/** Where a finger has put the thumb of a slider with [systemSliderDrag], in pixels from the start. */
@Stable
private class SystemTouch {
    var width = 0
    var place = 0f

    /** From [place] to the finger that came down, until something moves. */
    var jump = 0f
    var dragging by mutableStateOf(false)
    var held: PressInteraction.Press? = null
}

/**
 * The touch of Material's slider, from the same two parts in the same order. The finger's coming down is used up at once, so nothing
 * around the slider takes it for a tap of its own. A tap moves the thumb when the finger goes up. A drag begins past the system's
 * distance where that is more sideways than what is around it scrolls, and the thumb then goes on from where the finger came down.
 */
@Composable
private fun Modifier.systemSliderDrag(
    thumbWidth: Dp,
    interactions: MutableInteractionSource,
    begin: () -> Unit,
    move: (Float) -> Unit,
    finish: () -> Unit,
): Modifier {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val thumb = with(LocalDensity.current) { thumbWidth.roundToPx() }
    val touch = remember { SystemTouch() }
    val moveBy by rememberUpdatedState { delta: Float ->
        val last = (touch.width - thumb / 2f).coerceAtLeast(0f)
        val first = minOf(thumb / 2f, last)
        touch.place += delta + touch.jump
        touch.jump = 0f
        move(if (last > first) (touch.place.coerceIn(first, last) - first) / (last - first) else 0f)
    }

    fun letGo() {
        touch.held?.let { interactions.tryEmit(PressInteraction.Release(it)) }
        touch.held = null
        touch.dragging = false
    }
    DisposableEffect(interactions) { onDispose { letGo() } }
    return onSizeChanged { touch.width = it.width }
        .pointerInput(touch, rtl) {
            detectTapGestures(
                onPress = { at ->
                    begin()
                    touch.jump = (if (rtl) touch.width - at.x else at.x) - touch.place
                },
                onTap = {
                    moveBy(0f)
                    if (!touch.dragging) finish()
                },
            )
        }.draggable(
            state = rememberDraggableState { moveBy(it) },
            orientation = Orientation.Horizontal,
            startDragImmediately = touch.dragging,
            onDragStarted = { at ->
                touch.dragging = true
                touch.held = PressInteraction.Press(at).also { interactions.tryEmit(it) }
            },
            onDragStopped = {
                letGo()
                finish()
            },
            reverseDirection = rtl,
        )
}

@Composable
private fun DefaultSlider(
    config: DSSliderConfig,
    modifier: Modifier,
) {
    if (config.marks != null) {
        MarkedSlider(config, config.marks, modifier)
        return
    }
    val colors = DSTheme.colors
    val tickWidth = DSTheme.stroke.thick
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
                .sliderThumb(config.fraction, config.thumbWidth, config.thumbHeight)
                .usualThumb(config),
        )
    }
}

@Composable
private fun DSSliderConfig.thumbCorner(): Dp =
    when (thumb) {
        "square" -> DSTheme.shape.xs
        "bar" -> radius
        else -> thumbHeight / 2
    }

/** The thumb in the slider's colour, with the gap round it, its halo and its line. */
@Composable
private fun Modifier.usualThumb(config: DSSliderConfig): Modifier {
    val colors = DSTheme.colors
    val lined = config.stroke > 0.dp
    val gap = sliderGap(config.thumbHeight)
    val corner = config.thumbCorner()
    return dsFocusRing(config.press.focused, dsShape(corner))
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
        }
}

/** The thumb with a ground of its own: a line and a shadow, and no gap or halo. */
@Composable
private fun Modifier.facedThumb(
    config: DSSliderConfig,
    face: SliderFace,
): Modifier {
    // Under the platform's shadow a circle at any size in pixels, which half the height in units is not once it is rounded.
    val shape = if (face.raised != null && config.thumb == "round") CircleShape else dsShape(config.thumbCorner())
    return dsFocusRing(config.press.focused, shape)
        .then(if (face.raised == null) Modifier.dsShadow(face.shadow, shape) else Modifier.shadow(face.raised, shape))
        .background(face.color, shape)
        .border(face.lineWidth, face.line, shape)
}

/** The slider with [marks]. Its track is a box of its own, as high as its largest dot and in the middle of the thumb's height. */
@Composable
private fun MarkedSlider(
    config: DSSliderConfig,
    marks: SliderMarks,
    modifier: Modifier,
) {
    val colors = DSTheme.colors
    val tickWidth = DSTheme.stroke.thick
    val lineHeight = TRACK_SLIM * 3
    val dots = marks.dots
    val highest =
        when {
            config.steps == 0 -> config.track
            dots == null -> maxOf(config.track, lineHeight)
            else -> maxOf(config.track, dots.size, if (dots.marked == null) 0.dp else dots.markedSize)
        }
    Layout(
        content = {
            Spacer(
                Modifier.drawBehind {
                    val inset = if (marks.endsUnderThumb) 0f else config.thumbWidth.toPx() / 2
                    // Drawn from the start, and turned round where that is on the right.
                    scale(if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, 1f) {
                        markedTrack(config, colors.borderStrong, inset)
                        repeat(config.steps) { step ->
                            val at = step / (config.steps - 1f)
                            val center = Offset(inset + (size.width - 2 * inset) * step / (config.steps - 1), size.height / 2)
                            if (dots == null) {
                                val line = Size(tickWidth.toPx(), lineHeight.toPx())
                                drawRect(colors.textSubtle, center - Offset(line.width / 2, line.height / 2), line)
                            } else {
                                val color = dots.colorOf(step, at <= config.fraction + AS_GOOD_AS)
                                drawCircle(color, dots.sizeOf(step).toPx() / 2, center)
                            }
                        }
                    }
                },
            )
            Spacer(if (marks.face == null) Modifier.usualThumb(config) else Modifier.facedThumb(config, marks.face))
        },
        modifier = modifier,
    ) { (track, thumb), constraints ->
        val handle = thumb.measure(Constraints.fixed(config.thumbWidth.roundToPx(), config.thumbHeight.roundToPx()))
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else maxOf(constraints.minWidth, handle.width)
        val way = (width - handle.width).coerceAtLeast(0)
        val line = track.measure(Constraints.fixed(if (marks.endsUnderThumb) way else width, highest.roundToPx()))
        val high = maxOf(handle.height, line.height)
        val height = maxOf(constraints.minHeight, high)
        layout(width, height) {
            val top = ((height - high) / 2f).roundToInt()
            line.placeRelative(if (marks.endsUnderThumb) handle.width / 2 else 0, top + (high - line.height) / 2)
            handle.placeRelative((way * config.fraction).roundToInt(), top + (high - handle.height) / 2)
        }
    }
}

/** The track, and over it the part up to the value with an end as round as the track's. [inset] is where the middle of the thumb begins. */
private fun DrawScope.markedTrack(
    config: DSSliderConfig,
    line: Color,
    inset: Float,
) {
    val height = config.track.toPx()
    val topLeft = Offset(0f, size.height / 2 - height / 2)
    val corner = CornerRadius(minOf(config.radius.toPx(), height / 2))
    drawRoundRect(config.trackColor, topLeft, Size(size.width, height), corner)
    drawRoundRect(config.color, topLeft, Size(inset + (size.width - 2 * inset) * config.fraction, height), corner)
    val stroke = config.stroke.toPx()
    if (stroke > 0f) roundLine(line, stroke, topLeft, Size(size.width, height), corner.x)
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

/** The strength of the shadow under a thumb with a ground of its own, where the style does not say. */
private const val FACE_SHADOW = 0.12f

/** A step the thumb stands on counts as passed, however the fraction was rounded. */
private const val AS_GOOD_AS = 0.001f

/** Arrow key presses from one end of a continuous slider to the other. */
private const val KEY_STEPS = 100

/** A slim track's thickness, which the bar thumb and the ticks are drawn from. */
private val TRACK_SLIM = 4.dp

/** The spec's `small` thumb. */
private val THUMB_SMALL = 14.dp
