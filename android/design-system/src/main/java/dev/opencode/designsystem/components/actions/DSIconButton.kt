package dev.opencode.designsystem.components.actions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.components.feedback.DSSpinner
import dev.opencode.designsystem.components.feedback.DSSpinnerSize
import dev.opencode.designsystem.components.primitives.DSIconFill
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSPress
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.dsFocusRing
import dev.opencode.designsystem.draw.dsPressMotion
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

enum class DSIconButtonEmphasis { primary, secondary, tertiary, danger }

enum class DSIconButtonSize { regular, compact }

enum class DSIconButtonLabel { hidden, below }

/**
 * A button that shows an icon, `solid` with [glyphFill] when the glyph can be. [accessibilityLabel] says what it does, and with
 * [label] `below` it is also drawn under the shape. The two are then one button, no wider than its place.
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
) {
    val glyphSize = if (size == DSIconButtonSize.compact) DSTheme.size.iconSm else DSTheme.size.iconMd
    if (label == DSIconButtonLabel.below) {
        val style = DSTheme.component("iconButton", look.here())
        LabelledIconButton(
            style = style,
            label = accessibilityLabel,
            onClick = onClick,
            fill = style.labelledIconButtonFill(emphasis),
            side = style.size(if (size == DSIconButtonSize.compact) "sizeCompact" else "sizeLabelled"),
            press = rememberDSPress(enabled = enabled, loading = loading),
            modifier = modifier,
        ) { IconButtonMark(glyph, glyphSize, size, loading, glyphFill) }
        return
    }
    SizedIconButton(glyph, glyphSize, accessibilityLabel, onClick, modifier, emphasis, size, enabled, loading, glyphFill, look)
}

/** A [DSIconButton] whose glyph has a size of its own, as in a Top Bar with `actionGlyph`. */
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
) {
    val style = DSTheme.component("iconButton", look.here())
    val side = style.size(if (size == DSIconButtonSize.compact) "sizeCompact" else "size")
    val hangs = LocalDSRowEnd.current && (emphasis == DSIconButtonEmphasis.tertiary || emphasis == DSIconButtonEmphasis.danger)

    IconButtonFrame(
        accessibilityLabel = accessibilityLabel,
        onClick = onClick,
        fill = style.iconButtonFill(emphasis),
        shape = style.shape("radius"),
        side = side,
        elevation = style.elevation("elevation"),
        press = rememberDSPress(enabled = enabled, loading = loading),
        modifier = (if (hangs) modifier.outset(end = (side - glyphSize) / 2) else modifier).then(GlyphRoom((side - glyphSize) / 2)),
    ) { IconButtonMark(glyph, glyphSize, size, loading, glyphFill) }
}

/** The glyph, or the spinner while [loading]. */
@Composable
private fun IconButtonMark(
    glyph: DSGlyph,
    glyphSize: Dp,
    size: DSIconButtonSize,
    loading: Boolean,
    glyphFill: DSIconFill,
) = if (loading) {
    DSSpinner(size = if (size == DSIconButtonSize.compact) DSSpinnerSize.small else DSSpinnerSize.medium)
} else {
    DSGlyphMark(glyph, glyphSize, solid = glyphFill == DSIconFill.solid)
}

@Composable
internal fun DSComponentStyle.iconButtonFill(emphasis: DSIconButtonEmphasis): DSFill =
    when (emphasis) {
        DSIconButtonEmphasis.primary -> dsFill("solid", DSTone.of(option("primaryColor")), stroke("stroke"))
        DSIconButtonEmphasis.secondary -> {
            val fill = dsFill(option("secondaryFill"), DSTone.neutral, stroke("stroke"))
            if (option("secondaryColor") == "accent") fill.copy(content = DSTheme.colors.accentText) else fill
        }
        DSIconButtonEmphasis.tertiary -> {
            val content = if (LocalDSOnBar.current) DSTheme.colors.text else color("tertiaryColor")
            dsFill("ghost").copy(content = content)
        }
        DSIconButtonEmphasis.danger -> dsFill("ghost").forDanger()
    }.onPicture(stroke("stroke"))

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
    side: Dp,
    press: DSPress,
    modifier: Modifier,
    mark: @Composable () -> Unit,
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
                    indication = null,
                    enabled = press.enabled && !press.busy,
                    role = Role.Button,
                    onClick = { if (!press.loading) onClick() },
                ).then(if (together) motion else Modifier)
                .dsDisabled(!press.enabled),
        verticalArrangement = Arrangement.spacedBy(style.space("labelGap")),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        DSContainer(
            fill = fill,
            shape = shape,
            modifier = (if (together) Modifier else motion).dsFocusRing(press.focused, shape),
            elevation = elevation,
            press = press,
        ) { Box(Modifier.size(side), contentAlignment = Alignment.Center) { mark() } }
        DSLabel(
            text = label,
            type = style.text("labelText"),
            modifier = Modifier.clearAndSetSemantics {},
            color = style.iconButtonLabelColor(),
            align = TextAlign.Center,
        )
    }
}

/** Tells a Split Row how much [room] there is between a button's edge and its glyph. */
internal data class GlyphRoom(
    val room: Dp,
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
    content: @Composable () -> Unit,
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
