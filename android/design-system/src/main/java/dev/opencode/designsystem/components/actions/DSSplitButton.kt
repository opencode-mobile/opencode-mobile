package dev.opencode.designsystem.components.actions

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.zIndex
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlassPlace
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPress
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.LocalDSGlassPlace
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsFocusRing
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.dsPressMotion
import dev.opencode.designsystem.draw.dsPressTint
import dev.opencode.designsystem.draw.focusRingRoom
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.hoverOpacity
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.draw.roundOneLine
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor

enum class DSSplitButtonEmphasis { primary, secondary }

/**
 * A main action with a second part that opens more choices. The menu belongs to the caller: show it while [menuOpen],
 * which also turns the glyph. [menuLabel] is what a screen reader says for the second part.
 */
@Composable
fun DSSplitButton(
    label: String,
    onClick: () -> Unit,
    menuLabel: String,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasis: DSSplitButtonEmphasis = DSSplitButtonEmphasis.primary,
    menuGlyph: DSGlyph = DSGlyph.chevronDown,
    menuOpen: Boolean = false,
    enabled: Boolean = true,
    look: DSButtonLook? = null,
) {
    val style = DSTheme.component("splitButton", look)
    val fill = style.splitButtonFill(emphasis)
    val type = style.text("text")
    val shape = style.shape("radius").roundOneLine(style.size("height"), type, DSTheme.space.xs)
    val elevation = style.elevation("elevation")
    val main = rememberDSPress(enabled)
    val menu = rememberDSPress(enabled)
    val whole = rememberEither(main, menu)
    val turn = animateFloatAsState(if (menuOpen) 180f else 0f, DSTheme.motion.quickSpec(), label = "menu")

    DSContainer(
        fill = fill,
        shape = shape,
        modifier = modifier.dsPressMotion(whole, fill.shadow(elevation)).dsDisabled(!enabled),
        elevation = elevation,
        press = whole,
    ) {
        Row(Modifier.dsNaturalWidth().height(IntrinsicSize.Min).defaultMinSize(minHeight = style.size("height"))) {
            Half(
                onClick = onClick,
                press = main,
                other = menu,
                shape = shape.copy(topEnd = ZeroCornerSize, bottomEnd = ZeroCornerSize),
                modifier = Modifier.weight(1f, fill = false),
            ) {
                DSLabel(
                    text = label,
                    type = type,
                    modifier = Modifier.padding(horizontal = style.space("padX"), vertical = DSTheme.space.xs),
                    align = TextAlign.Center,
                )
            }
            // On a borderless fill the border colour is the fill itself, which would not show.
            val line = if (fill.border == fill.background) fill.content.copy(alpha = LINE_ON_FILL) else fill.border
            Spacer(Modifier.width(style.stroke("separator")).fillMaxHeight().background(line))
            Half(
                onClick = onMenuClick,
                press = menu,
                other = main,
                shape = shape.copy(topStart = ZeroCornerSize, bottomStart = ZeroCornerSize),
                modifier =
                    Modifier.semantics {
                        contentDescription = menuLabel
                        val toggle = {
                            onMenuClick()
                            true
                        }
                        if (enabled && menuOpen) collapse(action = toggle)
                        if (enabled && !menuOpen) expand(action = toggle)
                    },
            ) {
                DSGlyphMark(menuGlyph, DSTheme.size.iconMd, Modifier.graphicsLayer { rotationZ = turn.value })
            }
        }
    }
}

@Composable
internal fun DSComponentStyle.splitButtonFill(emphasis: DSSplitButtonEmphasis): DSFill {
    val stroke = stroke("stroke")
    return when (emphasis) {
        DSSplitButtonEmphasis.primary -> dsFill(option("primaryFill"), DSTone.of(option("primaryColor")), stroke)
        DSSplitButtonEmphasis.secondary -> {
            val word = option("secondaryFill")
            if (word == "wash") return buttonWash()
            dsFill(word, DSTone.neutral, stroke).let { if (word == "outline") it.outlinedIn(option("outlineColor")) else it }
        }
    }
}

/** One pressable part. The whole shape shows the press; the part under the finger is tinted once more. */
@Composable
private fun Half(
    onClick: () -> Unit,
    press: DSPress,
    other: DSPress,
    shape: Shape,
    modifier: Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val tint = LocalDSContentColor.current
    // On glass the whole shape has all the wash there may be.
    val onGlass = LocalDSGlassPlace.current == DSGlassPlace.onGlass
    val state = DSTheme.state
    Box(
        modifier =
            modifier
                .zIndex(if (press.focused) 1f else 0f)
                .fillMaxHeight()
                .defaultMinSize(minWidth = DSTheme.size.touch)
                .focusShape(focusRingRoom())
                .clickable(press.interactions, press.touch, enabled = press.enabled, role = Role.Button, onClick = onClick)
                .dsFocusRing(press.focused, shape)
                .dsPressTint(
                    press = rememberAlone(press, other),
                    shape = shape,
                    color = tint,
                    pressed = if (onGlass) 0f else state.pressedOverlay,
                    hovered = if (onGlass) 0f else state.hoverOpacity(),
                    onGlass = onGlass,
                ),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** Pressed while [first] or [second] is. */
@Composable
private fun rememberEither(
    first: DSPress,
    second: DSPress,
): DSPress {
    val one by rememberUpdatedState(first)
    val two by rememberUpdatedState(second)
    return DSPress(
        touches = remember(first.touch, second.touch) { listOf(first.touch, second.touch) },
        enabled = first.enabled,
        busy = false,
        loading = false,
        pressed = first.pressed || second.pressed,
        hovered = first.hovered || second.hovered,
        focused = false,
        progress = remember { derivedStateOf { maxOf(one.fraction, two.fraction) } },
        standing = remember { derivedStateOf { maxOf(one.settled, two.settled) } },
        mouse = remember { derivedStateOf { maxOf(one.hover, two.hover) } },
        motion = remember { derivedStateOf { maxOf(one.moved, two.moved) } },
    )
}

/** What [press] shows beyond [other]: nothing when both are held, as in a forced state, since the whole shape is tinted already. */
@Composable
private fun rememberAlone(
    press: DSPress,
    other: DSPress,
): DSPress {
    val one by rememberUpdatedState(press)
    val two by rememberUpdatedState(other)
    return DSPress(
        touches = press.touches,
        enabled = press.enabled,
        busy = false,
        loading = false,
        pressed = press.pressed,
        hovered = press.hovered,
        focused = false,
        progress = remember { derivedStateOf { (one.fraction - two.fraction).coerceAtLeast(0f) } },
        standing = remember { derivedStateOf { (one.settled - two.settled).coerceAtLeast(0f) } },
        mouse = remember { derivedStateOf { one.hover } },
        motion = remember { derivedStateOf { one.moved } },
    )
}

/** Opacity of a separator drawn in the content colour. */
private const val LINE_ON_FILL = 0.35f
