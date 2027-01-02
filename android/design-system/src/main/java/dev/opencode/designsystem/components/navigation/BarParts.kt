package dev.opencode.designsystem.components.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.BarLabels
import dev.opencode.designsystem.components.actions.BarSpot
import dev.opencode.designsystem.components.actions.ButtonBadge
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.actions.IconButtonFrame
import dev.opencode.designsystem.components.actions.LocalDSBarSpot
import dev.opencode.designsystem.components.actions.LocalDSOnBar
import dev.opencode.designsystem.components.actions.SizedIconButton
import dev.opencode.designsystem.components.actions.iconButtonFill
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.components.data.DSBadgePlace
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSFillMaterial
import dev.opencode.designsystem.draw.DSForcedState
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.draw.DSOverTint
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.LocalDSOnPicture
import dev.opencode.designsystem.draw.OnFill
import dev.opencode.designsystem.draw.WORDS
import dev.opencode.designsystem.draw.dsContainer
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsInsetFocusRing
import dev.opencode.designsystem.draw.dsPointer
import dev.opencode.designsystem.draw.dsPressMotion
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.forDanger
import dev.opencode.designsystem.draw.iconXl
import dev.opencode.designsystem.draw.indication
import dev.opencode.designsystem.draw.isGlassHere
import dev.opencode.designsystem.draw.materialFill
import dev.opencode.designsystem.draw.offGlass
import dev.opencode.designsystem.draw.onGlass
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.draw.pageGrounds
import dev.opencode.designsystem.draw.primaryInk
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.draw.withNeutral
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

/** What a Top Bar has at its end: a [DSBarAction], a [DSBarButton] or a [DSBarPart]. */
sealed interface DSBarItem

/** Something else among the actions of a Top Bar, such as a small Avatar. It stands on the text edge when it is the last. */
class DSBarPart(
    val content: @Composable () -> Unit,
) : DSBarItem

/** A compact Button with a [label] in a Top Bar. It keeps its own look, as tall as the round actions beside it. */
class DSBarButton(
    val label: String,
    val emphasis: DSButtonEmphasis = DSButtonEmphasis.secondary,
    val leadingIcon: DSGlyph? = null,
    val trailingIcon: DSGlyph? = null,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
) : DSBarItem

/**
 * One icon action in a Top Bar, Toolbar or Floating Dock. [label] is what a screen reader says; let it name what a
 * [badge] stands for, since the dot itself is not read. [badgeContent] is a `DSBadge` in place of that dot, a count or a glyph, which
 * is read when it has a label of its own, on the end corner at [badgePlace]. With a [look] that the style defines, a Top Bar draws the button as its
 * [emphasis] and that look say and not as its other actions: a `tertiary` one is bare and a `secondary` one has its own disc. [anchor] wraps the button, to hang a `DSMenu` or a `DSTooltip`
 * on it.
 */
class DSBarAction(
    val glyph: DSGlyph,
    val label: String,
    emphasis: DSIconButtonEmphasis? = null,
    val enabled: Boolean = true,
    val badge: Boolean = false,
    val look: DSIconButtonLook? = null,
    val anchor: @Composable (button: @Composable () -> Unit) -> Unit = { button -> button() },
    val badgeContent: (@Composable () -> Unit)? = null,
    val badgePlace: DSBadgePlace = DSBadgePlace.top,
    val onClick: () -> Unit,
) : DSBarItem {
    /** `tertiary` where the caller says nothing. */
    val emphasis: DSIconButtonEmphasis = emphasis ?: DSIconButtonEmphasis.tertiary

    /** The one that counts with `actionFill: own`, where an Icon Button is `secondary` unless it says otherwise. */
    internal val ownEmphasis: DSIconButtonEmphasis = emphasis ?: DSIconButtonEmphasis.secondary
}

/**
 * How a Top Bar draws its icon buttons: [circled] ones are [side] across, and [joined] ones share a capsule. [stroke] lines their shape, and
 * [gap] is the room between two shapes where the style sets it. With [own] each is the Icon Button it is, in the bar's material.
 */
internal data class BarButtonLook(
    val circled: Boolean,
    val side: Dp,
    val glyphSize: Dp,
    val joined: Boolean,
    val stroke: Dp,
    val gap: Dp? = null,
    val own: Boolean = false,
)

/** The room between two icon buttons. Those of a Media Header stand as far apart as on its picture, where they are circles. */
@Composable
internal fun BarButtonLook.between(inHeader: Boolean): Dp = gap ?: if (circled || own || inHeader) DSTheme.space.sm else DSTheme.space.xs

/** Whether a Top Bar draws this one by its own look, because the style has that look. */
@Composable
internal fun DSBarAction.hasOwnLook(): Boolean = look != null && look.name in DSTheme.style.looks("iconButton")

/** The button look a Top Bar's settings ask for. */
@Composable
internal fun DSComponentStyle.barButtonLook(): BarButtonLook {
    val circled = option("actionFill") == "tonal"
    val size = DSTheme.size
    val ownGap = option("actionGap").takeIf { it != "auto" }?.let { DSTheme.space[it] }
    if (option("actionFill") == "own") {
        val button = DSTheme.component("iconButton")
        val glyph = button.sizeBetween("glyph") ?: size.iconMd
        return BarButtonLook(false, button.size("size"), glyph, joined = false, stroke = DSTheme.stroke.none, gap = ownGap, own = true)
    }
    return BarButtonLook(
        circled = circled,
        side = if (circled) size("actionSize") else DSTheme.component("iconButton").size("sizeCompact"),
        glyphSize =
            when (option("actionGlyph")) {
                "iconMd" -> size.iconMd
                "iconLg" -> size.iconLg
                "iconXl" -> size.iconXl
                else -> if (circled) size.iconMd else size.iconSm
            },
        joined = circled && option("actionGroup") == "joined",
        stroke = if (circled) stroke("actionStroke") else DSTheme.stroke.none,
        gap = ownGap,
    )
}

/**
 * The actions of a Top Bar as it draws them, by index: each alone, or with [joined] all icon actions that are not `primary`
 * together, where the first of them stands. Those that are [apart] stay alone too.
 */
internal fun actionGroups(
    actions: List<DSBarItem>,
    joined: Boolean,
    apart: Set<Int> = emptySet(),
): List<List<Int>> {
    val shared =
        actions.indices.filter { index ->
            index !in apart && (actions[index] as? DSBarAction)?.emphasis?.equals(DSIconButtonEmphasis.primary) == false
        }
    if (!joined || shared.size < 2) return actions.indices.map { listOf(it) }
    return actions.indices.mapNotNull { index ->
        when (index) {
            shared.first() -> shared
            in shared -> null
            else -> listOf(index)
        }
    }
}

/** The trailing actions of a Top Bar. `DSForcedItem` around the bar holds one of them in a state. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BarActions(
    actions: List<DSBarItem>,
    look: BarButtonLook,
    modifier: Modifier = Modifier,
) {
    val space = DSTheme.space
    val between = look.between(inHeader = LocalDSHeaderButton.current != null)
    val forced = LocalForcedItem.current
    val button: @Composable (Int, Boolean) -> Unit = { index, inCapsule ->
        val drawn: @Composable () -> Unit = {
            when (val item = actions[index]) {
                is DSBarAction -> BarActionButton(item, look, inCapsule)
                is DSBarButton -> LabelledBarButton(item, order = index + 1)
                is DSBarPart -> item.content()
            }
        }
        if (forced?.index == index) DSForcedState(forced.state, drawn) else drawn()
    }
    val groups: @Composable () -> Unit = {
        val apart = actions.indices.filterTo(mutableSetOf()) { (actions[it] as? DSBarAction)?.hasOwnLook() == true }
        actionGroups(actions, look.joined, apart).forEach { group ->
            if (group.size == 1) {
                button(group.single(), false)
            } else {
                DSContainer(circleFill(DSIconButtonEmphasis.tertiary, look.stroke), dsShape(DSTheme.shape.full)) {
                    Row { group.forEach { button(it, true) } }
                }
            }
        }
    }
    if (actions.any { it is DSBarButton }) {
        // Labels grow with the text size, so what does not fit goes on a line of its own.
        FlowRow(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(look.gap ?: space.sm, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(space.xs),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) { groups() }
    } else {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(between),
            verticalAlignment = Alignment.CenterVertically,
        ) { groups() }
    }
}

@Composable
private fun LabelledBarButton(
    item: DSBarButton,
    order: Int,
) = CompositionLocalProvider(LocalDSBarSpot provides LocalDSBarSpot.current?.copy(order = order)) {
    DSButton(
        label = item.label,
        onClick = item.onClick,
        emphasis = item.emphasis,
        size = DSButtonSize.compact,
        leadingIcon = item.leadingIcon,
        trailingIcon = item.trailingIcon,
        enabled = item.enabled,
    )
}

/** Makes the labelled buttons inside as tall as the circles of [look]. Their [labels] can give way to a glyph. */
@Composable
internal fun BesideCircles(
    look: BarButtonLook,
    labels: BarLabels,
    content: @Composable () -> Unit,
) = CompositionLocalProvider(
    LocalDSBarSpot provides BarSpot(labels, order = 0, height = look.side.takeIf { look.circled }, glyphSize = look.glyphSize),
    content = content,
)

/**
 * One icon button of a bar. With a circled [look], as in a Top Bar with tonal actions, it is a filled circle whatever its
 * emphasis; [inCapsule] the capsule around has the fill, and the circle shows only the pressed and focused states.
 */
@Composable
internal fun BarActionButton(
    action: DSBarAction,
    look: BarButtonLook? = null,
    inCapsule: Boolean = false,
) {
    val glyphSize = look?.glyphSize ?: DSTheme.size.iconSm
    action.anchor {
        Box(contentAlignment = Alignment.Center) {
            if (look != null && (action.hasOwnLook() || LocalDSOnPicture.current)) {
                CompositionLocalProvider(LocalDSOnBar provides false) {
                    SizedIconButton(
                        glyph = action.glyph,
                        glyphSize = glyphSize,
                        accessibilityLabel = action.label,
                        onClick = action.onClick,
                        emphasis = action.emphasis,
                        enabled = action.enabled,
                        look = action.look,
                        badge = action.badgeContent,
                        badgePlace = action.badgePlace,
                        side = look.side,
                    )
                }
            } else if (look?.own == true) {
                OwnBarButton(action, look)
            } else if (look?.circled != true) {
                SizedIconButton(
                    glyph = action.glyph,
                    glyphSize = glyphSize,
                    accessibilityLabel = action.label,
                    onClick = action.onClick,
                    emphasis = action.emphasis,
                    size = DSIconButtonSize.compact,
                    enabled = action.enabled,
                    badge = action.badgeContent,
                    badgePlace = action.badgePlace,
                )
            } else {
                val fill = if (inCapsule) capsuleFill(action.emphasis) else circleFill(action.emphasis, look.stroke)
                val faint = fill.faintOnGlass(action.enabled)
                IconButtonFrame(
                    accessibilityLabel = action.label,
                    onClick = action.onClick,
                    fill = if (action.badgeContent == null) fill else fill.copy(borderWidth = 0.dp),
                    shape = dsShape(DSTheme.shape.full),
                    side = look.side,
                    elevation = DSTheme.elevation.none,
                    press = rememberDSPress(enabled = action.enabled),
                    modifier = if (faint == null) Modifier else Modifier.dsDisabled(true, faint),
                    fades = faint == null,
                    insetFocus = inCapsule,
                ) {
                    DSGlyphMark(action.glyph, glyphSize)
                    action.badgeContent?.let {
                        ButtonBadge(
                            fill,
                            DSTheme.shape.full,
                            look.side,
                            glyphSize,
                            action.badgePlace,
                            inCapsule,
                            it,
                        )
                    }
                }
            }
            if (action.badge && action.badgeContent == null) DSBadge(Modifier.onGlyphCorner(glyphSize))
        }
    }
}

/** An action with `actionFill: own`: the Icon Button it is. One without a colour of its own stands on the bar's material. */
@Composable
private fun OwnBarButton(
    action: DSBarAction,
    look: BarButtonLook,
) {
    val emphasis = action.ownEmphasis
    val faint = DSTheme.component("iconButton").iconButtonFill(emphasis).onBar(emphasis).faintOnGlass(action.enabled)
    SizedIconButton(
        glyph = action.glyph,
        glyphSize = look.glyphSize,
        accessibilityLabel = action.label,
        onClick = action.onClick,
        modifier = if (faint == null) Modifier else Modifier.dsDisabled(true, faint),
        emphasis = emphasis,
        enabled = action.enabled,
        badge = action.badgeContent,
        badgePlace = action.badgePlace,
        side = look.side,
        ground = { it.onBar(emphasis) },
        fades = faint == null,
    )
}

/**
 * This fill of an Icon Button in a bar with `actionFill: own`. A `primary` and an `accent` one, and a `danger` one that is filled, have a
 * colour of their own and stay solid; a `tertiary` one has no shape.
 */
@Composable
internal fun DSFill.onBar(emphasis: DSIconButtonEmphasis): DSFill {
    val bar = DSTheme.component("topBar")
    val danger = emphasis == DSIconButtonEmphasis.danger && background.alpha == 0f
    if (emphasis != DSIconButtonEmphasis.secondary && !danger || !bar.isGlassHere("actionMaterial")) return this
    return bar.materialFill("actionMaterial", if (danger) dsFill("sunken").forDanger() else this).seenThrough(bar)
}

/** This fill as strong as the style says that glass is under a bar's buttons. */
private fun DSFill.seenThrough(bar: DSComponentStyle): DSFill {
    val strength = bar.sizeBetween("actionGlassGround")?.takeIf { material == DSFillMaterial.glass } ?: return this
    return copy(background = background.copy(alpha = strength.value))
}

/** How strong all of a disabled button of glass is, where the style says it. Null where it is as any other. */
@Composable
private fun DSFill.faintOnGlass(enabled: Boolean): Float? =
    if (enabled || material != DSFillMaterial.glass) null else DSTheme.component("topBar").sizeBetween("actionDisabled")?.value

/** What an app puts into a Top Bar and draws as on the page: the bar gives its buttons no height, no glyph size and no shape. */
@Composable
fun DSApartFromBar(content: @Composable () -> Unit) =
    CompositionLocalProvider(
        LocalDSLeadingLook provides null,
        LocalDSBarSpot provides null,
        LocalDSOnBar provides false,
        content = content,
    )

/** How a Top Bar draws an Icon Button that stands in its leading place by itself. Null anywhere else. */
internal val LocalDSLeadingLook = staticCompositionLocalOf<BarButtonLook?> { null }

/** How far a bare button reaches over the page's edge, so that its glyph stands on it. A circle does not. */
@Composable
internal fun leadingOutset(
    look: BarButtonLook,
    action: DSBarAction,
): Dp = look.side - buttonHang(look, action, look.side)

/** The [action] of an Icon Button in the leading place: as the bar's own back button, with its glyph or its circle on the page's edge. */
@Composable
internal fun LeadingButton(
    action: DSBarAction,
    look: BarButtonLook,
    modifier: Modifier,
) = CompositionLocalProvider(LocalDSLeadingLook provides null) {
    Box(modifier.outset(start = leadingOutset(look, action))) { BarActionButton(action, look) }
}

/** One action of a capsule, which has the fill and the line for all of them. */
@Composable
private fun capsuleFill(emphasis: DSIconButtonEmphasis): DSFill =
    if (emphasis == DSIconButtonEmphasis.danger) dsFill("ghost").forDanger() else dsFill("ghost")

/** A `primary` action keeps its own colour in the circle; the others are tonal, with a line [stroke] wide inside their edge, or glass. */
@Composable
internal fun circleFill(
    emphasis: DSIconButtonEmphasis,
    stroke: Dp,
): DSFill =
    if (emphasis == DSIconButtonEmphasis.primary) {
        dsFill("solid", DSTone.of(DSTheme.component("iconButton").option("primaryColor")))
    } else if (emphasis == DSIconButtonEmphasis.accent) {
        dsFill("solid", DSTone.accent)
    } else {
        val bar = DSTheme.component("topBar")
        val shape = bar.materialFill("actionMaterial", dsFill("sunken", stroke = stroke)).seenThrough(bar)
        if (emphasis == DSIconButtonEmphasis.danger) shape.forDanger() else shape
    }

/** Where a badge on a bar's glyph ends, as a part of the glyph's height from its top. */
internal fun badgeFoot(dot: Boolean): Float = if (dot) 0.35f else 0.6f

/**
 * Puts a badge over the upper end corner of the glyph of [glyphSize] in the middle of the parent Box: on the corner itself,
 * or further [inside], where a count and anything on a Tab Bar goes. It takes no space of its own.
 * It stands [down] from there. A [dot] is much lower than a count, so it goes higher to be on the same corner. One that is [inside] stays within the room the parent has: a wide count moves in over its glyph.
 */
@Composable
internal fun Modifier.onGlyphCorner(
    glyphSize: Dp,
    inside: Boolean = false,
    down: Dp = 0.dp,
    dot: Boolean = false,
): Modifier {
    val over = DSTheme.space.xs
    val start = if (inside) glyphSize / 4 else glyphSize / 2 - over
    val bottom = if (inside) glyphSize * (badgeFoot(dot) - 0.5f) else over - glyphSize / 2
    return layout { measurable, constraints ->
        val badge = measurable.measure(Constraints())
        val most = if (inside && constraints.hasBoundedWidth) constraints.maxWidth / 2 + over.roundToPx() - badge.width else Int.MAX_VALUE
        val x = minOf(start.roundToPx(), most)
        // `placeRelative` does not change sides in a place without a width.
        layout(0, 0) {
            badge.place(
                if (layoutDirection ==
                    LayoutDirection.Rtl
                ) {
                    -x - badge.width
                } else {
                    x
                },
                (bottom + down).roundToPx() - badge.height,
            )
        }
    }
}

/** The focus in a Tab Bar or a Navigation Rail, which goes to the [chosen] place of the one that takes over from the other. */
@Stable
internal class DSPlacesFocus {
    val chosen = FocusRequester()
    var isInside = false
        private set

    /** True while the focus is on its way to the other one. What it rests on meanwhile has no claim to it. */
    var moves = false

    val tracker = Modifier.onFocusChanged { isInside = it.hasFocus }
}

internal val LocalDSPlacesFocus = staticCompositionLocalOf<DSPlacesFocus?> { null }

@Composable
internal fun Modifier.chosenPlace(selected: Boolean): Modifier =
    LocalDSPlacesFocus.current?.takeIf { selected }?.let { focusRequester(it.chosen) } ?: this

/** What a selected tab draws with: [on] by itself, [onSoft] on [soft], [onSolid] on [solid]. */
internal class SelectedColors(
    val on: Color,
    val soft: Color,
    val onSoft: Color,
    val solid: Color,
    val onSolid: Color,
)

/** [grounds] is what the item stands on: the fill of its bar, or without one every ground of a page. */
@Composable
internal fun selectedColors(
    option: String,
    grounds: List<Color> = DSTheme.colors.pageGrounds(),
    least: Float = WORDS,
): SelectedColors {
    val colors = DSTheme.colors
    val sunken = onGlass(colors.surfaceSunken, selected = true)
    return with(colors) {
        when (option) {
            "accent" -> SelectedColors(accentText, accentSoft, onAccentSoft, accent, onAccent)
            "primary" -> {
                val onSoft = primaryInk(grounds + grounds.withNeutral(colors), least)
                SelectedColors(primaryInk(grounds, least), sunken, onSoft, primary, onPrimary)
            }
            else -> SelectedColors(text, sunken, text, surfaceInverse, textInverse)
        }
    }
}

internal class ForcedItem(
    val index: Int,
    val state: DSInteractionState,
)

internal val LocalForcedItem = compositionLocalOf<ForcedItem?> { null }

/** Holds only the item at [index] of the bar or menu inside in [state]. For galleries and captures, not for app code. */
@Composable
fun DSForcedItem(
    index: Int,
    state: DSInteractionState,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalForcedItem provides ForcedItem(index, state), content = content)
}

/**
 * An item that touches its neighbours, such as a tab or a menu row. Like `DSPressable`, but its focus ring is drawn
 * inside its [shape], where neighbours and scrolling parents cannot cover it.
 */
@Composable
internal fun EdgePressable(
    index: Int,
    onClick: () -> Unit,
    background: Color,
    contentColor: Color,
    shape: Shape,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    role: Role? = Role.Button,
    contentAlignment: Alignment = Alignment.Center,
    destructive: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val forced = LocalForcedItem.current?.takeIf { it.index == index }
    val item: @Composable () -> Unit = {
        val press = rememberDSPress(enabled = enabled)
        val none = DSTheme.elevation.none
        val fill = DSFill(background, contentColor, destructive = destructive)
        val over = DSOverTint(shape).offGlass(fill)
        Box(
            modifier =
                modifier
                    .focusShape(isControl = enabled)
                    .dsPointer(enabled)
                    .clickable(press.interactions, press.indication(over), enabled = enabled, role = role, onClick = onClick)
                    .dsPressMotion(press, none)
                    .dsDisabled(!enabled)
                    .dsContainer(fill, shape, none, press)
                    .dsInsetFocusRing(press.focused, shape),
            contentAlignment = contentAlignment,
        ) {
            OnFill(fill, press) { content() }
        }
    }
    if (forced == null) item() else DSForcedState(forced.state, item)
}

/**
 * The top edge of a bar at the bottom of the screen: its own rule, [stroke] wide, or the rim of a glass [fill]. The rim is drawn only
 * there, since the other edges are the screen's.
 */
@Composable
internal fun Modifier.barEdge(
    fill: DSFill,
    stroke: Dp,
): Modifier {
    val isGlass = fill.material == DSFillMaterial.glass
    val color = if (isGlass) fill.border else DSTheme.colors.border
    return edgeRule(if (isGlass) fill.borderWidth else stroke, top = true) { color }
}

/** A line of [width] in the room that the bar leaves for it at its foot. Between two pixels it covers a part of the last one. */
internal fun Modifier.ruleBelow(
    width: Dp,
    color: Color,
): Modifier =
    drawWithContent {
        drawContent()
        val line = width.toPx()
        val middle = size.height - width.roundToPx() + line / 2
        if (line > 0f) drawLine(color, Offset(0f, middle), Offset(size.width, middle), line)
    }

/** A line along the top or bottom edge, over the bar's fill. The bar adds [width] of padding there. */
internal fun Modifier.edgeRule(
    width: Dp,
    top: Boolean,
    color: () -> Color,
): Modifier =
    drawWithContent {
        drawContent()
        val line = width.toPx()
        if (line > 0f) drawRect(color(), Offset(0f, if (top) 0f else size.height - line), Size(size.width, line))
    }
