package dev.opencode.designsystem.playground.foundations

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import java.util.Locale

/** `#RRGGBB`, with the opacity after it as in a style file when the colour is see-through. */
internal fun hexOf(color: Color): String {
    val argb = color.toArgb()
    val hex = String.format(Locale.ROOT, "#%06X", argb and 0xFFFFFF)
    val alpha = argb ushr 24
    return if (alpha == 0xFF) hex else hex + String.format(Locale.ROOT, "%02X", alpha)
}

/** The WCAG contrast of [color] on [background], as "4.6 : 1". Cut off, not rounded up: 4.49 does not reach 4.5. */
internal fun contrastText(
    color: Color,
    background: Color,
): String {
    val drawn = color.compositeOver(background).luminance()
    val behind = background.luminance()
    val ratio = (maxOf(drawn, behind) + 0.05) / (minOf(drawn, behind) + 0.05)
    return String.format(Locale.ROOT, "%.1f : 1", (ratio * 10 + 1e-6).toInt() / 10.0)
}
