package dev.opencode.designsystem.components.lists

import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextDirection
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
import dev.opencode.designsystem.draw.directionOfLayout
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.dsPressMotion
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.glyph
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.draw.longPressOf
import dev.opencode.designsystem.draw.losesItsInk
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.draw.pressLiesOver
import dev.opencode.designsystem.draw.rememberDSHaptics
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

/** How large a picture, a Media Tile without words or an Avatar at the start is. All rows of one list have the same. */
enum class DSListItemLeadingSize { regular, large, wide }

/**
 * The colour of the title. It repeats what the words say, since a screen reader does not hear it. `faint` is for a row that has no value
 * yet and invites one, `link` for one that leads somewhere.
 */
enum class DSListItemTone { default, muted, accent, danger, faint, link }

/** What takes the tone: the title, or also the leading glyph, the trailing value and the chevron, or all of them and the subtitle. */
enum class DSListItemToneOf { title, row, whole }

/** What a screen reader hears a row as where it is more than something to press. `radio` is one of a set where one is chosen. */
enum class DSListItemRole { radio }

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
 *
 * [emphasized] makes the title stronger, and [wrap] shows all of the title and the subtitle at every text size. [highlight] is the part of
 * the title that a search found, and [titleContent] takes Tags after it. [subtitleRuns] or a slot, [subtitleContent], stand in the place of
 * the subtitle, and [detailRuns] are one more line under it; all of them need [lines] over `one`. [caption] says when or how much, with a
 * [captionMark] before it, and [status] how it stands; they are never cut.
 *
 * [titleMaxLines] and [subtitleMaxLines] are for an app whose rows keep their shape at every text size. With either, the two have that many
 * lines at most, one where only the other is given, and nothing beside them gives way. `Int.MAX_VALUE` cuts nothing. [hook] is for the move
 * of such an app to the library.
 *
 * With the [role] `radio` the row is heard as the chosen one or not, by [checked] or, without it, by [selected]. [checked] leaves how the
 * row looks to what stands at its end.
 *
 * [longPress] asks for more about the row, also by a secondary click and the menu key, and [longPressLabel] is what a screen reader calls it.
 * [footer] stands under the row, in its card where it has one, and is not pressed with it.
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
    emphasized: Boolean = false,
    wrap: Boolean = false,
    highlight: IntRange? = null,
    titleContent: (@Composable () -> Unit)? = null,
    subtitleRuns: List<DSListItemRun>? = null,
    subtitleContent: (@Composable () -> Unit)? = null,
    detailRuns: List<DSListItemRun>? = null,
    caption: String? = null,
    captionMark: DSListItemCaptionMark? = null,
    status: DSListItemStatus? = null,
    titleMaxLines: Int? = null,
    subtitleMaxLines: Int? = null,
    longPress: (() -> Unit)? = null,
    longPressLabel: String? = null,
    footer: (@Composable () -> Unit)? = null,
    role: DSListItemRole? = null,
    hook: DSListItemHook? = null,
) {
    val style = DSTheme.component("listItem", look)
    val mark = style.option("selected").takeIf { selected }
    val fill = style.rowFill(mark)
    val washed = fill.material == DSFillMaterial.wash
    val shape = if (LocalDSInBlock.current) LocalDSRowShape.current else style.groundCorners(mark)
    val inset = rowInset(style)
    // Most rows reach over nothing, and a long list is spared the layout.
    val reach = if (inset.outset == 0.dp) Modifier else Modifier.outset(start = inset.outset, end = inset.outset)
    // The control dims itself, so the row dims only what is around it.
    val holdsControl = leading == DSListItemLeading.control || trailing == DSListItemTrailing.control
    val faint = !enabled && style.option("disabledLook") == "faint"
    val placed = modifier.focusShape(isControl = false, isChosen = selected).then(reach).then(style.faded("row", faint))
    val dimmed = Modifier.dsDisabled(!enabled && holdsControl && !faint)
    // On a tonal fill, the row's own or that of a lifted one, everything is in the colour that belongs to it.
    // So it is in a disabled row that is faint.
    val onTonal = if (faint) DSTheme.colors.textFaint else LocalDSLiftedInk.current ?: fill.content.takeIf { mark == "tonal" }
    val quiet = onTonal ?: DSTheme.colors.textMuted
    val ink = tone.ink()
    val rowInk = ink.takeIf { toneOf != DSListItemToneOf.title }
    val under = onTonal ?: ink?.takeIf { toneOf == DSListItemToneOf.whole } ?: style.color("subtitleColor")
    // The one ink of all the subtitle's words, which a disabled row can leave out.
    val subtitleTonal = onTonal.takeUnless { faint && style.option("disabledSubtitle") == "keep" }
    val subtitleInk = subtitleTonal ?: ink?.takeIf { toneOf == DSListItemToneOf.whole } ?: style.color("subtitleColor")
    val value = onTonal ?: rowInk ?: style.color("valueColor")
    val glyphInk = if (tone == DSListItemTone.faint && rowInk != null) DSTheme.colors.textFaint else rowInk
    val chevron = onTonal ?: glyphInk ?: style.glyphColor("chevronColor")
    // Where only what leads the row is weaker, its glyph keeps its colour.
    val glyphTonal = onTonal.takeUnless { faint && style.option("disabledPart") == "leading" }
    val glyph = glyphTonal ?: glyphInk ?: style.glyphColor("leadingColor")
    // On glass the glyph of a row that takes something away stays red beside its words.
    val redGlyph = tone == DSListItemTone.danger && rowInk != null
    // Content of the row's own, such as an Icon, is not quiet unless its tone says so.
    val own = onTonal ?: DSTheme.colors.text
    val ownGlyph = onTonal ?: glyphInk ?: own
    val ownLeading = leadingContent != null && (leading != DSListItemLeading.icon || leadingIcon == null)
    val ownTrailing = trailingContent != null && trailing != DSListItemTrailing.value
    val isRadio = role == DSListItemRole.radio
    val state =
        Modifier.semantics {
            if (isRadio) {
                this.role = Role.RadioButton
                this.selected = checked ?: selected
            } else {
                if (selected && hook == null) this.selected = true
                checked?.let { toggleableState = ToggleableState(it) }
            }
        }

    // An ellipsis would hide most of the words at a large text size, and nothing else on the row says them.
    val showsWhole = wrap || LocalDensity.current.fontScale > CUT_UP_TO
    val top = lines == DSListItemLines.three || wrap
    val most = rowLines(titleMaxLines, subtitleMaxLines, showsWhole, tall = top)
    val whole = most.whole
    val direction = if (most.kept) directionOfLayout() else TextDirection.Unspecified
    val side = RowSide(look, caption, captionMark, status, onTonal, isFaint = faint, direction = direction, apart = hook != null)
    val sideByLine = style.option("captionPlace") == "title"
    val sideAtEnd = !sideByLine && !side.isEmpty
    val buttons = remember { DSRowButtons() }
    val endAlign =
        when (style.option("trailingAlign")) {
            "title" -> RowEndAlign.title
            "center" -> RowEndAlign.center
            else -> null
        }
    val titleType = style.titleWords(emphasized)
    val padY = style.space("padY")
    val ending: @Composable () -> Unit = {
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
                        { RowChevron(style, LocalDSContentColor.current) }
                    }
                    DSListItemTrailing.value ->
                        trailingValue?.let { { DSLabel(it, style.text("subtitleText")) } } ?: trailingContent
                    DSListItemTrailing.control, DSListItemTrailing.badge -> trailingContent
                }
            }
        }
    }
    val beginning: @Composable () -> Unit = {
        Side(
            listOf(
                LocalDSThumbnail provides leadingSize.thumbnail(),
                LocalDSDestructive provides redGlyph,
            ),
            // Two icons stand closer than other things do.
            if (leading == DSListItemLeading.icon) DSTheme.space.xs else DSTheme.space.sm,
            if (ownLeading) ownGlyph else glyph,
            (if (leading == DSListItemLeading.control) Modifier.controlSide(checked) else dimmed)
                .then(style.faintLeading(faint))
                .then(style.leadingColumn(leadingSize)),
        ) {
            when (leading) {
                DSListItemLeading.none -> null
                DSListItemLeading.icon ->
                    leadingIcon?.let {
                        { LeadingIcon(it, style, style.iconFill(glyphTonal, glyphInk, redGlyph), washed, hook?.leadingLabel) }
                    } ?: leadingContent
                DSListItemLeading.avatar, DSListItemLeading.control -> leadingContent
            }
        }
    }
    // A size of the style's own can be less than a target. Touches beside the row count then, as they do for any small control.
    val leastHeight = hook?.minHeight ?: style.sizeBetween("minHeight") ?: maxOf(style.size("minHeight"), DSTheme.size.touch)
    val wordsEnd = style.sizeBetween("wordsEnd")
    val free = if (wordsEnd == null) Modifier else Modifier.padding(end = wordsEnd)
    val words: @Composable (Modifier) -> Unit = { place ->
        Column(place.then(dimmed).then(free), Arrangement.spacedBy(style.sizeBetween("textGap") ?: style.space("textGap"))) {
            val titleInk = onTonal ?: titleColor(mark, fill, ink)
            LineWithEnd(whole, if (sideByLine && side.hasCaption) ({ Caption(side) }) else null) {
                TitleLine(
                    title = title,
                    found = foundIn(title, highlight),
                    type = titleType,
                    color = titleInk,
                    most = most,
                    icon = titleIcon,
                    iconLabel = titleIconLabel,
                    look = look,
                    tags = titleContent,
                    enabled = enabled,
                    modifier = it,
                )
            }
            val type = style.subtitleWords()
            val stands = status.takeIf { sideByLine }
            val more = lines != DSListItemLines.one
            val second: (@Composable (Modifier) -> Unit)? =
                when {
                    !more -> null
                    subtitleContent != null -> ({ line -> Box(line, propagateMinConstraints = true) { subtitleContent() } })
                    subtitleRuns != null -> ({ line -> RunsLine(subtitleRuns, type, subtitleInk, subtitleTonal, line) })
                    subtitle == null -> null
                    most.kept -> {
                        { KeptLabel(subtitle, type, subtitleInk, most.subtitle, it, leftToRight = hook?.subtitleLeftToRight == true) }
                    }
                    whole -> ({ line -> AddressLabel(subtitle, type, subtitleInk, line) })
                    else -> ({ line -> DSLabel(subtitle, type, line, subtitleInk, maxLines = most.subtitle) })
                }
            if (second != null || stands != null) {
                LineWithEnd(whole, stands?.let { { StatusWord(side, it) } }) { line ->
                    // Without words the status still stands at the end.
                    if (second == null) Spacer(line) else second(line)
                }
            }
            if (more && !detailRuns.isNullOrEmpty()) RunsLine(detailRuns, type, under, onTonal)
            meta?.let { DSLabel(it, type, color = under, maxLines = if (whole) Int.MAX_VALUE else 1, direction = direction) }
        }
    }
    val leadGap = style.leadGap()
    val content: @Composable () -> Unit = {
        val room =
            Modifier
                .selectedMark(mark, shape)
                .then(style.faded("words", faint))
                .fillMaxWidth()
                .heightIn(min = leastHeight)
                .padding(horizontal = inset.padding, vertical = padY)
        if (most.kept && endAlign == null && leadGap == null) {
            KeptRow(
                modifier = if (hook == null) Modifier.dsNaturalWidth().then(room) else room,
                onTop = top,
                wordsInMiddle = wrap && trailing == DSListItemTrailing.control,
                before = {
                    if (hook == null || leadingIcon != null) {
                        beginning()
                    } else if (leadingContent != null) {
                        // A box only where there is something to fade.
                        when {
                            faint && hook.fadesLeading -> Box(style.faintLeading(true)) { leadingContent() }
                            // Beside a control the row fades its parts one by one.
                            !enabled && holdsControl && !faint -> Box(dimmed) { leadingContent() }
                            else -> leadingContent()
                        }
                    }
                },
                end = {
                    if (sideAtEnd) SideColumn(side)
                    if (hook == null) {
                        ending()
                    } else {
                        HookedEnd(inMiddle = top && trailing == DSListItemTrailing.control) {
                            trailingContent?.invoke()
                            if (trailing == DSListItemTrailing.chevron) RowChevron(style, chevron)
                        }
                    }
                },
                words = words,
            )
        } else {
            TitleRow(
                modifier =
                    Modifier
                        .dsNaturalWidth()
                        .then(room)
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
                        most.kept -> null
                        buttons.any -> TEXT_BESIDE_BUTTON
                        whole && buttons.links -> 0.dp
                        else -> null
                    }
                },
                // A caption and a status are never cut.
                mostEnd = if (sideAtEnd) 1f else MOST_SIDE,
                beforeOnTop = top,
                // One line of words beside a control stands on its middle.
                textOnTop = top && !(wrap && trailing == DSListItemTrailing.control),
                endOnTop = top,
                endAlign = endAlign,
                titleLine = titleType.lineHeight(),
                endReach = padY,
                leadGap = leadGap,
                before = beginning,
                end = {
                    if (sideAtEnd) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(DSTheme.space.md),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SideColumn(side)
                            ending()
                        }
                    } else {
                        ending()
                    }
                },
            ) {
                words(Modifier)
            }
        }
    }

    val haptics = rememberDSHaptics(if (leading == DSListItemLeading.control) "checkbox" else "switch")
    val click: (() -> Unit)? =
        onClick?.let {
            {
                if (!isRadio) checked?.let { haptics.turned(!it) }
                it()
            }
        }
    val untouched = onClick == null && longPress == null
    val control =
        when {
            // Said with what else the row is.
            untouched || isRadio -> null
            checked == null -> if (hook == null) Role.Button else null
            leading == DSListItemLeading.control -> Role.Checkbox
            else -> Role.Switch
        }
    val hold = longPressOf(longPress, longPressLabel)
    if (style.option("press") == "ground") {
        GroundRow(
            look = look,
            fill = fill,
            ground = rowGround(look, shape),
            touch = RowTouch(click, hold, enabled, control),
            selected = mark == "inset",
            fades = !holdsControl && !faint,
            footer = footer,
            modifier = placed,
            state = if (untouched && hook == null) Modifier.semantics(mergeDescendants = !holdsControl) {}.then(state) else state,
            content = content,
        )
        return
    }
    val isCard = style.option("container") == "card"
    val row: @Composable (Modifier) -> Unit = { place ->
        TintedRow(
            touch = RowTouch(click, hold, enabled, control),
            fill = fill,
            under = if (style.option("pressPlace") == "under" && pressLiesOver()) rowGround(look, shape) else null,
            shape = if (isCard) style.shape("containerRadius") else shape,
            holdsControl = holdsControl,
            fades = !faint,
            // A card would cut off a focus ring outside of the row.
            ringInside = isCard,
            modifier = place,
            state = state,
        ) {
            if (mark == "inset") GroundUnder(rowGround(look, shape), style.selectedGround())
            content()
        }
    }
    if (isCard || footer != null) RowFrame(look, footer, placed, selected = mark == "inset") { row(Modifier) } else row(placed)
}

/** A row whose press is the style's own, on its [fill]. */
@Composable
private fun TintedRow(
    touch: RowTouch,
    fill: DSFill,
    shape: Shape,
    holdsControl: Boolean,
    fades: Boolean,
    ringInside: Boolean,
    /** Where the ripple lies under the words, on a platform that has it over them. */
    under: RowGround?,
    modifier: Modifier,
    state: Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    if (!touch.any) {
        DSContainer(
            fill = fill,
            shape = shape,
            modifier =
                modifier
                    .then(LocalDSThing.current?.modifier ?: Modifier)
                    .semantics(mergeDescendants = !holdsControl) {}
                    .then(state)
                    .dsDisabled(!touch.enabled && !holdsControl && fades),
            content = content,
        )
    } else {
        val press = rememberDSPress(enabled = touch.enabled || holdsControl, busy = !touch.enabled)
        val moves = if (under == null) Modifier else Modifier.dsPressMotion(press, DSTheme.elevation.none)
        DSPressable(
            onClick = touch.onClick ?: {},
            fill = fill,
            shape = shape,
            modifier = modifier.then(state).then(moves),
            press = press,
            role = touch.role,
            joined = ringInside,
            fades = fades,
            longPress = touch.longPress,
            tints = under == null,
        ) {
            if (under != null) GroundUnder(under, Color.Transparent, Modifier.indication(press.interactions, rowRipple(fill.content)))
            content()
        }
    }
}

/** How strong this [part] of a disabled row that is [faint] is: less than 1 only for the one that `disabledPart` names. */
internal fun DSComponentStyle.strengthOf(
    part: String,
    faint: Boolean,
): Float = if (faint && option("disabledPart") == part) sizeBetween("disabled")?.value ?: 1f else 1f

/** Weakens this [part] as one picture. What reaches out of it, such as a line on its edge, is not cut. */
@Composable
private fun DSComponentStyle.faded(
    part: String,
    faint: Boolean,
): Modifier {
    val strength = strengthOf(part, faint)
    return if (strength < 1f) Modifier.dsDisabled(true, strength) else Modifier
}

private fun DSComponentStyle.faintLeading(faint: Boolean): Modifier = Modifier.alpha(strengthOf("leading", faint))

/** The [title] on the lines it has at [most], and what stands after it and keeps its room: the small mark or the [tags]. */
@Composable
private fun TitleLine(
    title: String,
    /** The part of it that a search found. */
    found: IntRange?,
    type: DSTypeRole,
    color: Color,
    most: RowLines,
    icon: DSGlyph?,
    iconLabel: String?,
    look: DSListItemLook?,
    tags: (@Composable () -> Unit)?,
    enabled: Boolean,
    modifier: Modifier,
) {
    val words: @Composable (Modifier) -> Unit = {
        when {
            found != null -> FoundTitle(look, title, found, type, color, most.title, enabled, it)
            most.kept -> KeptLabel(title, type, color, most.title, it)
            else -> DSLabel(title, type, it, color, maxLines = most.title)
        }
    }
    if (icon == null && tags == null) {
        words(modifier)
        return
    }
    val gap = if (tags == null) DSTheme.space.xs else DSTheme.space.xs + DSTheme.space.xxs
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(gap), Alignment.CenterVertically) {
        words(Modifier.weight(1f, fill = false))
        if (icon != null) {
            DSGlyphMark(icon, DSTheme.size.iconSm, color = DSTheme.colors.accentText, accessibilityLabel = iconLabel, solid = true)
        }
        tags?.invoke()
    }
}

/** The corners of the fill of a row with this selected [mark]. Only a ground that lies under the words has some between two steps. */
internal fun DSComponentStyle.groundCorners(mark: String?): RoundedCornerShape {
    val own = if (mark == "inset" || option("press") == "ground") sizeBetween("selectedCorner") else null
    return dsShape(own ?: radius("selectedRadius"))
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
private fun RowChevron(
    style: DSComponentStyle,
    color: Color,
) = DSGlyphMark(DSGlyph.chevronRight, style.sizeBetween("chevron") ?: style.glyphSize("chevronSize"), color = color)

@Composable
private fun LeadingIcon(
    glyph: DSGlyph,
    style: DSComponentStyle,
    fill: DSFill?,
    solid: Boolean,
    label: String?,
) {
    val size = style.glyphSize("leadingGlyph")
    if (fill == null) {
        val place = style.sizeBetween("leadingPlace")
        DSGlyphMark(
            glyph = glyph,
            size = style.sizeBetween("leadingGlyph") ?: size,
            modifier = if (place == null) Modifier else Modifier.widthIn(min = place).wrapContentWidth(),
            accessibilityLabel = label,
            solid = solid,
        )
    } else {
        val side = DSTheme.size.controlMd
        DSContainer(fill, style.shape("iconRadius"), Modifier.size(side), contentAlignment = Alignment.Center) {
            DSGlyphMark(glyph, minOf(size, side / 2 + DSTheme.space.xs), accessibilityLabel = label, solid = solid)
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
