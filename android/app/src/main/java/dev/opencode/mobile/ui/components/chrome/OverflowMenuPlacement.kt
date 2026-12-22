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

/**
 * The tallest the top-bar overflow menu may be: from its top (under the bar) down to the
 * window's safe bottom, less [margin]. A taller menu scrolls. Never below [minHeight], so a
 * very short window still shows at least one row.
 */
internal fun topBarOverflowMenuMaxHeight(
    barBottom: Int,
    topOffset: Int,
    windowHeight: Int,
    safeBottomInset: Int,
    margin: Int,
    minHeight: Int,
): Int = (windowHeight - safeBottomInset - margin - (barBottom + topOffset)).coerceAtLeast(minHeight)

/**
 * The anchored menu's top-left corner in the window: on [placement]'s side of the anchor when the
 * panel fits there, otherwise on the other side, and kept inside the window's width.
 */
internal fun anchoredOverflowMenuPosition(
    anchorBounds: IntRect,
    popupContentSize: IntSize,
    windowSize: IntSize,
    layoutDirection: LayoutDirection,
    gapPx: Int,
    placement: OpenCodeAnchoredOverflowPlacement,
): IntOffset {
    val leftToRight = layoutDirection == LayoutDirection.Ltr
    val alignsStart = placement != OpenCodeAnchoredOverflowPlacement.BelowEnd
    // Start edges meet on the left in a left-to-right layout; end edges meet on the right.
    val alignsLeft = alignsStart == leftToRight
    val left = if (alignsLeft) anchorBounds.left else anchorBounds.right - popupContentSize.width
    val x = left.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
    val above = anchorBounds.top - gapPx - popupContentSize.height
    val below = anchorBounds.bottom + gapPx
    val fitsAbove = above >= 0
    val fitsBelow = below + popupContentSize.height <= windowSize.height
    val y =
        when (placement) {
            OpenCodeAnchoredOverflowPlacement.Above -> if (fitsAbove) above else below
            OpenCodeAnchoredOverflowPlacement.Below,
            OpenCodeAnchoredOverflowPlacement.BelowEnd,
            -> if (fitsBelow || !fitsAbove) below else above
        }
    return IntOffset(x, y)
}
