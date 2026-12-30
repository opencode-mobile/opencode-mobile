package dev.opencode.designsystem.components.actions

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.semantics.Role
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
import dev.opencode.designsystem.draw.DSPress
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.LocalDSGlassPlace
import dev.opencode.designsystem.draw.LocalDSOverPage
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsFocusRing
import dev.opencode.designsystem.draw.dsPressMotion
import dev.opencode.designsystem.draw.filledOverPage
import dev.opencode.designsystem.draw.focusRingRoom
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.forDanger
import dev.opencode.designsystem.draw.here
import dev.opencode.designsystem.draw.loads
import dev.opencode.designsystem.draw.onPicture
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.spec.DSElevation
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.spec.DSPressStyle
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

enum class DSIconButtonEmphasis { primary, secondary, tertiary, danger }

enum class DSIconButtonSize { regular, compact, mini, match, large }

enum class DSIconButtonLabel { hidden, below }

/**
 * A button that shows an icon, `solid` with [glyphFill] when the glyph can be. [accessibilityLabel] says what it does, and with
 * [label] `below` it is also drawn under the shape. The two are then one button, no wider than its place. A `match` one is as tall as a
 * regular `DSButton`, to stand beside it. [badge] is a `DSBadge` on the end corner at [badgePlace].
 */
@Composable
fun DSIconButton(
    glyph: DSGlyph,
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
) {
    val leading = LocalDSLeadingLook.current
    if (leading != null && label == DSIconButtonLabel.hidden && !loading && glyphFill == DSIconFill.outline) {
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
    val glyphSize = size.glyph()
    if (label == DSIconButtonLabel.below) {
        val style = DSTheme.component("iconButton", look.here())
        LabelledIconButton(
            style = style,
            label = accessibilityLabel,
            onClick = onClick,
            fill = style.labelledIconButtonFill(emphasis),
            borderInside = badge != null,
            side = style.side(size, labelled = true),
            press = rememberDSPress(enabled = enabled, loading = loading),
            modifier = modifier,
        ) { fill, side ->
            IconButtonMark(glyph, glyphSize, loading, glyphFill)
            badge?.let { ButtonBadge(fill, style.radius("radius"), side, glyphSize, badgePlace, badge = it) }
        }
        return
    }
    SizedIconButton(
        glyph,
        glyphSize,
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
    )
}

/** A [DSIconButton] whose glyph has a size of its own, as in a Top Bar with `actionGlyph`, and maybe its shape too, [side] wide. */
@Composable
internal fun SizedIconButton(
    glyph: DSGlyph,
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
) {
    val style = DSTheme.component("iconButton", look.here())
    val spot = LocalDSBarSpot.current
    val side = side ?: style.side(size).atMost(spot?.most ?: LocalDSTileEnd.current)
    val fill = style.iconButtonFill(emphasis).inField(emphasis == DSIconButtonEmphasis.primary && style.option("primaryColor") == "primary")
    val hangs = LocalDSRowEnd.current && (emphasis == DSIconButtonEmphasis.tertiary || emphasis == DSIconButtonEmphasis.danger)

    IconButtonFrame(
        accessibilityLabel = accessibilityLabel,
        onClick = onClick,
        fill = if (badge == null) fill else fill.copy(borderWidth = 0.dp),
        shape = style.shape("radius"),
        side = side,
        elevation = style.elevation("elevation"),
        press = rememberDSPress(enabled = enabled, loading = loading),
        modifier =
            (
                if (hangs) {
                    modifier.outset(
                        end = (side - glyphSize) / 2,
                    )
                } else {
                    modifier
                }
            ).then(GlyphRoom((side - glyphSize) / 2, fill.isBare)),
        insetFocus = spot?.isField == true,
    ) {
        IconButtonMark(glyph, glyphSize, loading, glyphFill)
        badge?.let { ButtonBadge(fill, style.radius("radius"), side, glyphSize, badgePlace, badge = it) }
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

@Composable
private fun DSIconButtonSize.glyph(): Dp =
    when (this) {
        DSIconButtonSize.regular, DSIconButtonSize.match -> DSTheme.size.iconMd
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

/** The glyph, or the spinner while [loading]. */
@Composable
private fun IconButtonMark(
    glyph: DSGlyph,
    glyphSize: Dp,
    loading: Boolean,
    glyphFill: DSIconFill,
) = if (loading) {
    SizedSpinner(glyphSize)
} else {
    DSGlyphMark(glyph, glyphSize, solid = glyphFill == DSIconFill.solid)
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
            if (word == "outline") inked.outlinedIn(option("outlineColor")) else inked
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
        DSIconButtonEmphasis.danger -> dsFill("ghost").forDanger()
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
    borderInside: Boolean,
    side: Dp,
    press: DSPress,
    modifier: Modifier,
    mark: @Composable BoxScope.(fill: DSFill, side: Dp) -> Unit,
) {
    val shape = style.shape("radius")
    val elevation = style.elevation("elevation")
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
                .clickable(
                    interactionSource = press.interactions,
                    indication = press.touch,
                    enabled = press.enabled && !press.busy,
                    role = Role.Button,
                    onClick = { if (!press.loading) onClick() },
                ).then(if (together) motion else Modifier)
                .dsDisabled(!press.enabled),
        verticalArrangement = Arrangement.spacedBy(style.space("labelGap")),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        DSContainer(
            fill = if (borderInside) fill.copy(borderWidth = 0.dp) else fill,
            shape = shape,
            modifier = (if (together) Modifier else motion).dsFocusRing(press.focused, shape),
            elevation = elevation,
            press = press,
        ) { Box(Modifier.size(side), contentAlignment = Alignment.Center) { mark(fill, side) } }
        DSLabel(
            text = label,
            type = style.text("labelText"),
            modifier = Modifier.clearAndSetSemantics {},
            color = style.iconButtonLabelColor(),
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
    ) {
        Box(Modifier.size(side), contentAlignment = Alignment.Center) { content() }
    }
}
