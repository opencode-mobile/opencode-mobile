package dev.opencode.designsystem

import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowInsets
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.overlays.DSBottomSheet
import dev.opencode.designsystem.components.overlays.DSContextMenu
import dev.opencode.designsystem.components.overlays.DSContextMenuOpens
import dev.opencode.designsystem.components.overlays.DSDialog
import dev.opencode.designsystem.components.overlays.DSMenu
import dev.opencode.designsystem.components.overlays.DSMenuHook
import dev.opencode.designsystem.components.overlays.DSMenuItem
import dev.opencode.designsystem.components.overlays.DSMenuPlacement
import dev.opencode.designsystem.components.overlays.DSMenuSection
import dev.opencode.designsystem.components.overlays.DSOverlayAction
import dev.opencode.designsystem.components.overlays.DSOverlaysInWindow
import dev.opencode.designsystem.components.overlays.LocalDSMenuHook
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.theme.DSTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

/** What a menu is as a window, with the hook of an app that has its own: where it opens, how it closes, and what is under it. */
class MenuBehaviourTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private var style by mutableStateOf(DSLibrary.load(instrumentation.targetContext).style("opencode"))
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
        Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = place) {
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

    /** The panel round its two rows, which reaches 4 units over the first and under the last, with its line of 1 round them. */
    private fun panel(): Rect {
        val first = bounds("first")
        val line = px(1)
        val inset = px(4) + line
        return Rect(first.left - line, first.top - inset, first.right + line, bounds("second").bottom + inset)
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
        if (above) near("bottom", anchor.top - px(4), panel.bottom) else near("top", anchor.bottom + px(4), panel.top)
        val alignsLeft = (placement != DSMenuPlacement.belowEnd) == (direction == LayoutDirection.Ltr)
        val wanted = if (alignsLeft) anchor.left else anchor.right - panel.width
        near("left", wanted.coerceIn(page.left + px(SIDE), page.right - panel.width - px(SIDE)), panel.left)
        near("least width", px(198), panel.width)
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
            if (reads == LayoutDirection.Ltr) near("end", bar.right - px(SIDE), panel.right) else near("end", bar.left + px(SIDE), panel.left)
        }
    }

    @Test
    fun theMenuOfABarFollowsWhatIsToBeSeenOfTheBar() {
        var top by mutableStateOf(0.dp)
        var shown by mutableStateOf(64.dp)
        rule.setContent {
            Page {
                // A bar of 64 units that is pushed down, and then cut from below.
                Box(Modifier.offset(y = top).fillMaxWidth().height(shown).testTag("seen").clipToBounds()) {
                    val whole = Modifier.wrapContentHeight(Alignment.Top, unbounded = true)
                    DSMenu(open, ::close, few, "", whole, placement = DSMenuPlacement.barEnd) {
                        Box(Modifier.fillMaxWidth().height(64.dp))
                    }
                }
            }
        }
        show()
        near("under the bar", bounds("seen").bottom + px(4), panel().top)
        top = 100.dp
        rule.waitForIdle()
        near("under the moved bar", bounds("seen").bottom + px(4), panel().top)
        shown = 30.dp
        rule.waitForIdle()
        near("under what is left of it", bounds("seen").bottom + px(4), panel().top)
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
        assertEquals(listOf("run item 59", "close"), events)
    }

    @Test
    fun aLongNameLeavesRoomAtTheSides() {
        val long = DSMenuItem("Open this session in the terminal of the computer that runs the server", id = "second")
        rule.setContent { Page { AnchoredMenu(listOf(listOf(item("first"), long))) } }
        LayoutDirection.entries.forEach { reads ->
            DSMenuPlacement.entries.filter { it != DSMenuPlacement.beside }.forEach { asked ->
                open = false
                waitForPage()
                direction = reads
                placement = asked
                show()
                val page = bounds("page")
                val panel = panel()
                assertTrue("$asked, $reads: $panel in $page", panel.left >= page.left + px(SIDE) - 1.5f && panel.right <= page.right - px(SIDE) + 1.5f)
            }
        }
    }

    @Test
    fun aLongMenuInTheMiddleOfAPageStaysInTheWindowAndScrolls() {
        val many = listOf(List(60) { item(if (it == 0) "first" else "item $it") })
        rule.setContent { Page { AnchoredMenu(many) } }
        // A little over the middle, so that there is more room under it.
        place = BiasAlignment(0f, -0.2f)
        show()
        val first = bounds("first")
        assertTrue("under what opened it: $first", first.top >= bounds("anchor").bottom)
        rule.onNodeWithTag("item 59").performScrollTo()
        rule.waitForIdle()
        assertTrue(bounds("item 59").bottom <= bounds("page").bottom - px(8) + 1.5f)
    }

    /** `labelWidth` with names that wrap: a name is no wider than that, also in a menu that other rows make wider, and its lines stay close. */
    @Test
    fun aNameWrapsAtItsOwnWidthInLinesThatStandClose() {
        style = openCodeOver(instrumentation.targetContext, """{ "between": { "menu": { "labelWidth": 240 } } }""")
        val long = DSMenuItem("Open this session in the terminal of the computer", id = "second")
        var with by mutableStateOf<DSMenuItem?>(null)
        rule.setContent { Page { AnchoredMenu(listOf(listOfNotNull(item("first"), long, with))) } }
        show()
        val words = rule.onNodeWithText(long.label, useUnmergedTree = true)

        fun lines(): TextLayoutResult {
            val found = mutableListOf<TextLayoutResult>()
            words.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(found) }
            return found.single()
        }

        fun check() {
            rule.waitForIdle()
            val text = lines()
            assertEquals(2, text.lineCount)
            assertTrue("${text.size.width}", text.size.width <= px(240) + 1f)
            val step = text.getLineBaseline(1) - text.getLineBaseline(0)
            assertEquals("from line to line", px(22), step, 1.5f)
        }
        check()
        val panel = bounds("second").width
        assertTrue("as wide as the name asks for: $panel", panel <= px(240 + 2 * 16) + 2f)
        with = DSMenuItem("A short name", shortcut = "a shortcut that is much longer than the others", id = "wide")
        check()
        assertTrue("wider now", bounds("second").width > panel + px(20))
    }

    /** OpenCode with menus of [share] of the window, or without one a style that leaves it to the usual six tenths. */
    private fun sharing(share: Float?): DSStyle {
        if (share == null) return DSLibrary.load(instrumentation.targetContext).style("linear")
        val own = """{ "components": { "menu": { "tallest": "share" } }, "between": { "menu": { "tallestShare": $share, "endInset": 8 } } }"""
        return openCodeOver(instrumentation.targetContext, own)
    }

    /**
     * `tallestShare`: a long menu is that part of the whole window, and no taller than the larger side of its button, less `endInset`.
     * A Context Menu has the share of Menu. None of them ever lies over its button, without a share as well.
     */
    @Test
    fun aLongMenuTakesItsShareAndNeverLiesOverItsButton() {
        val many = listOf(List(60) { item(if (it == 0) "first" else "item $it") })
        var kind by mutableStateOf("menu")
        var window = 0
        rule.setContent {
            window = LocalWindowInfo.current.containerSize.height
            Page(if (kind == "hooked") DSMenuHook() else null) {
                Box(Modifier.fillMaxSize().safeDrawingPadding().testTag("safe"), contentAlignment = place) {
                    val anchor = @Composable { Box(Modifier.size(48.dp).testTag("anchor")) }
                    if (kind == "context") {
                        DSContextMenu(open, { open = it }, many, "Menu", "Hold", target = anchor)
                    } else {
                        DSMenu(open, ::close, many, "Menu", placement = placement, anchor = anchor)
                    }
                }
            }
        }
        listOf("menu", "hooked", "context").forEach { what ->
            listOf(null, 0.5f, 0.8f).forEach { share ->
                listOf(-1f, -0.4f, 0f, 0.4f, 1f).forEach { bias ->
                    open = false
                    waitForPage()
                    kind = what
                    style = sharing(share)
                    place = BiasAlignment(0f, bias)
                    rule.waitForIdle()
                    val button = bounds("anchor")
                    val safe = bounds("safe")
                    show()
                    val title = SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Menu")
                    val node = rule.onNode(title, useUnmergedTree = true).fetchSemanticsNode()
                    val panel = Rect(node.layoutInfo.coordinates.positionOnScreen(), node.size.toSize())
                    val name = "$what, share $share, at $bias: $panel, button $button, $safe of $window"
                    assertTrue(name, panel.bottom <= button.top + 1.5f || panel.top >= button.bottom - 1.5f)
                    assertTrue(name, panel.top >= safe.top - 1.5f && panel.bottom <= safe.bottom + 1.5f)
                    val end = px(if (share == null) 4 else 8)
                    val side = maxOf(button.top - safe.top, safe.bottom - button.bottom) - px(4) - end
                    assertEquals(name, minOf(window * (share ?: 0.6f), side), panel.height, 2.5f)
                }
            }
        }
    }

    @Test
    fun itRunsTheItemAndThenCloses() {
        rule.setContent { Page { AnchoredMenu() } }
        show()
        rule.onNodeWithTag("second").performClick()
        waitForPage()
        assertEquals(listOf("run second", "close"), events)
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

    @Test
    fun aSheetThatAnItemOpensTakesBackFirst() {
        var asks by mutableStateOf(false)
        val sections = listOf(listOf(DSMenuItem("Models", id = "first") { asks = true }))
        rule.setContent {
            Page {
                DSOverlaysInWindow {
                    AnchoredMenu(sections)
                    DSBottomSheet(asks, { asks = false }, title = "Models") { Box(Modifier.size(80.dp).testTag("in the sheet")) }
                }
            }
        }
        show()
        rule.onNodeWithTag("first").performClick()
        waitForPage()
        rule.onNodeWithTag("in the sheet").assertIsDisplayed()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        rule.waitUntil(WAIT) { rule.onAllNodesWithTag("in the sheet").fetchSemanticsNodes().isEmpty() }
        assertEquals(listOf("close"), events)
        assertEquals(0, rule.onAllNodesWithTag("first").fetchSemanticsNodes().size)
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

    /** A window as the app's menus had it before the library drew them, with two things in it. */
    @Composable
    private fun BareWindow() =
        Popup(onDismissRequest = {}, properties = PopupProperties(focusable = true, usePlatformDefaultWidth = false)) {
            Column { listOf("bare first", "bare second").forEach { Box(Modifier.size(48.dp).testTag(it).clickable {}) } }
        }

    private fun showBare(show: () -> Unit) {
        show()
        rule.waitUntil(WAIT) { rule.onAllNodesWithTag("bare first").fetchSemanticsNodes().isNotEmpty() && !rule.activity.hasWindowFocus() }
        rule.waitForIdle()
    }

    @Test
    fun theFirstFocusIsWhereTheSystemPutsIt() {
        var bare by mutableStateOf(false)
        instrumentation.setInTouchMode(false)
        rule.setContent {
            Page {
                AnchoredMenu()
                if (bare) BareWindow()
            }
        }

        fun focused(vararg tags: String) = tags.map { rule.onAllNodes(tagged(it) and isFocused()).fetchSemanticsNodes().size }
        waitForPage()
        rule.runOnIdle { anchorFocus.requestFocus() }
        showBare { bare = true }
        val usual = focused("bare first", "bare second")
        bare = false
        waitForPage()
        rule.runOnIdle { anchorFocus.requestFocus() }
        show()
        assertEquals(usual, focused("first", "second"))
    }

    @Test
    fun theKeyboardStaysAsItDoesUnderAnyWindowOfItsSize() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
        var bare by mutableStateOf(false)
        place = Alignment.Center
        placement = DSMenuPlacement.above
        rule.setContent {
            Page {
                BasicTextField("", {}, Modifier.fillMaxWidth().height(48.dp).testTag("field"))
                AnchoredMenu()
                if (bare) BareWindow()
            }
        }
        waitForPage()
        rule.onNodeWithTag("field").performClick()
        // A device with a hardware keyboard may show none.
        assumeTrue(comesTrue { keyboardIsUp() })
        showBare { bare = true }
        SystemClock.sleep(SETTLE)
        val usual = keyboardIsUp()
        bare = false
        waitForPage()
        rule.onNodeWithTag("field").performClick()
        assumeTrue(comesTrue { keyboardIsUp() })
        show()
        SystemClock.sleep(SETTLE)
        assertEquals("the keyboard is up", usual, keyboardIsUp())
    }

    private fun keyboardIsUp(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            rule.runOnUiThread { rule.activity.window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true }

    private fun comesTrue(what: () -> Boolean): Boolean =
        try {
            rule.waitUntil(WAIT) { what() }
            true
        } catch (_: ComposeTimeoutException) {
            false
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
        assertTrue(bounds("first").height >= px(44) - 1f)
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
    fun aSecondaryClickAloneCanOpenTheContextMenu() {
        rule.setContent {
            Page(hook = null) {
                DSContextMenu(open, { open = it }, few, "", openLabel = "", opens = DSContextMenuOpens.secondary) {
                    DSButton("Row", { events += "row" }, Modifier.testTag("row"))
                }
            }
        }
        rule.onNodeWithTag("row").performTouchInput { longClick() }
        rule.waitForIdle()
        // Without a long press of its own the thing takes it as a slow tap.
        assertEquals(listOf("row") to false, events.toList() to open)
        val heard = rule.onNodeWithTag("row").fetchSemanticsNode().config
        assertNull(heard.getOrNull(SemanticsActions.CustomActions))
        assertNull(heard.getOrNull(SemanticsActions.OnLongClick))
        rule.onNodeWithTag("row").performMouseInput { rightClick() }
        rule.waitUntil(WAIT) { rule.onAllNodesWithTag("first").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("first").performClick()
        waitForPage()
        assertEquals(listOf("row", "run first") to false, events.toList() to open)
    }

    @Test
    fun inTheLibrarysLayerALongMenuTakesTheRoomOnItsSide() {
        place = Alignment.TopStart
        val many = listOf(List(60) { item(if (it == 0) "first" else "item $it") })
        rule.setContent { Page(hook = null) { AnchoredMenu(many) } }
        show()
        rule.onNodeWithTag("item 59").performScrollTo()
        rule.waitForIdle()
        val page = bounds("page")
        val last = bounds("item 59").bottom
        assertTrue("clear of the edge: $last of $page", last <= page.bottom - px(8) + 1.5f)
        assertTrue("more than a share of the window: $last of $page", last > page.top + page.height * 0.75f)
    }

    @Test
    fun withoutTheHookAnItemIsAButton() {
        rule.setContent { Page(hook = null) { AnchoredMenu() } }
        show()
        rule.onNodeWithTag("first").assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).performClick()
        waitForPage()
        assertEquals(listOf("run first", "close"), events)
    }

    private companion object {
        /** How far a menu stays from the sides of the window. */
        const val SIDE = 20
        const val WAIT = 10_000L

        /** How long a keyboard may take to go. */
        const val SETTLE = 1_000L
    }
}
