package dev.opencode.mobile.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.sp

/**
 * Every style takes its paragraph direction from the text's first letter, not the app's layout:
 * an English session title or path in a right-to-left app keeps its punctuation at the end, and
 * an Arabic message in a left-to-right app reads right to left. iOS text does this on its own.
 */
val Typography =
    Typography(
        displaySmall =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Medium,
                fontSize = 28.sp,
                lineHeight = 34.sp,
                letterSpacing = (-0.16).sp,
            ),
        titleLarge =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Medium,
                fontSize = 20.sp,
                lineHeight = 28.sp,
                letterSpacing = (-0.16).sp,
            ),
        titleMedium =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Medium,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                letterSpacing = 0.sp,
            ),
        bodyLarge =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Normal,
                fontSize = 16.sp,
                // ~1.6× size: agent prose reads less dense than Material's 24sp default.
                lineHeight = 26.sp,
                letterSpacing = 0.sp,
            ),
        bodyMedium =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Normal,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.sp,
            ),
        bodySmall =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Normal,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                letterSpacing = 0.sp,
            ),
        labelLarge =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                letterSpacing = 0.sp,
            ),
        labelSmall =
            TextStyle(
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.Normal,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.sp,
            ),
    ).withContentDirection()

val CodeTextStyle =
    TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
        // Code with no letters (numbers, symbols) still reads left to right.
        textDirection = TextDirection.ContentOrLtr,
    )

private fun Typography.withContentDirection(): Typography {
    fun TextStyle.byContent() = copy(textDirection = TextDirection.Content)
    return Typography(
        displayLarge = displayLarge.byContent(),
        displayMedium = displayMedium.byContent(),
        displaySmall = displaySmall.byContent(),
        headlineLarge = headlineLarge.byContent(),
        headlineMedium = headlineMedium.byContent(),
        headlineSmall = headlineSmall.byContent(),
        titleLarge = titleLarge.byContent(),
        titleMedium = titleMedium.byContent(),
        titleSmall = titleSmall.byContent(),
        bodyLarge = bodyLarge.byContent(),
        bodyMedium = bodyMedium.byContent(),
        bodySmall = bodySmall.byContent(),
        labelLarge = labelLarge.byContent(),
        labelMedium = labelMedium.byContent(),
        labelSmall = labelSmall.byContent(),
    )
}
