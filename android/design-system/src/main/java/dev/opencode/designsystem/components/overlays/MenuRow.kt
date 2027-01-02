package dev.opencode.designsystem.components.overlays

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import dev.opencode.designsystem.components.data.tabular
import dev.opencode.designsystem.components.navigation.LocalForcedItem
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSForcedState
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSOverTint
import dev.opencode.designsystem.draw.DSPress
import dev.opencode.designsystem.draw.OnFill
import dev.opencode.designsystem.draw.directionOfLayout
import dev.opencode.designsystem.draw.dsContainer
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsInsetFocusRing
import dev.opencode.designsystem.draw.dsPressMotion
import dev.opencode.designsystem.draw.dsPressTint
import dev.opencode.designsystem.draw.dsTouch
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.hoverOpacity
import dev.opencode.designsystem.draw.isTrimmed
import dev.opencode.designsystem.draw.lineStep
import dev.opencode.designsystem.draw.offGlass
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.draw.ringLiesOverTouch
import dev.opencode.designsystem.spec.DSColors
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.spec.weighted
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import kotlin.math.ceil

/** The colour of an item's words. */
internal fun DSComponentStyle.itemInk(
    item: DSMenuItem,
    colors: DSColors,
): Color =
    when {
        !item.enabled && option("disabledLook") == "faint" -> colors.textSubtle
        item.item == DSMenuItemKind.danger -> color("dangerColor")
        else -> colors.text
    }

/** One item of the menu whose settings are [style]'s. [column] keeps the room of a glyph on one that has none. */
@Composable
internal fun MenuRow(
    style: DSComponentStyle,
    item: DSMenuItem,
    index: Int,
    column: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    // A Context Menu has Menu's sizes.
    val sizes = DSTheme.component("menu")
    val faint = !item.enabled && style.option("disabledLook") == "faint"
    val strength = if (faint) sizes.sizeBetween("disabled")?.value ?: DSTheme.state.disabledOpacity else 1f
    val padX = sizes.sizeBetween("padX") ?: DSTheme.space.lg
    val padY = sizes.sizeBetween("padY") ?: DSTheme.space.xs
    val more = if (item.subtitle == null) 0.dp else sizes.sizeBetween("subtitlePadY") ?: 0.dp
    val cuts = style.option("labelCut") == "end"
    val hasGlyph = column || item.glyph != null
    val spacing = if (cuts && !hasGlyph) 0.dp else DSTheme.space.md
    // Words that are cut have the spacing twice before the end of the row, with what fills the row between them.
    val trailingGap = (if (column) sizes.sizeBetween("trailingGap") else null) ?: DSTheme.space.lg
    val before = (trailingGap - if (cuts) spacing * 2 else spacing).coerceAtLeast(0.dp)
    MenuPressable(style, item, index, fades = !faint, modifier, onClick) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = maxOf(style.size("itemHeight"), DSTheme.size.touch))
                    .padding(horizontal = padX, vertical = padY + more)
                    .alpha(strength),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hasGlyph) ItemGlyph(item, if (faint) DSTheme.colors["glyphMuted"] else null)
            if (cuts) {
                ItemWords(style, item, Modifier.widthIn(max = sizes.sizeBetween("labelWidth") ?: Dp.Infinity), sizes.sizeBetween("textGap"))
            } else {
                // In a menu that other rows make wider the name still wraps at its own width.
                Box(Modifier.weight(1f)) {
                    ItemWords(style, item, Modifier.widthIn(max = sizes.sizeBetween("labelWidth") ?: Dp.Infinity), sizes.sizeBetween("textGap"))
                }
            }
            ItemEnd(style, item, faint, cuts, before)
        }
    }
}

@Composable
private fun ItemGlyph(
    item: DSMenuItem,
    color: Color?,
) {
    val size = DSTheme.size.iconMd
    val glyph = item.glyph
    if (glyph == null) {
        Spacer(Modifier.size(size))
    } else {
        DSGlyphMark(glyph, size, color = color ?: LocalDSContentColor.current, accessibilityLabel = item.glyphLabel)
    }
}

/** How a name is set that may wrap: its lines are [line] pixels apart, and the first and the last stand [room] pixels from the row's own room. */
internal class NameLines(
    val line: Float,
    val room: Int,
)

/**
 * The lines of a name, closer together than those of a text to read, so that they are one name and not two rows. What each gives up is the
 * same above and below and in whole pixels, so a name of one line stands exactly where it would with the lines of [type].
 */
internal fun Density.nameLines(type: TextStyle): NameLines {
    val own = lineStep(type)
    val drawn = ceil(own - EVEN)
    val room = ((drawn - type.fontSize.toPx() * NAME_LINE) / 2 + EVEN).toInt().coerceAtLeast(0)
    return if (room == 0) NameLines(own, 0) else NameLines(drawn - 2 * room, room)
}

/** For a sum of pixels that comes out a hair over or under a whole one. */
private const val EVEN = 0.01f

private fun DSTypeRole.withLines(
    lines: NameLines,
    density: Density,
): DSTypeRole {
    if (lines.room == 0) return this
    // Compose rounds the height of a line up to a whole pixel, so it is asked for a hair less.
    val share = (lines.line - EVEN / 2) / with(density) { text.fontSize.toPx() }
    return DSTypeRole(text.copy(lineHeight = text.fontSize * share), family, uppercase, isTitle)
}

/** From one line of a name to the next, in text sizes: 22 for words of 16. Scripts with tall letters still have their room. */
private const val NAME_LINE = 1.375f

/** The label and what stands under it. Words that are cut take the direction of the layout. */
@Composable
private fun ItemWords(
    style: DSComponentStyle,
    item: DSMenuItem,
    modifier: Modifier,
    gap: Dp?,
) {
    val cuts = style.option("labelCut") == "end"
    val label: @Composable (Modifier) -> Unit = {
        if (cuts) {
            DSLabel(item.label, style.text("text"), it, maxLines = 1, direction = directionOfLayout())
        } else {
            val type = style.text("text")
            val density = LocalDensity.current
            val lines = density.nameLines(type.text)
            // Trimmed lines have nothing above and below to give up.
            val room = if (type.text.isTrimmed) 0.dp else with(density) { lines.room.toDp() }
            DSLabel(item.label, type.withLines(lines, density), it.padding(vertical = room))
        }
    }
    val subtitle = item.subtitle ?: return label(modifier)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap ?: 0.dp)) {
        label(Modifier)
        val color = style.color("subtitleColor")
        if (cuts) {
            DSLabel(subtitle, style.text("subtitleText"), color = color, maxLines = 2, direction = directionOfLayout())
        } else {
            DSLabel(subtitle, style.text("subtitleText"), color = color)
        }
    }
}

/** The typed way to the same, a count and the mark of a choice, at the end of the row. [before] is the room before a word. */
@Composable
private fun RowScope.ItemEnd(
    style: DSComponentStyle,
    item: DSMenuItem,
    faint: Boolean,
    cuts: Boolean,
    before: Dp,
) {
    val choice = item.item == DSMenuItemKind.checked
    val hasWords = item.shortcut != null || item.count != null
    // Words that are cut take only their own width.
    if (cuts && (hasWords || choice)) Spacer(Modifier.weight(1f))
    val type = style.text("subtitleText")
    item.shortcut?.let {
        // The label says what the item does. How to type it is only to be seen.
        val mono = DSTypeRole(type.text.copy(fontFamily = FontFamily.Monospace), type.family, type.uppercase)
        EndWords(it, mono, style.color("subtitleColor"), before, Modifier.clearAndSetSemantics {})
    }
    item.count?.let {
        val spoken = item.countLabel?.let { words -> Modifier.clearAndSetSemantics { contentDescription = words } } ?: Modifier
        val digits = if (style.option("countDigits") == "tabular") type.tabular() else type
        EndWords(it.toString(), digits, if (faint) DSTheme.colors.textSubtle else DSTheme.colors.textMuted, before, spoken)
    }
    if (choice) {
        DSGlyphMark(DSGlyph.check, DSTheme.size.iconMd, Modifier.alpha(if (item.checked) 1f else 0f), DSTheme.colors.accentText)
    }
}

@Composable
private fun EndWords(
    words: String,
    type: DSTypeRole,
    color: Color,
    before: Dp,
    modifier: Modifier,
) = Box(Modifier.padding(start = before)) {
    DSLabel(words, type, modifier, color, maxLines = 1, direction = directionOfLayout())
}

/** What takes the press of an item. Its focus ring lies inside it, where the rows beside it cannot cover it. */
@Composable
private fun MenuPressable(
    style: DSComponentStyle,
    item: DSMenuItem,
    index: Int,
    fades: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val hook = LocalDSMenuHook.current
    val danger = item.item == DSMenuItemKind.danger
    val choice = item.item == DSMenuItemKind.checked
    val fill = DSFill(Color.Transparent, style.itemInk(item, DSTheme.colors), destructive = danger)
    val shape = style.shape("itemRadius")
    val role =
        when {
            choice -> Role.RadioButton
            hook != null -> null
            else -> Role.Button
        }
    val row: @Composable () -> Unit = {
        val press = rememberDSPress(enabled = item.enabled)
        val ringOver = ringLiesOverTouch()
        val over = DSOverTint(shape, shows = style.option("press") != "none").offGlass(fill)
        Box(
            modifier =
                modifier
                    .fillMaxWidth()
                    .then(if (choice) Modifier.semantics { selected = item.checked } else Modifier)
                    .focusShape(isControl = item.enabled)
                    .dsTouch(press, onClick, shape, role, ring = shape.takeIf { ringOver }, over = over)
                    .named(item)
                    .dsPressMotion(press, DSTheme.elevation.none)
                    .dsDisabled(fades && !item.enabled)
                    .itemGround(style, fill, shape, press)
                    .then(if (ringOver) Modifier else Modifier.dsInsetFocusRing(press.focused, shape)),
            contentAlignment = Alignment.Center,
        ) {
            OnFill(fill, press) { content() }
        }
    }
    val forced = LocalForcedItem.current?.takeIf { it.index == index }
    if (forced == null) row() else DSForcedState(forced.state, row)
}

/** What a screen reader says in the place of all the words, and the name a test finds the item by. */
private fun Modifier.named(item: DSMenuItem): Modifier =
    then(item.accessibilityLabel?.let { Modifier.semantics(mergeDescendants = true) { contentDescription = it } } ?: Modifier)
        .then(item.id?.let { Modifier.testTag(it) } ?: Modifier)

/** The tint of a press, a mouse and the focus, or with `press: none` only that of a mouse. The ripple is the system's own press already. */
@Composable
private fun Modifier.itemGround(
    style: DSComponentStyle,
    fill: DSFill,
    shape: Shape,
    press: DSPress,
): Modifier =
    if (style.option("press") == "none") {
        dsPressTint(press, shape, fill.content, pressed = 0f, hovered = DSTheme.state.hoverOpacity(), showsFocus = false)
    } else {
        dsContainer(fill, shape, DSTheme.elevation.none, press)
    }

/** The name of a section. [first] is one with nothing or a line before it. */
@Composable
internal fun MenuHeading(
    style: DSComponentStyle,
    words: String,
    first: Boolean,
) {
    val sizes = DSTheme.component("menu")
    val role = style.text("headingText").weighted(style.option("headingWeight"))
    val locale = LocalDSMenuHook.current?.capitals ?: LocalConfiguration.current.locales[0]
    val space = DSTheme.space
    DSLabel(
        text = if (role.uppercase || style.option("headingCase") == "upper") words.uppercase(locale) else words,
        type = role.asWritten(sizes.sizeBetween("headingTracking")?.value?.sp ?: TextUnit.Unspecified),
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = sizes.sizeBetween("padX") ?: space.lg)
                .padding(top = if (first) space.sm else space.md, bottom = space.xs)
                .semantics {
                    // In the case it was written in: a screen reader may spell capitals out.
                    contentDescription = words
                    heading()
                },
        color = DSTheme.colors.textMuted,
        maxLines = 1,
        direction = directionOfLayout(),
    )
}

/** The role for words that have their capitals already, with [tracking] where there is one. */
private fun DSTypeRole.asWritten(tracking: TextUnit): DSTypeRole =
    DSTypeRole(if (tracking.isSpecified) text.copy(letterSpacing = tracking) else text, family, uppercase = false)
