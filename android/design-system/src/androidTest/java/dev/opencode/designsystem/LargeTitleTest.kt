package dev.opencode.designsystem

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.layout.DSScreenScaffold
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarSize
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** A large title gives its room to the page when it folds. The page must not go back for it. */
class LargeTitleTest {
    @get:Rule
    val rule = createComposeRule()

    private val library = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext)
    private var page by mutableStateOf(Page(0.dp, 1f, 0))
    private var scroll = ScrollState(0)
    private lateinit var input: InputModeManager

    private data class Page(
        val content: Dp,
        val text: Float,
        val turn: Int,
    )

    private fun show() {
        rule.setContent {
            DSTheme(library.style("opencode")) {
                input = LocalInputModeManager.current
                key(page.turn) {
                    CompositionLocalProvider(LocalDensity provides Density(1f, page.text)) {
                        Box(Modifier.requiredSize(320.dp, 480.dp)) {
                            DSScreenScaffold(
                                modifier = Modifier.testTag("page"),
                                topBar = {
                                    DSTopBar(
                                        "Kept for Winter",
                                        Modifier.testTag("bar"),
                                        size = DSTopBarSize.large,
                                        scrolled =
                                            scroll.value > 0,
                                    )
                                },
                                scroll = scroll,
                            ) {
                                Column(Modifier.requiredHeight(page.content), Arrangement.SpaceBetween) {
                                    repeat(BUTTONS) { DSButton("$it", {}, Modifier.testTag("button $it")) }
                                    Box(Modifier.height(1.dp).testTag("end"))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /** A page [extra] longer than its room with the title whole. */
    private fun open(
        extra: Int,
        text: Float,
    ) {
        scroll = ScrollState(0)
        page = Page(2000.dp, text, page.turn + 1)
        rule.waitForIdle()
        page = page.copy(content = (2000 - scroll.maxValue + extra).dp)
        rule.waitForIdle()
        assertEquals(extra, scroll.maxValue)
    }

    /** Where the scroll and [tag] are for a while from now, which is one place. */
    private fun rests(
        what: String,
        tag: String,
    ): String? {
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        val places =
            List(60) {
                rule.mainClock.advanceTimeByFrame()
                scroll.value to
                    rule
                        .onNodeWithTag(tag)
                        .getUnclippedBoundsInRoot()
                        .top.value
                        .toInt()
            }.distinct()
        rule.mainClock.autoAdvance = true
        return "$what: $places".takeIf { places.size > 1 }
    }

    @Test
    fun theEndOfAPageThatIsHardlyTooLongIsReached() {
        show()
        val faults = mutableListOf<String>()
        for (text in listOf(1f, 2f)) {
            for (extra in listOf(1, 5, 10, 40, 80, 120, 160, 260)) {
                val ways =
                    mapOf(
                        "drag" to { repeat(3) { rule.onNodeWithTag("page").performTouchInput { swipeUp() } } },
                        "code" to {
                            repeat(2) {
                                rule.runOnIdle { runBlocking { scroll.scroll { scrollBy(10_000f) } } }
                                rule.waitForIdle()
                            }
                        },
                        "keyboard" to {
                            rule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
                            repeat(BUTTONS) { rule.onRoot().performKeyInput { pressKey(Key.Tab) } }
                        },
                    )
                ways.forEach { (way, go) ->
                    open(extra, text)
                    go()
                    val what = "$way, $extra more, text $text"
                    rests(what, "end")?.let { faults += it }
                    // Tab goes to the last button, just over the end, and not past it.
                    val left = scroll.maxValue - scroll.value
                    val last = rule.onNodeWithTag("button ${BUTTONS - 1}").getUnclippedBoundsInRoot()
                    if (if (way ==
                            "keyboard"
                        ) {
                            last.bottom > 480.dp
                        } else {
                            left > 0 || last.bottom > 480.dp
                        }
                    ) {
                        faults +=
                            "$what: $left left, the last ends at ${last.bottom}"
                    }
                }
            }
        }
        assertEquals("", faults.joinToString("\n"))
    }

    @Test
    fun theTitleOfALongPageFolds() {
        show()
        for (text in listOf(1f, 2f)) {
            open(600, text)
            rule.onNodeWithTag("page").performTouchInput { swipeUp() }
            rule.waitForIdle()
            assertTrue("${scroll.maxValue} at text $text", scroll.maxValue in 100..560)
        }
    }

    private fun to(place: Int) {
        rule.runOnIdle { runBlocking { scroll.scrollTo(place) } }
        rule.waitForIdle()
    }

    /** The lowest row of the bar in the middle. */
    private fun line() =
        rule
            .onNodeWithTag("bar")
            .captureToImage()
            .toPixelMap()
            .let { it[it.width / 2, it.height - 1] }

    @Test
    fun theTitleFoldsWhereThePageStaysMoreThanTheLeastTooLong() {
        show()
        for (text in listOf(1f, 2f)) {
            open(600, text)
            to(100)
            val title = 600 - scroll.maxValue
            open(title + 8, text)
            val still = line()
            to(20)
            assertEquals("8 more at text $text", title + 8, scroll.maxValue)
            assertNotEquals("the line under the bar at text $text", still, line())
            to(title + 8)
            assertEquals(title + 8, scroll.value)
            open(title + 9, text)
            to(5)
            assertEquals("9 more at text $text", 9, scroll.maxValue)
            to(1)
            assertEquals("folded until the start at text $text", 9, scroll.maxValue)
            to(0)
            assertEquals("back at the start at text $text", title + 9, scroll.maxValue)
        }
    }

    @Test
    fun whatGetsTheFocusComesToRest() {
        show()
        val faults = mutableListOf<String>()
        for (text in listOf(1f, 2f)) {
            for (extra in listOf(20, 60, 100, 140, 200, 300, 500)) {
                open(extra, text)
                rule.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
                repeat(BUTTONS) {
                    rule.onRoot().performKeyInput { pressKey(Key.Tab) }
                    rests("on to $it, $extra more, text $text", "button $it")?.let { fault -> faults += fault }
                }
                (BUTTONS - 2 downTo 0).forEach {
                    rule.onRoot().performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
                    rests("back to $it, $extra more, text $text", "button $it")?.let { fault -> faults += fault }
                }
            }
        }
        assertEquals("", faults.joinToString("\n"))
    }

    private companion object {
        const val BUTTONS = 5
    }
}
