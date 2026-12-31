package dev.opencode.designsystem.components.inputs

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.lerp
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSOverTint
import dev.opencode.designsystem.draw.DSPress
import dev.opencode.designsystem.draw.DSRendered
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsContainer
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsFocusRing
import dev.opencode.designsystem.draw.dsPointer
import dev.opencode.designsystem.draw.dsPressMotion
import dev.opencode.designsystem.draw.dsPressOver
import dev.opencode.designsystem.draw.focusRingRoom
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.offGlass
import dev.opencode.designsystem.draw.rememberDSHaptics
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

/**
 * What a switch renderer draws. [onFill] is the look of the on side, [onThumb] and [offThumb] the thumb's colour on each
 * side; [radius], [stroke] and [thumb] are the settings.
 */
@Immutable
internal class DSSwitchConfig(
    val on: Boolean,
    val press: DSPress,
    val onFill: DSFill,
    val onThumb: Color,
    val offThumb: Color,
    val radius: Dp,
    val stroke: Dp,
    val thumb: String,
)

/** Turns one setting on or off at once. [accessibilityLabel] says which one. */
@Composable
fun DSSwitch(
    on: Boolean,
    onChange: (Boolean) -> Unit,
    accessibilityLabel: String?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val style = DSTheme.component("switch")
    val press = rememberInputPress(enabled)
    val haptics = rememberDSHaptics("switch")
    val stroke = style.stroke("stroke")
    val onFill = dsFill("solid", DSTone.of(style.option("onColor")), stroke)
    val config =
        DSSwitchConfig(
            on = on,
            press = press,
            onFill = onFill,
            onThumb = style.thumbColor(true, onFill),
            offThumb = style.thumbColor(false, onFill),
            radius = style.radius("radius"),
            stroke = stroke,
            thumb = style.option("thumb"),
        )
    Box(
        modifier
            .inputLabel(accessibilityLabel)
            .focusShape(focusRingRoom())
            .dsPointer(press.takesInput)
            .toggleable(
                value = on,
                interactionSource = press.interactions,
                indication = press.touch,
                enabled = press.takesInput,
                role = Role.Switch,
                onValueChange = {
                    haptics.turned(it)
                    onChange(it)
                },
            ).dsDisabled(!press.enabled),
    ) {
        DSRendered(style, config) { switch, drawn -> DefaultSwitch(switch, drawn) }
    }
}

@Composable
internal fun DSComponentStyle.thumbColor(
    on: Boolean,
    onFill: DSFill,
): Color =
    when {
        option("thumbColor") == "inverse" -> DSTheme.colors.surfaceInverse
        option("thumbColor") == "light" -> Color.White
        on -> onFill.content
        else -> DSTheme.colors.bg
    }

/** 0 when off, 1 when on, and between while the thumb slides. */
@Composable
private fun switchProgress(on: Boolean): State<Float> =
    animateFloatAsState(if (on) 1f else 0f, DSTheme.motion.standardSpec(), label = "switch")

@Composable
private fun DefaultSwitch(
    config: DSSwitchConfig,
    modifier: Modifier,
) {
    val colors = DSTheme.colors
    val height = DSTheme.size.controlSm * TRACK_HEIGHT
    val inset = config.stroke + if (config.thumb == "flush") DSTheme.space.none else DSTheme.space.xxs * THUMB_GAP
    val shape = dsShape(config.radius)
    val progress = switchProgress(config.on)
    val motion = DSTheme.motion
    val track by animateColorAsState(if (config.on) config.onFill.background else colors.textSubtle, motion.standardSpec(), label = "track")
    val thumb by animateColorAsState(if (config.on) config.onThumb else config.offThumb, motion.standardSpec(), label = "thumb")
    val fill =
        DSFill(
            background = track,
            content = if (config.on) config.onFill.content else colors.text,
            border = if (config.on) config.onFill.border else colors.borderStrong,
            borderWidth = config.stroke,
        )
    Spacer(
        modifier
            .dsPressMotion(config.press, DSTheme.elevation.none)
            .dsFocusRing(config.press.focused, shape)
            .dsPressOver(config.press, DSOverTint(shape).offGlass(fill))
            .dsContainer(fill, shape, press = config.press)
            .size(height * TRACK_RATIO, height)
            .drawBehind {
                val gap = inset.toPx()
                val side = size.height - 2 * gap
                val travelled = lerp(gap, size.width - gap - side, progress.value)
                val x = if (layoutDirection == LayoutDirection.Rtl) size.width - side - travelled else travelled
                val radius = (minOf(config.radius.toPx(), size.height / 2) - gap).coerceAtLeast(0f)
                drawRoundRect(thumb, Offset(x, gap), Size(side, side), CornerRadius(radius))
            },
    )
}

// Shares of `controlSm`, of the track's height and of `xxs`.
private const val TRACK_HEIGHT = 0.875f
private const val TRACK_RATIO = 1.7f
private const val THUMB_GAP = 1.5f
