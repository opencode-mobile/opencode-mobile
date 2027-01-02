package dev.opencode.designsystem

import androidx.compose.animation.core.snap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.overlays.CLOSE_UNDER
import dev.opencode.designsystem.components.overlays.CLOSE_UNDER_QUARTER
import dev.opencode.designsystem.components.overlays.DSBottomSheetDetent
import dev.opencode.designsystem.components.overlays.DSBottomSheetGrows
import dev.opencode.designsystem.components.overlays.DSBottomSheetKeyboard
import dev.opencode.designsystem.components.overlays.SheetFit
import dev.opencode.designsystem.components.overlays.SheetMeasures
import dev.opencode.designsystem.components.overlays.SheetParts
import dev.opencode.designsystem.components.overlays.SheetPull
import dev.opencode.designsystem.components.overlays.SheetStops
import dev.opencode.designsystem.components.overlays.barInside
import dev.opencode.designsystem.components.overlays.cornerInside
import dev.opencode.designsystem.components.overlays.heightOverKeyboard
import dev.opencode.designsystem.components.overlays.letGoAt
import dev.opencode.designsystem.components.overlays.liftOverKeyboard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The stops of a sheet. The numbers are those of OpenCode Mobile's own tests, `OpenCodeBottomSheetLayoutTest`, `…DetentsTest` and
 * `…KeyboardHeightTest`, which this has to agree with.
 */
class SheetStopsTest {
    private val app =
        SheetMeasures(topGap = 8.dp, under = 20.dp, halfPlus = 16.dp, compactMost = 420.dp, countsPanel = true, headGuess = 60.dp)
    private val content = DSBottomSheetDetent.content
    private val compact = DSBottomSheetDetent.compact
    private val half = DSBottomSheetDetent.half

    private fun same(
        expected: Dp,
        actual: Dp,
    ) = assertEquals(expected.value, actual.value, 0.01f)

    private fun fit(
        body: Dp,
        detent: DSBottomSheetDetent = compact,
        scrolled: Boolean = false,
        head: Dp = 64.dp,
        top: Dp = 0.dp,
        foot: Dp = 0.dp,
        panel: Dp = 760.dp,
        measures: SheetMeasures = app,
    ) = measures.fit(detent, scrolled, SheetParts(head, top, body, foot), panel)

    @Test
    fun `half and full of a window`() {
        // The app takes half of the window without the inset below.
        same(392.dp, app.half(792.dp))
        same(192.dp, app.half(392.dp))
        same(760.dp, app.fullPanel(800.dp, 24.dp, 8.dp, room = 792.dp))
        same(712.dp, app.fullPanel(800.dp, 24.dp, 56.dp, room = 792.dp))
        same(212.dp, app.fullPanel(400.dp, 200.dp, 100.dp, room = 392.dp))
    }

    @Test
    fun `up to 420 a sheet is as high as its content, and then it scrolls`() {
        assertEquals(SheetFit.measuring, fit(0.dp))
        assertEquals(SheetFit.fits, fit(336.dp))
        assertEquals(SheetFit.scrolls, fit(337.dp))
        assertEquals("with what stays at both ends", SheetFit.fits, fit(236.dp, top = 40.dp, foot = 60.dp))
        assertEquals(SheetFit.scrolls, fit(236.dp, top = 40.dp, foot = 61.dp))
        assertEquals("with a head to come", SheetFit.fits, fit(340.dp, head = 0.dp))
        assertEquals(SheetFit.scrolls, fit(341.dp, head = 0.dp))
        assertEquals("and stays so", SheetFit.scrolls, fit(40.dp, scrolled = true))
    }

    @Test
    fun `it can count the content alone`() {
        val alone = app.copy(countsPanel = false)
        assertEquals(SheetFit.fits, fit(420.dp, measures = alone))
        assertEquals(SheetFit.scrolls, fit(421.dp, measures = alone))
        assertEquals("but not past the window", SheetFit.scrolls, fit(420.dp, foot = 257.dp, measures = alone))
    }

    @Test
    fun `one of its content is as high as that up to the window`() {
        assertEquals(SheetFit.measuring, fit(0.dp, content))
        assertEquals(SheetFit.fits, fit(676.dp, content))
        assertEquals(SheetFit.scrolls, fit(677.dp, content))
        assertEquals(SheetFit.fits, fit(500.dp, content, top = 40.dp, foot = 136.dp))
        assertEquals(SheetFit.scrolls, fit(500.dp, content, top = 40.dp, foot = 137.dp))
    }

    @Test
    fun `a half sheet scrolls from the first frame`() {
        assertEquals(SheetFit.scrolls, fit(0.dp, detent = half))
        assertEquals(SheetFit.scrolls, fit(40.dp, detent = half))
    }

    @Test
    fun `the stops of each`() {
        val parts = SheetParts(head = 64.dp, content = 144.dp)

        fun stops(
            detent: DSBottomSheetDetent,
            grows: DSBottomSheetGrows,
            fit: SheetFit,
            panel: Dp = 760.dp,
        ) = app.stops(detent, grows, fit, parts, 792.dp, panel)

        for (detent in listOf(half, compact)) {
            assertEquals(SheetStops(392.dp, 740.dp), stops(detent, DSBottomSheetGrows.full, SheetFit.scrolls))
        }
        assertEquals("full is never under half", SheetStops(392.dp, 392.dp), stops(half, DSBottomSheetGrows.full, SheetFit.scrolls, 170.dp))
        for (grows in DSBottomSheetGrows.entries) {
            assertEquals("a compact one that shows all has one", SheetStops(208.dp, 208.dp), stops(compact, grows, SheetFit.fits))
            assertNull(stops(compact, grows, SheetFit.measuring))
        }
        assertEquals(SheetStops(208.dp, 208.dp), stops(content, DSBottomSheetGrows.none, SheetFit.fits))
        assertEquals("from its content", SheetStops(208.dp, 740.dp), stops(content, DSBottomSheetGrows.full, SheetFit.fits))
        assertEquals(SheetStops(740.dp, 740.dp), stops(content, DSBottomSheetGrows.none, SheetFit.scrolls))
        assertEquals(SheetStops(392.dp, 392.dp), stops(half, DSBottomSheetGrows.none, SheetFit.scrolls))
        assertEquals(SheetStops(740.dp, 740.dp), stops(DSBottomSheetDetent.full, DSBottomSheetGrows.full, SheetFit.scrolls))
    }

    private fun letGo(
        extent: Float,
        velocity: Float = 0f,
        low: Float = LOW,
        high: Float = HIGH,
        flick: Float = FLICK,
        closeUnder: Float = CLOSE_UNDER,
    ) = letGoAt(extent, velocity, low, high, flick, closeUnder)

    @Test
    fun `let go it goes to the nearer stop, or closes under 60 percent of the lower one`() {
        assertEquals(LOW, letGo(400f))
        assertEquals(LOW, letGo(579f))
        assertEquals(HIGH, letGo(580f))
        assertEquals(LOW, letGo(241f))
        assertNull(letGo(239f))
        assertNull(letGo(0f))
    }

    @Test
    fun `a flick is faster than 900`() {
        assertEquals(HIGH, letGo(400f, -901f))
        assertEquals(HIGH, letGo(120f, -2_000f))
        assertEquals(LOW, letGo(420f, -900f))
        assertEquals(LOW, letGo(760f, 901f))
        assertEquals(LOW, letGo(500f, 3_000f))
        assertNull(letGo(401f, 901f))
        assertNull(letGo(380f, 1_500f))
    }

    @Test
    fun `with one stop it stays there or closes`() {
        assertEquals(208f, letGo(168f, low = 208f, high = 208f))
        assertNull(letGo(124f, low = 208f, high = 208f))
        assertNull(letGo(208f, 1_000f, 208f, 208f))
        assertEquals(208f, letGo(150f, -1_000f, 208f, 208f))
    }

    @Test
    fun `with a quarter only the way counts`() {
        fun quarter(
            extent: Float,
            velocity: Float = 0f,
        ) = letGo(extent, velocity, flick = Float.POSITIVE_INFINITY, closeUnder = CLOSE_UNDER_QUARTER)
        assertEquals(LOW, quarter(301f))
        assertNull(quarter(299f))
        assertEquals("a flick is nothing", LOW, quarter(390f, 9_000f))
        assertEquals(LOW, quarter(390f, -9_000f))
    }

    private fun over(
        now: Dp,
        settled: Dp = 320.dp,
        keyboard: DSBottomSheetKeyboard = DSBottomSheetKeyboard.expand,
        resting: Dp = 400.dp,
    ) = heightOverKeyboard(resting, 860.dp, now, settled, keyboard)

    @Test
    fun `the height over a keyboard`() {
        same(400.dp, over(320.dp, keyboard = DSBottomSheetKeyboard.keep))
        same(540.dp, over(320.dp, keyboard = DSBottomSheetKeyboard.auto, resting = 820.dp))
        same(540.dp, over(320.dp, keyboard = DSBottomSheetKeyboard.keep, resting = 820.dp))
        same(820.dp, over(320.dp, keyboard = DSBottomSheetKeyboard.dismiss, resting = 820.dp))
        same(400.dp, over(0.dp))
        same(400.dp, over(0.dp, settled = 0.dp))
        same(470.dp, over(160.dp))
        same(540.dp, over(320.dp))
        same(540.dp, over(320.dp, resting = 180.dp))
        same(540.dp, over(320.dp, resting = 820.dp))
        same(48.dp, over(900.dp, settled = 900.dp))
    }

    @Test
    fun `how far it goes up`() {
        same(320.dp, liftOverKeyboard(320.dp, 0.dp))
        same(272.dp, liftOverKeyboard(320.dp, 48.dp))
        same(0.dp, liftOverKeyboard(20.dp, 48.dp))
        same(0.dp, liftOverKeyboard(0.dp, 0.dp))
    }

    @Test
    fun `what it leaves free of the system's bar below what it holds`() {
        same(0.dp, barInside(bar = 24.dp, inset = 8.dp, under = 20.dp, onEdge = false))
        same(20.dp, barInside(bar = 48.dp, inset = 8.dp, under = 20.dp, onEdge = false))
        same(24.dp, barInside(bar = 24.dp, inset = 0.dp, under = 20.dp, onEdge = true))
    }

    @Test
    fun `the corners inside those of the screen`() {
        same(47.dp, cornerInside(null, 8.dp, least = 16.dp))
        same(32.dp, cornerInside(40.dp, 8.dp, least = 16.dp))
        same(16.dp, cornerInside(10.dp, 8.dp, least = 16.dp))
    }

    private fun pull(
        low: Float = LOW,
        high: Float = HIGH,
    ) = SheetPull(CoroutineScope(Dispatchers.Unconfined), { snap() }).apply {
        flick = FLICK
        setStops(low, high, opening = 1)
    }

    private fun SheetPull.before(by: Float) = nestedScroll.onPreScroll(Offset(0f, by), NestedScrollSource.UserInput).y

    private fun SheetPull.after(by: Float) = nestedScroll.onPostScroll(Offset.Zero, Offset(0f, by), NestedScrollSource.UserInput).y

    @Test
    fun `under its lowest stop it keeps its height and goes down`() {
        val sheet = pull()
        assertEquals(LOW, sheet.height)
        sheet.pull(100f)
        assertEquals(LOW, sheet.height)
        assertEquals(100f, sheet.offset)
        sheet.pull(-260f)
        assertEquals(560f, sheet.height)
        assertEquals(0f, sheet.offset)
        sheet.pull(-1_000f)
        assertEquals(HIGH, sheet.extent)
    }

    @Test
    fun `pulled by its content it grows first and shrinks last`() {
        val sheet = pull()
        assertEquals(-100f, sheet.before(-100f))
        assertEquals("what is left to the top", -260f, sheet.before(-400f))
        assertEquals("then the content scrolls", 0f, sheet.before(-50f))
        assertEquals("down the content is first", 0f, sheet.before(80f))
        assertEquals(80f, sheet.after(80f))
        assertEquals(680f, sheet.extent)
    }

    @Test
    fun `a fling of the content does not pull it, and goes on when all of it shows`() =
        runBlocking {
            val sheet = pull()
            assertEquals(0f, sheet.nestedScroll.onPreScroll(Offset(0f, -100f), NestedScrollSource.SideEffect).y)
            sheet.before(-1_000f)
            assertEquals(Velocity.Zero, sheet.nestedScroll.onPreFling(Velocity(0f, -3_000f)))
            assertTrue(sheet.isHigh)
        }

    @Test
    fun `let go on its way it takes the whole speed`() =
        runBlocking {
            var closed = false
            val sheet = pull().apply { onDismiss = { closed = true } }
            sheet.after(250f)
            assertEquals(Velocity(0f, 1_200f), sheet.nestedScroll.onPreFling(Velocity(0f, 1_200f)))
            assertTrue(closed)
        }

    @Test
    fun `one as high as its content is only pulled down`() {
        val sheet = pull(208f, 208f)
        assertFalse(sheet.canGrow)
        assertEquals(0f, sheet.before(-100f))
        assertEquals(60f, sheet.after(60f))
        assertEquals(60f, sheet.offset)
        assertFalse("nor by a screen reader", sheet.rest(high = true))
    }

    @Test
    fun `a new opening starts at its first stop, and on its way out it takes nothing`() {
        val sheet = pull()
        sheet.pull(-1_000f)
        sheet.reset()
        sheet.setStops(208f, 208f, opening = 2)
        assertEquals(208f, sheet.extent)
        assertFalse(sheet.isHigh)
        sheet.enabled = false
        assertEquals(0f, sheet.pull(100f))
        assertEquals(0f, sheet.offset)
    }

    private companion object {
        const val LOW = 400f
        const val HIGH = 760f
        const val FLICK = 900f
    }
}
