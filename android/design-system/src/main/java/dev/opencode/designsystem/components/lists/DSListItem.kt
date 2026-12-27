package dev.opencode.designsystem.components.lists

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import dev.opencode.designsystem.components.actions.DSRowButtons
import dev.opencode.designsystem.components.actions.LocalDSRowButtons
import dev.opencode.designsystem.components.actions.LocalDSRowEnd
import dev.opencode.designsystem.components.inputs.LocalChoiceInRow
import dev.opencode.designsystem.components.primitives.LocalDSThumbnail
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.LocalDSThing
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import dev.opencode.designsystem.theme.dsShape

enum class DSListItemLines { one, two, three }

enum class DSListItemLeading { none, icon, avatar, control }

enum class DSListItemTrailing { none, chevron, value, control, badge }

/**
 * One row. [leadingIcon] fills the `icon` side and [trailingValue] the `value` side; an avatar, a badge or a control
 * goes in [leadingContent] or [trailingContent]. Those also take an Image, an Icon or two, or a Tag in place of what the
 * variant draws; a leading picture becomes a small thumbnail. A compact Button or an Icon Button in [trailingContent] is a
 * target of its own. A Button with a label goes below the text when there is no room for it beside it.
 *
 * [titleIcon] is a small mark after the title that always shows, and [titleIconLabel] says what it means.
 *
 * A row for an on/off control passes [checked] and changes it in [onClick]. The whole row then is the switch (or, with
 * a leading control, the checkbox) for input and screen readers, and the control inside only shows the value. A control
 * draws its own disabled look, so disable it together with the row.
 */
@Composable
fun DSListItem(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    lines: DSListItemLines = DSListItemLines.one,
    leading: DSListItemLeading = DSListItemLeading.none,
    trailing: DSListItemTrailing = DSListItemTrailing.none,
    leadingIcon: DSGlyph? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    trailingValue: String? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    selected: Boolean = false,
    checked: Boolean? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    titleIcon: DSGlyph? = null,
    titleIconLabel: String? = null,
) {
    val style = DSTheme.component("listItem")
    val mark = style.option("selected").takeIf { selected }
    val fill = if (mark == "tonal") dsFill("tonal", DSTone.accent) else dsFill("ghost")
    val shape = if (LocalDSInBlock.current) LocalDSRowShape.current else style.shape("selectedRadius")
    val inset = rowInset()
    val placed = modifier.focusShape(isControl = false).outset(start = inset.outset, end = inset.outset)
    // The control dims itself, so the row dims only what is around it.
    val holdsControl = leading == DSListItemLeading.control || trailing == DSListItemTrailing.control
    val dimmed = Modifier.dsDisabled(!enabled && holdsControl)
    val quiet = if (mark == "tonal") fill.content else DSTheme.colors.textMuted
    // Content of the row's own, such as an Icon, is not quiet unless its tone says so.
    val own = if (mark == "tonal") fill.content else DSTheme.colors.text
    val ownLeading = leadingContent != null && (leading != DSListItemLeading.icon || leadingIcon == null)
    val ownTrailing = trailingContent != null && trailing != DSListItemTrailing.value
    val iconFill = style.iconFill(mark)
    val state =
        Modifier.semantics {
            if (selected) this.selected = true
            checked?.let { toggleableState = ToggleableState(it) }
        }

    // The width inside the row. Written while measuring it, before the end that reads it is measured.
    val inside = remember { mutableIntStateOf(Constraints.Infinity) }
    val buttons = remember { DSRowButtons() }
    val content: @Composable () -> Unit = {
        Row(
            modifier =
                Modifier
                    .dsNaturalWidth()
                    .selectedMark(mark, shape)
                    .fillMaxWidth()
                    .heightIn(min = maxOf(style.size("minHeight"), DSTheme.size.touch))
                    .padding(horizontal = inset.padding, vertical = style.space("padY"))
                    .layout { measurable, constraints ->
                        inside.intValue = constraints.maxWidth
                        val row = measurable.measure(constraints)
                        layout(row.width, row.height) { row.place(0, 0) }
                    },
            horizontalArrangement = Arrangement.spacedBy(DSTheme.space.md),
            verticalAlignment = if (lines == DSListItemLines.three) Alignment.Top else Alignment.CenterVertically,
        ) {
            Side(
                LocalDSThumbnail,
                // Two icons stand closer than other things do.
                if (leading == DSListItemLeading.icon) DSTheme.space.xs else DSTheme.space.sm,
                if (ownLeading) own else quiet,
                if (leading ==
                    DSListItemLeading.control
                ) {
                    Modifier.atMostHalfWidth().controlSide(checked)
                } else {
                    Modifier.atMostHalfWidth().then(dimmed)
                },
            ) {
                when (leading) {
                    DSListItemLeading.none -> null
                    DSListItemLeading.icon -> leadingIcon?.let { { LeadingIcon(it, iconFill) } } ?: leadingContent
                    DSListItemLeading.avatar, DSListItemLeading.control -> leadingContent
                }
            }
            TextAndEnd(
                buttons = buttons,
                rowWidth = { inside.intValue },
                top = lines == DSListItemLines.three,
                modifier = Modifier.weight(1f),
                text = {
                    Column(dimmed) {
                        val titleLabel: @Composable (Modifier) -> Unit = {
                            DSLabel(title, style.text("titleText"), it, color = titleColor(mark, fill), maxLines = 1)
                        }
                        if (titleIcon == null) {
                            titleLabel(Modifier)
                        } else {
                            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(DSTheme.space.xs), Alignment.CenterVertically) {
                                titleLabel(Modifier.weight(1f, fill = false))
                                DSGlyphMark(
                                    glyph = titleIcon,
                                    size = DSTheme.size.iconSm,
                                    color = DSTheme.colors.accentText,
                                    accessibilityLabel = titleIconLabel,
                                    solid = true,
                                )
                            }
                        }
                        if (subtitle != null && lines != DSListItemLines.one) {
                            DSLabel(
                                text = subtitle,
                                type = style.text("subtitleText"),
                                color = quiet,
                                maxLines = if (lines == DSListItemLines.three) 2 else 1,
                            )
                        }
                    }
                },
                end = {
                    CompositionLocalProvider(LocalDSRowButtons provides buttons) {
                        Side(
                            LocalDSRowEnd,
                            DSTheme.space.sm,
                            if (ownTrailing) own else quiet,
                            if (trailing ==
                                DSListItemTrailing.control
                            ) {
                                Modifier.controlSide(checked)
                            } else {
                                dimmed
                            },
                        ) {
                            when (trailing) {
                                DSListItemTrailing.none -> null
                                DSListItemTrailing.chevron -> {
                                    { DSGlyphMark(DSGlyph.chevronRight, DSTheme.size.iconSm) }
                                }
                                DSListItemTrailing.value ->
                                    trailingValue?.let { { DSLabel(it, style.text("subtitleText")) } } ?: trailingContent
                                DSListItemTrailing.control, DSListItemTrailing.badge -> trailingContent
                            }
                        }
                    }
                },
            )
        }
    }

    if (onClick == null) {
        DSContainer(
            fill = fill,
            shape = shape,
            modifier =
                placed
                    .then(
                        LocalDSThing.current?.modifier ?: Modifier,
                    ).semantics(mergeDescendants = !holdsControl) {}
                    .then(state)
                    .dsDisabled(
                        !enabled && !holdsControl,
                    ),
        ) { content() }
    } else {
        DSPressable(
            onClick = onClick,
            fill = fill,
            shape = shape,
            modifier = placed.then(state),
            press = rememberDSPress(enabled = enabled || holdsControl, busy = !enabled),
            role =
                when {
                    checked == null -> Role.Button
                    leading == DSListItemLeading.control -> Role.Checkbox
                    else -> Role.Switch
                },
        ) { content() }
    }
}

/** The title's colour in a row with this selected [mark] (null when it is not selected) on [fill]. */
@Composable
internal fun titleColor(
    mark: String?,
    fill: DSFill,
): Color = if (mark == "text") DSTheme.colors.accentText else fill.content

/** The circle behind the leading icon and the icon's colour on it, or null when the icon stands by itself. */
@Composable
internal fun DSComponentStyle.iconFill(mark: String?): DSFill? {
    val content = if (mark == "tonal") DSTheme.colors.onAccentSoft else DSTheme.colors.text
    return when (option("iconContainer")) {
        "tonal" -> dsFill("sunken").copy(content = content)
        "outline" -> dsFill("ghost").copy(content = content, border = DSTheme.colors.border, borderWidth = DSTheme.stroke.hairline)
        else -> null
    }
}

@Composable
private fun LeadingIcon(
    glyph: DSGlyph,
    circle: DSFill?,
) {
    if (circle == null) {
        DSGlyphMark(glyph, DSTheme.size.iconMd)
    } else {
        DSContainer(circle, dsShape(DSTheme.shape.full), Modifier.size(DSTheme.size.controlMd), contentAlignment = Alignment.Center) {
            DSGlyphMark(glyph, DSTheme.size.iconMd)
        }
    }
}

/**
 * The leading or trailing content in the row's quiet colour, nothing when there is none.
 * [place] tells what is inside which side it is on, and [gap] stands between two things there.
 */
@Composable
private fun Side(
    place: ProvidableCompositionLocal<Boolean>,
    gap: Dp,
    color: Color,
    modifier: Modifier,
    content: @Composable () -> (@Composable () -> Unit)?,
) {
    val drawn = content() ?: return
    CompositionLocalProvider(LocalDSContentColor provides color, LocalChoiceInRow provides true, place provides true) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically,
        ) { drawn() }
    }
}

/** With a [checked] row the row itself is the control, so the one inside is neither focused nor read. */
private fun Modifier.controlSide(checked: Boolean?): Modifier =
    if (checked == null) this else focusProperties { canFocus = false }.clearAndSetSemantics {}

/** `bar` is a block along the start edge, `outline` a border. `tonal` is the row's fill and `text` the title's colour. */
@Composable
private fun Modifier.selectedMark(
    mark: String?,
    shape: Shape,
): Modifier {
    val color = DSTheme.colors.accentText
    val thick = DSTheme.stroke.thick
    val bar = thick * 2
    return when (mark) {
        "bar" ->
            drawWithCache {
                val outline = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
                val width = bar.toPx()
                val start = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
                onDrawWithContent {
                    drawContent()
                    clipPath(outline) { drawRect(color, Offset(start, 0f), Size(width, size.height)) }
                }
            }
        "outline" -> border(thick, color, shape)
        else -> this
    }
}
