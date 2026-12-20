package dev.opencode.mobile.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Release on a removable swipe: a row that shows as armed (96 dp) always goes, however the finger
 * lifts, and a short drag never does. Before, `SwipeToDismissBox` chose the anchor on release, so a
 * finger that stopped past 96 dp but short of half the row, or a swipe that reached the full row
 * width before lifting, snapped the row back.
 */
class OpenCodeSwipeToRemoveGestureTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var removed = 0
    private var markedRead = 0
    private var cancelled = 0

    /**
     * A Recent row; [withShortAction] makes it an unread one, with Mark as read on a short swipe.
     * [widthDp] narrows the row.
     */
    private fun setRow(
        withShortAction: Boolean = false,
        widthDp: Float? = null,
    ) {
        rule.setContent {
            OpenCodeTheme {
                OpenCodeSwipeToRemove(
                    label = "Hide",
                    onRemove = { removed++ },
                    modifier = if (widthDp != null) Modifier.width(widthDp.dp) else Modifier,
                    shortAction =
                        OpenCodeSwipeShortAction(label = "Mark as read", icon = OpenCodeIcons.Check, onAction = { markedRead++ })
                            .takeIf { withShortAction },
                    onSwipeCancelled = { cancelled++ },
                ) {
                    Box(Modifier.fillMaxWidth().height(56.dp).testTag("row")) { Text("Session") }
                }
            }
        }
    }

    /** Drags [dragDp] toward the start in small steps, then pauses or eases back before lifting. */
    private fun drag(
        dragDp: Float,
        pauseMs: Long = 0,
        backDp: Float = 0f,
        systemCancel: Boolean = false,
    ) {
        val px = with(rule.density) { dragDp.dp.toPx() }
        val backPx = with(rule.density) { backDp.dp.toPx() }
        rule.onNodeWithTag("row").performTouchInput {
            // From near the end edge, so a long drag stays on the row.
            down(centerRight - Offset(with(rule.density) { 8.dp.toPx() }, 0f))
            val steps = 20
            repeat(steps) { moveBy(Offset(-px / steps, 0f)) }
            if (pauseMs > 0) {
                advanceEventTime(pauseMs)
                moveBy(Offset.Zero)
            }
            if (backPx > 0f) moveBy(Offset(backPx, 0f))
            if (systemCancel) cancel() else up()
        }
        rule.waitForIdle()
    }

    @Test
    fun armedDrag_fingerStoppedBeforeLift_removes() {
        setRow()
        drag(150f, pauseMs = 300)
        assertEquals(1, removed)
    }

    @Test
    fun armedDrag_fingerEasedBack_removes() {
        setRow()
        drag(150f, backDp = 3f)
        assertEquals(1, removed)
    }

    @Test
    fun armedDrag_stillMovingAtLift_removes() {
        setRow()
        drag(150f)
        assertEquals(1, removed)
    }

    @Test
    fun shortDrag_keepsRow() {
        setRow()
        drag(60f, pauseMs = 300)
        assertEquals(0, removed)
        assertEquals(1, cancelled)
    }

    @Test
    fun armedDrag_cancelledBySystem_keepsRow() {
        setRow()
        drag(150f, pauseMs = 300, systemCancel = true)
        assertEquals(0, removed)
        assertEquals(1, cancelled)
        // The next real swipe still works.
        drag(150f, pauseMs = 300)
        assertEquals(1, removed)
        assertEquals(1, cancelled)
    }

    @Test
    fun markedRead_tapWhileSpringingBack_doesNotHide() {
        // Marking read drops the short action, as on an unread Recent row.
        rule.setContent {
            var unread by remember { mutableStateOf(true) }
            OpenCodeTheme {
                OpenCodeSwipeToRemove(
                    label = "Hide",
                    onRemove = { removed++ },
                    shortAction =
                        OpenCodeSwipeShortAction(label = "Mark as read", icon = OpenCodeIcons.Check, onAction = {
                            markedRead++
                            unread = false
                        }).takeIf { unread },
                ) {
                    Box(Modifier.fillMaxWidth().height(56.dp).testTag("row")) { Text("Session") }
                }
            }
        }
        val restX = rule.onNodeWithTag("row").fetchSemanticsNode().positionInRoot.x
        rule.mainClock.autoAdvance = false
        val px = with(rule.density) { 140.dp.toPx() }
        rule.onNodeWithTag("row").performTouchInput {
            down(centerRight - Offset(with(rule.density) { 8.dp.toPx() }, 0f))
            repeat(20) { moveBy(Offset(-px / 20, 0f)) }
            advanceEventTime(300)
            moveBy(Offset.Zero)
            up()
        }
        // A frame or two into the spring-back the row is still past the threshold.
        repeat(2) { rule.mainClock.advanceTimeByFrame() }
        assertEquals(1, markedRead)
        rule.onNodeWithText("Mark as read").assertExists()
        val travel = restX - rule.onNodeWithTag("row").fetchSemanticsNode().positionInRoot.x
        assertTrue("still past the threshold: $travel", travel >= with(rule.density) { 96.dp.toPx() })
        rule.onNodeWithTag("row").performTouchInput { click() }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(1, markedRead)
        assertEquals(0, removed)
    }

    @Test
    fun shortActionRow_cancelledBySystem_runsNothing() {
        setRow(withShortAction = true)
        drag(130f, pauseMs = 300, systemCancel = true)
        assertEquals(0, markedRead)
        assertEquals(0, removed)
        assertEquals(1, cancelled)
    }

    @Test
    fun narrowShortActionRow_shortDrag_marksRead_andHalfTheRow_hides() {
        // 200 dp wide: Hide takes over at 100 dp, so Mark as read arms at 52 dp.
        setRow(withShortAction = true, widthDp = 200f)
        drag(75f, pauseMs = 300)
        assertEquals(1, markedRead)
        assertEquals(0, removed)
        drag(140f, pauseMs = 300)
        assertEquals(1, markedRead)
        assertEquals(1, removed)
        assertEquals(0, cancelled)
    }

    @Test
    fun shortFastFlick_removes() {
        setRow()
        val px = with(rule.density) { 120.dp.toPx() }
        rule.onNodeWithTag("row").performTouchInput {
            swipe(start = center, end = center - Offset(px, 0f), durationMillis = 60)
        }
        rule.waitForIdle()
        assertEquals(1, removed)
    }

    @Test
    fun fullWidthSwipe_removes() {
        setRow()
        rule.onNodeWithTag("row").performTouchInput { swipeLeft(durationMillis = 100) }
        rule.waitForIdle()
        assertEquals(1, removed)
    }

    @Test
    fun shortActionRow_armedShortDrag_runsTheShortActionOnly() {
        setRow(withShortAction = true)
        drag(130f, pauseMs = 300)
        assertEquals(1, markedRead)
        assertEquals(0, removed)
    }

    @Test
    fun shortActionRow_dragPastHalfTheRow_removesOnly() {
        setRow(withShortAction = true)
        val rowWidthPx =
            rule
                .onNodeWithTag("row")
                .fetchSemanticsNode()
                .size.width
        val rowWidthDp = with(rule.density) { rowWidthPx.toDp().value }
        drag(rowWidthDp * 0.75f, pauseMs = 300)
        assertEquals(1, removed)
        assertEquals(0, markedRead)
    }

    @Test
    fun shortActionRow_pulledBackUnderTheThreshold_cancels() {
        setRow(withShortAction = true)
        drag(130f, backDp = 80f)
        assertEquals(0, markedRead)
        assertEquals(0, removed)
        assertEquals(1, cancelled)
    }

    @Test
    fun shortActionRow_shortFastFlick_runsNothing() {
        setRow(withShortAction = true)
        val px = with(rule.density) { 60.dp.toPx() }
        rule.onNodeWithTag("row").performTouchInput {
            swipe(start = centerRight - Offset(20f, 0f), end = centerRight - Offset(20f + px, 0f), durationMillis = 40)
        }
        rule.waitForIdle()
        assertEquals(0, markedRead)
        assertEquals(0, removed)
    }
}
