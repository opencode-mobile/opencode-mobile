package dev.opencode.designsystem

import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.Settings
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonLabel
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.glass
import dev.opencode.designsystem.draw.pressClock
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.theme.DSTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** "Press, hover and haptics" in the spec's README, as it is drawn. */
class PressFeedbackTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val platform = DSLibrary.load(context)

    /** What a press adds in the OpenCode style on Android. */
    private val overlay = platform.style("opencode").state.pressedOverlay

    /** What a resting mouse adds there: the style says nothing of its own, so half of a press. */
    private val mouse = overlay / 2

    /** The same styles, each asking for the flat tint. */
    private val flat =
        DSLibrary.parse { path ->
            val text =
                context.assets
                    .open("design-system/$path")
                    .bufferedReader()
                    .use { it.readText() }
            text.replace("\"pressedOverlay\"", "\"pressForm\": \"flat\", \"pressedOverlay\"")
        }

    private var ink = Color.Unspecified

    /** What the device had, once a test has changed it. */
    private var speedBefore: String? = null

    @After
    fun asItWas() {
        pressClock = SystemClock::uptimeMillis
        speedBefore?.let(::setSpeed)
    }

    /**
     * How many times as long the system's own animations take. Its ripple plays in its own time, which no test can stop, so it is slowed
     * down until also a busy machine sees it on its way. Also where the device has its animations off.
     */
    private fun systemAnimationsTake(times: Int) {
        // Never deleted again: after a 0 that leaves them off.
        if (speedBefore == null) speedBefore = Settings.Global.getString(context.contentResolver, SPEED) ?: "1.0"
        setSpeed("$times.0")
    }

    private fun setSpeed(speed: String) {
        val shell = InstrumentationRegistry.getInstrumentation().uiAutomation
        ParcelFileDescriptor.AutoCloseInputStream(shell.executeShellCommand("settings put global $SPEED $speed")).use { it.readBytes() }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val end = SystemClock.uptimeMillis() + PATIENCE
        while (ValueAnimator.getDurationScale() != speed.toFloat() && SystemClock.uptimeMillis() < end) SystemClock.sleep(20)
        assertEquals("the app has heard of it", speed.toFloat(), ValueAnimator.getDurationScale(), 0f)
    }

    @Composable
    private fun Page(
        style: DSStyle,
        dark: Boolean = false,
        behind: Color? = null,
        content: @Composable () -> Unit,
    ) = DSTheme(style, dark = dark) {
        ink = DSTheme.colors.text
        Box(Modifier.testTag("page").background(behind ?: DSTheme.colors.bg).padding(16.dp)) { content() }
    }

    /** An empty shape to press, on the page or [onGlass]. */
    @Composable
    private fun Shape(
        onGlass: Boolean = false,
        word: String = "ghost",
    ) {
        val pressable = @Composable {
            DSPressable({}, dsFill(word), RoundedCornerShape(16.dp), Modifier.testTag("shape")) { Box(Modifier.size(200.dp, 80.dp)) }
        }
        if (onGlass) DSContainer(dsFill("surface").glass(DSTheme.colors, 0.dp), RoundedCornerShape(16.dp)) { pressable() } else pressable()
    }

    /** The page as it stands. Only the screenshot can come too late on a busy machine: nothing moves meanwhile, so the next is the same. */
    private fun shot(): PixelMap {
        repeat(TRIES - 1) {
            try {
                return rule.onNodeWithTag("page").captureToImage().toPixelMap()
            } catch (late: RuntimeException) {
                // Compose keeps the class to itself.
                if (late.javaClass.simpleName != "PixelCopyException") throw late
                SystemClock.sleep(100)
            }
        }
        return rule.onNodeWithTag("page").captureToImage().toPixelMap()
    }

    private fun step(
        a: Color,
        b: Color,
    ): Int {
        val (x, y) = a.toArgb() to b.toArgb()
        return listOf(16, 8, 0).maxOf { abs((x shr it and 255) - (y shr it and 255)) }
    }

    /** The mean step in a small square round a place given in shares of the width and the height. */
    private fun PixelMap.near(
        rest: PixelMap,
        x: Float,
        y: Float = .5f,
    ): Float {
        val (left, top) = (width * x).toInt() to (height * y).toInt()
        return (-SPOT..SPOT)
            .flatMap { i ->
                (-SPOT..SPOT).map { step(this[left + i, top + it], rest[left + i, top + it]) }
            }.average()
            .toFloat()
    }

    private fun PixelMap.most(rest: PixelMap): Int =
        (0 until width).maxOf { x -> (0 until height).maxOf { step(this[x, it], rest[x, it]) } }

    private fun tinted(
        rest: Color,
        strength: Float,
    ): Int = step(ink.copy(alpha = strength).compositeOver(rest), rest)

    private fun window(area: Rect): Bitmap {
        val bitmap = Bitmap.createBitmap(area.width(), area.height(), Bitmap.Config.ARGB_8888)
        var result = PixelCopy.ERROR_UNKNOWN
        repeat(TRIES) {
            val done = CountDownLatch(1)
            val heard = PixelCopy.OnPixelCopyFinishedListener { code -> result = code.also { done.countDown() } }
            PixelCopy.request(rule.activity.window, area, bitmap, heard, Handler(Looper.getMainLooper()))
            assertTrue("a screenshot", done.await(PATIENCE, TimeUnit.MILLISECONDS))
            if (result == PixelCopy.SUCCESS) return bitmap
        }
        throw AssertionError("no screenshot: $result")
    }

    private fun pageArea(): Rect {
        val at = rule.onNodeWithTag("page").fetchSemanticsNode().boundsInWindow
        return Rect(at.left.toInt(), at.top.toInt(), at.right.toInt(), at.bottom.toInt())
    }

    /** The system draws its ripple in its own time, so this looks at the window until [seen] is true. */
    private fun watch(
        limit: Long = PATIENCE,
        seen: (Bitmap) -> Boolean,
    ): Boolean {
        val area = pageArea()
        val end = SystemClock.uptimeMillis() + limit
        while (SystemClock.uptimeMillis() < end) if (seen(window(area))) return true
        return false
    }

    private fun Bitmap.at(
        x: Int,
        y: Int,
    ) = Color(getPixel(x, y))

    @Test
    fun offGlassAPressIsTheSystemsRipple() {
        systemAnimationsTake(SLOW)
        rule.setContent { Page(platform.style("opencode")) { Shape() } }
        rule.waitForIdle()
        val rest = window(pageArea())
        val unit = rule.density.density
        val margin = (16 * unit).toInt()
        val middle = rest.height / 2
        val (near, far) = margin + (30 * unit).toInt() to rest.width - margin - (8 * unit).toInt()

        fun Bitmap.spot(x: Int) =
            (-SPOT..SPOT)
                .flatMap { i ->
                    (-SPOT..SPOT).map {
                        step(at(x + i, middle + it), rest.at(x + i, middle + it))
                    }
                }.average()

        fun Bitmap.outside(): Int {
            val corner = margin + (2 * unit).toInt()
            val round = (0 until width step 3).flatMap { x -> listOf(x to margin / 2, x to height - margin / 2) }
            return (round + listOf(corner to corner, width - corner to corner)).maxOf { (x, y) -> step(at(x, y), rest.at(x, y)) }
        }

        rule.onNodeWithTag("shape").performTouchInput { down(Offset(30 * unit, centerY)) }
        var strongestOutside = 0
        val grows =
            watch {
                strongestOutside = maxOf(strongestOutside, it.outside())
                it.spot(near) >= it.spot(far) + 4
            }
        assertTrue("strongest at the touch", grows)
        // It fills the shape in the tint's colour, no stronger than it is asked for.
        val whole = tinted(rest.at(near, middle), overlay)
        var last: Bitmap? = null
        val fills =
            watch {
                strongestOutside = maxOf(strongestOutside, it.outside())
                last = it
                // The system's circle has a soft edge, which the ends of the shape keep.
                it.spot(far) >= whole * .3
            }
        assertTrue("fills the shape", fills)
        assertTrue("${last!!.spot(near)} of $whole", last!!.spot(near) <= whole + 1)
        assertTrue("outside: $strongestOutside", strongestOutside <= 1)
        rule.onNodeWithTag("shape").performTouchInput { up() }
        assertTrue("goes", watch { it.spot(near) < .5 && it.spot(far) < .5 })
    }

    @Test
    fun aQuickTapInAScrollingPageIsSeen() {
        systemAnimationsTake(SLOW)
        rule.setContent {
            Page(platform.style("opencode")) {
                Column(Modifier.height(200.dp).verticalScroll(rememberScrollState())) {
                    Shape()
                    Box(Modifier.size(200.dp, 600.dp))
                }
            }
        }
        rule.waitForIdle()
        val rest = window(pageArea())
        val at = Offset(rest.width / 2f, 48 * rule.density.density)
        rule.onNodeWithTag("shape").performTouchInput { click() }
        val seen = watch { step(it.at(at.x.toInt(), at.y.toInt()), rest.at(at.x.toInt(), at.y.toInt())) >= 8 }
        assertTrue(seen)
    }

    @Test
    fun onGlassTheWashGrowsAndIsNeverStronger() {
        var dark by mutableStateOf(false)
        var behind by mutableStateOf(Color.White)
        rule.setContent { key(dark, behind) { Page(platform.style("opencode"), dark, behind) { Shape(onGlass = true) } } }
        for (mode in listOf(false, true)) {
            for (backing in listOf(Color.White, Color.Black)) {
                rule.mainClock.autoAdvance = true
                dark = mode
                behind = backing
                rule.waitForIdle()
                val rest = shot()
                val wash = tinted(rest[rest.width / 2, rest.height / 2], GLASS_WASH)
                for (mouse in listOf(false, true)) {
                    val name = "dark $mode over $backing, mouse $mouse"
                    if (mouse) rule.onNodeWithTag("shape").performMouseInput { moveTo(center) }
                    rule.waitForIdle()
                    rule.mainClock.autoAdvance = false
                    val press = Offset(30 * rule.density.density, 40 * rule.density.density)
                    rule
                        .onNodeWithTag(
                            "shape",
                        ).let { if (mouse) it.performMouseInput { press() } else it.performTouchInput { down(press) } }
                    var grew = false
                    repeat(FRAMES) {
                        rule.mainClock.advanceTimeByFrame()
                        val now = shot()
                        assertTrue("$name, frame $it: ${now.most(rest)} of $wash", now.most(rest) <= wash + 1)
                        val (left, right) =
                            if (mouse) {
                                now.near(rest, .5f) to now.near(rest, .9f)
                            } else {
                                now.near(rest, .22f) to
                                    now.near(rest, .9f)
                            }
                        if (left >= right + 3) grew = true
                    }
                    assertTrue("$name grows from the touch", grew)
                    val settled = shot()
                    assertEquals("$name settles", wash.toFloat(), settled.near(rest, .22f), 1.01f)
                    assertEquals("$name fills", wash.toFloat(), settled.near(rest, .9f), 1.01f)
                    rule.onNodeWithTag("shape").let { if (mouse) it.performMouseInput { release() } else it.performTouchInput { up() } }
                    rule.mainClock.autoAdvance = true
                    rule.waitForIdle()
                    if (mouse) rule.onNodeWithTag("shape").performMouseInput { exit(Offset(-30f, -30f)) }
                    rule.waitForIdle()
                    assertTrue("$name goes", shot().most(rest) <= 1)
                }
            }
        }
    }

    @Test
    fun theWashBeginsAtTheTouchAlsoWhereTheTintIsSmaller() {
        rule.setContent {
            Page(platform.style("opencode"), behind = Color.White) {
                DSContainer(dsFill("surface").glass(DSTheme.colors, 0.dp), RoundedCornerShape(16.dp)) {
                    DSIconButton(
                        DSGlyph.close,
                        "Close",
                        {},
                        Modifier.testTag("shape"),
                        DSIconButtonEmphasis.tertiary,
                        label = DSIconButtonLabel.below,
                    )
                }
            }
        }
        val rest = shot()
        rule.mainClock.autoAdvance = false
        // On the words, which are not tinted.
        rule.onNodeWithTag("shape").performTouchInput { down(Offset(centerX, height - 4f)) }
        var least = Int.MAX_VALUE
        repeat(4) {
            rule.mainClock.advanceTimeByFrame()
            val now = shot()
            val column = rest.width / 2
            val changed = (0 until now.height).filter { y -> step(now[column, y], rest[column, y]) >= 4 }
            if (changed.isNotEmpty()) least = minOf(least, changed.first())
            if (it == 1) {
                assertTrue("tinted at the foot", changed.isNotEmpty())
                val edge = 34 * rule.density.density
                assertTrue("and not yet at the top: ${changed.first()}", changed.first() > edge)
            }
        }
        rule.onNodeWithTag("shape").performTouchInput { up() }
    }

    @Test
    fun flatIsAllThereAtOnceAndLeavesOverQuick() {
        // Or a slow screenshot between the touch and its end would count as a long press.
        pressClock = { rule.mainClock.currentTime }
        var onGlass by mutableStateOf(false)
        rule.setContent { key(onGlass) { Page(flat.style("opencode"), behind = Color.White) { Shape(onGlass) } } }
        for (glass in listOf(false, true)) {
            rule.mainClock.autoAdvance = true
            onGlass = glass
            rule.waitForIdle()
            val rest = shot()
            val whole = tinted(rest[rest.width / 2, rest.height / 2], if (glass) GLASS_WASH else overlay).toFloat()
            rule.mainClock.autoAdvance = false
            rule.onNodeWithTag("shape").performTouchInput { down(Offset(20f, 20f)) }
            repeat(2) { rule.mainClock.advanceTimeByFrame() }
            val first = shot()
            for (x in listOf(.22f, .5f, .9f)) assertEquals("glass $glass at $x", whole, first.near(rest, x), 1.01f)
            rule.onNodeWithTag("shape").performTouchInput { up() }
            // A quick tap still shows for 200 ms.
            rule.mainClock.advanceTimeBy(150)
            assertEquals("glass $glass, held", whole, shot().near(rest, .5f), 1.01f)
            var between = 0
            repeat(40) {
                rule.mainClock.advanceTimeByFrame()
                if (shot().near(rest, .5f) in 2f..whole - 2) between++
            }
            assertTrue("fades: $between", between >= 3)
            assertTrue("gone", shot().most(rest) <= 1)
        }
    }

    @Test
    fun aRestingMouseShowsItsStrengthAndATouchLeavesNothing() {
        var form by mutableStateOf("platform")
        var onGlass by mutableStateOf(false)
        var word by mutableStateOf("ghost")
        rule.setContent {
            key(form, onGlass, word) {
                Page((if (form == "flat") flat else platform).style("opencode"), behind = Color.White) { Shape(onGlass, word) }
            }
        }

        fun rests(
            name: String,
            strength: Float,
        ) {
            rule.waitForIdle()
            val rest = shot()
            val half = tinted(rest[rest.width / 2, rest.height / 2], strength).toFloat()
            rule.onNodeWithTag("shape").performMouseInput { moveTo(center) }
            rule.waitForIdle()
            val now = shot()
            for (x in listOf(.22f, .9f)) assertEquals("$name at $x", half, now.near(rest, x), 1.01f)
            rule.onNodeWithTag("shape").performMouseInput { exit(Offset(-30f, -30f)) }
            rule.waitForIdle()
            assertTrue("$name goes", shot().most(rest) <= 1)
        }
        rests("ripple", mouse)
        form = "flat"
        rests("flat", mouse)
        form = "platform"
        onGlass = true
        rests("glass", GLASS_WASH / 2)
        // On a wash of 6% it comes to 9% in all.
        word = "tonal"
        rests("a wash", 1 - (1 - .09f) / (1 - .06f))
        onGlass = false
        form = "flat"
        word = "ghost"
        rule.waitForIdle()
        val rest = shot()
        rule.onNodeWithTag("shape").performTouchInput { click() }
        rule.mainClock.advanceTimeBy(1000)
        rule.waitForIdle()
        assertTrue("after a touch", shot().most(rest) <= 1)
    }

    @Test
    fun whatIsDisabledOrLoadingShowsNothing() {
        // With the animations off there would be nothing to see in any case.
        systemAnimationsTake(1)
        var loading by mutableStateOf(false)
        rule.setContent {
            key(loading) {
                Page(platform.style("opencode")) { DSButton("Save", {}, Modifier.testTag("shape"), enabled = loading, loading = loading) }
            }
        }
        for (works in listOf(false, true)) {
            rule.mainClock.autoAdvance = false
            loading = works
            repeat(3) { rule.mainClock.advanceTimeByFrame() }
            val rest = window(pageArea())
            // Beside the spinner, which turns.
            val beside = (rest.width / 8 until rest.width / 3 step 4)
            rule.onNodeWithTag("shape").performMouseInput { moveTo(center) }
            rule.onNodeWithTag("shape").performTouchInput { down(center) }
            var most = 0

            fun look(now: Bitmap) {
                most = maxOf(most, beside.maxOf { x -> step(now.at(x, now.height / 3), rest.at(x, now.height / 3)) })
            }
            watch(600) { now ->
                look(now)
                false
            }
            // The finger is still down, so what comes would be there by now, also if that was time for one look only.
            look(window(pageArea()))
            assertTrue("loading $works: $most", most <= 1)
            rule.onNodeWithTag("shape").performTouchInput { up() }
        }
    }

    private companion object {
        /** OpenCode's `pressedOverlay`. */
        const val GLASS_WASH = .12f
        const val SPOT = 3
        const val FRAMES = 24
        const val SPEED = "animator_duration_scale"

        /** The ripple takes about half a second in its own time. */
        const val SLOW = 10

        /** In milliseconds, for what a busy machine does in its own time. */
        const val PATIENCE = 30_000L
        const val TRIES = 10
    }
}
