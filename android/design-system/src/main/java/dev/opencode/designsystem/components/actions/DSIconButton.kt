package dev.opencode.designsystem.components.actions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.opencode.designsystem.components.feedback.DSSpinner
import dev.opencode.designsystem.components.feedback.DSSpinnerSize
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.rememberDSPress
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

enum class DSIconButtonEmphasis { primary, secondary, tertiary }

enum class DSIconButtonSize { regular, compact }

/** A button that shows only an icon, so [accessibilityLabel] says what it does. */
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
) {
    val style = DSTheme.component("iconButton")
    val stroke = style.stroke("stroke")
    val fill =
        when (emphasis) {
            DSIconButtonEmphasis.primary -> dsFill("solid", DSTone.of(style.option("primaryColor")), stroke)
            DSIconButtonEmphasis.secondary -> dsFill(style.option("secondaryFill"), DSTone.neutral, stroke)
            DSIconButtonEmphasis.tertiary -> dsFill("ghost")
        }
    val compact = size == DSIconButtonSize.compact

    DSPressable(
        onClick = onClick,
        fill = fill,
        shape = style.shape("radius"),
        modifier = modifier.semantics { contentDescription = accessibilityLabel },
        elevation = style.elevation("elevation"),
        press = rememberDSPress(enabled = enabled, busy = loading),
    ) {
        Box(
            modifier = Modifier.size(style.size(if (compact) "sizeCompact" else "size")),
            contentAlignment = Alignment.Center,
        ) {
            if (loading) {
                DSSpinner(size = if (compact) DSSpinnerSize.small else DSSpinnerSize.medium)
            } else {
                DSGlyphMark(glyph, if (compact) DSTheme.size.iconSm else DSTheme.size.iconMd)
            }
        }
    }
}
