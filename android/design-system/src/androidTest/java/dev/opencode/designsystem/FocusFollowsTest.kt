package dev.opencode.designsystem

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.showsFocus
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Rule 4 of "Keyboard focus", on the pixels of every frame: a place in the layout does not say what is drawn. */
class FocusFollowsTest {
    @get:Rule
    val rule = createComposeRule()

    private val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).styles.first()
    private val scroll = ScrollState(0)
    private val focus = FocusRequester()
    private var above by mutableStateOf(40.dp)
    private var below by mutableStateOf(600.dp)
    private var moved by mutableStateOf(0.dp)
    private var room by mutableStateOf(200.dp)
    private lateinit var scope: CoroutineScope

    private fun show() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        rule.setContent {
            scope = rememberCoroutineScope()
            DSTheme(style) {
                Box(Modifier.size(100.dp, room).background(Color.White).testTag("room")) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .verticalScroll(scroll)
                            .showsFocus(scroll),
                    ) {
                        Spacer(Modifier.height(above))
                        Box(
                            Modifier
                                .offset(y = moved)
                                .focusShape()
                                .focusRequester(focus)
                                .focusable()
                                .fillMaxWidth()
                                .height(CONTROL)
                                .background(Color.Red),
                        )
                        Spacer(Modifier.height(below))
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.runOnIdle { focus.requestFocus() }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
    }

    /** How much of the control shows, in pixels. */
    private fun seen(): Int {
        val pixels = rule.onNodeWithTag("room").captureToImage().toPixelMap()
        return (0 until pixels.height).count { pixels[pixels.width / 2, it] == Color.Red }
    }

    private fun px(dp: Dp): Int = with(rule.density) { dp.roundToPx() }

    /** [step] changes something a little in each of the frames, as an animation does, and all of the control shows in all of them. */
    private fun everyFrameShowsIt(
        frames: Int = FRAMES,
        step: (Int) -> Unit,
    ) {
        val cut =
            (1..frames).mapNotNull { frame ->
                rule.runOnUiThread { step(frame) }
                rule.mainClock.advanceTimeByFrame()
                seen().takeIf { it < px(CONTROL) - 1 }?.let { frame to it }
            }
        assertEquals("frames that cut it off", emptyList<Pair<Int, Int>>(), cut)
    }

    private fun scrollBy(by: Dp) {
        rule.runOnUiThread { scope.launch { scroll.scrollBy(px(by).toFloat()) } }
        repeat(SETTLED) { rule.mainClock.advanceTimeByFrame() }
    }

    @After
    fun touchAgain() = InstrumentationRegistry.getInstrumentation().setInTouchMode(true)

    @Test
    fun staysInViewWhileSomethingAboveOpensAndCloses() {
        show()
        everyFrameShowsIt { above += 24.dp }
        assertTrue("the page has scrolled", scroll.value > 0)
        everyFrameShowsIt { above -= 24.dp }
    }

    @Test
    fun staysInViewWhenOnlyItMoves() {
        show()
        everyFrameShowsIt { moved += 16.dp }
        everyFrameShowsIt { moved -= 16.dp }
    }

    @Test
    fun staysInViewWhileTheRoomGetsSmaller() {
        above = 150.dp
        show()
        everyFrameShowsIt { room -= 6.dp }
    }

    @Test
    fun aScrollOfThePersonThatCutsItOffIsTheirs() {
        show()
        scrollBy(60.dp)
        val left = seen()
        assertTrue("part of it shows: $left", left in 1 until px(CONTROL) - 1)
        val at = scroll.value
        rule.runOnUiThread { room = 170.dp }
        repeat(SETTLED) { rule.mainClock.advanceTimeByFrame() }
        assertEquals("a smaller room", at, scroll.value)
        rule.runOnUiThread { below += 100.dp }
        repeat(SETTLED) { rule.mainClock.advanceTimeByFrame() }
        assertEquals("a longer page", at, scroll.value)
        // Once all of it is back in view it is followed again.
        scrollBy((-60).dp)
        everyFrameShowsIt { above += 24.dp }
    }

    private companion object {
        val CONTROL = 40.dp
        const val FRAMES = 14
        const val SETTLED = 8
    }
}
