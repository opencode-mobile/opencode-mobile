package dev.opencode.mobile.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Resolve a named semantic token from the current theme at composition time.
 * Tokens match the OpenCode desktop theme schema (e.g. "text-strong", "surface-base").
 */
@Composable
fun openCodeColor(token: String): Color {
    val isDark = LocalOpenCodeDarkTheme.current
    val hex = if (isDark) ThemeManager.resolvedDark[token] else ThemeManager.resolvedLight[token]
    return ThemeResolver.parseHexColor(hex)
}

/**
 * Resolve a named semantic token for a specific mode without composition.
 */
fun openCodeColor(
    token: String,
    isDark: Boolean,
): Color {
    val hex = if (isDark) ThemeManager.resolvedDark[token] else ThemeManager.resolvedLight[token]
    return ThemeResolver.parseHexColor(hex)
}

// --- Letter badge colors (no desktop equivalent, hardcoded component tokens) ---

internal val LightListItemLetterRedFill = Color(0xFFFADBD5)
internal val LightListItemLetterRedTint = Color(0xFFA12A2A)
internal val DarkListItemLetterRedFill = Color(0xFF4D2222)
internal val DarkListItemLetterRedTint = Color(0xFFFF9B9B)

internal val LightListItemLetterAmberFill = Color(0xFFFBE5CC)
internal val LightListItemLetterAmberTint = Color(0xFF9A5200)
internal val DarkListItemLetterAmberFill = Color(0xFF4D3218)
internal val DarkListItemLetterAmberTint = Color(0xFFFFB35C)

internal val LightListItemLetterLimeFill = Color(0xFFEBF3C4)
internal val LightListItemLetterLimeTint = Color(0xFF5A6E00)
internal val DarkListItemLetterLimeFill = Color(0xFF3A4219)
internal val DarkListItemLetterLimeTint = Color(0xFFD8F07A)

internal val LightListItemLetterGreenFill = Color(0xFFD3F0DC)
internal val LightListItemLetterGreenTint = Color(0xFF1E7A3C)
internal val DarkListItemLetterGreenFill = Color(0xFF1D4029)
internal val DarkListItemLetterGreenTint = Color(0xFF8FE3A6)

internal val LightListItemLetterCyanFill = Color(0xFFCDEEF4)
internal val LightListItemLetterCyanTint = Color(0xFF0E6E80)
internal val DarkListItemLetterCyanFill = Color(0xFF173C45)
internal val DarkListItemLetterCyanTint = Color(0xFF8ADCEB)

internal val LightListItemLetterBlueFill = Color(0xFFD6E2FB)
internal val LightListItemLetterBlueTint = Color(0xFF2F55B0)
internal val DarkListItemLetterBlueFill = Color(0xFF1C2D52)
internal val DarkListItemLetterBlueTint = Color(0xFF9EC0FF)

internal val LightListItemLetterVioletFill = Color(0xFFE6DCF7)
internal val LightListItemLetterVioletTint = Color(0xFF6B3FB5)
internal val DarkListItemLetterVioletFill = Color(0xFF36275A)
internal val DarkListItemLetterVioletTint = Color(0xFFD2BCF5)

internal val LightListItemLetterRoseFill = Color(0xFFF2D2EC)
internal val LightListItemLetterRoseTint = Color(0xFFA3306A)
internal val DarkListItemLetterRoseFill = Color(0xFF4D2240)
internal val DarkListItemLetterRoseTint = Color(0xFFFFA8D0)
