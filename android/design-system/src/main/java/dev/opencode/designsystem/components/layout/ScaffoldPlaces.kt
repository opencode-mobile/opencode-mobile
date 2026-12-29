package dev.opencode.designsystem.components.layout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Where the parts of a Screen Scaffold stand in a window [height] high, in pixels from its top. "The on-screen keyboard" in the
 * spec's reading: what moves between places or starts something new stays, and the [keyboard] covers it. A bar that acts on what is
 * typed [rises] with it, and the page ends there. [outside] is what the scaffold round this one lies over it. [fade] is how far above
 * the bar the page begins to fade out behind it, 0 when it does not. [fadeOver] is the same of a docked bar, where the page is gone at
 * the bar's top edge and may scroll up to it, so it does not count as covered.
 */
internal class ScaffoldPlaces(
    private val height: Int,
    head: Int,
    private val foot: Int,
    strip: Int,
    private val outside: Int,
    private val keyboard: Int,
    private val floats: Boolean,
    private val rises: Boolean,
    fade: Int = 0,
    fadeOver: Int = 0,
) {
    private val floor = height - outside

    /** The top of the bar at the bottom, and of that bar where no keyboard is. */
    val bar: Int = (if (rises) height - maxOf(outside, keyboard) else floor) - foot
    val barAtRest: Int = floor - foot

    private val isDocked = foot > 0 && !floats

    /** The first line that the keyboard covers, or what stands on it. */
    val edge: Int = if (rises) bar else height - keyboard
    val hasKeyboard: Boolean = keyboard > 0

    /** Where the page ends, and how high it is. */
    val pageEnd: Int = if (isDocked) minOf(height - keyboard, bar) else height - keyboard
    val page: Int = (pageEnd - head).coerceAtLeast(0)

    /** Where the page begins to fade out, and how high the part is in which it does. */
    val fade: Int = barAtRest - maxOf(fade, fadeOver)
    val fadeHeight: Int = if (fadeOver > 0) fadeOver else height - this.fade

    /** The top of the strip with the gap over it, and what lies over the page from there, or from a bar that has gone up with the keyboard. */
    val strip: Int = barAtRest - strip
    val covered: Int = (pageEnd - if (rises) minOf(this.strip, bar) else minOf(this.strip, barAtRest - fade)).coerceAtLeast(0)

    /** The room that a control in the corner has, with a keyboard or without. */
    val corner: Int = ((if (isDocked) barAtRest else height) - head).coerceAtLeast(0)

    /** How much a control in the corner [high] lies over the page above what [covered] says. */
    fun over(high: Int): Int = (pageEnd - (strip - high) - covered).coerceAtLeast(0)

    /** Whether the keyboard covers all of a part that starts at [top] and does not rise. Such a part is not there. */
    fun hides(top: Int): Boolean = keyboard > 0 && top >= edge

    /** The lower edge of a message, over what stands at the bottom, which starts at [top]. */
    fun message(top: Int): Int = minOf(top, if (rises) minOf(pageEnd, bar) else pageEnd)
}

/** What the bar at the bottom of a scaffold says of itself. It lies over the page also where its glass is drawn solid, so nothing moves with a system setting. */
@Stable
internal class BottomBarKind {
    private var staying by mutableIntStateOf(0)
    private var floating by mutableIntStateOf(0)
    private var fading by mutableIntStateOf(0)
    private var fadingOver by mutableIntStateOf(0)

    /** It leads to places, so that the keyboard covers it. */
    val stays: Boolean get() = staying > 0

    /** It lies over the page and does not end it. */
    val floats: Boolean get() = floating > 0

    /** The page fades out behind it. */
    val fadesBehind: Boolean get() = fading > 0

    /** The page fades out above it, down to its top edge. */
    val fadesOver: Boolean get() = fadingOver > 0

    @Composable
    fun NotePlaces(
        floats: Boolean,
        fadesBehind: Boolean = false,
        fadesOver: Boolean = false,
    ) = DisposableEffect(this, floats, fadesBehind, fadesOver) {
        staying++
        if (floats) floating++
        if (fadesBehind) fading++
        if (fadesOver) fadingOver++
        onDispose {
            staying--
            if (floats) floating--
            if (fadesBehind) fading--
            if (fadesOver) fadingOver--
        }
    }

    /** For a bar that does not lead to places. */
    @Composable
    fun NoteOver(floats: Boolean) =
        DisposableEffect(this, floats) {
            if (floats) floating++
            onDispose { if (floats) floating-- }
        }
}

/** Where a Tab Bar tells the scaffold that it is there, or null anywhere else. */
internal val LocalDSBottomBarKind = staticCompositionLocalOf<BottomBarKind?> { null }
