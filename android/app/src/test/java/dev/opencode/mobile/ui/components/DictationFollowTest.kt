package dev.opencode.mobile.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DictationFollowTest {
    private val follow = DictationFollow(slop = 8f)

    private fun layout(
        contentHeight: Int,
        liveEnd: Int = contentHeight,
    ) = DictationFollow.Layout(maxOffset = contentHeight - 200, viewportHeight = 200, liveEnd = liveEnd.toFloat())

    @Test
    fun growingText_scrollsToTheNewestWords() {
        assertFalse(follow.update(0, layout(200)))
        assertTrue(follow.update(0, layout(300)))
        assertFalse(follow.update(60, layout(300)))
        assertTrue(follow.update(60, layout(400)))
        assertTrue(follow.isFollowing)
    }

    @Test
    fun scrollingBack_stopsFollowingUntilTheUserReturns() {
        follow.update(100, layout(300))
        follow.update(60, layout(300))
        assertFalse(follow.isFollowing)
        assertFalse(follow.update(60, layout(400)))

        follow.update(196, layout(400))
        assertTrue(follow.isFollowing)
        assertTrue(follow.update(196, layout(430)))
    }

    @Test
    fun rerecordingInTheMiddle_followsThatTake() {
        assertTrue(follow.update(400, layout(600, liveEnd = 300)))
        assertFalse(follow.update(100, layout(600, liveEnd = 300)))
        follow.update(180, layout(600, liveEnd = 300))
        assertFalse(follow.isFollowing)
    }
}
