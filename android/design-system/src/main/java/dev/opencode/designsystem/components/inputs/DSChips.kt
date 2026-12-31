package dev.opencode.designsystem.components.inputs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.layout.FillsRow
import dev.opencode.designsystem.components.layout.LocalDSEdgeInset
import dev.opencode.designsystem.components.layout.ScrollsRow
import dev.opencode.designsystem.components.layout.rememberRowReach
import dev.opencode.designsystem.draw.DSDot
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSFillMaterial
import dev.opencode.designsystem.draw.DSFixedSize
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPress
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.KeepChosenInView
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.filledOverPage
import dev.opencode.designsystem.draw.losesItsInk
import dev.opencode.designsystem.draw.rememberDSHaptics
import dev.opencode.designsystem.draw.rememberRowPlaces
import dev.opencode.designsystem.draw.scrollWithRoom
import dev.opencode.designsystem.draw.selected
import dev.opencode.designsystem.draw.selectedOnGlass
import dev.opencode.designsystem.spec.DSChipsLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSChipsSelection { single, multiple, none }

enum class DSChipsLayout { scroll, wrap }

enum class DSChipsSize { regular, mini }

@Immutable
data class DSChip(
    val label: String,
    val leadingIcon: DSGlyph? = null,
    /** A dot of a colour of its own in place of the icon, for a label that has one. */
    val leadingDot: Color? = null,
)

/**
 * Small pills for filters and choices. A press gives [onSelectedChange] the new set of indexes; with
 * [DSChipsSelection.none] chips are plain buttons and only [onPress] runs. [leading] is one thing before the first chip that
 * scrolls or wraps with them, such as a small Avatar, and is not one of the choices. In a `DSEdgeToEdge` a scrolling row runs from
 * edge to edge; [scrollInset] is for one that does so outside a page, the room before its first and after its last item. `mini` chips
 * stand beside small text.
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
    leading: (@Composable () -> Unit)? = null,
    scrollInset: Dp = LocalDSEdgeInset.current,
    look: DSChipsLook? = null,
    size: DSChipsSize = DSChipsSize.regular,
) {
    val style = DSTheme.component("chips", look)
    val mini = size == DSChipsSize.mini
    val gap = if (mini) DSTheme.space.xs else style.space("gap")
    // The targets of two lines of small ones meet halfway.
    val lineGap = if (mini) DSTheme.space.sm else gap
    val group =
        Modifier
            .inputLabel(accessibilityLabel)
            .then(if (selection == DSChipsSelection.single) Modifier.selectableGroup() else Modifier)
    val haptics = rememberDSHaptics("chips")
    val wraps = layout == DSChipsLayout.wrap && style.option("overflow") == "wrap"
    val places = rememberRowPlaces()
    val chips: @Composable () -> Unit = {
        items.forEachIndexed { index, chip ->
            ForcedStateFor(index == 0) {
                Chip(chip, index in selected, selection, enabled, style, mini, wraps, places.ofItem(index)) {
                    when (selection) {
                        DSChipsSelection.single -> if (selected != setOf(index)) haptics.ticked()
                        DSChipsSelection.multiple -> haptics.turned(index !in selected)
                        DSChipsSelection.none -> Unit
                    }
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
    val first = leading?.let { @Composable { CompositionLocalProvider(LocalDSEdgeInset provides 0.dp, content = it) } }
    val reach = rememberRowReach()
    val place = if (reach == null) FillsRow else ScrollsRow(reach)
    val room = DSTheme.state.focusWidth + DSTheme.state.focusOffset
    val scroll = rememberScrollState()
    val scrolling = Modifier.scrollWithRoom(room, scrollInset, reach = reach, scroll = scroll).then(places.ofRow)
    if (layout == DSChipsLayout.scroll && selection != DSChipsSelection.none) {
        val ends = with(LocalDensity.current) { (room + scrollInset).roundToPx() * 2 }
        KeepChosenInView(scroll, places, selected, { ends + (reach?.start ?: 0) + (reach?.end ?: 0) })
    }
    val apart = Arrangement.spacedBy(gap)
    when {
        layout == DSChipsLayout.wrap && first != null -> WrapAfter(first, style.space("leadingGap"), gap, lineGap, modifier, group, chips)
        layout == DSChipsLayout.wrap -> FlowRow(modifier.then(group), apart, Arrangement.spacedBy(lineGap)) { chips() }
        first != null ->
            Row(
                modifier.then(place).semantics { isTraversalGroup = true }.then(scrolling),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.padding(end = style.space("leadingGap")).readFirst()) { first() }
                Row(group, apart) { chips() }
            }
        else -> Row(modifier.then(place).then(group).then(scrolling), apart) { chips() }
    }
}

/** Before its neighbours in the same traversal group. */
private fun Modifier.readFirst() =
    semantics {
        isTraversalGroup = true
        traversalIndex = -1f
    }

/** The top of the place [WrapAfter] keeps free on the first line. */
private val LeadingTop = HorizontalAlignmentLine(::minOf)

/**
 * [leading] and then [chips], wrapping as one, though only the chips are inside [group]. The chips leave a place free on their first
 * line, and [leading] is put there.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WrapAfter(
    leading: @Composable () -> Unit,
    leadingGap: Dp,
    gap: Dp,
    lineGap: Dp,
    modifier: Modifier,
    group: Modifier,
    chips: @Composable () -> Unit,
) {
    // Written while measuring the leading part, before the chips that read it are measured.
    val taken = remember { mutableStateOf(IntSize.Zero) }
    val place =
        Modifier.layout { measurable, _ ->
            val nothing = measurable.measure(Constraints.fixed(0, 0))
            val width = taken.value.width + (leadingGap - gap).roundToPx()
            layout(width.coerceAtLeast(0), taken.value.height, mapOf(LeadingTop to 0)) { nothing.place(0, 0) }
        }
    Layout(
        contents =
            listOf(
                { Box(Modifier.readFirst()) { leading() } },
                {
                    FlowRow(
                        modifier = group,
                        horizontalArrangement = Arrangement.spacedBy(gap),
                        verticalArrangement = Arrangement.spacedBy(lineGap),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Spacer(place)
                        chips()
                    }
                },
            ),
        modifier = modifier.semantics { isTraversalGroup = true },
    ) { (firsts, rows), constraints ->
        val first = firsts.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
        taken.value = IntSize(first.width, first.height)
        val row = rows.first().measure(constraints)
        val top = row[LeadingTop].let { if (it == AlignmentLine.Unspecified) 0 else it }
        layout(row.width, row.height) {
            first.placeRelative(0, top)
            row.placeRelative(0, 0)
        }
    }
}

@Composable
private fun Chip(
    chip: DSChip,
    isSelected: Boolean,
    selection: DSChipsSelection,
    enabled: Boolean,
    style: DSComponentStyle,
    mini: Boolean,
    /** Whether a label that is wider than its place goes on to a second line. */
    wraps: Boolean,
    modifier: Modifier,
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
        modifier = modifier.then(state),
        style = style,
        mini = mini,
        gap = if (mini) DSTheme.space.xs else style.space("glyphGap"),
    ) {
        val solid = isSelected && style.option("selectedFill") == "outline" && losesItsInk()
        val dot = chip.leadingDot
        if (dot != null) {
            DSDot(dot)
        } else {
            chip.leadingIcon?.let { DSGlyphMark(it, if (mini) DSFixedSize.glyph else style.chipGlyph(), solid = solid) }
        }
        DSLabel(
            text = chip.label,
            type = if (mini) DSTheme.type.labelSmall else style.text("text"),
            modifier = Modifier.weight(1f, fill = false),
            maxLines = if (wraps) Int.MAX_VALUE else 1,
        )
    }
}

/** The glyph of a chip that is not `mini`. */
@Composable
internal fun DSComponentStyle.chipGlyph(): Dp =
    when (option("glyphSize")) {
        "between" -> (DSTheme.size.iconSm + DSTheme.size.iconMd) / 2
        "iconMd" -> DSTheme.size.iconMd
        else -> DSTheme.size.iconSm
    }

/** What a chip is filled with. The line round a [selected] one is at least `selectedStroke` wide; `neutral` and `ghost` have none. */
@Composable
internal fun DSComponentStyle.chipFill(selected: Boolean): DSFill {
    val fill = restingOrSelectedFill(selected)
    val bare = option(if (selected) "selectedFill" else "fill") in setOf("neutral", "ghost", "wash")
    return when {
        bare -> fill
        selected -> fill.copy(borderWidth = maxOf(fill.borderWidth, stroke("selectedStroke")))
        option("lineColor") == "auto" -> fill
        else -> fill.copy(border = color("lineColor"))
    }
}

/** A disabled chip with `disabledLook: plain`, which keeps its strength. */
@Composable
internal fun DSComponentStyle.plainChipFill(): DSFill =
    dsFill("surface", stroke = stroke("stroke")).copy(content = DSTheme.colors.textMuted, border = DSTheme.colors.borderSoft)

@Composable
private fun DSComponentStyle.restingOrSelectedFill(selected: Boolean): DSFill {
    val stroke = stroke("stroke")
    val word = option(if (selected) "selectedFill" else "fill")
    return when {
        // Weak colour of its own: `text` at rest without a line, where the line's room stays, and `accent` with a line when selected.
        word == "wash" && !selected -> {
            val text = DSTheme.colors.text
            DSFill(text.copy(alpha = sizeBetween("wash")?.value ?: WASH), text, Color.Transparent, stroke)
        }
        word == "wash" -> {
            val accent = DSTheme.colors.accent
            val line = accent.copy(alpha = sizeBetween("selectedLine")?.value ?: WASH_LINE)
            val ground = accent.copy(alpha = sizeBetween("selectedWash")?.value ?: WASH_SELECTED)
            DSFill(ground, DSTheme.colors.accentText, line, maxOf(stroke, DSTheme.stroke.thin))
        }
        // The spec's `sunken` without its border.
        selected && word == "neutral" -> dsFill("sunken").selected()
        // On glass the line alone may be round every chip.
        selected && word == "outline" && losesItsInk() ->
            dsFill(word, DSTone.accent, stroke).copy(background = selectedOnGlass().background, material = DSFillMaterial.wash)
        selected -> dsFill(word, if (word == "solid") DSTone.selection else DSTone.accent, stroke)
        word == "ghost" -> dsFill("ghost").copy(content = DSTheme.colors.textMuted)
        else -> dsFill(word, stroke = stroke)
    }
}

/** How strong the washes are where the style does not say. */
private const val WASH = 0.08f
private const val WASH_SELECTED = 0.12f
private const val WASH_LINE = 0.3f

/** One chip's shape, from the settings of `chips`. Select's `chip` shape uses it too. */
@Composable
internal fun ChipFrame(
    onClick: () -> Unit,
    filled: Boolean,
    press: DSPress,
    role: Role,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    style: DSComponentStyle = DSTheme.component("chips"),
    mini: Boolean = false,
    gap: Dp = DSTheme.space.xs,
    content: @Composable RowScope.(DSComponentStyle) -> Unit,
) {
    val stroke = style.stroke("stroke")
    val plain = !press.enabled && style.option("disabledLook") == "plain"
    val usual = (if (plain) style.plainChipFill() else style.chipFill(filled)).filledOverPage()
    val fill =
        if (isError) usual.copy(border = DSTheme.colors.danger, borderWidth = maxOf(stroke, DSTheme.stroke.thin)) else usual
    DSPressable(
        onClick = onClick,
        fill = fill,
        shape = style.sizeBetween("radius")?.let(::dsShape) ?: style.shape("radius"),
        modifier = modifier,
        press = press,
        role = role,
        fades = !plain,
    ) {
        Row(
            modifier =
                Modifier
                    .dsNaturalWidth()
                    .defaultMinSize(minHeight = style.size(if (mini) "heightMini" else "height"))
                    .padding(
                        horizontal = if (mini) DSTheme.space.sm else DSTheme.space.md,
                        vertical = if (mini) DSTheme.space.xxs else style.space("padY"),
                    ),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically,
        ) { content(style) }
    }
}
