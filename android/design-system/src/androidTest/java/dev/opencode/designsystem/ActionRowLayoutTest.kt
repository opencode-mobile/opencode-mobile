package dev.opencode.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.actions.DSActionRow
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSSplitButton
import dev.opencode.designsystem.components.actions.DSSplitButtonEmphasis
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.roundToInt

/** An Action Row as it is drawn. The sums themselves are in ActionRowTest, with the cases every platform shares. */
class ActionRowLayoutTest {
    @get:Rule
    val rule = createComposeRule()

    @After
    fun touchAgain() = InstrumentationRegistry.getInstrumentation().setInTouchMode(true)

    private val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")

    private var room by mutableStateOf(WIDE)

    /** Null is the density of the device. */
    private var density by mutableStateOf<Float?>(null)
    private var loading by mutableStateOf<String?>(null)
    private var enabled by mutableStateOf(true)
    private var menuTaps by mutableIntStateOf(0)
    private var nextTaps by mutableIntStateOf(0)
    private var made = 0

    private fun show(
        labels: List<String> = listOf("Deny", "Always", "Allow once"),
        settings: Map<String, Map<String, String>> = emptyMap(),
        direction: LayoutDirection = LayoutDirection.Ltr,
        scale: Float = 1f,
    ) = rule.setContent {
        CompositionLocalProvider(
            LocalLayoutDirection provides direction,
            LocalDensity provides Density(density ?: LocalDensity.current.density, scale),
        ) {
            DSTheme(style.withSettings(settings), dark = false) {
                Box(Modifier.background(Color.White).width(room).testTag("room")) {
                    DSActionRow {
                        // What a caller puts round it: the host of its menu.
                        Box {
                            DSSplitButton(
                                label = labels.first(),
                                onClick = {},
                                menuLabel = "More",
                                onMenuClick = { menuTaps++ },
                                emphasis = DSSplitButtonEmphasis.secondary,
                                longPress = true,
                                enabled = enabled,
                                loading = loading == labels.first(),
                            )
                            DisposableEffect(Unit) {
                                made++
                                onDispose {}
                            }
                        }
                        labels.drop(1).forEach { label ->
                            Box { DSButton(label, { nextTaps++ }, emphasis = DSButtonEmphasis.secondary, loading = loading == label) }
                        }
                    }
                }
            }
        }
    }

    private fun bounds(label: String): DpRect = rule.onNodeWithText(label).getUnclippedBoundsInRoot()

    private val menu: DpRect get() = rule.onNodeWithContentDescription("More").getUnclippedBoundsInRoot()

    /** The widths of the whole Split Button, its second half, and the two Buttons. */
    private fun widths() = listOf(menu.right - bounds("Deny").left, menu.width, bounds("Always").width, bounds("Allow once").width)

    private fun assertWidths(
        what: String,
        expected: List<Dp>,
    ) = expected.zip(widths()).forEach { (wanted, drawn) -> assertEquals(what, wanted.value, drawn.value, 0.8f) }

    private fun give(units: Int) {
        rule.runOnIdle { room = units.dp }
        rule.waitForIdle()
    }

    private fun words(label: String): TextLayoutResult {
        val found = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(label, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(found) }
        return found.single()
    }

    /** Every letter is on a line that fits. `hasVisualOverflow` says so of any label in the middle, whose paragraph is wider than its words. */
    private fun isWhole(label: String): Boolean =
        words(label).run {
            getLineEnd(lineCount - 1) == label.length &&
                (0 until lineCount).all { !isLineEllipsized(it) && getLineRight(it) - getLineLeft(it) <= size.width + 1 }
        }

    private fun isOneLine() = bounds("Deny").top == bounds("Allow once").top

    @Test
    fun theButtonsGiveUpRoomInStepsAndThenTheLineBreaks() {
        show()
        // Where a unit is no whole number of pixels, a width in units is rounded before the row gets it.
        (listOf(null) + DENSITIES).forEach {
            rule.runOnIdle {
                density = it
                room = WIDE
            }
            rule.waitForIdle()
            stepsThenTwoLines()
        }
    }

    /** Each part of a button is rounded to a pixel by itself. None of them may take the pixel its label needs. */
    @Test
    fun noLabelBreaksForAPixelWhileTheRowIsOneLine() {
        var labels by mutableStateOf(listOf("Deny", "Always", "Allow once"))
        var at by mutableStateOf(DENSITIES.first())
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(at, 1f)) {
                DSTheme(style) {
                    Box(Modifier.width(room)) {
                        DSActionRow {
                            DSSplitButton(labels[0], {}, "More", {})
                            DSButton(labels[1], {})
                            DSButton(labels[2], {})
                        }
                    }
                }
            }
        }
        var rows = 0
        listOf(labels, listOf("No", "Later", "Yes"), listOf("Refuse", "Each time", "Just now"), listOf("Stop", "Skip it", "Go on")).forEach { words ->
            DENSITIES.forEach { density ->
                rule.runOnIdle {
                    labels = words
                    at = density
                }
                var units = 320
                while (true) {
                    give(units)
                    if (bounds(words[0]).top != bounds(words[2]).top) break
                    words.forEach { assertTrue("$it at $density in $units", words(it).lineCount == 1 && isWhole(it)) }
                    assertTrue("$words at $density in $units", bounds(words[2]).right <= units.dp + 0.8.dp)
                    rows++
                    units--
                }
            }
        }
        assertTrue("$rows rows", rows > 500)
    }

    private fun stepsThenTwoLines() {
        val natural = widths()
        val need = (natural[0] + natural[2] + natural[3] + 16.dp).value.roundToInt()
        assertEquals(44f, natural[1].value, 0.8f)

        fun less(
            side: Int,
            half: Int,
        ) = listOf(natural[0] - (2 * side + half).dp, natural[1] - half.dp, natural[2] - (2 * side).dp, natural[3] - (2 * side).dp)
        val steps = listOf(0 to less(0, 0), 24 to less(4, 0), 36 to less(6, 0), 44 to less(6, 8))
        steps.forEachIndexed { at, (saved, expected) ->
            give(need - saved)
            assertTrue("one line with $saved less", isOneLine())
            assertWidths("$saved less", expected)
            assertEquals(room.value, bounds("Allow once").right.value, 0.8f)
            listOf("Deny", "Always", "Allow once").forEach {
                assertEquals(it, 1, words(it).lineCount)
                assertTrue(it, isWhole(it))
            }
            give(need - saved - 1)
            steps.getOrNull(at + 1)?.let { (next, tighter) ->
                assertTrue("one line with ${saved + 1} less", isOneLine())
                assertWidths("${saved + 1} less, as with $next", tighter)
            }
        }
        // One less than the last step: two filled lines, with the second half as wide as it was.
        assertTrue(!isOneLine())
        assertEquals(bounds("Deny").top, bounds("Always").top)
        assertEquals(room.value, bounds("Always").right.value, 0.8f)
        assertEquals(0f, bounds("Allow once").left.value, 0.4f)
        assertEquals(room.value, bounds("Allow once").width.value, 0.8f)
        assertEquals(44f, menu.width.value, 0.8f)
        assertEquals(8f, (bounds("Allow once").top - bounds("Deny").bottom).value, 0.8f)
    }

    /** With the least side room "No" would be narrower than a touch. */
    @Test
    fun aShortLabelKeepsATouchTarget() {
        show(labels = listOf("No", "Always", "Allow once"))

        fun main() = menu.left - rule.onNodeWithTag("room").getUnclippedBoundsInRoot().left
        val widest = (menu.right + bounds("Always").width + bounds("Allow once").width + 16.dp).value.roundToInt()
        (widest downTo widest - 40).forEach {
            give(it)
            val one = bounds("No").top == bounds("Allow once").top
            assertTrue("in $it: ${main()}", main() >= 43.5.dp)
            assertEquals("in $it", 1, words("No").lineCount)
            if (one) assertTrue("in $it", bounds("Allow once").right <= it.dp + 0.8.dp)
        }
        assertTrue("it has come to two lines", bounds("No").top != bounds("Allow once").top)
    }

    @Test
    fun itIsMirroredFromRightToLeft() {
        show(direction = LayoutDirection.Rtl)
        give(300)
        assertEquals(300f, bounds("Deny").right.value, 0.8f)
        assertEquals(0f, bounds("Allow once").left.value, 0.4f)
        assertTrue(menu.right <= bounds("Deny").left + 2.dp && bounds("Always").right < menu.left)
    }

    @Test
    fun loadingMovesNothingAndTurnsTheSecondHalfOff() {
        listOf(300, 264, 230).let { rooms ->
            show()
            rooms.forEach { units ->
                rule.runOnIdle { loading = null }
                give(units)
                val labels = listOf("Deny", "Always", "Allow once")
                val before = labels.map { bounds(it) } + menu
                labels.forEach { label ->
                    rule.runOnIdle { loading = label }
                    rule.waitForIdle()
                    assertEquals("$label in $units", before, labels.map { bounds(it) } + menu)
                }
            }
        }
        rule.runOnIdle { loading = "Deny" }
        rule.onNodeWithContentDescription("More").performTouchInput { click() }
        rule.runOnIdle { assertEquals(0, menuTaps) }
    }

    /** Loading keeps a button at its strength; off as well, it is faint as a whole: the second half with the first. */
    @Test
    fun aSplitButtonThatIsOffWhileItLoadsIsFaintInBothHalves() {
        show()

        fun ink(): Float {
            val map = rule.onNodeWithContentDescription("More").captureToImage().toPixelMap()
            return 1f - (map.width / 4 until map.width * 3 / 4).minOf { x -> (map.height / 4 until map.height * 3 / 4).minOf { y -> map[x, y].luminance() } }
        }
        val usual = ink()
        rule.runOnIdle { loading = "Deny" }
        rule.waitForIdle()
        assertEquals(usual, ink(), 0.02f)
        rule.runOnIdle { enabled = false }
        rule.waitForIdle()
        assertTrue("$usual, off ${ink()}", usual > 0.9f && ink() < 0.8f)
        rule.onNodeWithContentDescription("More").performTouchInput { click() }
        rule.runOnIdle { assertEquals(0, menuTaps) }
    }

    @Test
    fun aNewWidthKeepsTheButtonsAndTheFocus() {
        // A finger gives no button the focus.
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        show()
        rule.onNodeWithText("Deny").performSemanticsAction(SemanticsActions.RequestFocus)
        rule.onNodeWithText("Deny").assertIsFocused()
        listOf(300, 264, 200, 120, 320).forEach {
            give(it)
            rule.onNodeWithText("Deny").assertIsFocused()
        }
        rule.runOnIdle { assertEquals(1, made) }
    }

    @Test
    fun aTouchBesideTheNarrowSecondHalfOpensTheMenuAndOneOnTheNextButtonDoesNot() {
        show()
        val natural = widths()
        give((natural[0] + natural[2] + natural[3] + 16.dp).value.roundToInt() - 44)
        assertEquals(36f, menu.width.value, 0.8f)
        val beside = menu.right + 2.dp
        val middle = (menu.top + menu.bottom) / 2
        val next = bounds("Always").left + 1.dp
        rule.onNodeWithTag("room").performTouchInput { click(Offset(beside.toPx(), middle.toPx())) }
        rule.runOnIdle { assertEquals(1 to 0, menuTaps to nextTaps) }
        rule.onNodeWithTag("room").performTouchInput { click(Offset(next.toPx(), middle.toPx())) }
        rule.runOnIdle { assertEquals(1 to 1, menuTaps to nextTaps) }
    }

    @Test
    fun aStyleCanBreakTheLineAtOnceOrGiveEachALine() {
        show(settings = mapOf("actionRow" to mapOf("fit" to "wrap", "overflow" to "stack")))
        val natural = widths()
        val need = (natural[0] + natural[2] + natural[3] + 16.dp).value.roundToInt()
        give(need)
        assertTrue(isOneLine())
        give(need - 1)
        val tops = listOf("Deny", "Always", "Allow once").map { bounds(it).top }
        assertEquals(tops.sorted().distinct(), tops)
        listOf("Always", "Allow once").forEach { assertEquals(room.value, bounds(it).width.value, 0.8f) }
    }

    @Test
    fun aLabelThatIsTooLongForALineOfItsOwnWraps() {
        val long = listOf("Only on Saturday morning", "Whenever the others can come too", "Every weekend until the summer")
        var halves by mutableStateOf("joined")
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                DSTheme(style.withSettings(mapOf("splitButton" to mapOf("halves" to halves)))) {
                    Box(Modifier.width(240.dp)) {
                        DSActionRow {
                            DSSplitButton(long[0], {}, "More", {})
                            DSButton(long[1], {})
                            DSButton(long[2], {})
                        }
                    }
                }
            }
        }
        listOf("joined", "apart").forEach { kind ->
            rule.runOnIdle { halves = kind }
            rule.waitForIdle()
            long.forEach {
                assertTrue("$kind: $it", words(it).lineCount > 1 && isWhole(it))
                assertTrue("$kind: $it", bounds(it).height > 60.dp && bounds(it).right <= 240.5.dp)
            }
            assertEquals(menu.height.value, bounds(long[0]).height.value, 1f)
        }
    }

    /** As a Grid asks an item, and any parent with `IntrinsicSize.Min`. */
    @Test
    fun aParentThatAsksForTheLeastWidthGetsTheWidestButtonAndBreaksNoLabel() {
        val labels = listOf("Deny", "Always", "Allow once")
        var at by mutableStateOf(DENSITIES.first())
        var scale by mutableStateOf(1f)
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(at, scale)) {
                DSTheme(style) {
                    Box(Modifier.width(IntrinsicSize.Min).testTag("room")) {
                        DSActionRow {
                            DSSplitButton(labels[0], {}, "More", {})
                            DSButton(labels[1], {})
                            DSButton(labels[2], {})
                        }
                    }
                }
            }
        }
        DENSITIES.forEach { density ->
            listOf(1f, 2f).forEach { size ->
                rule.runOnIdle {
                    at = density
                    scale = size
                }
                rule.waitForIdle()
                val what = "$density, text $size"
                val row = rule.onNodeWithTag("room").getUnclippedBoundsInRoot()
                labels.forEach { assertTrue("$it at $what", words(it).lineCount == 1 && isWhole(it)) }
                assertEquals("$what: a line each", 3, labels.map { bounds(it).top }.distinct().size)
                // The widest label with its least side room, and nothing beside it.
                val widest = words("Allow once").run { (getLineRight(0) - getLineLeft(0)) / density }
                assertEquals("$what: room for a label of $widest", widest + 2 * 10, row.width.value, 1.1f)
            }
        }
    }

    private companion object {
        val WIDE = 400.dp

        /** Of phones, and of a phone with its display size changed. */
        val DENSITIES = listOf(2f, 2.625f, 2.75f, 2.8125f, 3f)
    }
}
