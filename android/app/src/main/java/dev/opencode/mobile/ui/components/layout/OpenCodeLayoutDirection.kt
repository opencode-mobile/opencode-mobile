package dev.opencode.mobile.ui.components.layout

import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection

/**
 * A physical horizontal distance (positive is right) measured along the layout instead
 * (positive is toward the end edge).
 *
 * Compose reports touch positions in physical coordinates even in a right-to-left layout,
 * while `offset {}`, alignment and placement mirror. A drag that moves mirrored content
 * goes through this so the content follows the finger in both directions.
 */
fun LayoutDirection.alongLayout(dx: Float): Float = if (this == LayoutDirection.Rtl) -dx else dx

/**
 * Left and Right arrow keys as the layout reads them: in a right-to-left layout Left moves
 * toward the end and Right toward the start, so the keys swap. Other keys pass through.
 */
fun LayoutDirection.arrowAlongLayout(key: Key): Key =
    when {
        this != LayoutDirection.Rtl -> key
        key == Key.DirectionLeft -> Key.DirectionRight
        key == Key.DirectionRight -> Key.DirectionLeft
        else -> key
    }

/**
 * The physical x of a point [fromStart] pixels from the start edge of something [width] wide:
 * the same value left to right, measured from the right edge right to left. Canvas and
 * `drawBehind` draw in physical coordinates, so a drawing that lines up with mirrored layout
 * (a rail through a start-aligned dot, a fill from the start) places its x through this.
 */
fun LayoutDirection.physicalX(
    fromStart: Float,
    width: Float,
): Float = if (this == LayoutDirection.Rtl) width - fromStart else fromStart

/**
 * The physical alignment of the start edge: [TextAlign.Left] left to right, [TextAlign.Right]
 * right to left. For text whose paragraph direction comes from its content
 * (`TextDirection.Content`) but whose alignment should follow the layout, since
 * [TextAlign.Start] resolves against the paragraph, not the layout.
 */
fun LayoutDirection.startTextAlign(): TextAlign = if (this == LayoutDirection.Rtl) TextAlign.Right else TextAlign.Left

/** The physical alignment of the end edge; see [startTextAlign]. */
fun LayoutDirection.endTextAlign(): TextAlign = if (this == LayoutDirection.Rtl) TextAlign.Left else TextAlign.Right

/**
 * Runs [block] mirrored horizontally around the drawing's center in a right-to-left layout, so
 * a drawing laid out start to end (a time series with "now" at the end, an illustration of a
 * left-to-right screen) mirrors with the layout around it. Don't draw text inside: it would
 * read backwards.
 */
inline fun DrawScope.mirroredInRightToLeft(block: DrawScope.() -> Unit) {
    if (layoutDirection == LayoutDirection.Rtl) {
        scale(scaleX = -1f, scaleY = 1f, pivot = center, block = block)
    } else {
        block()
    }
}
