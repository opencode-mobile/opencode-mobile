package dev.opencode.designsystem.components.lists

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidedValue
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
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSThumbnail
import dev.opencode.designsystem.components.primitives.LocalDSThumbnail
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSFillMaterial
import dev.opencode.designsystem.draw.DSFixedSize
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.LocalDSDestructive
import dev.opencode.designsystem.draw.LocalDSThing
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.glyph
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.draw.losesItsInk
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.draw.rememberDSHaptics
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.draw.selectedOnGlass
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSListItemLook
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor

enum class DSListItemLines { one, two, three }

enum class DSListItemLeading { none, icon, avatar, control }

enum class DSListItemTrailing { none, chevron, value, control, badge }

/** How large a picture, a Media Tile without words or an Avatar at the start is. All rows of one list have the same. */
enum class DSListItemLeadingSize { regular, large, wide }

/**
 * The colour of the title. It repeats what the words say, since a screen reader does not hear it. `faint` is for a row that has no value
 * yet and invites one, `link` for one that leads somewhere.
 */
enum class DSListItemTone { default, muted, accent, danger, faint, link }

/** What takes the tone: the title, or also the leading glyph, the trailing value and the chevron, or all of them and the subtitle. */
enum class DSListItemToneOf { title, row, whole }

/**
 * One row. [leadingIcon] fills the `icon` side and [trailingValue] the `value` side; an avatar, a badge or a control
 * goes in [leadingContent] or [trailingContent]. Those also take an Image, an Icon or two, or a Tag in place of what the
 * variant draws; a leading picture becomes a small thumbnail. A compact Button or an Icon Button in [trailingContent] is a
 * target of its own. A Button with a label goes below the text when there is no room for it beside it.
 *
 * Over 130% text the title and the subtitle are not cut short, and what stands beside them gives way to their longest word.
 *
 * [leadingSize] is for a picture or an Avatar in [leadingContent]. [tone] colours the title, or with [toneOf] `row` also the leading
 * glyph, the trailing value and the chevron, and with `whole` the subtitle and [meta] too.
 *
 * [meta] is one short line of its own under the subtitle, such as a time or an age, for what must not get lost at the end of a long one.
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
    leadingSize: DSListItemLeadingSize = DSListItemLeadingSize.regular,
    tone: DSListItemTone = DSListItemTone.default,
    toneOf: DSListItemToneOf = DSListItemToneOf.title,
    meta: String? = null,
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
    // On a tonal fill, the row's own or that of a lifted one, everything is in the colour that belongs to it.
    val onTonal = LocalDSLiftedInk.current ?: fill.content.takeIf { mark == "tonal" }
    val quiet = onTonal ?: DSTheme.colors.textMuted
    val ink = tone.ink()
    val rowInk = ink.takeIf { toneOf != DSListItemToneOf.title }
    val under = onTonal ?: ink?.takeIf { toneOf == DSListItemToneOf.whole } ?: quiet
    val value = onTonal ?: rowInk ?: style.color("valueColor")
    val glyphInk = if (tone == DSListItemTone.faint && rowInk != null) DSTheme.colors.textFaint else rowInk
    val chevron = onTonal ?: glyphInk ?: style.glyphColor("chevronColor")
    val glyph = onTonal ?: glyphInk ?: style.glyphColor("leadingColor")
    // On glass the glyph of a row that takes something away stays red beside its words.
    val redGlyph = tone == DSListItemTone.danger && rowInk != null
    // Content of the row's own, such as an Icon, is not quiet unless its tone says so.
    val own = onTonal ?: DSTheme.colors.text
    val ownGlyph = onTonal ?: glyphInk ?: own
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
    val endAlign =
        when (style.option("trailingAlign")) {
            "title" -> RowEndAlign.title
            "center" -> RowEndAlign.center
            else -> null
        }
    val titleType = style.text("titleText")
    val padY = style.space("padY")
    val content: @Composable () -> Unit = {
        TitleRow(
            modifier =
                Modifier
                    .dsNaturalWidth()
                    .selectedMark(mark, shape)
                    .fillMaxWidth()
                    .heightIn(min = maxOf(style.size("minHeight"), DSTheme.size.touch))
                    .padding(horizontal = inset.padding, vertical = padY)
                    // The row itself puts its end in the middle of all its height.
                    .then(
                        if (top && endAlign == RowEndAlign.center) {
                            Modifier
                        } else {
                            Modifier.wrapContentHeight(if (top) Alignment.Top else Alignment.CenterVertically)
                        },
                    ),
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
            endAlign = endAlign,
            titleLine = titleType.lineHeight(),
            endReach = padY,
            leadGap = style.leadGap(),
            before = {
                Side(
                    listOf(
                        LocalDSThumbnail provides leadingSize.thumbnail(),
                        LocalDSDestructive provides redGlyph,
                    ),
                    // Two icons stand closer than other things do.
                    if (leading == DSListItemLeading.icon) DSTheme.space.xs else DSTheme.space.sm,
                    if (ownLeading) ownGlyph else glyph,
                    (
                        if (leading ==
                            DSListItemLeading.control
                        ) {
                            Modifier.controlSide(checked)
                        } else {
                            dimmed
                        }
                    ).then(style.leadingColumn(leadingSize)),
                ) {
                    when (leading) {
                        DSListItemLeading.none -> null
                        DSListItemLeading.icon ->
                            leadingIcon?.let { { LeadingIcon(it, style, style.iconFill(onTonal, glyphInk, redGlyph), solid = washed) } }
                                ?: leadingContent
                        DSListItemLeading.avatar, DSListItemLeading.control -> leadingContent
                    }
                }
            },
            end = {
                CompositionLocalProvider(LocalDSRowButtons provides buttons) {
                    Side(
                        listOf(LocalDSRowEnd provides true, LocalDSThumbnail provides style.trailingThumbnail()),
                        DSTheme.space.sm,
                        when {
                            ownTrailing -> own
                            trailing == DSListItemTrailing.value -> value
                            trailing == DSListItemTrailing.chevron -> chevron
                            else -> quiet
                        },
                        if (trailing == DSListItemTrailing.control) Modifier.controlSide(checked) else dimmed,
                    ) {
                        when (trailing) {
                            DSListItemTrailing.none -> null
                            DSListItemTrailing.chevron -> {
                                { DSGlyphMark(DSGlyph.chevronRight, style.glyphSize("chevronSize")) }
                            }
                            DSListItemTrailing.value ->
                                trailingValue?.let { { DSLabel(it, style.text("subtitleText")) } } ?: trailingContent
                            DSListItemTrailing.control, DSListItemTrailing.badge -> trailingContent
                        }
                    }
                }
            },
        ) {
            Column(dimmed, Arrangement.spacedBy(style.space("textGap"))) {
                TitleAndIcon(title, titleType, onTonal ?: titleColor(mark, fill, ink), whole, titleIcon, titleIconLabel)
                if (subtitle != null && lines != DSListItemLines.one) {
                    val type = style.text("subtitleText")
                    if (whole) {
                        AddressLabel(subtitle, type, under)
                    } else {
                        DSLabel(subtitle, type, color = under, maxLines = if (top) 2 else 1)
                    }
                }
                meta?.let { DSLabel(it, style.text("subtitleText"), color = under, maxLines = if (whole) Int.MAX_VALUE else 1) }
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
        val haptics = rememberDSHaptics(if (leading == DSListItemLeading.control) "checkbox" else "switch")
        DSPressable(
            onClick = {
                checked?.let { haptics.turned(!it) }
                onClick()
            },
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
    tone: Color? = null,
): Color =
    when (mark) {
        "text" -> DSTheme.colors.accentText
        "tonal" -> fill.content
        else -> tone ?: fill.content
    }

/** What the words of a row with this tone draw in, or null for its usual colours. */
@Composable
internal fun DSListItemTone.ink(): Color? =
    when (this) {
        DSListItemTone.default -> null
        DSListItemTone.muted -> DSTheme.colors.textMuted
        DSListItemTone.accent -> DSTheme.colors.accentText
        DSListItemTone.danger -> DSTheme.colors.dangerText
        // Its words invite somebody to do something. Only its glyphs are as faint as the theme allows.
        DSListItemTone.faint -> DSTheme.colors.textMuted
        DSListItemTone.link -> DSTheme.colors.link
    }

/** The colour of a glyph, where `accent` is the one for words. */
@Composable
internal fun DSComponentStyle.glyphColor(key: String): Color =
    when (option(key)) {
        "accent" -> DSTheme.colors.accentText
        "text" -> DSTheme.colors.text
        "textFaint" -> DSTheme.colors.textFaint
        else -> DSTheme.colors.textMuted
    }

/** The room after the leading part, or null for what stands between all parts. */
@Composable
internal fun DSComponentStyle.leadGap(): Dp? = DSTheme.space[option("leadingGap")]

@Composable
internal fun DSComponentStyle.glyphSize(key: String): Dp = DSTheme.size.glyph(option(key)) ?: DSTheme.size.iconSm

@Composable
private fun DSListItemLeadingSize.thumbnail(): DSThumbnail =
    when (this) {
        DSListItemLeadingSize.regular -> DSThumbnail(DSTheme.size.controlLg)
        DSListItemLeadingSize.large -> DSThumbnail(DSFixedSize.xl, DSFixedSize.xl, DSAvatarSize.xl)
        DSListItemLeadingSize.wide -> DSThumbnail(DSFixedSize.wide, DSTheme.size.controlLg, DSAvatarSize.large)
    }

/** The size of a picture at the end, or null when the caller gives it. */
@Composable
private fun DSComponentStyle.trailingThumbnail(): DSThumbnail? =
    DSTheme.size[option("trailingPicture")]?.let {
        DSThumbnail(it, it, set = true)
    }

/** Rows with the same setting or [size] start their words at one line. A wider part keeps its own width. */
@Composable
private fun DSComponentStyle.leadingColumn(size: DSListItemLeadingSize): Modifier {
    // A round Avatar among wide pictures stands at the start of the same room.
    val wide = if (size == DSListItemLeadingSize.wide) DSFixedSize.wide else 0.dp
    val column = maxOf(DSTheme.size[option("leadingColumn")] ?: 0.dp, wide)
    return if (column > 0.dp) Modifier.widthIn(min = column) else Modifier
}

/** The shape behind the leading icon and the icon's colour on it, or null when the icon stands by itself. */
@Composable
internal fun DSComponentStyle.iconFill(
    onTonal: Color?,
    tone: Color? = null,
    destructive: Boolean = false,
): DSFill? {
    val content = onTonal ?: DSTheme.colors.text
    return when (option("iconContainer")) {
        "tonal" -> dsFill("sunken").copy(content = content)
        "outline" ->
            dsFill("ghost").copy(
                // A ring has no fill, so the glyph in it takes the row's tone.
                content = onTonal ?: tone ?: content,
                border = DSTheme.colors.border,
                borderWidth = DSTheme.stroke.hairline,
                destructive = destructive,
            )
        "solid" -> dsFill("solid", DSTone.primary)
        else -> null
    }
}

@Composable
private fun LeadingIcon(
    glyph: DSGlyph,
    style: DSComponentStyle,
    fill: DSFill?,
    solid: Boolean,
) {
    val size = style.glyphSize("leadingGlyph")
    if (fill == null) {
        DSGlyphMark(glyph, size, solid = solid)
    } else {
        val side = DSTheme.size.controlMd
        DSContainer(fill, style.shape("iconRadius"), Modifier.size(side), contentAlignment = Alignment.Center) {
            DSGlyphMark(glyph, minOf(size, side / 2 + DSTheme.space.xs), solid = solid)
        }
    }
}

/**
 * The leading or trailing content in the row's quiet colour, nothing when there is none.
 * [place] tells what is inside where it is, and [gap] stands between two things there.
 */
@Composable
private fun Side(
    place: List<ProvidedValue<*>>,
    gap: Dp,
    color: Color,
    modifier: Modifier,
    content: @Composable () -> (@Composable () -> Unit)?,
) {
    val drawn = content() ?: return
    CompositionLocalProvider(LocalDSContentColor provides color, LocalChoiceInRow provides true, *place.toTypedArray()) {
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
