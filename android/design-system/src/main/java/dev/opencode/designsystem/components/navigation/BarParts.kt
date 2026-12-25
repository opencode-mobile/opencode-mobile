package dev.opencode.designsystem.components.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.actions.IconButtonFrame
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSForcedState
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsContainer
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsInsetFocusRing
import dev.opencode.designsystem.draw.dsPressMotion
import dev.opencode.designsystem.draw.dsTouchTarget
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import dev.opencode.designsystem.theme.dsShape

/**
 * One icon action in a Top Bar, Toolbar or Floating Dock. [label] is what a screen reader says; let it name what a
 * [badge] stands for, since the dot itself is not read. [anchor] wraps the button, to hang a `DSMenu` or a `DSTooltip`
 * on it.
 */
class DSBarAction(
    val glyph: DSGlyph,
    val label: String,
    val emphasis: DSIconButtonEmphasis = DSIconButtonEmphasis.tertiary,
    val enabled: Boolean = true,
    val badge: Boolean = false,
    val anchor: @Composable (button: @Composable () -> Unit) -> Unit = { button -> button() },
    val onClick: () -> Unit,
)

/** With [circled], as in a Top Bar with tonal actions, the button is a filled circle whatever its emphasis. */
@Composable
internal fun BarActionButton(
    action: DSBarAction,
    circled: Boolean = false,
) {
    action.anchor {
        Box(contentAlignment = Alignment.Center) {
            if (!circled) {
                DSIconButton(
                    glyph = action.glyph,
                    accessibilityLabel = action.label,
                    onClick = action.onClick,
                    emphasis = action.emphasis,
                    size = DSIconButtonSize.compact,
                    enabled = action.enabled,
                )
            } else {
                IconButtonFrame(
                    accessibilityLabel = action.label,
                    onClick = action.onClick,
                    fill = circleFill(action.emphasis),
                    shape = dsShape(DSTheme.shape.full),
                    side = DSTheme.size.controlMd,
                    elevation = DSTheme.elevation.none,
                    press = rememberDSPress(enabled = action.enabled),
                ) { DSGlyphMark(action.glyph, DSTheme.size.iconSm) }
            }
            if (action.badge) DSBadge(Modifier.onGlyphCorner(DSTheme.size.iconSm))
        }
    }
}

/** A `primary` action keeps its own colour in the circle; the others are tonal. */
@Composable
internal fun circleFill(emphasis: DSIconButtonEmphasis): DSFill =
    if (emphasis == DSIconButtonEmphasis.primary) {
        dsFill("solid", DSTone.of(DSTheme.component("iconButton").option("primaryColor")))
    } else {
        dsFill("sunken")
    }

/**
 * Puts a badge over the upper end corner of the glyph of [glyphSize] in the middle of the parent Box: a dot on the corner
 * itself, a [count] further in, since it is larger. It takes no space of its own.
 */
@Composable
internal fun Modifier.onGlyphCorner(
    glyphSize: Dp,
    count: Boolean = false,
): Modifier {
    val over = DSTheme.space.xs
    val start = if (count) glyphSize / 4 else glyphSize / 2 - over
    val bottom = if (count) glyphSize / 10 else over - glyphSize / 2
    return layout { measurable, _ ->
        val badge = measurable.measure(Constraints())
        layout(0, 0) { badge.placeRelative(start.roundToPx(), bottom.roundToPx() - badge.height) }
    }
}

/** The room a compact icon button reserves for touch beyond what it draws. Bars take it out of their own gaps. */
@Composable
internal fun compactButtonSlack(): Dp = (DSTheme.size.touch - DSTheme.component("iconButton").size("sizeCompact")).coerceAtLeast(0.dp)

/** What a selected tab draws with: [on] by itself, [onSoft] on [soft], [onSolid] on [solid]. */
internal class SelectedColors(
    val on: Color,
    val soft: Color,
    val onSoft: Color,
    val solid: Color,
    val onSolid: Color,
)

@Composable
internal fun selectedColors(option: String): SelectedColors {
    val colors = DSTheme.colors
    return with(colors) {
        when (option) {
            "accent" -> SelectedColors(accentText, accentSoft, onAccentSoft, accent, onAccent)
            "primary" -> SelectedColors(primary, surfaceSunken, primary, primary, onPrimary)
            else -> SelectedColors(text, surfaceSunken, text, surfaceInverse, textInverse)
        }
    }
}

internal class ForcedItem(
    val index: Int,
    val state: DSInteractionState,
)

internal val LocalForcedItem = compositionLocalOf<ForcedItem?> { null }

/** Holds only the item at [index] of the bar or menu inside in [state]. For galleries and captures, not for app code. */
@Composable
fun DSForcedItem(
    index: Int,
    state: DSInteractionState,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalForcedItem provides ForcedItem(index, state), content = content)
}

/**
 * An item that touches its neighbours, such as a tab or a menu row. Like `DSPressable`, but its focus ring is drawn
 * inside its [shape], where neighbours and scrolling parents cannot cover it.
 */
@Composable
internal fun EdgePressable(
    index: Int,
    onClick: () -> Unit,
    background: Color,
    contentColor: Color,
    shape: Shape,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    role: Role? = Role.Button,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    val forced = LocalForcedItem.current?.takeIf { it.index == index }
    val item: @Composable () -> Unit = {
        val press = rememberDSPress(enabled = enabled)
        val none = DSTheme.elevation.none
        Box(
            modifier =
                modifier
                    .dsTouchTarget()
                    .clickable(press.interactions, indication = null, enabled = enabled, role = role, onClick = onClick)
                    .dsPressMotion(press, none)
                    .dsDisabled(!enabled)
                    .dsContainer(DSFill(background, contentColor), shape, none, press)
                    .dsInsetFocusRing(press.focused, shape),
            contentAlignment = contentAlignment,
        ) {
            CompositionLocalProvider(LocalDSContentColor provides contentColor) { content() }
        }
    }
    if (forced == null) item() else DSForcedState(forced.state, item)
}

/** A line along the top or bottom edge, over the bar's fill. The bar adds [width] of padding there. */
internal fun Modifier.edgeRule(
    width: Dp,
    top: Boolean,
    color: () -> Color,
): Modifier =
    drawWithContent {
        drawContent()
        val line = width.toPx()
        if (line > 0f) drawRect(color(), Offset(0f, if (top) 0f else size.height - line), Size(size.width, line))
    }
