package dev.opencode.designsystem.components.lists

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSRowButtons
import dev.opencode.designsystem.components.actions.LocalDSRowButtons
import dev.opencode.designsystem.components.actions.LocalDSRowEnd
import dev.opencode.designsystem.components.inputs.LocalChoiceInRow
import dev.opencode.designsystem.components.primitives.LocalDSThumbnail
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSFillMaterial
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.LocalDSThing
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.losesItsInk
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.draw.selectedOnGlass
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSListItemLook
import dev.opencode.designsystem.spec.DSTypeRole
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
 * Over 130% text the title and the subtitle are not cut short, and what stands beside them gives way to their longest word.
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
    look: DSListItemLook? = null,
) {
    val style = DSTheme.component("listItem", look)
    val mark = style.option("selected").takeIf { selected }
    val fill = style.rowFill(mark)
    val washed = fill.material == DSFillMaterial.wash
    val shape = if (LocalDSInBlock.current) LocalDSRowShape.current else style.shape("selectedRadius")
    val inset = rowInset(style)
    val placed = modifier.focusShape(isControl = false, isChosen = selected).outset(start = inset.outset, end = inset.outset)
    // The control dims itself, so the row dims only what is around it.
    val holdsControl = leading == DSListItemLeading.control || trailing == DSListItemTrailing.control
    val dimmed = Modifier.dsDisabled(!enabled && holdsControl)
    val quiet = if (mark == "tonal") fill.content else DSTheme.colors.textMuted
    val value = if (mark == "tonal") fill.content else style.color("valueColor")
    // Content of the row's own, such as an Icon, is not quiet unless its tone says so.
    val own = if (mark == "tonal") fill.content else DSTheme.colors.text
    val ownLeading = leadingContent != null && (leading != DSListItemLeading.icon || leadingIcon == null)
    val ownTrailing = trailingContent != null && trailing != DSListItemTrailing.value
    val state =
        Modifier.semantics {
            if (selected) this.selected = true
            checked?.let { toggleableState = ToggleableState(it) }
        }

    // An ellipsis would hide most of the words at a large text size, and nothing else on the row says them.
    val whole = LocalDensity.current.fontScale > CUT_UP_TO
    val top = lines == DSListItemLines.three
    val buttons = remember { DSRowButtons() }
    val content: @Composable () -> Unit = {
        TitleRow(
            modifier =
                Modifier
                    .dsNaturalWidth()
                    .selectedMark(mark, shape)
                    .fillMaxWidth()
                    .heightIn(min = maxOf(style.size("minHeight"), DSTheme.size.touch))
                    .padding(horizontal = inset.padding, vertical = style.space("padY"))
                    .wrapContentHeight(if (top) Alignment.Top else Alignment.CenterVertically),
            showsWhole = whole,
            leastBesideButton = {
                when {
                    buttons.any -> TEXT_BESIDE_BUTTON
                    whole && buttons.links -> 0.dp
                    else -> null
                }
            },
            mostEnd = MOST_SIDE,
            beforeOnTop = top,
            textOnTop = top,
            endOnTop = top,
            before = {
                Side(
                    LocalDSThumbnail,
                    // Two icons stand closer than other things do.
                    if (leading == DSListItemLeading.icon) DSTheme.space.xs else DSTheme.space.sm,
                    if (ownLeading) own else quiet,
                    if (leading == DSListItemLeading.control) Modifier.controlSide(checked) else dimmed,
                ) {
                    when (leading) {
                        DSListItemLeading.none -> null
                        DSListItemLeading.icon ->
                            leadingIcon?.let { { LeadingIcon(it, style.iconFill(mark), solid = washed) } }
                                ?: leadingContent
                        DSListItemLeading.avatar, DSListItemLeading.control -> leadingContent
                    }
                }
            },
            end = {
                CompositionLocalProvider(LocalDSRowButtons provides buttons) {
                    Side(
                        LocalDSRowEnd,
                        DSTheme.space.sm,
                        when {
                            ownTrailing -> own
                            trailing == DSListItemTrailing.value -> value
                            else -> quiet
                        },
                        if (trailing == DSListItemTrailing.control) Modifier.controlSide(checked) else dimmed,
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
        ) {
            Column(dimmed) {
                TitleAndIcon(title, style.text("titleText"), titleColor(mark, fill), whole, titleIcon, titleIconLabel)
                if (subtitle != null && lines != DSListItemLines.one) {
                    val type = style.text("subtitleText")
                    if (whole) {
                        AddressLabel(subtitle, type, quiet)
                    } else {
                        DSLabel(subtitle, type, color = quiet, maxLines = if (top) 2 else 1)
                    }
                }
            }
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

/** The [title], on one line unless it shows [whole], and the small mark after it, which keeps its room. */
@Composable
private fun TitleAndIcon(
    title: String,
    type: DSTypeRole,
    color: Color,
    whole: Boolean,
    icon: DSGlyph?,
    iconLabel: String?,
) {
    val lines = if (whole) Int.MAX_VALUE else 1
    if (icon == null) {
        DSLabel(title, type, color = color, maxLines = lines)
        return
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(DSTheme.space.xs), Alignment.CenterVertically) {
        DSLabel(title, type, Modifier.weight(1f, fill = false), color = color, maxLines = lines)
        DSGlyphMark(icon, DSTheme.size.iconSm, color = DSTheme.colors.accentText, accessibilityLabel = iconLabel, solid = true)
    }
}

/** What a row with this selected [mark] (null when it is not selected) is filled with. On glass one that only changes the title's ink gets a wash. */
@Composable
internal fun DSComponentStyle.rowFill(mark: String?): DSFill =
    when {
        mark == "tonal" -> dsFill("tonal", DSTone.accent)
        mark == "text" && losesItsInk() -> selectedOnGlass()
        else -> dsFill("ghost")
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
    solid: Boolean,
) {
    if (circle == null) {
        DSGlyphMark(glyph, DSTheme.size.iconMd, solid = solid)
    } else {
        DSContainer(circle, dsShape(DSTheme.shape.full), Modifier.size(DSTheme.size.controlMd), contentAlignment = Alignment.Center) {
            DSGlyphMark(glyph, DSTheme.size.iconMd, solid = solid)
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

/** Up to this text size the title and the subtitle are cut short, over it they show whole. */
private const val CUT_UP_TO = 1.3f

/** What stands before the text or after it takes at most this much of the row. */
private const val MOST_SIDE = 0.5f
