package dev.opencode.designsystem.components.actions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.components.feedback.DSSpinner
import dev.opencode.designsystem.components.feedback.DSSpinnerSize
import dev.opencode.designsystem.components.primitives.DSIconFill
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSPress
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.spec.DSElevation
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

enum class DSIconButtonEmphasis { primary, secondary, tertiary, danger }

enum class DSIconButtonSize { regular, compact }

/** A button that shows only an icon, `solid` with [glyphFill] when the glyph can be, so [accessibilityLabel] says what it does. */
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
) {
    val glyphSize = if (size == DSIconButtonSize.compact) DSTheme.size.iconSm else DSTheme.size.iconMd
    SizedIconButton(glyph, glyphSize, accessibilityLabel, onClick, modifier, emphasis, size, enabled, loading, glyphFill)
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
) {
    val style = DSTheme.component("iconButton")
    val stroke = style.stroke("stroke")
    val fill =
        when (emphasis) {
            DSIconButtonEmphasis.primary -> dsFill("solid", DSTone.of(style.option("primaryColor")), stroke)
            DSIconButtonEmphasis.secondary -> dsFill(style.option("secondaryFill"), DSTone.neutral, stroke)
            DSIconButtonEmphasis.tertiary -> dsFill("ghost")
            DSIconButtonEmphasis.danger -> dsFill("ghost").copy(content = DSTheme.colors.danger)
        }
    val compact = size == DSIconButtonSize.compact
    val side = style.size(if (compact) "sizeCompact" else "size")
    val hangs = LocalDSRowEnd.current && (emphasis == DSIconButtonEmphasis.tertiary || emphasis == DSIconButtonEmphasis.danger)

    IconButtonFrame(
        accessibilityLabel = accessibilityLabel,
        onClick = onClick,
        fill = fill,
        shape = style.shape("radius"),
        side = side,
        elevation = style.elevation("elevation"),
        press = rememberDSPress(enabled = enabled, busy = loading),
        modifier = if (hangs) modifier.outset(end = (side - glyphSize) / 2) else modifier,
    ) {
        if (loading) {
            DSSpinner(size = if (compact) DSSpinnerSize.small else DSSpinnerSize.medium)
        } else {
            DSGlyphMark(glyph, glyphSize, solid = glyphFill == DSIconFill.solid)
        }
    }
}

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
