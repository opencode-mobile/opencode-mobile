package dev.opencode.designsystem.components.lists

import androidx.compose.foundation.Indication
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material.ripple.createRippleModifierNode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.OutlineCache
import dev.opencode.designsystem.draw.WithoutContent
import dev.opencode.designsystem.draw.hoverOpacity
import dev.opencode.designsystem.draw.overlayOpacity
import dev.opencode.designsystem.draw.pressOnGlass
import dev.opencode.designsystem.spec.DSPressPlace
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme

/** `pressPlace`: whether the ripple of a row with this [fill] lies under its words. On glass it always does. */
@Composable
internal fun DSComponentStyle.pressLiesUnder(fill: DSFill): Boolean =
    option("pressPlace") == "under" || DSTheme.state.pressPlace == DSPressPlace.under || fill.pressOnGlass() != null

/**
 * The system's ripple in [color], as strong as the style has a press, a mouse and the focus. It has no state of its own, so that a long
 * list pays nothing for it. [cut] is the shape it is cut to, or null where what it lies on is cut already.
 */
@Composable
internal fun rowRipple(
    color: Color,
    cut: Shape? = null,
): Indication {
    val state = DSTheme.state
    val strengths =
        RippleAlpha(
            draggedAlpha = 0f,
            focusedAlpha = state.focusOverlay ?: 0f,
            hoveredAlpha = state.hoverOpacity(),
            pressedAlpha = state.overlayOpacity(DSTheme.elevation.none),
        )
    return remember(color, strengths, cut) { RowRipple(color, strengths, cut) }
}

private data class RowRipple(
    val color: Color,
    val strengths: RippleAlpha,
    val cut: Shape?,
) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode {
        val ripple = createRippleModifierNode(interactionSource, bounded = true, radius = Dp.Unspecified, color = { color }) { strengths }
        return if (cut == null) ripple else CutRippleNode(ripple, cut)
    }
}

/** A ripple over what the row holds, which itself is not cut. */
private class CutRippleNode(
    ripple: DelegatableNode,
    private val cut: Shape,
) : DelegatingNode(),
    DrawModifierNode {
    private val outlines = OutlineCache()
    private val ripple = delegate(ripple) as DrawModifierNode

    override fun ContentDrawScope.draw() {
        drawContent()
        clipPath(outlines.path(cut, this)) { with(ripple) { WithoutContent(this@draw).draw() } }
    }
}
