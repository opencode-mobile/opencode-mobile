package dev.opencode.designsystem.playground.tool

import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

// Where the bubble with the playground's controls lies, and its panel. All in units of the interface.

/** Where a person left the bubble: at the end of the lines or their start, and its middle as a [share] of the window's height. */
internal data class BubblePlace(
    val atEnd: Boolean = true,
    val share: Float = 2f / 3,
) {
    companion object {
        val Saver = listSaver<BubblePlace, Any>({ listOf(it.atEnd, it.share) }) { BubblePlace(it[0] as Boolean, it[1] as Float) }
    }
}

/** A window and what the system keeps at each of its edges, the keyboard among it. */
internal data class BubbleRoom(
    val width: Float,
    val height: Float,
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 0f,
    val bottom: Float = 0f,
) {
    private val highest = top + BUBBLE_EDGE
    private val lowest = height - bottom - BUBBLE_EDGE

    private fun held(y: Float) = y.coerceIn(highest + HALF, maxOf(highest + HALF, lowest - HALF))

    /** The middle of the bubble at rest. */
    fun rest(
        place: BubblePlace,
        rtl: Boolean,
    ): Offset {
        val x = if (place.atEnd != rtl) width - right - BUBBLE_SIDE - HALF else left + BUBBLE_SIDE + HALF
        return Offset(x, held(place.share * height))
    }

    /** What to remember of a bubble that was let go with its middle at [centre]. */
    fun dropped(
        centre: Offset,
        rtl: Boolean,
    ): BubblePlace {
        val middle = (left + width - right) / 2
        val atEnd = centre.x == middle || (centre.x > middle) != rtl
        return BubblePlace(atEnd, held(centre.y) / height)
    }

    /** How wide the panel is. */
    val panelWidth: Float = minOf(PANEL_WIDTH, width - left - right - BUBBLE_SIDE * 2).coerceAtLeast(0f)

    /**
     * Where a panel goes that wants to be [tall], from a bubble at rest at [centre]: above it, below it or beside it, the first that has
     * room for all of it. Beside it the panel may scroll too. With no room anywhere it scrolls above or below, where there is more.
     */
    fun panel(
        centre: Offset,
        tall: Float,
    ): Rect {
        val above = centre.y - HALF - BUBBLE_GAP - highest
        val below = lowest - (centre.y + HALF + BUBBLE_GAP)
        val onRight = centre.x > (left + width - right) / 2
        val beside = if (onRight) centre.x - left else width - right - centre.x
        val x = if (onRight) centre.x + HALF - panelWidth else centre.x - HALF

        fun over(high: Float) = box(x, centre.y - HALF - BUBBLE_GAP - high, high)

        fun under(high: Float) = box(x, centre.y + HALF + BUBBLE_GAP, high)
        return when {
            tall <= above -> over(tall)
            tall <= below -> under(tall)
            beside - HALF - BUBBLE_GAP - BUBBLE_SIDE >= panelWidth -> {
                val high = minOf(tall, lowest - highest)
                val inward = if (onRight) centre.x - HALF - BUBBLE_GAP - panelWidth else centre.x + HALF + BUBBLE_GAP
                box(inward, (centre.y - high / 2).coerceIn(highest, lowest - high), high)
            }
            above >= below -> over(above.coerceAtLeast(0f))
            else -> under(below.coerceAtLeast(0f))
        }
    }

    private fun box(
        x: Float,
        y: Float,
        high: Float,
    ) = Rect(x, y, x + panelWidth, y + high)
}

internal const val BUBBLE = 48f
private const val HALF = BUBBLE / 2

/** Clear of the sides, of the top and the bottom, and of the panel. */
private const val BUBBLE_SIDE = 16f
private const val BUBBLE_EDGE = 8f
private const val BUBBLE_GAP = 8f
private const val PANEL_WIDTH = 320f
