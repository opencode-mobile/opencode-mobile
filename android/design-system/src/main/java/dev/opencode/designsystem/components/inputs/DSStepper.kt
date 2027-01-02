package dev.opencode.designsystem.components.inputs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSOverTint
import dev.opencode.designsystem.draw.OnFill
import dev.opencode.designsystem.draw.dsContainer
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.offGlass
import dev.opencode.designsystem.draw.rememberDSHaptics
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

/** A number with minus and plus buttons. The button that would leave the [range] is disabled. */
@Composable
fun DSStepper(
    value: Int,
    onValueChange: (Int) -> Unit,
    range: IntRange,
    accessibilityLabel: String?,
    decreaseLabel: String,
    increaseLabel: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val style = DSTheme.component("stepper")
    val press = rememberInputPress(enabled)
    val fill = dsFill(style.option("fill"), stroke = style.stroke("stroke"))
    val line = fill.borderWidth
    val haptics = rememberDSHaptics("stepper")
    val step = { by: Int ->
        haptics.ticked()
        onValueChange(value + by)
    }
    val height = style.size("height")
    val inner = (style.radius("radius") - line).coerceAtLeast(0.dp)
    Row(
        modifier =
            modifier
                .inputLabel(accessibilityLabel)
                .dsDisabled(!press.enabled)
                .dsContainer(fill, style.shape("radius"))
                .defaultMinSize(minHeight = height)
                .padding(line)
                .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OnFill(fill) {
            StepButton(DSGlyph.minus, decreaseLabel, value > range.first, press.takesInput, height, inner) { step(-1) }
            Spacer(Modifier.width(line).fillMaxHeight().background(fill.border))
            Box(
                modifier = Modifier.defaultMinSize(minWidth = height).padding(horizontal = DSTheme.space.sm),
                contentAlignment = Alignment.Center,
            ) {
                DSLabel(
                    text = value.toString(),
                    type = DSTheme.type.bodyStrong,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = fill.content,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.width(line).fillMaxHeight().background(fill.border))
            StepButton(DSGlyph.plus, increaseLabel, value < range.last, press.takesInput, height, inner) { step(1) }
        }
    }
}

@Composable
private fun StepButton(
    glyph: DSGlyph,
    label: String,
    possible: Boolean,
    takesInput: Boolean,
    height: Dp,
    radius: Dp,
    onClick: () -> Unit,
) {
    // A disabled stepper dims as a whole, so its buttons do not dim again.
    val press = rememberDSPress(enabled = possible || !takesInput, busy = !takesInput)
    val shape = dsShape(radius)
    val fill = dsFill("ghost")
    Box(
        modifier =
            Modifier
                .semantics { contentDescription = label }
                .innerPressable(press, onClick, shape, DSOverTint(shape).offGlass(fill))
                .dsContainer(fill, shape, press = press)
                .fillMaxHeight()
                .defaultMinSize(minWidth = maxOf(height, DSTheme.size.touch)),
        contentAlignment = Alignment.Center,
    ) { DSGlyphMark(glyph, DSTheme.size.iconMd, color = fill.content) }
}
