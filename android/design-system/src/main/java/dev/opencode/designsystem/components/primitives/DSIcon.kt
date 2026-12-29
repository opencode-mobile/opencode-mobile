package dev.opencode.designsystem.components.primitives

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.LocalDSTileEnd
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor

enum class DSIconSize { small, medium, large }

enum class DSIconTone { default, muted, accent, success, warning, danger, info, inverse, faint, link }

enum class DSIconFill { outline, solid }

/** One glyph. Only the glyphs the icon set marks can be `solid`; the others stay an outline. Without an [accessibilityLabel] it is decoration and screen readers skip it. */
@Composable
fun DSIcon(
    glyph: DSGlyph,
    modifier: Modifier = Modifier,
    size: DSIconSize = DSIconSize.medium,
    tone: DSIconTone = DSIconTone.default,
    fill: DSIconFill = DSIconFill.outline,
    enabled: Boolean = true,
    accessibilityLabel: String? = null,
) {
    val colors = DSTheme.colors
    val atTileEnd = LocalDSTileEnd.current != null
    DSGlyphMark(
        glyph = glyph,
        size =
            when (if (atTileEnd) DSIconSize.small else size) {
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
                DSIconTone.success -> colors.success
                DSIconTone.warning -> colors.warning
                DSIconTone.danger -> colors.dangerText
                DSIconTone.info -> colors.info
                DSIconTone.inverse -> colors.textInverse
                DSIconTone.faint -> colors.textFaint
                DSIconTone.link -> colors.link
            },
        accessibilityLabel = accessibilityLabel.takeUnless { atTileEnd },
        solid = fill == DSIconFill.solid,
    )
}
