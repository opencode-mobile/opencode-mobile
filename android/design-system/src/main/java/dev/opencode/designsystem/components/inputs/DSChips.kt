package dev.opencode.designsystem.components.inputs

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPress
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme

enum class DSChipsSelection { single, multiple, none }

enum class DSChipsLayout { scroll, wrap }

@Immutable
data class DSChip(
    val label: String,
    val leadingIcon: DSGlyph? = null,
)

/**
 * Small pills for filters and choices. A press gives [onSelectedChange] the new set of indexes; with
 * [DSChipsSelection.none] chips are plain buttons and only [onPress] runs. [scrollInset] is the room before the first and
 * after the last chip of a row that scrolls from edge to edge.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DSChips(
    items: List<DSChip>,
    modifier: Modifier = Modifier,
    selected: Set<Int> = emptySet(),
    onSelectedChange: (Set<Int>) -> Unit = {},
    onPress: (Int) -> Unit = {},
    selection: DSChipsSelection = DSChipsSelection.single,
    layout: DSChipsLayout = DSChipsLayout.scroll,
    enabled: Boolean = true,
    accessibilityLabel: String? = null,
    scrollInset: Dp = 0.dp,
) {
    val style = DSTheme.component("chips")
    val gap = style.space("gap")
    val group =
        modifier
            .inputLabel(accessibilityLabel)
            .then(if (selection == DSChipsSelection.single) Modifier.selectableGroup() else Modifier)
    val chips: @Composable () -> Unit = {
        items.forEachIndexed { index, chip ->
            ForcedStateFor(index == 0) {
                Chip(chip, index in selected, selection, enabled) {
                    onPress(index)
                    when (selection) {
                        DSChipsSelection.single -> onSelectedChange(setOf(index))
                        DSChipsSelection.multiple -> onSelectedChange(if (index in selected) selected - index else selected + index)
                        DSChipsSelection.none -> Unit
                    }
                }
            }
        }
    }
    when (layout) {
        DSChipsLayout.scroll ->
            Row(
                modifier = group.scrollWithRoom(DSTheme.state.focusWidth + DSTheme.state.focusOffset, scrollInset),
                horizontalArrangement = Arrangement.spacedBy(gap),
            ) { chips() }
        DSChipsLayout.wrap -> {
            // The touch size around each chip already keeps the lines apart.
            val reserved = (DSTheme.size.touch - style.size("height")).coerceAtLeast(0.dp)
            FlowRow(
                modifier = group,
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalArrangement = Arrangement.spacedBy((gap - reserved).coerceAtLeast(0.dp)),
            ) { chips() }
        }
    }
}

@Composable
private fun Chip(
    chip: DSChip,
    isSelected: Boolean,
    selection: DSChipsSelection,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val state =
        when (selection) {
            DSChipsSelection.single -> Modifier.semantics { selected = isSelected }
            DSChipsSelection.multiple -> Modifier.semantics { toggleableState = ToggleableState(isSelected) }
            DSChipsSelection.none -> Modifier
        }
    ChipFrame(
        onClick = onClick,
        filled = isSelected && selection != DSChipsSelection.none,
        press = rememberInputPress(enabled),
        role =
            when (selection) {
                DSChipsSelection.single -> Role.RadioButton
                DSChipsSelection.multiple -> Role.Checkbox
                DSChipsSelection.none -> Role.Button
            },
        modifier = state,
    ) { style ->
        chip.leadingIcon?.let { DSGlyphMark(it, DSTheme.size.iconSm) }
        DSLabel(chip.label, style.text("text"), Modifier.weight(1f, fill = false), maxLines = 1)
    }
}

@Composable
internal fun DSComponentStyle.chipFill(selected: Boolean): DSFill {
    val stroke = stroke("stroke")
    val word = option(if (selected) "selectedFill" else "fill")
    return when {
        // The spec's `sunken` without its border.
        selected && word == "neutral" -> dsFill("sunken")
        selected -> dsFill(word, DSTone.accent, stroke)
        word == "ghost" -> dsFill("ghost").copy(content = DSTheme.colors.textMuted)
        else -> dsFill(word, stroke = stroke)
    }
}

/** One chip's shape, from the settings of `chips`. Select's `chip` shape uses it too. */
@Composable
internal fun ChipFrame(
    onClick: () -> Unit,
    filled: Boolean,
    press: DSPress,
    role: Role,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    content: @Composable RowScope.(DSComponentStyle) -> Unit,
) {
    val style = DSTheme.component("chips")
    val stroke = style.stroke("stroke")
    val usual = style.chipFill(filled)
    val fill =
        if (isError) usual.copy(border = DSTheme.colors.danger, borderWidth = maxOf(stroke, DSTheme.stroke.thin)) else usual
    DSPressable(
        onClick = onClick,
        fill = fill,
        shape = style.shape("radius"),
        modifier = modifier,
        press = press,
        role = role,
    ) {
        Row(
            modifier =
                Modifier
                    .dsNaturalWidth()
                    .defaultMinSize(minHeight = style.size("height"))
                    .padding(horizontal = DSTheme.space.md, vertical = DSTheme.space.xxs),
            horizontalArrangement = Arrangement.spacedBy(DSTheme.space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) { content(style) }
    }
}

/** A horizontal scroll that clips [room] outside its own edges, so the first chip's focus ring is whole. */
@Composable
private fun Modifier.scrollWithRoom(
    room: Dp,
    inset: Dp,
): Modifier =
    layout { measurable, constraints ->
        val extra = room.roundToPx()
        val row = measurable.measure(constraints.offset(horizontal = 2 * extra))
        layout(row.width - 2 * extra, row.height) { row.place(-extra, 0) }
    }.horizontalScroll(rememberScrollState()).padding(horizontal = room + inset)
