package dev.opencode.designsystem.components.inputs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsPointer
import dev.opencode.designsystem.draw.focusRingRoom
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.rememberDSHaptics
import dev.opencode.designsystem.theme.DSTheme

enum class DSRadioGroupAxis { stack, row }

/** Picks exactly one of a few [options]. [selected] is an index, or null before the first choice. A radio is a circle in every style. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DSRadioGroup(
    options: List<String>,
    selected: Int?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    axis: DSRadioGroupAxis = DSRadioGroupAxis.stack,
    enabled: Boolean = true,
    accessibilityLabel: String? = null,
) {
    val group = modifier.inputLabel(accessibilityLabel).selectableGroup()
    val radios: @Composable () -> Unit = {
        options.forEachIndexed { index, label ->
            ForcedStateFor(index == 0) { Radio(label, index == selected, enabled) { onSelect(index) } }
        }
    }
    when (axis) {
        DSRadioGroupAxis.stack -> Column(group) { radios() }
        DSRadioGroupAxis.row -> FlowRow(group, horizontalArrangement = Arrangement.spacedBy(DSTheme.space.lg)) { radios() }
    }
}

@Composable
private fun Radio(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
) {
    val style = DSTheme.component("radioGroup")
    val press = rememberInputPress(enabled)
    val haptics = rememberDSHaptics("radioGroup")
    val line = maxOf(style.stroke("stroke"), DSTheme.stroke.thin)
    val dot = style.option("mark") == "dot"
    val fill = choiceFill(selected, solid = !dot, tone = DSTone.of(style.option("onColor")), line = line)
    ChoiceRow(
        label = label,
        press = press,
        modifier =
            Modifier.focusShape(focusRingRoom()).dsPointer(press.takesInput).selectable(
                selected = selected,
                interactionSource = press.interactions,
                indication = press.touch,
                enabled = press.takesInput,
                role = Role.RadioButton,
                onClick = {
                    if (!selected) haptics.ticked()
                    onSelect()
                },
            ),
    ) {
        ChoiceMark(fill, CircleShape, press, line) { side ->
            if (selected && dot) Box(Modifier.size(side * DOT_SHARE).background(fill.content, CircleShape))
        }
    }
}

/** The dot's share of the space inside the ring's line. */
private const val DOT_SHARE = 0.5f
