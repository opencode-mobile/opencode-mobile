package dev.opencode.designsystem.draw

import androidx.compose.animation.core.animate
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material.ripple.createRippleModifierNode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import dev.opencode.designsystem.components.feedback.animationsAreOff
import dev.opencode.designsystem.spec.DSMotion
import dev.opencode.designsystem.spec.DSPressForm
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/** How the tint of a press comes. */
internal enum class TintForm {
    /** The system's own ripple. */
    ripple,

    /** Grows from the touch and settles at its strength, which no part of it passes. */
    wash,

    /** All of it at once. */
    flat,
}

/**
 * "Press, hover and haptics" in the spec's README. On glass a measurement on Android 17 found the sparkle of the system's ripple at up to
 * 2.8 times the wash that words are sure to be readable on, and no other version was measured, so there the library draws its own.
 */
internal fun tintForm(
    form: DSPressForm,
    onGlass: Boolean,
    isStill: Boolean,
): TintForm =
    when {
        isStill || form == DSPressForm.flat -> TintForm.flat
        onGlass -> TintForm.wash
        else -> TintForm.ripple
    }

/**
 * The tint of a [press] and of a mouse that rests on the control: [color] at [pressed] and at [hovered], inside [shape]. It lies over
 * what is drawn before it and under what comes after. Where [pressLiesOver] it is not here, but on what takes the press.
 */
@Composable
internal fun Modifier.dsPressTint(
    press: DSPress,
    shape: Shape,
    color: Color,
    pressed: Float,
    hovered: Float,
    onGlass: Boolean = false,
    /** For a control that keeps it here where the platform has it over the content. */
    staysUnder: Boolean = false,
    /** False where only the ring says the focus. */
    showsFocus: Boolean = true,
): Modifier =
    if (LocalDSPressHook.current?.indication != null || !staysUnder && pressLiesOver(onGlass)) {
        this
    } else {
        then(
            PressTintElement(
                press,
                shape,
                color,
                pressed,
                hovered,
                // How strong a wash on glass may be is settled, and the ring says it there.
                (if (onGlass || !showsFocus) null else DSTheme.state.focusOverlay) ?: 0f,
                tintForm(DSTheme.state.pressForm, onGlass, animationsAreOff()),
                DSTheme.motion,
            ),
        )
    }

private data class PressTintElement(
    val press: DSPress,
    val shape: Shape,
    val color: Color,
    val pressed: Float,
    val hovered: Float,
    val focused: Float,
    val form: TintForm,
    val motion: DSMotion,
) : ModifierNodeElement<PressTintNode>() {
    override fun create() = PressTintNode(this)

    override fun update(node: PressTintNode) = node.take(this)

    override fun InspectorInfo.inspectableProperties() {
        name = "dsPressTint"
    }
}

private class PressTintNode(
    private var look: PressTintElement,
) : DelegatingNode(),
    DrawModifierNode {
    /** What the ripple hears: the presses at their place in this shape, and nothing while the control works. */
    private val told = MutableInteractionSource()
    private var ripple: DrawModifierNode? = null
    private val presses = mutableMapOf<PressInteraction.Press, PressInteraction.Press>()

    /** The mouse that rests on the control, and what the ripple was told of it. */
    private var mouse: HoverInteraction.Enter? = null
    private var toldMouse: HoverInteraction.Enter? = null

    /** Where the wash grows from, and how far it has. One that no touch began is there as a whole. */
    private var from = Offset.Zero
    private var grown by mutableFloatStateOf(1f)
    private var growing: Job? = null
    private var hearing: Job? = null

    private val outlines = OutlineCache()

    override fun onAttach() {
        setRipple()
        hear()
    }

    override fun onDetach() {
        dropRipple()
        mouse = null
        grown = 1f
    }

    fun take(next: PressTintElement) {
        val before = look
        look = next
        if (before.form != next.form) setRipple()
        if (before.press.touches != next.press.touches) hear()
        tellMouse()
    }

    private fun hear() {
        hearing?.cancel()
        hearing =
            coroutineScope.launch {
                look.press.touches.forEach { touch ->
                    launch { touch.interactions.interactions.collect { heard(touch, it) } }
                }
            }
    }

    private fun setRipple() {
        dropRipple()
        if (look.form != TintForm.ripple) return
        ripple =
            delegate(
                createRippleModifierNode(told, bounded = true, radius = Dp.Unspecified, color = { look.color }) {
                    RippleAlpha(draggedAlpha = 0f, focusedAlpha = 0f, hoveredAlpha = look.hovered, pressedAlpha = look.pressed)
                },
            ) as DrawModifierNode
    }

    private fun dropRipple() {
        ripple?.let { undelegate(it) }
        ripple = null
        presses.clear()
        toldMouse = null
    }

    private fun heard(
        touch: DSTouch,
        what: Interaction,
    ) {
        when (what) {
            is PressInteraction.Press -> if (!look.press.loading && look.pressed > 0f) begin(what, placeOf(touch, what.pressPosition))
            is PressInteraction.Release -> presses.remove(what.press)?.let { told.tryEmit(PressInteraction.Release(it)) }
            is PressInteraction.Cancel -> presses.remove(what.press)?.let { told.tryEmit(PressInteraction.Cancel(it)) }
            is HoverInteraction.Enter -> mouse = what
            is HoverInteraction.Exit -> mouse = null
        }
        tellMouse()
    }

    private fun begin(
        press: PressInteraction.Press,
        at: Offset,
    ) {
        if (look.form == TintForm.ripple) {
            val own = PressInteraction.Press(at)
            presses[press] = own
            told.tryEmit(own)
        } else if (look.form == TintForm.wash) {
            from = at
            grown = 0f
            growing?.cancel()
            growing = coroutineScope.launch { animate(0f, 1f, animationSpec = look.motion.standardSpec()) { value, _ -> grown = value } }
        }
    }

    private fun tellMouse() {
        val rests = mouse != null && !look.press.loading && ripple != null
        val now = toldMouse
        if (rests && now == null) {
            toldMouse = HoverInteraction.Enter().also(told::tryEmit)
        } else if (!rests && now != null) {
            told.tryEmit(HoverInteraction.Exit(now))
            toldMouse = null
        }
    }

    /**
     * A [position] in what is pressed, which can be larger than this shape, as the nearest place in it. The middle, where a keyboard
     * presses, is the middle here too.
     */
    private fun placeOf(
        touch: DSTouch,
        position: Offset,
    ): Offset {
        val here = requireLayoutCoordinates()
        val size = here.size.toSize()
        val middle = Offset(size.width / 2, size.height / 2)
        val there = touch.coordinates ?: return middle
        if (!position.isSpecified || !there.isAttached) return middle
        if (abs(position.x - there.size.width / 2f) < 1f && abs(position.y - there.size.height / 2f) < 1f) return middle
        val at = here.localPositionOf(there, position)
        return Offset(at.x.coerceIn(0f, size.width), at.y.coerceIn(0f, size.height))
    }

    override fun ContentDrawScope.draw() {
        val press = look.press
        if (press.focused) flat(look.focused)
        when (look.form) {
            TintForm.ripple -> {
                flat(look.pressed * press.settled)
                ripple?.let { own -> clipPath(outlines.path(look.shape, this)) { with(own) { WithoutContent(this@draw).draw() } } }
            }
            TintForm.flat -> flat(lerp(look.hovered * press.hover, look.pressed, press.fraction))
            TintForm.wash -> {
                val under = look.hovered * press.hover
                flat(under)
                wash(washOver(look.pressed, under) * press.fraction)
            }
        }
        drawContent()
    }

    private fun DrawScope.flat(strength: Float) {
        if (strength > 0f) drawOutline(outlines.outline(look.shape, this), look.color, alpha = strength)
    }

    private fun DrawScope.wash(strength: Float) {
        if (strength <= 0f) return
        if (grown >= 1f) return flat(strength)
        val far = Offset(maxOf(from.x, size.width - from.x), maxOf(from.y, size.height - from.y)).getDistance()
        val radius = lerp(far * WASH_BEGINS, far / WASH_CORE, grown).coerceAtLeast(1f)
        val full = look.color.copy(alpha = strength)
        val soft = Brush.radialGradient(0f to full, WASH_CORE to full, 1f to full.copy(alpha = 0f), center = from, radius = radius)
        drawOutline(outlines.outline(look.shape, this), soft)
    }
}

/** The shape at the size it is drawn at, made again only when that changes. */
internal class OutlineCache {
    private var key: List<Any>? = null
    private var outline: Outline? = null
    private var path: Path? = null

    fun outline(
        shape: Shape,
        scope: DrawScope,
    ): Outline {
        val now = listOf(shape, scope.size, scope.layoutDirection, scope.density, scope.fontScale)
        outline?.takeIf { key == now }?.let { return it }
        key = now
        path = null
        return shape.createOutline(scope.size, scope.layoutDirection, scope).also { outline = it }
    }

    fun path(
        shape: Shape,
        scope: DrawScope,
    ): Path {
        val outline = outline(shape, scope)
        return path ?: Path().apply { addOutline(outline) }.also { path = it }
    }
}

/** The ripple draws the content and then itself. Here it has to lie under the content, which is drawn after it. */
internal class WithoutContent(
    scope: ContentDrawScope,
) : ContentDrawScope,
    DrawScope by scope {
    override fun drawContent() = Unit
}

/** The part of the way to the farthest corner that the wash has reached when it begins, and the part of it that is not its soft edge. */
private const val WASH_BEGINS = 0.3f
private const val WASH_CORE = 0.7f
