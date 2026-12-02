package dev.opencode.mobile.ui.scroll

import org.junit.Assert.assertEquals
import org.junit.Test

class MessageListGrowthHoldTest {
    private val hold = MessageListGrowthHold

    /** Holding with the question (above the streaming reply) as the reference at 900 px. */
    private fun pinned() =
        hold.step(MessageListGrowthHold.State(), listOf("reply" to 700, "question" to 900), isHolding = true).state

    @Test
    fun firstHoldingFrame_pinsTheHighestRow() {
        val step = hold.step(MessageListGrowthHold.State(), listOf("reply" to 700, "question" to 900), isHolding = true)
        assertEquals(MessageListGrowthHold.State(referenceKey = "question", referenceTop = 900), step.state)
        assertEquals(0, step.drawShift)
        assertEquals(0, step.requestScroll)
    }

    @Test
    fun growthBelow_drawsShiftedAndRequestsTheScrollOnce() {
        val grown = hold.step(pinned(), listOf("reply" to 748, "question" to 948), isHolding = true)
        assertEquals(48, grown.drawShift)
        assertEquals(48, grown.requestScroll)
        // Next frame before the scroll lands: still shifted, nothing new requested.
        val waiting = hold.step(grown.state, listOf("reply" to 748, "question" to 948), isHolding = true)
        assertEquals(48, waiting.drawShift)
        assertEquals(0, waiting.requestScroll)
    }

    @Test
    fun afterTheScrollLands_noShift() {
        val grown = hold.step(pinned(), listOf("reply" to 748, "question" to 948), isHolding = true)
        val landed = hold.scrollLanded(grown.state, requested = 48, consumed = 48)
        val next = hold.step(landed, listOf("reply" to 700, "question" to 900), isHolding = true)
        assertEquals(0, next.drawShift)
        assertEquals(0, next.requestScroll)
    }

    @Test
    fun moreGrowthWhileAScrollIsInFlight_requestsOnlyTheDifference() {
        val grown = hold.step(pinned(), listOf("reply" to 748, "question" to 948), isHolding = true)
        val more = hold.step(grown.state, listOf("reply" to 780, "question" to 980), isHolding = true)
        assertEquals(80, more.drawShift)
        assertEquals(32, more.requestScroll)
    }

    @Test
    fun replyFillingTheScreen_isItsOwnReference() {
        val start = hold.step(MessageListGrowthHold.State(), listOf("reply" to 2400), isHolding = true).state
        val grown = hold.step(start, listOf("reply" to 2448), isHolding = true)
        assertEquals(48, grown.drawShift)
        assertEquals(48, grown.requestScroll)
    }

    @Test
    fun notHolding_dropsTheReference() {
        val step = hold.step(pinned(), listOf("reply" to 748, "question" to 948), isHolding = false)
        assertEquals(MessageListGrowthHold.State(), step.state)
        assertEquals(0, step.drawShift)
        assertEquals(0, step.requestScroll)
    }

    @Test
    fun referenceGone_pinsTheNewHighestRow() {
        val step = hold.step(pinned(), listOf("reply" to 700, "other" to 1100), isHolding = true)
        assertEquals(MessageListGrowthHold.State(referenceKey = "other", referenceTop = 1100), step.state)
        assertEquals(0, step.drawShift)
    }

    @Test
    fun shortScrollAtTheEnd_keepsWhatCouldNotBeScrolled() {
        val grown = hold.step(pinned(), listOf("reply" to 748, "question" to 948), isHolding = true)
        val landed = hold.scrollLanded(grown.state, requested = 48, consumed = 20)
        assertEquals(928, landed.referenceTop)
        val next = hold.step(landed, listOf("reply" to 728, "question" to 928), isHolding = true)
        assertEquals(0, next.drawShift)
        assertEquals(0, next.requestScroll)
    }

    @Test
    fun restoreTarget_keepsTheOffsetFromTheRowTop() {
        // Captured 300 px into a 1000 px reply; it has grown to 1080 px since.
        val anchor = MessageListVisibleAnchor(messageId = "reply", scrollOffset = 300, itemSize = 1000)
        val target =
            MessageListVisibleAnchorScroll.restoreTarget(
                anchor = anchor,
                messageIdsChronological = listOf("question", "reply"),
                currentItemSize = 1080,
            )
        assertEquals(380, target?.scrollOffset)
    }

    @Test
    fun restoreTarget_unmeasuredRow_keepsTheCapturedOffset() {
        val anchor = MessageListVisibleAnchor(messageId = "reply", scrollOffset = 300, itemSize = 1000)
        val target =
            MessageListVisibleAnchorScroll.restoreTarget(
                anchor = anchor,
                messageIdsChronological = listOf("question", "reply"),
                currentItemSize = null,
            )
        assertEquals(300, target?.scrollOffset)
    }
}
