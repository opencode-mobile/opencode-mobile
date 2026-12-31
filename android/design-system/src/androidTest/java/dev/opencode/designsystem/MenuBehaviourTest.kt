package dev.opencode.designsystem

import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.overlays.DSContextMenu
import dev.opencode.designsystem.components.overlays.DSDialog
import dev.opencode.designsystem.components.overlays.DSMenu
import dev.opencode.designsystem.components.overlays.DSMenuHook
import dev.opencode.designsystem.components.overlays.DSMenuItem
import dev.opencode.designsystem.components.overlays.DSMenuPlacement
import dev.opencode.designsystem.components.overlays.DSMenuSection
import dev.opencode.designsystem.components.overlays.DSOverlayAction
import dev.opencode.designsystem.components.overlays.LocalDSMenuHook
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** What a menu is as a window, with the hook of an app that has its own: where it opens, how it closes, and what is under it. */
class MenuBehaviourTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val style = DSLibrary.load(instrumentation.targetContext).style("opencode")
    private var open by mutableStateOf(false)
    private var place by mutableStateOf(Alignment.Center)
    private var placement by mutableStateOf(DSMenuPlacement.below)
    private var direction by mutableStateOf(LayoutDirection.Ltr)
    private val events = mutableListOf<String>()
    private val anchorFocus = FocusRequester()

    private val few = listOf(listOf(item("first"), item("second")))

    private fun item(id: String) = DSMenuItem(id, id = id) { events += "run $id" }

    @After
    fun touchAgain() = instrumentation.setInTouchMode(true)

    /** A page that hears taps and Back itself, with an anchor of 48 units somewhere on it. */
    @Composable
    private fun Page(
        hook: DSMenuHook? = DSMenuHook(),
        content: @Composable BoxScope.() -> Unit,
    ) = CompositionLocalProvider(LocalLayoutDirection provides direction, LocalDSMenuHook provides hook) {
        DSTheme(style) {
            BackHandler { events += "page back" }
            Box(Modifier.fillMaxSize().clickable { events += "page tap" }.testTag("page")) { content() }
        }
    }

    @Composable
    private fun AnchoredMenu(sections: List<List<DSMenuItem>> = few) =
        Box(Modifier.fillMaxSize(), contentAlignment = place) {
            DSMenu(open, ::close, sections, "", placement = placement) {
                Box(Modifier.size(48.dp).testTag("anchor").focusRequester(anchorFocus).clickable { open = true })
            }
        }

    private fun close() {
        events += "close"
        open = false
    }

    private fun bounds(tag: String): Rect {
        val at = rule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().layoutInfo.coordinates
        return Rect(at.positionOnScreen(), at.size.toSize())
    }

    /** The panel round its two rows, which reaches 4 units over the first and under the last. */
    private fun panel(): Rect {
        val first = bounds("first")
        val inset = px(4)
        return Rect(first.left, first.top - inset, first.right, bounds("second").bottom + inset)
    }

    private fun px(units: Int): Float = units * rule.density.density

    private fun show() {
        open = true
        rule.waitUntil(WAIT) { rule.onAllNodesWithTag("first").fetchSemanticsNodes().isNotEmpty() && !rule.activity.hasWindowFocus() }
        rule.waitForIdle()
    }

    private fun waitForPage() {
        rule.waitUntil(WAIT) { rule.activity.hasWindowFocus() }
        rule.waitForIdle()
    }

    private fun near(
        what: String,
        expected: Float,
        actual: Float,
    ) = assertEquals("$what, $placement, $direction", expected, actual, 1.5f)

    @Test
    fun itOpensAtItsAnchorOnTheSideWithRoom() {
        rule.setContent { Page { AnchoredMenu() } }
        LayoutDirection.entries.forEach { reads ->
            listOf(Alignment.TopStart, Alignment.TopEnd, Alignment.Center, Alignment.BottomStart, Alignment.BottomEnd).forEach { corner ->
                listOf(DSMenuPlacement.below, DSMenuPlacement.belowEnd, DSMenuPlacement.above).forEach { asked ->
                    open = false
                    waitForPage()
                    direction = reads
                    place = corner
                    placement = asked
                    show()
                    checkPlace(corner)
                }
            }
        }
    }

    private fun checkPlace(corner: Alignment) {
        val anchor = bounds("anchor")
        val panel = panel()
        val page = bounds("page")
        val isTop = corner == Alignment.TopStart || corner == Alignment.TopEnd
        val isBottom = corner == Alignment.BottomStart || corner == Alignment.BottomEnd
        val above = isBottom || placement == DSMenuPlacement.above && !isTop
        if (above) near("bottom", anchor.top - px(8), panel.bottom) else near("top", anchor.bottom + px(8), panel.top)
        val alignsLeft = (placement != DSMenuPlacement.belowEnd) == (direction == LayoutDirection.Ltr)
        val wanted = if (alignsLeft) anchor.left else anchor.right - panel.width
        near("left", wanted.coerceIn(page.left, page.right - panel.width), panel.left)
        near("least width", px(200), panel.width)
    }

    @Test
    fun theMenuOfABarStandsInFromItsEnd() {
        placement = DSMenuPlacement.barEnd
        rule.setContent {
            Page { DSMenu(open, ::close, few, "", placement = placement) { Box(Modifier.fillMaxWidth().height(48.dp).testTag("anchor")) } }
        }
        LayoutDirection.entries.forEach { reads ->
            open = false
            waitForPage()
            direction = reads
            show()
            val bar = bounds("anchor")
            val panel = panel()
            if (reads == LayoutDirection.Ltr) near("end", bar.right - px(4), panel.right) else near("end", bar.left + px(4), panel.left)
        }
    }

    @Test
    fun aLongMenuOfABarScrollsAboveTheEdge() {
        placement = DSMenuPlacement.barEnd
        place = Alignment.TopStart
        val many = listOf(List(60) { item(if (it == 0) "first" else "item $it") })
        rule.setContent { Page { AnchoredMenu(many) } }
        show()
        rule.onNodeWithTag("item 59").performScrollTo()
        rule.waitForIdle()
        assertTrue(bounds("item 59").bottom <= bounds("page").bottom - px(8) + 1.5f)
        rule.onNodeWithTag("item 59").performClick()
        assertEquals(listOf("close", "run item 59"), events)
    }

    @Test
    fun itClosesAndThenRunsTheItem() {
        rule.setContent { Page { AnchoredMenu() } }
        show()
        rule.onNodeWithTag("second").performClick()
        waitForPage()
        assertEquals(listOf("close", "run second"), events)
        assertEquals(0, rule.onAllNodesWithTag("first").fetchSemanticsNodes().size)
    }

    @Test
    fun whatAnItemOpensIsThere() {
        var asks by mutableStateOf(false)
        val sections = listOf(listOf(DSMenuItem("Delete", id = "first") { asks = true }))
        rule.setContent {
            Page {
                AnchoredMenu(sections)
                val delete = DSOverlayAction("Delete") { events += "deleted" }
                DSDialog(asks, { asks = false }, "Delete it?", "It is gone then.", listOf(delete))
            }
        }
        show()
        rule.onNodeWithTag("first").performClick()
        rule.waitUntil(WAIT) { rule.onAllNodes(hasWords("Delete")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(hasWords("Delete")).performClick()
        rule.waitForIdle()
        assertEquals(listOf("close", "deleted"), events)
    }

    private fun hasWords(words: String) =
        SemanticsMatcher("says $words") { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == words } == true }

    @Test
    fun backAndEscapeCloseOnlyTheMenu() {
        rule.setContent { Page { AnchoredMenu() } }
        listOf(KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE).forEach { key ->
            events.clear()
            show()
            instrumentation.sendKeyDownUpSync(key)
            waitForPage()
            assertEquals(listOf("close"), events)
        }
    }

    @Test
    fun aTapOutsideClosesItAndGoesNoFurther() {
        rule.setContent { Page { AnchoredMenu() } }
        show()
        val page = bounds("page")
        tap(page.center.x, page.bottom - page.height / 8)
        waitForPage()
        assertEquals(listOf("close"), events)
        tap(page.center.x, page.bottom - page.height / 8)
        rule.waitForIdle()
        assertEquals("the page hears the next one", listOf("close", "page tap"), events)
    }

    private fun tap(
        x: Float,
        y: Float,
    ) {
        val start = SystemClock.uptimeMillis()
        listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach { action ->
            val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, x, y, 0)
            instrumentation.sendPointerSync(event)
            event.recycle()
        }
    }

    @Test
    fun theFocusGoesBackToTheAnchor() {
        instrumentation.setInTouchMode(false)
        rule.setContent { Page { AnchoredMenu() } }
        waitForPage()
        rule.runOnIdle { anchorFocus.requestFocus() }
        rule.onNodeWithTag("anchor").assertIsFocused()
        show()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_TAB)
        val anItem = isFocused() and (tagged("first") or tagged("second"))
        rule.waitUntil(WAIT) { rule.onAllNodes(anItem).fetchSemanticsNodes().isNotEmpty() }
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ESCAPE)
        waitForPage()
        rule.onNodeWithTag("anchor").assertIsFocused()
    }

    private fun tagged(tag: String) = SemanticsMatcher.expectValue(SemanticsProperties.TestTag, tag)

    @Test
    fun aScreenReaderHearsTheWordsOfTheApp() {
        val rows =
            listOf(
                DSMenuItem("New", shortcut = "/new", id = "first") {},
                DSMenuItem("Review", count = 3, countLabel = "3 files", id = "count") {},
                DSMenuItem("Main", accessibilityLabel = "Main, selected", id = "named") {},
                DSMenuItem("Fork", enabled = false, subtitle = "Needs a newer server", id = "off") { events += "run off" },
            )
        rule.setContent { Page { AnchoredMenu(listOf(DSMenuSection(rows, heading = "Session"))) } }
        show()
        rule.onNode(isHeading()).assertContentDescriptionEquals("Session")
        val first = rule.onNodeWithTag("first").fetchSemanticsNode()
        assertEquals(listOf("New"), first.config[SemanticsProperties.Text].map { it.text })
        // The app's items have no role, and nothing counts them.
        assertNull(first.config.getOrNull(SemanticsProperties.Role))
        assertNull(first.config.getOrNull(SemanticsProperties.CollectionItemInfo))
        rule.onNodeWithTag("count").assertContentDescriptionEquals("3 files")
        rule.onNodeWithTag("named").assertContentDescriptionEquals("Main, selected")
        rule.onNodeWithTag("off").assertIsNotEnabled().performClick()
        assertEquals(emptyList<String>(), events)
        assertTrue(bounds("first").height >= px(48) - 1f)
    }

    @Test
    fun theContextMenuOpensAtThePointer() {
        var at by mutableStateOf<IntOffset?>(null)
        rule.setContent {
            Page {
                Box(Modifier.align(place).size(300.dp, 60.dp).testTag("row")) {
                    DSContextMenu(at, { at = null }, few, "")
                }
            }
        }
        LayoutDirection.entries.forEach { reads ->
            at = null
            waitForPage()
            direction = reads
            val pointer = IntOffset(px(if (reads == LayoutDirection.Ltr) 20 else 280).toInt(), px(30).toInt())
            at = pointer
            rule.waitUntil(WAIT) { !rule.activity.hasWindowFocus() }
            rule.waitForIdle()
            val row = bounds("row")
            val panel = panel()
            near("top", row.top + pointer.y, panel.top)
            near("start corner", row.left + pointer.x, if (reads == LayoutDirection.Ltr) panel.left else panel.right)
        }
    }

    @Test
    fun withoutTheHookAnItemIsAButton() {
        rule.setContent { Page(hook = null) { AnchoredMenu() } }
        show()
        rule.onNodeWithTag("first").assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).performClick()
        waitForPage()
        assertEquals(listOf("close", "run first"), events)
    }

    private companion object {
        const val WAIT = 10_000L
    }
}
