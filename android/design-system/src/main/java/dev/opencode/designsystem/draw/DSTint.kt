package dev.opencode.designsystem.draw

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import dev.opencode.designsystem.spec.DSColors

/** Something that has to be seen on a tint: words of the colour [ink], or with [least] at 3 a mark. */
internal class DSOnTint(
    val ink: Color,
    val least: Float = 4.5f,
)

/**
 * The ground that a [tint] from a picture makes: "A tint from a picture" in the spec's README. As much of it over the page's colour as
 * lets all of [on] be read, in steps of a tenth. What is [shaded] stands on the shade of that ground too, over any picture.
 */
internal fun DSColors.tinted(
    tint: Color,
    on: List<DSOnTint>,
    shaded: List<DSOnTint> = emptyList(),
): Color {
    val page = bg.compositeOver(Color.White)
    val grounds = (TENTHS downTo 1).map { tint.copy(alpha = it / TENTHS.toFloat()).compositeOver(page) }
    return grounds.firstOrNull { ground ->
        on.all { it.readsOn(ground) } &&
            listOf(Color.White, Color.Black).all { behind -> shaded.all { it.readsOn(ground.shade().compositeOver(behind)) } }
    } ?: page
}

private fun DSOnTint.readsOn(ground: Color): Boolean = contrast(ink.compositeOver(ground), ground) >= least

/** How far apart two opaque colours are, from 1 to 21. */
internal fun contrast(
    one: Color,
    other: Color,
): Float {
    val (dark, light) = listOf(one.luminance(), other.luminance()).sorted()
    return (light + LEAST_LIGHT) / (dark + LEAST_LIGHT)
}

/**
 * `primary` as the colour of words, a glyph or a line, where it reaches [least] on all of [grounds], which are opaque, and else
 * `accentText`: "Contrast" in the spec's README. It is a fill first, and can be too light to be read.
 */
internal fun DSColors.primaryInk(
    grounds: List<Color>,
    least: Float = WORDS,
): Color = if (grounds.all { contrast(primary.compositeOver(it), it) >= least }) primary else accentText

/** Every ground that a part without one of its own may stand on. */
internal fun DSColors.pageGrounds(): List<Color> = listOf(bg, bgSubtle, bgDeep, surface, surfaceRaised, surfaceSunken).map(::ground)

/** These grounds with a neutral fill laid over each. */
internal fun List<Color>.withNeutral(colors: DSColors): List<Color> = map { colors.surfaceSunken.compositeOver(it) }

internal const val WORDS = 4.5f
internal const val GLYPHS = 3f

private const val TENTHS = 10
private const val LEAST_LIGHT = 0.05f
