package dev.opencode.mobile.ui.components

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection

/**
 * Where the top-bar overflow menu's left edge goes: inset from the bar's end edge, where the
 * overflow button sits. That is the right edge left to right and the left edge right to left.
 * Kept on screen.
 */
internal fun topBarOverflowMenuX(
    barLeft: Int,
    barRight: Int,
    popupWidth: Int,
    endInset: Int,
    windowWidth: Int,
    layoutDirection: LayoutDirection,
): Int {
    val x =
        if (layoutDirection == LayoutDirection.Rtl) {
            barLeft + endInset
        } else {
            barRight - popupWidth - endInset
        }
    return x.coerceIn(0, (windowWidth - popupWidth).coerceAtLeast(0))
}

/**
 * Where a context menu opened by a secondary click goes, in window coordinates. [pointer] is
 * the physical click position inside [anchorBounds]. The menu's start corner sits at the
 * pointer: its top-left left to right, its top-right right to left, so it opens toward the
 * end. Kept inside the window.
 */
internal fun contextMenuPosition(
    anchorBounds: IntRect,
    pointer: IntOffset,
    popupSize: IntSize,
    windowSize: IntSize,
    layoutDirection: LayoutDirection,
): IntOffset {
    val pointerX = anchorBounds.left + pointer.x
    val x = if (layoutDirection == LayoutDirection.Rtl) pointerX - popupSize.width else pointerX
    val y = anchorBounds.top + pointer.y
    return IntOffset(
        x = x.coerceIn(0, (windowSize.width - popupSize.width).coerceAtLeast(0)),
        y = y.coerceIn(0, (windowSize.height - popupSize.height).coerceAtLeast(0)),
    )
}
