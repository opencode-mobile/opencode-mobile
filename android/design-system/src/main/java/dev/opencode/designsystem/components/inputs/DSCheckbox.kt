package dev.opencode.designsystem.components.inputs

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSOverTint
import dev.opencode.designsystem.draw.DSPress
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.OnFill
import dev.opencode.designsystem.draw.dsContainer
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsFocusRing
import dev.opencode.designsystem.draw.dsPointer
import dev.opencode.designsystem.draw.dsPressMotion
import dev.opencode.designsystem.draw.dsPressOver
import dev.opencode.designsystem.draw.offGlass
import dev.opencode.designsystem.draw.onOwnGround
import dev.opencode.designsystem.draw.rememberDSHaptics
import dev.opencode.designsystem.draw.tone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

/**
 * Picks any number of options from a set. [indeterminate] draws a dash, for a box that stands for a partly checked
 * set. Without a [label], pass an [accessibilityLabel].
 */
@Composable
fun DSCheckbox(
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    indeterminate: Boolean = false,
    enabled: Boolean = true,
    accessibilityLabel: String? = null,
) {
    val style = DSTheme.component("checkbox")
    val press = rememberInputPress(enabled)
    val haptics = rememberDSHaptics("checkbox")
    val tone = DSTone.of(style.option("onColor"))
    val mark = style.option("mark")
    val on = checked || indeterminate
    val line = maxOf(style.stroke("stroke"), DSTheme.stroke.thin)
    val radius = style.radius("radius")
    val fill = choiceFill(on, solid = mark != "fill", tone = tone, line = line)
    val named = if (label == null) Modifier.inputLabel(accessibilityLabel) else Modifier
    ChoiceRow(
        label = label,
        press = press,
        modifier =
            modifier.then(named).dsPointer(press.takesInput).triStateToggleable(
                state =
                    when {
                        indeterminate -> ToggleableState.Indeterminate
                        checked -> ToggleableState.On
                        else -> ToggleableState.Off
                    },
                interactionSource = press.interactions,
                indication = press.touch,
                enabled = press.takesInput,
                role = Role.Checkbox,
                onClick = {
                    haptics.turned(!checked)
                    onChange(!checked)
                },
            ),
    ) {
        val dash = DSTheme.stroke.thick
        ChoiceMark(fill, style.shape("radius"), press, line) { side ->
            when {
                indeterminate -> Box(Modifier.size(side).drawBehind { dash(fill.content, dash) })
                !checked -> Unit
                mark == "fill" ->
                    Box(
                        Modifier.size(side * FILL_SHARE).drawBehind {
                            drawRoundRect(fill.content, cornerRadius = CornerRadius(radius.toPx() / 2))
                        },
                    )
                mark == "cross" -> DSGlyphMark(DSGlyph.close, side * GLYPH_SHARE, color = fill.content)
                else -> DSGlyphMark(DSGlyph.check, side * GLYPH_SHARE, color = fill.content)
            }
        }
    }
}

/**
 * The fill of a checkbox or radio. [solid] fills the whole mark when it is on; otherwise only its line takes the tone. Without a fill of
 * the tone it keeps its ground inside glass, as a field does, since a box that glass shows through can hardly be seen.
 */
@Composable
internal fun choiceFill(
    on: Boolean,
    solid: Boolean,
    tone: DSTone,
    line: Dp,
): DSFill {
    val colors = DSTheme.colors
    val tones = colors.tone(tone)
    return when {
        !on -> DSFill(onOwnGround(colors.surface), colors.text, colors.borderControl, line)
        solid -> dsFill("solid", tone, line)
        else -> DSFill(onOwnGround(colors.surface), tones.ink, tones.line, line)
    }
}

/** The box or ring of a choice. [content] gets the side of the space inside the line. */
@Composable
internal fun ChoiceMark(
    fill: DSFill,
    shape: Shape,
    press: DSPress,
    line: Dp,
    content: @Composable (side: Dp) -> Unit,
) {
    val quick = DSTheme.motion
    val background by animateColorAsState(fill.background, quick.quickSpec(), label = "choice")
    val border by animateColorAsState(fill.border, quick.quickSpec(), label = "choiceLine")
    val outer = DSTheme.size.iconLg
    Box(
        modifier =
            Modifier
                .dsPressMotion(press, DSTheme.elevation.none)
                .dsFocusRing(press.focused, shape)
                .dsPressOver(press, DSOverTint(shape).offGlass(fill))
                .dsContainer(fill.copy(background = background, border = border), shape, press = press)
                .size(outer)
                .padding(line),
        contentAlignment = Alignment.Center,
    ) { OnFill(fill) { content(outer - line * 2) } }
}

private fun DrawScope.dash(
    color: Color,
    thickness: Dp,
) {
    val height = maxOf(thickness.toPx(), size.height * DASH_HEIGHT)
    val width = size.width * DASH_WIDTH
    drawRect(color, Offset((size.width - width) / 2, (size.height - height) / 2), Size(width, height))
}

// Shares of the space inside the box's line.
private const val GLYPH_SHARE = 0.88f
private const val FILL_SHARE = 0.64f
private const val DASH_WIDTH = 0.56f
private const val DASH_HEIGHT = 0.14f
