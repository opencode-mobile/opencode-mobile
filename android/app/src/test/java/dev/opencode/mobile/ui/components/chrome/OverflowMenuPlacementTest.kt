package dev.opencode.mobile.ui.components

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class OverflowMenuPlacementTest {
    private fun topBarX(
        layoutDirection: LayoutDirection,
        popupWidth: Int = 600,
        windowWidth: Int = 1080,
    ) = topBarOverflowMenuX(
        barLeft = 0,
        barRight = 1080,
        popupWidth = popupWidth,
        endInset = 12,
        windowWidth = windowWidth,
        layoutDirection = layoutDirection,
    )

    @Test
    fun `top bar menu opens under the overflow button at the bar's end edge`() {
        assertEquals(1080 - 600 - 12, topBarX(LayoutDirection.Ltr))
        assertEquals(12, topBarX(LayoutDirection.Rtl))
    }

    @Test
    fun `top bar menu stays on screen`() {
        assertEquals(0, topBarX(LayoutDirection.Ltr, popupWidth = 1200))
        assertEquals(0, topBarX(LayoutDirection.Rtl, popupWidth = 1200))
        assertEquals(1080 - 1075, topBarX(LayoutDirection.Rtl, popupWidth = 1075))
    }

    private val row = IntRect(left = 40, top = 500, right = 1040, bottom = 640)
    private val window = IntSize(1080, 2400)
    private val menu = IntSize(500, 300)

    @Test
    fun `context menu opens at the physical pointer toward the end`() {
        val pointer = IntOffset(300, 60)
        assertEquals(IntOffset(340, 560), contextMenuPosition(row, pointer, menu, window, LayoutDirection.Ltr))
        // Right to left the menu's top-right corner sits at the pointer, not at the mirrored spot.
        val farRight = IntOffset(900, 60)
        assertEquals(IntOffset(940 - 500, 560), contextMenuPosition(row, farRight, menu, window, LayoutDirection.Rtl))
        // Too close to the left edge to open leftwards: it stays on screen.
        assertEquals(IntOffset(0, 560), contextMenuPosition(row, pointer, menu, window, LayoutDirection.Rtl))
    }

    @Test
    fun `context menu stays inside the window`() {
        val nearEdge = IntOffset(950, 1850)
        assertEquals(
            IntOffset(1080 - 500, 2400 - 300),
            contextMenuPosition(row, nearEdge, menu, window, LayoutDirection.Ltr),
        )
    }

    @Test
    fun `top bar menu fits between the bar and the safe bottom edge`() {
        val maxHeight =
            topBarOverflowMenuMaxHeight(
                barBottom = 300,
                topOffset = 20,
                windowHeight = 1080,
                safeBottomInset = 60,
                margin = 20,
                minHeight = 120,
            )

        assertEquals(1080 - 60 - 20 - 320, maxHeight)
    }

    @Test
    fun `top bar menu keeps one row on a very short window`() {
        val maxHeight =
            topBarOverflowMenuMaxHeight(
                barBottom = 300,
                topOffset = 20,
                windowHeight = 400,
                safeBottomInset = 60,
                margin = 20,
                minHeight = 120,
            )

        assertEquals(120, maxHeight)
    }

    private val moreButton = IntRect(left = 960, top = 500, right = 1040, bottom = 560)

    private fun anchored(
        placement: OpenCodeAnchoredOverflowPlacement,
        anchor: IntRect = moreButton,
        layoutDirection: LayoutDirection = LayoutDirection.Ltr,
    ) = anchoredOverflowMenuPosition(anchor, menu, window, layoutDirection, gapPx = 8, placement = placement)

    @Test
    fun `anchored menu opens above its anchor from the start edge`() {
        val plus = IntRect(left = 40, top = 2000, right = 120, bottom = 2080)
        assertEquals(IntOffset(40, 2000 - 8 - 300), anchored(OpenCodeAnchoredOverflowPlacement.Above, plus))
        assertEquals(IntOffset(0, 2000 - 8 - 300), anchored(OpenCodeAnchoredOverflowPlacement.Above, plus, LayoutDirection.Rtl))
        // No room above: it opens below instead.
        val high = IntRect(left = 40, top = 100, right = 120, bottom = 180)
        assertEquals(IntOffset(40, 188), anchored(OpenCodeAnchoredOverflowPlacement.Above, high))
    }

    @Test
    fun `below end menu hangs from the anchor's end edge`() {
        assertEquals(IntOffset(1040 - 500, 568), anchored(OpenCodeAnchoredOverflowPlacement.BelowEnd))
        // Right to left the end edge is the left one; the panel is then moved back on screen.
        assertEquals(IntOffset(580, 568), anchored(OpenCodeAnchoredOverflowPlacement.BelowEnd, layoutDirection = LayoutDirection.Rtl))
        assertEquals(IntOffset(580, 568), anchored(OpenCodeAnchoredOverflowPlacement.Below))
    }

    @Test
    fun `below menu flips above when it would run off the bottom`() {
        val low = IntRect(left = 960, top = 2200, right = 1040, bottom = 2260)
        assertEquals(IntOffset(540, 2200 - 8 - 300), anchored(OpenCodeAnchoredOverflowPlacement.BelowEnd, low))
    }
}
