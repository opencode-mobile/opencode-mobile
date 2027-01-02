package dev.opencode.designsystem.components.actions

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.zIndex
import dev.opencode.designsystem.components.feedback.SizedSpinner
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlassPlace
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSLongPress
import dev.opencode.designsystem.draw.DSOverTint
import dev.opencode.designsystem.draw.DSPress
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.LocalDSGlassPlace
import dev.opencode.designsystem.draw.directionOfLayout
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsFocusRing
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.draw.dsPressMotion
import dev.opencode.designsystem.draw.dsPressTint
import dev.opencode.designsystem.draw.dsTouch
import dev.opencode.designsystem.draw.focusRingRoom
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.hoverOpacity
import dev.opencode.designsystem.draw.loads
import dev.opencode.designsystem.draw.longPressOf
import dev.opencode.designsystem.draw.pressOnGlass
import dev.opencode.designsystem.draw.ringLiesOverTouch
import dev.opencode.designsystem.draw.roundOneLine
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor

enum class DSSplitButtonEmphasis { primary, secondary, accent }

enum class DSSplitButtonSize { regular, medium }

/**
 * A main action with a second part that opens more choices. The menu belongs to the caller: show it while [menuOpen],
 * which also turns the glyph. [menuLabel] is what a screen reader says for the second part. With [longPress] holding the first part opens
 * the menu as well, and so do a secondary click and the menu key. A style may draw the two parts as buttons of their own.
 * [maxLines] cuts the label; without it only a first part of its own is cut, to one line, and that not in an Action Row. While [loading]
 * the spinner stands in place of the label, which keeps its room, and the second part is off.
 */
@Composable
fun DSSplitButton(
    label: String,
    onClick: () -> Unit,
    menuLabel: String,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasis: DSSplitButtonEmphasis = DSSplitButtonEmphasis.primary,
    menuGlyph: DSGlyph = DSGlyph.chevronDown,
    menuOpen: Boolean = false,
    enabled: Boolean = true,
    look: DSButtonLook? = null,
    size: DSSplitButtonSize = DSSplitButtonSize.regular,
    longPress: Boolean = false,
    maxLines: Int? = null,
    /** Whether a screen reader offers to expand and to collapse the part that opens the menu, besides the tap that does it. */
    offersExpand: Boolean = true,
    loading: Boolean = false,
) {
    val give = LocalDSRowGive.current
    val style = DSTheme.component("splitButton", look)
    val held = longPressOf(onMenuClick.takeIf { longPress }, menuLabel)
    if (style.option("halves") == "apart") {
        CompositionLocalProvider(LocalJoinedHalf provides true) {
            HalvesApart(
                style = style,
                label = label,
                onClick = onClick,
                held = held,
                menuLabel = menuLabel,
                onMenuClick = onMenuClick,
                modifier = modifier,
                emphasis = emphasis,
                menuGlyph = menuGlyph,
                menuOpen = menuOpen,
                enabled = enabled,
                look = look,
                size = size,
                maxLines = maxLines ?: if (give == null) 1 else Int.MAX_VALUE,
                offersExpand = offersExpand,
                loading = loading,
            )
        }
        return
    }
    val type = style.text("text")
    val height = style.size(if (size == DSSplitButtonSize.medium) "heightMedium" else "height")
    val button = DSTheme.component("button")
    val above = button.sizeBetween("padY") ?: DSTheme.space.xs
    val shape = style.shape("radius").roundOneLine(height, type, above)
    val elevation = style.elevation("elevation")
    val side = button.sizeBetween("padX") ?: style.space("padX")
    give?.Note(side)
    val main = button.rememberButtonPress(enabled, loading)
    val menu = button.rememberButtonPress(enabled && !loading)
    val whole = rememberEither(main, menu)
    val isSecondary = emphasis == DSSplitButtonEmphasis.secondary
    val inSurface = isSecondary && style.option("secondaryFill") == "surface"
    val kind = style.kindOf(emphasis)
    val face = style.rememberButtonFace(style.splitButtonFill(emphasis), kind, style.stroke("stroke"), whole, inSurface, isSecondary)
    val fill = face.fill
    val over = OverHalf(fill.content, shows = face.tints && fill.pressOnGlass() == null)
    val turn = animateFloatAsState(if (menuOpen) 180f else 0f, DSTheme.motion.quickSpec(), label = "menu")

    DSContainer(
        fill = fill,
        shape = shape,
        modifier =
            modifier
                .then(face.modifier)
                .then(if (face.tints) Modifier.dsPressMotion(whole, fill.shadow(elevation)) else Modifier)
                .dsDisabled(face.fades && !enabled),
        elevation = elevation,
        press = whole,
        tints = face.tints,
    ) {
        // On a borderless fill the border colour is the fill itself, which would not show.
        val line = if (fill.border == fill.background) fill.content.copy(alpha = LINE_ON_FILL) else fill.border
        val separator = style.stroke("separator")
        val first: @Composable (Modifier, Modifier) -> Unit = { size, sides ->
            Half(
                onClick = onClick,
                press = main,
                other = menu,
                shape = shape.copy(topEnd = ZeroCornerSize, bottomEnd = ZeroCornerSize),
                modifier = size,
                tints = face.tints,
                over = over,
                longPress = held,
            ) {
                DSLabel(
                    text = label,
                    type = type,
                    modifier = sides.padding(vertical = above).alpha(if (loading) 0f else 1f),
                    align = TextAlign.Center,
                    maxLines = maxLines ?: Int.MAX_VALUE,
                    direction = if (maxLines == null) TextDirection.Unspecified else directionOfLayout(),
                )
                if (loading) SizedSpinner(DSTheme.size.iconMd)
            }
        }
        val second: @Composable (Modifier) -> Unit = { size ->
            Half(
                onClick = onMenuClick,
                press = menu,
                other = main,
                shape = shape.copy(topStart = ZeroCornerSize, bottomStart = ZeroCornerSize),
                modifier = size.opensMenu(menuLabel, menuOpen, enabled && !loading && offersExpand, onMenuClick),
                tints = face.tints,
                over = over,
            ) {
                DSGlyphMark(menuGlyph, DSTheme.size.iconMd, Modifier.graphicsLayer { rotationZ = turn.value })
            }
        }
        val whole = Modifier.dsNaturalWidth().height(IntrinsicSize.Min).defaultMinSize(minHeight = height)
        if (give != null) {
            RowHalves(
                give = give,
                most = DSTheme.size.touch,
                between = separator,
                least = DSTheme.size.touch,
                modifier = whole,
                first = { first(Modifier, RowSides(side, give.leastOf(side))) },
                line = { Spacer(Modifier.fillMaxHeight().background(line)) },
                second = { second(Modifier) },
            )
        } else {
            val touch = Modifier.defaultMinSize(minWidth = DSTheme.size.touch)
            Row(whole) {
                first(Modifier.weight(1f, fill = false).then(touch), Modifier.padding(horizontal = side))
                Spacer(Modifier.width(separator).fillMaxHeight().background(line))
                second(touch)
            }
        }
    }
}

/** A Button and an Icon Button beside each other, equally tall, with small corners where they meet. */
@Composable
private fun HalvesApart(
    style: DSComponentStyle,
    label: String,
    onClick: () -> Unit,
    held: DSLongPress?,
    menuLabel: String,
    onMenuClick: () -> Unit,
    modifier: Modifier,
    emphasis: DSSplitButtonEmphasis,
    menuGlyph: DSGlyph,
    menuOpen: Boolean,
    enabled: Boolean,
    look: DSButtonLook?,
    size: DSSplitButtonSize,
    maxLines: Int,
    offersExpand: Boolean,
    loading: Boolean,
) {
    val inner = CornerSize(style.sizeBetween("innerRadius") ?: DSTheme.space.xs)
    val outer = style.shape("radius")
    val medium = size == DSSplitButtonSize.medium
    val apart = style.sizeBetween("halfGap") ?: DSTheme.space.xxs
    val menuWidth = style.sizeBetween("menuWidth") ?: DSTheme.size.controlSm
    val first: @Composable (Modifier) -> Unit = { width ->
        ButtonBody(
            label = label,
            onClick = onClick,
            shape = outer.copy(topEnd = inner, bottomEnd = inner),
            modifier = width.fillMaxHeight(),
            emphasis =
                when (emphasis) {
                    DSSplitButtonEmphasis.primary -> DSButtonEmphasis.primary
                    DSSplitButtonEmphasis.secondary -> DSButtonEmphasis.secondary
                    DSSplitButtonEmphasis.accent -> DSButtonEmphasis.accent
                },
            size = if (medium) DSButtonSize.medium else DSButtonSize.regular,
            width = DSButtonWidth.hug,
            leadingIcon = null,
            trailingIcon = null,
            enabled = enabled,
            loading = loading,
            look = look,
            maxLines = maxLines,
            longPress = held,
        )
    }
    val second: @Composable (Modifier) -> Unit = { width ->
        MenuHalf(
            onClick = onMenuClick,
            shape = outer.copy(topStart = inner, bottomStart = inner),
            modifier =
                width
                    .fillMaxHeight()
                    .defaultMinSize(minHeight = style.size(if (medium) "heightMedium" else "height"))
                    .opensMenu(menuLabel, menuOpen, enabled && !loading && offersExpand, onMenuClick),
            emphasis =
                when (emphasis) {
                    DSSplitButtonEmphasis.primary -> DSIconButtonEmphasis.primary
                    DSSplitButtonEmphasis.secondary -> DSIconButtonEmphasis.secondary
                    DSSplitButtonEmphasis.accent -> DSIconButtonEmphasis.accent
                },
            glyph = menuGlyph,
            enabled = enabled && !loading,
        )
    }
    val whole = modifier.dsNaturalWidth().height(IntrinsicSize.Min)
    val give = LocalDSRowGive.current
    if (give != null) {
        // A half that is a button of its own has no least width outside a row, and none here.
        RowHalves(give, menuWidth, apart, DSTheme.space.none, whole, first = { first(Modifier) }, line = {}, second = { second(Modifier) })
        return
    }
    Row(
        modifier = whole,
        horizontalArrangement = Arrangement.spacedBy(apart),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        first(Modifier.weight(1f, fill = false))
        second(Modifier.width(menuWidth))
    }
}

/** The second of two halves that are apart: an Icon Button as tall as the first. */
@Composable
private fun MenuHalf(
    onClick: () -> Unit,
    shape: Shape,
    modifier: Modifier,
    emphasis: DSIconButtonEmphasis,
    glyph: DSGlyph,
    enabled: Boolean,
) {
    val style = DSTheme.component("iconButton")
    val press = style.rememberButtonPress(enabled)
    val isSecondary = emphasis == DSIconButtonEmphasis.secondary
    val inSurface = isSecondary && style.option("secondaryFill") == "surface"
    val stroke = style.stroke("stroke")
    val face = style.rememberButtonFace(style.iconButtonFill(emphasis), style.kindOf(emphasis), stroke, press, inSurface, isSecondary)
    DSPressable(
        onClick = onClick,
        fill = face.fill,
        shape = shape,
        modifier = modifier.then(face.modifier),
        elevation = style.elevation("elevation"),
        press = press,
        fades = face.fades,
        tints = face.tints,
    ) { DSGlyphMark(glyph, DSTheme.size.iconSm) }
}

/** The part that opens the menu, for a screen reader. */
private fun Modifier.opensMenu(
    label: String,
    isOpen: Boolean,
    toggles: Boolean,
    onClick: () -> Unit,
): Modifier =
    semantics {
        contentDescription = label
        val toggle = {
            onClick()
            true
        }
        if (toggles && isOpen) collapse(action = toggle)
        if (toggles && !isOpen) expand(action = toggle)
    }

private fun DSComponentStyle.kindOf(emphasis: DSSplitButtonEmphasis): ButtonKind =
    when (emphasis) {
        DSSplitButtonEmphasis.primary -> ButtonKind.filled
        DSSplitButtonEmphasis.secondary -> if (option("secondaryFill") == "wash") ButtonKind.wash else ButtonKind.filled
        DSSplitButtonEmphasis.accent -> ButtonKind.accent
    }

@Composable
internal fun DSComponentStyle.splitButtonFill(emphasis: DSSplitButtonEmphasis): DSFill {
    val stroke = stroke("stroke")
    return when (emphasis) {
        DSSplitButtonEmphasis.primary -> dsFill(option("primaryFill"), DSTone.of(option("primaryColor")), stroke)
        DSSplitButtonEmphasis.accent -> dsFill("solid", DSTone.accent, stroke)
        DSSplitButtonEmphasis.secondary -> {
            val word = option("secondaryFill")
            if (word == "wash") return buttonWash()
            dsFill(word, DSTone.neutral, stroke).let { if (word == "outline") it.outlinedIn(option("outlineColor")) else it.linedAs(word) }
        }
    }
}

/** For a press that lies over a half: the colour of the button's words, and whether there is one. */
private class OverHalf(
    val ink: Color,
    val shows: Boolean,
)

/** One pressable part. The whole shape shows the press; the part under the finger is tinted once more. */
@Composable
private fun Half(
    onClick: () -> Unit,
    press: DSPress,
    other: DSPress,
    shape: Shape,
    modifier: Modifier,
    tints: Boolean,
    over: OverHalf,
    longPress: DSLongPress? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val tint = LocalDSContentColor.current
    // On glass the whole shape has all the wash there may be.
    val onGlass = LocalDSGlassPlace.current == DSGlassPlace.onGlass
    val state = DSTheme.state
    val ringOver = ringLiesOverTouch()
    Box(
        modifier =
            modifier
                .zIndex(if (press.focused) 1f else 0f)
                .fillMaxHeight()
                .focusShape(focusRingRoom())
                .loads(press)
                .dsTouch(
                    press = press,
                    onClick = onClick,
                    shape = shape,
                    longPress = longPress,
                    ring = shape.takeIf { ringOver },
                    over = if (over.shows) DSOverTint(shape, over.ink) else null,
                )
                .then(if (ringOver) Modifier else Modifier.dsFocusRing(press.focused, shape))
                .dsPressTint(
                    press = rememberAlone(press, other),
                    shape = shape,
                    color = tint,
                    pressed = if (onGlass || !tints) 0f else state.pressedOverlay,
                    hovered = if (onGlass || !tints) 0f else state.hoverOpacity(),
                    onGlass = onGlass,
                ),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** Pressed while [first] or [second] is. */
@Composable
private fun rememberEither(
    first: DSPress,
    second: DSPress,
): DSPress {
    val one by rememberUpdatedState(first)
    val two by rememberUpdatedState(second)
    return DSPress(
        touches = remember(first.touch, second.touch) { listOf(first.touch, second.touch) },
        enabled = first.enabled,
        busy = false,
        loading = false,
        pressed = first.pressed || second.pressed,
        hovered = first.hovered || second.hovered,
        focused = false,
        progress = remember { derivedStateOf { maxOf(one.fraction, two.fraction) } },
        standing = remember { derivedStateOf { maxOf(one.settled, two.settled) } },
        mouse = remember { derivedStateOf { maxOf(one.hover, two.hover) } },
        motion = remember { derivedStateOf { maxOf(one.moved, two.moved) } },
    )
}

/** What [press] shows beyond [other]: nothing when both are held, as in a forced state, since the whole shape is tinted already. */
@Composable
private fun rememberAlone(
    press: DSPress,
    other: DSPress,
): DSPress {
    val one by rememberUpdatedState(press)
    val two by rememberUpdatedState(other)
    return DSPress(
        touches = press.touches,
        enabled = press.enabled,
        busy = false,
        loading = false,
        pressed = press.pressed,
        hovered = press.hovered,
        focused = false,
        progress = remember { derivedStateOf { (one.fraction - two.fraction).coerceAtLeast(0f) } },
        standing = remember { derivedStateOf { (one.settled - two.settled).coerceAtLeast(0f) } },
        mouse = remember { derivedStateOf { one.hover } },
        motion = remember { derivedStateOf { one.moved } },
    )
}

/** Opacity of a separator drawn in the content colour. */
private const val LINE_ON_FILL = 0.35f
