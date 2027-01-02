package dev.opencode.designsystem.components.actions

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.data.CornerBadge
import dev.opencode.designsystem.components.data.DSBadgePlace
import dev.opencode.designsystem.components.data.cornerInset
import dev.opencode.designsystem.components.feedback.SizedSpinner
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.LeadingButton
import dev.opencode.designsystem.components.navigation.LocalDSLeadingLook
import dev.opencode.designsystem.components.primitives.DSIconFill
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSFixedSize
import dev.opencode.designsystem.draw.DSGlassPlace
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSLongPress
import dev.opencode.designsystem.draw.DSOverTint
import dev.opencode.designsystem.draw.DSPress
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.LocalDSGlassPlace
import dev.opencode.designsystem.draw.LocalDSOverPage
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsFocusRing
import dev.opencode.designsystem.draw.dsPressMotion
import dev.opencode.designsystem.draw.dsPressOver
import dev.opencode.designsystem.draw.dsTouch
import dev.opencode.designsystem.draw.filledOverPage
import dev.opencode.designsystem.draw.focusRingRoom
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.forDanger
import dev.opencode.designsystem.draw.here
import dev.opencode.designsystem.draw.loads
import dev.opencode.designsystem.draw.longPressOf
import dev.opencode.designsystem.draw.offGlass
import dev.opencode.designsystem.draw.onPicture
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.spec.DSElevation
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.spec.DSPressStyle
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSIconButtonEmphasis { primary, secondary, tertiary, danger, accent }

enum class DSIconButtonSize { regular, compact, mini, match, large }

enum class DSIconButtonLabel { hidden, below }

enum class DSIconButtonShape { auto, circle, square }

/**
 * A button that shows an icon, `solid` with [glyphFill] when the glyph can be. [accessibilityLabel] says what it does, and with
 * [label] `below` it is also drawn under the shape. The two are then one button, no wider than its place. A `match` one is as tall as a
 * regular `DSButton`, to stand beside it. [badge] is a `DSBadge` on the end corner at [badgePlace]. [letters], one or two of them, take
 * the place of the [glyph]. [longPress] is a second thing the button does when it is held, on a secondary click and on the menu key, and
 * [longPressLabel] what a screen reader says that it does.
 */
@Composable
fun DSIconButton(
    glyph: DSGlyph?,
    accessibilityLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasis: DSIconButtonEmphasis = DSIconButtonEmphasis.secondary,
    size: DSIconButtonSize = DSIconButtonSize.regular,
    enabled: Boolean = true,
    loading: Boolean = false,
    glyphFill: DSIconFill = DSIconFill.outline,
    label: DSIconButtonLabel = DSIconButtonLabel.hidden,
    look: DSIconButtonLook? = null,
    badge: (@Composable () -> Unit)? = null,
    badgePlace: DSBadgePlace = DSBadgePlace.top,
    shape: DSIconButtonShape = DSIconButtonShape.auto,
    letters: String? = null,
    longPress: (() -> Unit)? = null,
    longPressLabel: String? = null,
) {
    val leading = LocalDSLeadingLook.current
    val held = longPressOf(longPress, longPressLabel)
    // What a bar draws before its title is a glyph in the bar's own shape.
    val isUsual = letters == null && held == null && shape == DSIconButtonShape.auto
    if (leading != null && isUsual && glyph != null && label == DSIconButtonLabel.hidden && !loading && glyphFill == DSIconFill.outline) {
        val action =
            DSBarAction(
                glyph,
                accessibilityLabel,
                emphasis,
                enabled,
                look = look,
                badgeContent = badge,
                badgePlace = badgePlace,
                onClick = onClick,
            )
        LeadingButton(action, leading, modifier)
        return
    }
    if (label == DSIconButtonLabel.below) {
        val style = DSTheme.component("iconButton", look.here())
        val glyphSize = style.glyphSize(size)
        val corner = style.corner(shape)
        LabelledIconButton(
            style = style,
            label = accessibilityLabel,
            onClick = onClick,
            fill = style.labelledIconButtonFill(emphasis),
            kind = style.kindOf(emphasis),
            shape = style.outline(shape),
            longPress = held,
            borderInside = badge != null,
            side = style.side(size, labelled = true),
            press = style.rememberButtonPress(enabled, loading),
            modifier = modifier,
        ) { fill, side ->
            IconButtonMark(glyph, glyphSize, loading, glyphFill, letters)
            badge?.let { ButtonBadge(fill, corner, side, glyphSize, badgePlace, badge = it) }
        }
        return
    }
    SizedIconButton(
        glyph,
        DSTheme.component("iconButton", look.here()).glyphSize(size),
        accessibilityLabel,
        onClick,
        modifier,
        emphasis,
        size,
        enabled,
        loading,
        glyphFill,
        look,
        badge,
        badgePlace,
        shape = shape,
        letters = letters,
        longPress = held,
    )
}

/** A [DSIconButton] whose glyph has a size of its own, as in a Top Bar with `actionGlyph`, and maybe its shape too, [side] wide. */
@Composable
internal fun SizedIconButton(
    glyph: DSGlyph?,
    glyphSize: Dp,
    accessibilityLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasis: DSIconButtonEmphasis = DSIconButtonEmphasis.secondary,
    size: DSIconButtonSize = DSIconButtonSize.regular,
    enabled: Boolean = true,
    loading: Boolean = false,
    glyphFill: DSIconFill = DSIconFill.outline,
    look: DSIconButtonLook? = null,
    badge: (@Composable () -> Unit)? = null,
    badgePlace: DSBadgePlace = DSBadgePlace.top,
    side: Dp? = null,
    shape: DSIconButtonShape = DSIconButtonShape.auto,
    letters: String? = null,
    longPress: DSLongPress? = null,
    /** What a bar makes of the button's own fill. */
    ground: (@Composable (DSFill) -> DSFill)? = null,
    /** False where what is around fades a disabled one. */
    fades: Boolean = true,
) {
    val style = DSTheme.component("iconButton", look.here())
    val spot = LocalDSBarSpot.current
    val side = side ?: style.side(size).atMost(spot?.most ?: LocalDSTileEnd.current)
    val filled =
        style.iconButtonFill(emphasis).inField(emphasis == DSIconButtonEmphasis.primary && style.option("primaryColor") == "primary")
    val resting = if (ground == null) filled else ground(filled)
    val press = style.rememberButtonPress(enabled, loading)
    val isSecondary = emphasis == DSIconButtonEmphasis.secondary
    val inSurface = isSecondary && style.option("secondaryFill") == "surface"
    val face = style.rememberButtonFace(resting, style.kindOf(emphasis), style.stroke("stroke"), press, inSurface, isSecondary)
    val fill = face.fill
    val corner = style.corner(shape)
    val hangs = LocalDSRowEnd.current && style.kindOf(emphasis) == ButtonKind.bare

    IconButtonFrame(
        accessibilityLabel = accessibilityLabel,
        onClick = onClick,
        fill = if (badge == null) fill else fill.copy(borderWidth = 0.dp),
        shape = style.outline(shape),
        side = side,
        elevation = style.elevation("elevation"),
        press = press,
        modifier =
            (
                if (hangs) {
                    modifier.outset(
                        end = (side - glyphSize) / 2,
                    )
                } else {
                    modifier
                }
            ).then(GlyphRoom((side - glyphSize) / 2, fill.isBare)).then(face.modifier),
        insetFocus = spot?.isField == true,
        fades = face.fades && fades,
        tints = face.tints,
        longPress = longPress,
    ) {
        IconButtonMark(glyph, glyphSize, loading, glyphFill, letters)
        badge?.let { ButtonBadge(fill, corner, side, glyphSize, badgePlace, badge = it) }
    }
}

/** Whether there is no shape at rest. */
internal val DSFill.isBare: Boolean get() = background.alpha == 0f && borderWidth <= 0.dp

internal fun Dp.atMost(most: Dp?): Dp = if (most == null) this else minOf(this, most)

/** The ink of what stands on an `inverse` field without a fill of its own. Null elsewhere. */
internal val LocalDSFieldInk = staticCompositionLocalOf<Color?> { null }

/**
 * This fill of a button, which on an `inverse` field has the field's ink where it has no ground of its own. `primary` can match that
 * field, so one filled [inPrimary] turns round there. A see-through fill is laid over `bg`, or its glyph could match the field.
 */
@Composable
internal fun DSFill.inField(inPrimary: Boolean): DSFill {
    val ink = LocalDSFieldInk.current
    return when {
        ink == null -> this
        background.alpha == 0f -> copy(content = ink)
        inPrimary -> copy(background = ink, content = DSTheme.colors.surfaceInverse)
        background.alpha < 1f -> copy(background = background.compositeOver(DSTheme.colors.bg))
        else -> this
    }
}

/** How wide the shape is. */
@Composable
private fun DSComponentStyle.side(
    size: DSIconButtonSize,
    labelled: Boolean = false,
): Dp =
    when (size) {
        DSIconButtonSize.regular -> size(if (labelled) "sizeLabelled" else "size")
        DSIconButtonSize.compact -> size("sizeCompact")
        DSIconButtonSize.mini -> size("sizeMini")
        DSIconButtonSize.match -> DSTheme.component("button").size("height")
        DSIconButtonSize.large -> DSFixedSize.xl
    }

/** The corner of one button. */
internal fun DSComponentStyle.corner(shape: DSIconButtonShape): Dp =
    when (shape) {
        DSIconButtonShape.auto -> radius("radius")
        DSIconButtonShape.circle -> CIRCLE
        DSIconButtonShape.square -> radius("squareRadius")
    }

/**
 * The outline of a `circle` Icon Button, for an app that moves to the library and draws its circles in another way: the two differ in the
 * last pixel of the edge. An aid for the move, as `DSPressHook` is, and no choice of a style.
 */
val LocalDSCircle = staticCompositionLocalOf<Shape?> { null }

@Composable
private fun DSComponentStyle.outline(shape: DSIconButtonShape): Shape =
    LocalDSCircle.current.takeIf { shape == DSIconButtonShape.circle } ?: dsShape(corner(shape))

/** More than half of any button, whatever `full` is in the style. */
private val CIRCLE = 999.dp

@Composable
private fun DSComponentStyle.glyphSize(size: DSIconButtonSize): Dp =
    when (size) {
        DSIconButtonSize.regular, DSIconButtonSize.match -> sizeBetween("glyph") ?: DSTheme.size.iconMd
        DSIconButtonSize.compact -> DSTheme.size.iconSm
        DSIconButtonSize.mini -> DSFixedSize.glyph
        DSIconButtonSize.large -> DSTheme.size.iconLg
    }

/**
 * The [badge] on the edge of the shape, or on the corner of the glyph where there is none, inside the button's own target. In a bar the
 * targets of two buttons meet halfway between them, and one [inCell] of a capsule touches the next.
 */
@Composable
internal fun BoxScope.ButtonBadge(
    fill: DSFill,
    radius: Dp,
    side: Dp,
    glyphSize: Dp,
    place: DSBadgePlace,
    inCell: Boolean = false,
    badge: @Composable () -> Unit,
) {
    // A container draws its border over what is in it. This one is under the badge.
    if (fill.borderWidth > 0.dp) Spacer(Modifier.matchParentSize().border(fill.borderWidth, fill.border, dsShape(radius)))
    if (!fill.isBare) {
        CornerBadge(place, side, cornerInset(side, radius), badge = badge)
    } else {
        val inBar = LocalDSOnBar.current || LocalDSBarSpot.current?.isField == false
        val past =
            when {
                inCell -> 0.dp
                inBar -> DSTheme.space.xs / 2
                else -> ((DSTheme.size.touch - side) / 2).coerceAtLeast(0.dp)
            }
        CornerBadge(place, side, (side - glyphSize) / 2 / side, past, badge = badge)
    }
}

/** The glyph, or the [letters] in its place, or the spinner while [loading]. */
@Composable
private fun IconButtonMark(
    glyph: DSGlyph?,
    glyphSize: Dp,
    loading: Boolean,
    glyphFill: DSIconFill,
    letters: String? = null,
) = when {
    loading -> SizedSpinner(glyphSize)
    letters != null -> {
        val style = DSTheme.component("iconButton")
        // The button has a name of its own, and they are not read.
        DSLabel(letters, style.textBetween("letters") ?: style.text("lettersText"), Modifier.clearAndSetSemantics {})
    }
    glyph != null -> DSGlyphMark(glyph, glyphSize, solid = glyphFill == DSIconFill.solid)
    else -> Unit
}

internal fun DSComponentStyle.kindOf(emphasis: DSIconButtonEmphasis): ButtonKind =
    when (emphasis) {
        DSIconButtonEmphasis.accent -> ButtonKind.accent
        DSIconButtonEmphasis.tertiary -> ButtonKind.bare
        DSIconButtonEmphasis.danger -> if (option("dangerFill") == "solid") ButtonKind.filled else ButtonKind.bare
        else -> ButtonKind.filled
    }

@Composable
internal fun DSComponentStyle.iconButtonFill(emphasis: DSIconButtonEmphasis): DSFill =
    when (emphasis) {
        DSIconButtonEmphasis.primary -> dsFill("solid", DSTone.of(option("primaryColor")), stroke("stroke"))
        DSIconButtonEmphasis.secondary -> {
            val word = option("secondaryFill")
            val fill = dsFill(word, DSTone.neutral, stroke("stroke"))
            val inked =
                if (option("secondaryColor") == "accent" && word != "inverse") fill.copy(content = DSTheme.colors.accentText) else fill
            if (word == "outline") inked.outlinedIn(option("outlineColor")) else inked.linedAs(word)
        }
        DSIconButtonEmphasis.tertiary -> {
            val content =
                when {
                    LocalDSOnBar.current -> DSTheme.colors.text
                    option("tertiaryColor") == "accent" -> DSTheme.colors.accentText
                    else -> color("tertiaryColor")
                }
            dsFill("ghost").copy(content = content)
        }
        DSIconButtonEmphasis.danger ->
            if (option("dangerFill") == "solid") dsFill("solid", DSTone.danger, stroke("stroke")) else dsFill("ghost").forDanger()
        DSIconButtonEmphasis.accent -> dsFill("solid", DSTone.accent, stroke("stroke"))
    }.let { if (emphasis == DSIconButtonEmphasis.secondary) it.filledOverPage() else it }
        .onPicture(stroke("stroke"))
        .let { if (emphasis == DSIconButtonEmphasis.secondary && option("secondaryStrength") == "half") it.half() else it }

/** This fill with what is behind showing through. What floats over a page that scrolls stays whole, and so does what stands on glass. */
@Composable
private fun DSFill.half(): DSFill =
    if (LocalDSOverPage.current || LocalDSGlassPlace.current != DSGlassPlace.outside) {
        this
    } else {
        copy(background = background.copy(alpha = background.alpha * HALF))
    }

private const val HALF = 0.5f

/** With its label below, a danger button has the word beside its glyph, which so stays red on glass. */
@Composable
internal fun DSComponentStyle.labelledIconButtonFill(emphasis: DSIconButtonEmphasis): DSFill =
    iconButtonFill(emphasis).copy(destructive = emphasis == DSIconButtonEmphasis.danger)

@Composable
internal fun DSComponentStyle.iconButtonLabelColor(): Color =
    when (option("labelTone")) {
        "muted" -> DSTheme.colors.textMuted
        "accent" -> DSTheme.colors.accentText
        else -> DSTheme.colors.text
    }

/**
 * The shape over its [label], pressed as one. Only the shape gets the tint, the spinner and the focus ring. In a place wider than
 * both it stands in the middle, at the top.
 */
@Composable
private fun LabelledIconButton(
    style: DSComponentStyle,
    label: String,
    onClick: () -> Unit,
    fill: DSFill,
    kind: ButtonKind,
    shape: Shape,
    longPress: DSLongPress?,
    borderInside: Boolean,
    side: Dp,
    press: DSPress,
    modifier: Modifier,
    mark: @Composable BoxScope.(fill: DSFill, side: Dp) -> Unit,
) {
    val elevation = style.elevation("elevation")
    val plain = keepsStrengthDisabled()
    val shown = if (plain && !press.enabled) fill.disabledPlainly(kind, style.stroke("stroke")) else fill
    // Scaling shrinks the two together. Sinking moves the shape alone, onto its shadow.
    val together = DSTheme.state.press == DSPressStyle.scale
    val motion = Modifier.dsPressMotion(press, fill.shadow(elevation))
    Column(
        modifier =
            modifier
                .wrapContentSize(Alignment.TopCenter)
                .focusShape(focusRingRoom())
                .semantics { contentDescription = label }
                .loads(press)
                .dsTouch(press, onClick, shape, longPress = longPress, over = null)
                .then(if (together) motion else Modifier)
                .dsDisabled(!plain && !press.enabled),
        verticalArrangement = Arrangement.spacedBy(style.space("labelGap")),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        DSContainer(
            fill = if (borderInside) shown.copy(borderWidth = 0.dp) else shown,
            shape = shape,
            modifier =
                (if (together) Modifier else motion)
                    .dsFocusRing(press.focused, shape)
                    .dsPressOver(press, DSOverTint(shape).offGlass(shown)),
            elevation = elevation,
            press = press,
        ) { Box(Modifier.size(side), contentAlignment = Alignment.Center) { mark(shown, side) } }
        DSLabel(
            text = label,
            type = style.text("labelText"),
            modifier = Modifier.clearAndSetSemantics {},
            color = if (plain && !press.enabled) DSTheme.colors.textMuted else style.iconButtonLabelColor(),
            align = TextAlign.Center,
        )
    }
}

/**
 * Tells a Split Row, a field or a tile how much [room] there is between a button's edge and its glyph, or its glyph [alone] when its label has
 * given way. A [bare] button has no shape at rest.
 */
internal data class GlyphRoom(
    val room: Dp,
    val bare: Boolean = false,
    val alone: Dp = room,
) : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?): Any = this@GlyphRoom
}

/** True on a Top Bar or a Toolbar, where a plain icon button has the bar's content colour. */
internal val LocalDSOnBar = staticCompositionLocalOf { false }

/** True at the end of a List Item, where a plain icon button puts its glyph, not its circle, on the row's edge. */
internal val LocalDSRowEnd = staticCompositionLocalOf { false }

/**
 * The pressable [side] square of an icon button. A Top Bar draws its own [fill] and [shape] in it. With [insetFocus] the
 * focus ring stays inside the square.
 */
@Composable
internal fun IconButtonFrame(
    accessibilityLabel: String,
    onClick: () -> Unit,
    fill: DSFill,
    shape: Shape,
    side: Dp,
    elevation: DSElevation,
    press: DSPress,
    modifier: Modifier = Modifier,
    insetFocus: Boolean = false,
    fades: Boolean = true,
    tints: Boolean = true,
    longPress: DSLongPress? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    DSPressable(
        onClick = onClick,
        fill = fill,
        shape = shape,
        modifier = modifier.semantics { contentDescription = accessibilityLabel },
        elevation = elevation,
        press = press,
        joined = insetFocus,
        fades = fades,
        tints = tints,
        longPress = longPress,
    ) {
        Box(Modifier.size(side), contentAlignment = Alignment.Center) { content() }
    }
}
