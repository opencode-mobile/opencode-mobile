package dev.opencode.designsystem.components.lists

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.translate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.opencode.designsystem.components.feedback.animationsAreOff
import dev.opencode.designsystem.components.layout.LocalDSToEdge
import dev.opencode.designsystem.components.primitives.DividerLine
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.draw.DSLongPress
import dev.opencode.designsystem.draw.LocalDSOverPage
import dev.opencode.designsystem.draw.LocalDSPressHook
import dev.opencode.designsystem.draw.LocalDSThing
import dev.opencode.designsystem.draw.LocalForcedState
import dev.opencode.designsystem.draw.OnFill
import dev.opencode.designsystem.draw.around
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFocusRing
import dev.opencode.designsystem.draw.dsPointer
import dev.opencode.designsystem.draw.dsRingOverTouch
import dev.opencode.designsystem.draw.opensToo
import dev.opencode.designsystem.draw.ringLiesInside
import dev.opencode.designsystem.spec.DSListItemLook
import dev.opencode.designsystem.spec.DSMove
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSStrongTitles
import dev.opencode.designsystem.theme.dsShape
import kotlin.math.roundToInt

/** What a row does when it is touched. */
@Immutable
internal class RowTouch(
    val onClick: (() -> Unit)?,
    val longPress: DSLongPress?,
    val enabled: Boolean,
    val role: Role?,
) {
    val any: Boolean get() = onClick != null || longPress != null
}

/** The ground under the words of a row: how far it stays inside the row, and its corners. */
@Immutable
internal data class RowGround(
    val x: Dp,
    val y: Dp,
    val corners: Shape,
) {
    /** The same as a shape of the whole row. */
    val shape: Shape get() = if (x == 0.dp && y == 0.dp) corners else InsetShape(corners, x, y)
}

/** The ground of a row in this look. [usual] is the shape of its selected fill, for a row that is no card. */
@Composable
internal fun rowGround(
    look: DSListItemLook?,
    usual: Shape,
): RowGround {
    val style = DSTheme.component("listItem", look)
    return RowGround(
        x = style.sizeBetween("selectedX") ?: 0.dp,
        y = style.sizeBetween("selectedY") ?: 0.dp,
        corners = if (style.option("container") == "card") dsShape(style.radius("containerRadius")) else usual,
    )
}

/** Whether `selected: inset` is in a colour that a press does not have. */
private val DSComponentStyle.isTinted: Boolean get() = option("selectedFill") == "accentSoft"

/** What `selected: inset` is filled with. */
@Composable
internal fun DSComponentStyle.selectedGround(): Color = if (isTinted) DSTheme.colors.accentSoft else DSTheme.colors.surface

/** How a row gets smaller under a finger: by the spring of its look, which gives both numbers, or as all rows of the style. */
internal fun DSComponentStyle.pressMove(usually: FiniteAnimationSpec<Float>): FiniteAnimationSpec<Float> {
    val swing = sizeBetween("pressSpring") ?: return move("press", usually)
    val damping = sizeBetween("pressDamping") ?: return move("press", usually)
    return DSMove(spring = swing.value.roundToInt(), damping = damping.value).spec()
}

/** Draws the [ground] in [color] under what the row holds. */
@Composable
internal fun BoxScope.GroundUnder(
    ground: RowGround,
    color: Color,
    modifier: Modifier = Modifier,
) = Box(
    Modifier
        .matchParentSize()
        .padding(horizontal = ground.x, vertical = ground.y)
        // Cut and not drawn in the shape, since a ripple on it is cut as well: one edge for both.
        .clip(ground.corners)
        .background(color, ground.corners)
        .then(modifier),
)

/** A [row] and what it has under itself: the card round both, where the look has one, and the [footer] below a line. */
@Composable
internal fun RowFrame(
    look: DSListItemLook?,
    footer: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
    /** Fills all of the card, its footer too. A row that is no card fills its own ground. */
    selected: Boolean = false,
    row: @Composable () -> Unit,
) {
    val style = DSTheme.component("listItem", look)
    val isCard = style.option("container") == "card"
    val colors = DSTheme.colors
    val card =
        if (isCard) {
            val shape = style.shape("containerRadius")
            val ground = if (selected) style.selectedGround() else colors.surfaceQuiet
            cardLine(style, shape).clip(shape).background(ground, shape).then(cardLine(style, shape, inside = true))
        } else {
            Modifier
        }
    Column(modifier.fillMaxWidth().then(card)) {
        row()
        if (footer != null) {
            val inset = style.sizeBetween("footerInset") ?: if (isCard) 0.dp else DSTheme.space.lg
            val system = style.option("footerStroke") == "system"
            DividerLine(Modifier.padding(horizontal = inset), color = colors.borderSoft, system = system)
            Box(
                modifier =
                    Modifier.fillMaxWidth().padding(
                        horizontal = style.sizeBetween("footerPadX") ?: DSTheme.space.lg,
                        vertical = style.sizeBetween("footerPadY") ?: DSTheme.space.md,
                    ),
                propagateMinConstraints = true,
            ) { footer() }
        }
    }
}

/** The line of a card, which `strokePlace` puts over its edge, [inside] of it, or half on each side, where the card would cut it. */
@Composable
private fun cardLine(
    style: DSComponentStyle,
    shape: Shape,
    inside: Boolean = false,
): Modifier {
    val color = DSTheme.colors.borderSoft
    val width = DSTheme.stroke.thin
    return when {
        inside == (style.option("strokePlace") == "edge") -> Modifier
        inside -> Modifier.border(width, color, shape)
        else -> Modifier.lineOnEdge(DSFill(Color.Transparent, color, border = color, borderWidth = width), shape)
    }
}

/**
 * A row with `press: ground`: pressed it is filled as a selected one, a little weaker, and shrinks, with the system's ripple on the
 * [ground] or, by `pressPlace`, over the words. It has one layer, which is there for the size, and reads that while drawing.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GroundRow(
    look: DSListItemLook?,
    fill: DSFill,
    ground: RowGround,
    touch: RowTouch,
    selected: Boolean,
    fades: Boolean,
    footer: (@Composable () -> Unit)?,
    modifier: Modifier,
    /** What a screen reader hears of the row, and not of its footer. */
    state: Modifier,
    content: @Composable () -> Unit,
) {
    val style = DSTheme.component("listItem", look)
    val hook = LocalDSPressHook.current
    val thing = LocalDSThing.current
    val forced = LocalForcedState.current
    val interactions = remember { MutableInteractionSource() }
    val touched by interactions.collectIsPressedAsState()
    val hasFocus by interactions.collectIsFocusedAsState()
    val live = touch.any && touch.enabled
    val pressed = live && (touched || thing?.held == true || forced == DSInteractionState.pressed)
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val focused = live && (hasFocus && keyboard || forced == DSInteractionState.focused)
    val size = rowSize(look, small = pressed && thing?.held != true, pops = touch.longPress != null)
    val surface = DSTheme.colors.surface
    val isCard = style.option("container") == "card"
    val color =
        when {
            // The card has it already.
            selected && isCard -> Color.Transparent
            // A tint gives way to the ground of a press, which is not the same colour.
            selected && !(pressed && style.isTinted) -> style.selectedGround()
            pressed -> surface.copy(alpha = surface.alpha * (style.sizeBetween("pressStrength")?.value ?: 1f))
            else -> Color.Transparent
        }
    val under = style.pressLiesUnder(fill)
    val ripple =
        if (touch.any) {
            hook?.indication ?: rowRipple(hook?.ink ?: fill.content, cut = if (under || isCard) null else ground.shape)
        } else {
            null
        }
    val ringInside = ringLiesInside()
    val ring = if (ringInside) Modifier else Modifier.dsFocusRing(focused, ground.shape)
    // A ring that lies outside would be under the next row and the row's own footer.
    val above = if (focused && !ringInside) Modifier.zIndex(1f) else Modifier
    RowFrame(
        look = look,
        footer = footer,
        selected = selected,
        modifier =
            modifier
                .then(above)
                .graphicsLayer {
                    scaleX = size.now
                    scaleY = scaleX
                }
                // Outside of the card, which would cut it off.
                .then(if (isCard) ring else Modifier),
    ) {
        val held by rememberUpdatedState(touch.longPress)
        val open = remember { { held?.run?.invoke() ?: Unit } }
        val hold = {
            size.pop()
            open()
        }
        // A row that gets the focus in the moment it appears has it before anyone listens to its interactions.
        var hears by remember { mutableStateOf(false) }
        val heard = Modifier.onFocusChanged { hears = it.isFocused }
        Box(
            modifier =
                above
                    .fillMaxWidth()
                    .then(thing?.modifier ?: Modifier)
                    .then(state)
                    .dsDisabled(fades && !touch.enabled)
                    .then(if (isCard) Modifier else ring)
                    // One that lies inside goes round what takes the press, and not round the footer.
                    .then(if (!ringInside || !live) Modifier else if (under) heard else Modifier.dsRingOverTouch(focused, ground.shape))
                    .then(if (touch.any) Modifier.dsPointer(touch.enabled).then(hook.around(ground.shape, touch.enabled)) else Modifier)
                    .then(if (live && touch.longPress != null) Modifier.opensToo(open) else Modifier)
                    .then(
                        when {
                            !touch.any -> Modifier
                            touch.longPress == null ->
                                Modifier.clickable(
                                    interactionSource = interactions,
                                    // Under the words it lies on the ground, which is smaller than what takes the press.
                                    indication = if (under) null else ripple,
                                    enabled = touch.enabled,
                                    role = touch.role,
                                    onClick = touch.onClick ?: {},
                                )
                            else ->
                                // It gives the haptic of a long press by itself.
                                Modifier.combinedClickable(
                                    interactionSource = interactions,
                                    indication = if (under) null else ripple,
                                    enabled = touch.enabled,
                                    role = touch.role,
                                    onLongClickLabel = touch.longPress.label,
                                    onLongClick = hold,
                                    onClick = touch.onClick ?: {},
                                )
                        },
                    ),
        ) {
            // The card cuts it at its own corners, and only there.
            GroundUnder(
                ground = if (isCard) ground.copy(corners = RectangleShape) else ground,
                color = color,
                modifier =
                    if (under && ripple != null) {
                        // The ring lies on the ground too, and the ripple over both.
                        val ringHere = if (ringInside && live) Modifier.dsRingOverTouch(focused || hears, ground.corners) else Modifier
                        Modifier.indication(interactions, ripple).then(ringHere)
                    } else {
                        Modifier
                    },
            )
            OnFill(fill) {
                CompositionLocalProvider(
                    LocalDSToEdge provides 0.dp,
                    LocalDSOverPage provides false,
                    LocalDSThing provides null,
                    LocalDSStrongTitles provides (LocalDSStrongTitles.current && touch.role != Role.Button),
                    content = content,
                )
            }
        }
    }
}

/** How large a row is while it is pressed, and for a moment after it was held. */
@Stable
internal class RowSize(
    private val press: () -> Float,
    private val popped: () -> Float?,
    val pop: () -> Unit,
) {
    val now: Float get() = popped() ?: press()
}

@Composable
private fun rowSize(
    look: DSListItemLook?,
    small: Boolean,
    pops: Boolean,
): RowSize {
    val style = DSTheme.component("listItem", look)
    val motion = DSTheme.motion
    val smallest = style.sizeBetween("pressScale")?.value ?: motion.pressScale
    var popping by remember { mutableStateOf(false) }
    val press = animateFloatAsState(if (small && !popping) smallest else 1f, style.pressMove(motion.quickSpec()), label = "row press")
    val largest = style.sizeBetween("pop")?.value
    if (!pops || largest == null || animationsAreOff()) return remember(press) { RowSize({ press.value }, { null }, {}) }

    val size = remember { Animatable(1f) }
    var times by remember { mutableIntStateOf(0) }
    val up = style.move("pop", motion.standardSpec<Float>())
    val back = style.move("settle", motion.standardSpec<Float>())
    LaunchedEffect(times) {
        if (times == 0) return@LaunchedEffect
        popping = true
        // From where the finger has pressed it to.
        size.snapTo(smallest)
        size.animateTo(largest, up)
        size.animateTo(1f, back)
        popping = false
    }
    return remember(press) { RowSize({ press.value }, { if (popping) size.value else null }, { times++ }) }
}

/** The [corners] of something that stays [x] inside at both sides, and [y] above and below. */
@Immutable
private data class InsetShape(
    val corners: Shape,
    val x: Dp,
    val y: Dp,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val by = with(density) { Offset(x.roundToPx().toFloat(), y.roundToPx().toFloat()) }
        val inner = Size((size.width - by.x * 2).coerceAtLeast(0f), (size.height - by.y * 2).coerceAtLeast(0f))
        return when (val outline = corners.createOutline(inner, layoutDirection, density)) {
            is Outline.Rectangle -> Outline.Rectangle(outline.rect.translate(by))
            is Outline.Rounded -> Outline.Rounded(outline.roundRect.translate(by))
            is Outline.Generic -> Outline.Generic(Path().apply { addPath(outline.path, by) })
        }
    }
}
