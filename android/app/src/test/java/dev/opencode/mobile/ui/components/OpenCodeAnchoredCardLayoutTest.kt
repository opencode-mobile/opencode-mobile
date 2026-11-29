package dev.opencode.mobile.ui.components

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.LayoutDirection
import dev.opencode.mobile.theme.OpenCodeLargeShape
import dev.opencode.mobile.theme.OpenCodeRadius
import dev.opencode.mobile.ui.sessionchat.view.SessionChatCornerSlotsLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class OpenCodeAnchoredCardLayoutTest {
    private val pill = IntRect(left = 42, top = 300, right = 330, bottom = 394)

    private fun offset(
        anchor: IntRect,
        layoutDirection: LayoutDirection,
    ) = OpenCodeAnchoredCardLayout.cardOffset(anchor, gap = 21, cardWidth = 840, windowWidth = 1080, layoutDirection = layoutDirection)

    @Test
    fun card_linesUpWithThePillsLeadingEdge_gapBelow() {
        assertEquals(
            IntOffset(42, 394 + 21),
            offset(pill, LayoutDirection.Ltr),
        )
    }

    @Test
    fun rightToLeft_cardLinesUpWithThePillsRightEdge() {
        val rtlPill = IntRect(left = 750, top = 300, right = 1038, bottom = 394)
        assertEquals(
            IntOffset(1038 - 840, 394 + 21),
            offset(rtlPill, LayoutDirection.Rtl),
        )
        // Never off the left edge.
        assertEquals(
            IntOffset(0, 394 + 21),
            offset(pill, LayoutDirection.Rtl),
        )
    }

    @Test
    fun rightToLeft_widthIsWhatFitsLeftOfThePillsRightEdge() {
        fun width(
            right: Int,
            preferred: Int,
        ) = OpenCodeAnchoredCardLayout.cardWidth(
            anchorLeft = right - 288,
            anchorRight = right,
            windowWidth = 1080,
            preferredWidth = preferred,
            edgeInset = 42,
            layoutDirection = LayoutDirection.Rtl,
        )
        assertEquals(840, width(right = 1038, preferred = 840))
        assertEquals(1038 - 42, width(right = 1038, preferred = 2000))
        assertEquals(680 - 42, width(right = 680, preferred = 2000))
        assertEquals(0, width(right = 20, preferred = 840))
    }

    @Test
    fun gap_matchesTheGapBetweenCornerPills() {
        assertEquals(SessionChatCornerSlotsLayout.Spacing, OpenCodeAnchoredCardLayout.Gap)
    }

    private fun ltrWidth(
        anchorLeft: Int,
        preferred: Int,
    ) = OpenCodeAnchoredCardLayout.cardWidth(
        anchorLeft = anchorLeft,
        anchorRight = anchorLeft + 288,
        windowWidth = 1080,
        preferredWidth = preferred,
        edgeInset = 42,
        layoutDirection = LayoutDirection.Ltr,
    )

    @Test
    fun width_isPreferredWhenItFits_elseKeepsTheEdgeInset() {
        assertEquals(840, ltrWidth(anchorLeft = 42, preferred = 840))
        assertEquals(1080 - 2 * 42, ltrWidth(anchorLeft = 42, preferred = 2000))
        // A pill further in (after todos) keeps the same screen-edge inset.
        assertEquals(1080 - 400 - 42, ltrWidth(anchorLeft = 400, preferred = 2000))
        assertEquals(0, ltrWidth(anchorLeft = 1060, preferred = 840))
    }

    @Test
    fun edgeInset_matchesTheCornerSlotInset() {
        assertEquals(SessionChatCornerSlotsLayout.HorizontalPadding, OpenCodeAnchoredCardLayout.EdgeInset)
    }

    @Test
    fun shape_isTheLargeTokenMatchingThePillCapsule() {
        assertSame(OpenCodeLargeShape, OpenCodeAnchoredCardLayout.Shape)
        assertEquals(FloatingPillMinHeight / 2, OpenCodeRadius.large)
    }
}
