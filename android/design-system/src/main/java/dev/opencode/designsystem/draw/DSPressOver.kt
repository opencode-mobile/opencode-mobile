package dev.opencode.designsystem.draw

import androidx.compose.foundation.Indication
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material.ripple.createRippleModifierNode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.util.lerp
import dev.opencode.designsystem.spec.DSPressForm
import dev.opencode.designsystem.spec.DSPressPlace
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter

/** What a press draws over all that a control holds, where the style has `pressPlace: over`. */
@Immutable
internal class DSOverTint(
    /** It is cut to this. */
    val shape: Shape,
    /** The colour of the control's own words. A control without a fill has none of its own, and null is the colour it stands in. */
    val ink: Color? = null,
    /** False for a control that shows only a mouse. The ring says the focus there. */
    val shows: Boolean = true,
)

/**
 * `state.pressPlace: over`: the tint lies over what a control holds, and what takes the press draws it. On glass it stays under, but for
 * an app with an ink of its own. A [DSPressHook] with an indication goes before the word.
 */
@Composable
internal fun pressLiesOver(onGlass: Boolean = false): Boolean {
    val hook = LocalDSPressHook.current
    return DSTheme.state.pressPlace == DSPressPlace.over && hook?.indication == null && (!onGlass || hook?.covers == true)
}

/** Whether the line of a control with this fill lies over its press: as a [DSPressHook] with an ink says, else when it can be seen. */
@Composable
internal fun DSFill.lineLiesOver(): Boolean {
    val hook = LocalDSPressHook.current
    return if (hook?.covers == true) hook.lineOver else border != background
}

/** The tint of a control whose [fill] is known: in the colour of its words, and none where it stays under on glass. */
@Composable
internal fun DSOverTint.offGlass(fill: DSFill): DSOverTint? =
    ofWordsOn(fill).takeIf { LocalDSPressHook.current?.covers == true || fill.pressOnGlass() == null }

/** In the colour of the words on [fill], as under them: what is around a filled control can be the colour of the fill itself. */
internal fun DSOverTint.ofWordsOn(fill: DSFill): DSOverTint =
    if (ink != null || !fill.content.isSpecified) this else DSOverTint(shape, fill.content, shows)

/**
 * For the `clickable` of a control: what shows its press. That is the app's own, or [over] all of the control, or nothing here, since
 * [dsPressTint] draws it under the content.
 */
@Composable
internal fun DSPress.indication(over: DSOverTint?): Indication {
    val hook = LocalDSPressHook.current
    hook?.indication?.let { return it }
    if (over == null || !pressLiesOver()) return touch
    val state = DSTheme.state
    val look =
        OverLook(
            press = this,
            shape = if (hook?.covers != true || hook.cutsInk) over.shape else RectangleShape,
            color = hook?.ink ?: over.ink ?: LocalDSContentColor.current,
            pressed = if (over.shows) state.overlayOpacity(DSTheme.elevation.none) else 0f,
            hovered = state.hoverOpacity(),
            focused = state.focusOverlay?.takeIf { over.shows } ?: 0f,
            held = LocalForcedState.current == DSInteractionState.pressed,
        )
    val now = rememberUpdatedState(look)
    // With animations off too the system's ripple stays, as in every other app of the phone.
    val isFlat = state.pressForm == DSPressForm.flat
    return remember(now, isFlat) { OverIndication(now, isFlat) }
}

/** The tint [over] a part that does not take the press itself, such as the box of a checkbox beside its label. */
@Composable
internal fun Modifier.dsPressOver(
    press: DSPress,
    over: DSOverTint?,
): Modifier = if (over == null || !pressLiesOver()) this else indication(press.interactions, press.indication(over))

@Immutable
internal class OverLook(
    val press: DSPress,
    val shape: Shape,
    val color: Color,
    val pressed: Float,
    val hovered: Float,
    val focused: Float,
    /** Pressed for a picture. A thing that is held while its menu is open shows nothing here. */
    val held: Boolean,
) {
    /** A control that works on what was asked shows no press. */
    val takesPress: Boolean get() = pressed > 0f && !press.loading

    /** For the system's ripple. */
    fun strengths(): RippleAlpha =
        RippleAlpha(
            draggedAlpha = 0f,
            focusedAlpha = focused,
            hoveredAlpha = if (press.loading) 0f else hovered,
            pressedAlpha = pressed,
        )

    /** For `pressForm: flat`, all of it at once: no more than the strongest of the three. */
    fun flat(
        fraction: Float = press.fraction,
        hover: Float = press.hover,
        hasFocus: Boolean = press.focused,
    ): Float = lerp(maxOf(hovered * hover, if (hasFocus) focused else 0f), pressed, fraction)
}

/** The same one as long as the control is there, so that a ripple runs to its end whatever changes. */
private data class OverIndication(
    val look: State<OverLook>,
    val isFlat: Boolean,
) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = OverNode(interactionSource, look, isFlat)
}

/**
 * What the ripple hears of [all] that happens: no press while there is none to show, since one without strength could still sparkle, and
 * no focus without a tint, which would take the place of the mouse.
 */
private class HeardByRipple(
    all: InteractionSource,
    look: State<OverLook>,
) : InteractionSource {
    override val interactions: Flow<Interaction> =
        all.interactions.filter {
            when (it) {
                is PressInteraction.Press -> look.value.takesPress
                is FocusInteraction.Focus -> look.value.focused > 0f
                else -> true
            }
        }
}

private class OverNode(
    interactions: InteractionSource,
    private val look: State<OverLook>,
    isFlat: Boolean,
) : DelegatingNode(),
    DrawModifierNode {
    private val outlines = OutlineCache()
    private val ripple: DrawModifierNode? =
        if (isFlat) {
            null
        } else {
            delegate(
                createRippleModifierNode(
                    interactionSource = HeardByRipple(interactions, look),
                    bounded = true,
                    radius = Dp.Unspecified,
                    color = { look.value.color },
                    rippleAlpha = { look.value.strengths() },
                ),
            ) as DrawModifierNode
        }

    override fun ContentDrawScope.draw() {
        drawContent()
        val now = look.value
        if (ripple == null) {
            tint(now, now.flat())
        } else {
            if (now.held) tint(now, now.pressed * now.press.settled)
            clipPath(outlines.path(now.shape, this)) { with(ripple) { WithoutContent(this@draw).draw() } }
        }
    }

    private fun DrawScope.tint(
        now: OverLook,
        strength: Float,
    ) {
        if (strength > 0f) drawOutline(outlines.outline(now.shape, this), now.color, alpha = strength)
    }
}
