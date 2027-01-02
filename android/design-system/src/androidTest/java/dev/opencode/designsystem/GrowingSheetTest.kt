package dev.opencode.designsystem

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.overlays.DSBottomSheet
import dev.opencode.designsystem.components.overlays.DSBottomSheetDetent
import dev.opencode.designsystem.components.overlays.DSBottomSheetEdge
import dev.opencode.designsystem.components.overlays.DSBottomSheetGrows
import dev.opencode.designsystem.components.overlays.DSBottomSheetStop
import dev.opencode.designsystem.components.overlays.DSOverlaysInWindow
import dev.opencode.designsystem.components.overlays.DSSheetState
import dev.opencode.designsystem.components.overlays.rememberDSSheetState
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** A sheet with stops on a screen: what pulls it, where it rests, what a screen reader can do. */
class GrowingSheetTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")
    private var open by mutableStateOf(true)
    private var high by mutableStateOf(2000.dp)
    private var closed = 0
    private var state: DSSheetState? = null
    private val stops = mutableListOf<DSBottomSheetStop>()

    private fun show(
        detent: DSBottomSheetDetent = DSBottomSheetDetent.half,
        grows: DSBottomSheetGrows = DSBottomSheetGrows.full,
    ) {
        rule.setContent {
            DSTheme(style) {
                DSOverlaysInWindow {
                    val sheet = rememberDSSheetState().also { state = it }
                    DSBottomSheet(
                        open = open,
                        onDismiss = {
                            closed++
                            open = false
                        },
                        title = "Things",
                        detent = detent,
                        edge = DSBottomSheetEdge.floating,
                        state = sheet,
                        grows = grows,
                        growLabel = "Expand",
                        shrinkLabel = "Collapse",
                        top = { Box(Modifier.testTag("top").fillMaxWidth().height(40.dp)) },
                        onStopChange = { stops += it },
                    ) { Box(Modifier.testTag("body").fillMaxWidth().height(high)) }
                }
            }
        }
        rule.waitForIdle()
    }

    private val window: Dp get() = rule.onNode(isDialog()).getUnclippedBoundsInRoot().height

    private fun top(tag: String = "top"): Dp {
        rule.waitForIdle()
        return rule.onNodeWithTag(tag).getUnclippedBoundsInRoot().top
    }

    /** In the content, just above where it ends. A bar with buttons holds the sheet higher than one for gestures. */
    private val foot: Dp get() = rule.onNodeWithTag("body").getBoundsInRoot().bottom - 16.dp

    /** Slowly, so that where it is let go counts and not how fast. */
    private fun drag(
        by: Dp,
        from: Dp,
        millis: Long = 1_500,
    ) {
        rule.onNode(isDialog()).performTouchInput {
            val start = Offset(centerX, from.toPx())
            swipe(start, start + Offset(0f, by.toPx()), millis)
        }
        rule.waitForIdle()
    }

    private fun ways() =
        rule
            .onNodeWithText("Things")
            .fetchSemanticsNode()
            .config
            .getOrNull(SemanticsActions.CustomActions)
            .orEmpty()

    private fun perform(label: String) {
        val way = ways().single()
        assertEquals(label, way.label)
        rule.runOnUiThread { way.action() }
        rule.waitForIdle()
    }

    @Test
    fun theContentPullsTheSheetUpBeforeItScrollsAndDownAfterwards() {
        show()
        val resting = top()
        assertTrue("near the middle: $resting of $window", resting > window * 0.4f && resting < window * 0.65f)
        drag(-window * 0.35f, from = foot)
        assertTrue("at the top: ${top()}", top() < window * 0.25f)
        assertEquals("nothing has scrolled", 0, state?.scroll?.value)
        drag(-100.dp, from = foot)
        assertTrue("now it scrolls", (state?.scroll?.value ?: 0) > 0)
        drag(window * 0.15f, from = window * 0.5f)
        assertEquals("back at its top first", 0, state?.scroll?.value)
        drag(window * 0.4f, from = window * 0.4f)
        assertEquals("then down", resting.value, top().value, 2f)
        assertEquals(0, closed)
    }

    @Test
    fun aFlickDownFromHalfCloses() {
        show()
        rule.onNodeWithText("Things").performTouchInput { swipe(center, center + Offset(0f, 120.dp.toPx()), 60) }
        rule.waitForIdle()
        assertEquals(1, closed)
        rule.onNodeWithTag("body").assertDoesNotExist()
    }

    @Test
    fun aScreenReaderExpandsAndCollapsesOnTheTitle() {
        show()
        val resting = top()
        perform("Expand")
        assertTrue(top() < window * 0.25f)
        perform("Collapse")
        assertEquals(resting.value, top().value, 2f)
        assertEquals("and the caller hears both", listOf(DSBottomSheetStop.full, DSBottomSheetStop.low), stops)
    }

    @Test
    fun aShortSheetFollowsItsContentAndGetsStopsPast420() {
        high = 100.dp
        show(DSBottomSheetDetent.compact)
        val short = top()
        assertTrue("it has one height", ways().isEmpty())
        assertEquals(true, state?.fits)
        high = 200.dp
        assertEquals("as much higher as its content", (short - 100.dp).value, top().value, 2f)
        high = 2000.dp
        rule.waitForIdle()
        assertEquals(false, state?.fits)
        val half = top()
        assertEquals("Expand", ways().single().label)
        high = 100.dp
        assertEquals("and keeps them", half.value, top().value, 2f)
    }

    @Test
    fun oneThatDoesNotGrowShowsAllUpToTheWindow() {
        high = window(share = 0.6f)
        show(DSBottomSheetDetent.content, DSBottomSheetGrows.none)
        assertEquals(true, state?.fits)
        assertTrue(ways().isEmpty())
        high = 3000.dp
        rule.waitForIdle()
        assertEquals(false, state?.fits)
        assertTrue("all of the window", top() < window * 0.25f)
        assertTrue("with one height", ways().isEmpty())
    }

    /** Before anything is on the screen. */
    private fun window(share: Float): Dp =
        with(rule.density) {
            (rule.activity.resources.displayMetrics.heightPixels * share)
                .toDp()
        }
}
