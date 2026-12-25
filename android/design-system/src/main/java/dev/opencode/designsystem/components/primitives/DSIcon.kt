package dev.opencode.designsystem.components.primitives

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor

enum class DSIconSize { small, medium, large }

enum class DSIconTone { default, muted, accent, danger, inverse }

/** One glyph. Without an [accessibilityLabel] it is decoration and screen readers skip it. */
@Composable
fun DSIcon(
    glyph: DSGlyph,
    modifier: Modifier = Modifier,
    size: DSIconSize = DSIconSize.medium,
    tone: DSIconTone = DSIconTone.default,
    enabled: Boolean = true,
    accessibilityLabel: String? = null,
) {
    val colors = DSTheme.colors
    DSGlyphMark(
        glyph = glyph,
        size =
            when (size) {
                DSIconSize.small -> DSTheme.size.iconSm
                DSIconSize.medium -> DSTheme.size.iconMd
                DSIconSize.large -> DSTheme.size.iconLg
            },
        modifier = modifier.dsDisabled(!enabled),
        color =
            when (tone) {
                DSIconTone.default -> LocalDSContentColor.current
                DSIconTone.muted -> colors.textMuted
                DSIconTone.accent -> colors.accentText
                DSIconTone.danger -> colors.danger
                DSIconTone.inverse -> colors.textInverse
            },
        accessibilityLabel = accessibilityLabel,
    )
}
