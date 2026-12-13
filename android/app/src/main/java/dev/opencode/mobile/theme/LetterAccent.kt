package dev.opencode.mobile.theme

import androidx.compose.ui.graphics.Color

/**
 * Returns [fill, tint] for the badge in the current theme: dark mode pairs a saturated dark fill
 * with a light glyph, light mode a light fill with a dark glyph.
 */
fun LetterAccent.badgeColors(useDarkTheme: Boolean): Pair<Color, Color> =
    if (useDarkTheme) darkBadgeColors() else lightBadgeColors()

private fun LetterAccent.darkBadgeColors(): Pair<Color, Color> =
    when (this) {
        LetterAccent.Red -> DarkListItemLetterRedFill to DarkListItemLetterRedTint
        LetterAccent.Amber -> DarkListItemLetterAmberFill to DarkListItemLetterAmberTint
        LetterAccent.Lime -> DarkListItemLetterLimeFill to DarkListItemLetterLimeTint
        LetterAccent.Green -> DarkListItemLetterGreenFill to DarkListItemLetterGreenTint
        LetterAccent.Cyan -> DarkListItemLetterCyanFill to DarkListItemLetterCyanTint
        LetterAccent.Blue -> DarkListItemLetterBlueFill to DarkListItemLetterBlueTint
        LetterAccent.Violet -> DarkListItemLetterVioletFill to DarkListItemLetterVioletTint
        LetterAccent.Rose -> DarkListItemLetterRoseFill to DarkListItemLetterRoseTint
    }

private fun LetterAccent.lightBadgeColors(): Pair<Color, Color> =
    when (this) {
        LetterAccent.Red -> LightListItemLetterRedFill to LightListItemLetterRedTint
        LetterAccent.Amber -> LightListItemLetterAmberFill to LightListItemLetterAmberTint
        LetterAccent.Lime -> LightListItemLetterLimeFill to LightListItemLetterLimeTint
        LetterAccent.Green -> LightListItemLetterGreenFill to LightListItemLetterGreenTint
        LetterAccent.Cyan -> LightListItemLetterCyanFill to LightListItemLetterCyanTint
        LetterAccent.Blue -> LightListItemLetterBlueFill to LightListItemLetterBlueTint
        LetterAccent.Violet -> LightListItemLetterVioletFill to LightListItemLetterVioletTint
        LetterAccent.Rose -> LightListItemLetterRoseFill to LightListItemLetterRoseTint
    }
