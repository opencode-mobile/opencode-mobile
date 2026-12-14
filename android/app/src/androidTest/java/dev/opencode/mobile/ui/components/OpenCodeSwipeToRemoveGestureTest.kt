package dev.opencode.mobile.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import org.junit.Assert.assertEquals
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

    /** A Recent row; [withShortAction] makes it an unread one, with Mark as read on a short swipe. */
    private fun setRow(withShortAction: Boolean = false) {
        rule.setContent {
            OpenCodeTheme {
                OpenCodeSwipeToRemove(
                    label = "Hide",
                    onRemove = { removed++ },
                    shortAction =
                        OpenCodeSwipeShortAction(label = "Mark as read", icon = OpenCodeIcons.Check, onAction = { markedRead++ })
                            .takeIf { withShortAction },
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
            up()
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
