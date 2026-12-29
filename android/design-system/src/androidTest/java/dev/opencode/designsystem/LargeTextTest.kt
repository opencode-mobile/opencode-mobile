package dev.opencode.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.navigation.DSTabBar
import dev.opencode.designsystem.components.navigation.DSTabBarItem
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSSurfaceLevel
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** What is laid out or drawn, and so cannot be asked of a function. */
class LargeTextTest {
    @get:Rule
    val rule = createComposeRule()

    private val library = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext)
    private var scale by mutableStateOf(1f)

    private fun show(content: @Composable () -> Unit) =
        rule.setContent {
            DSTheme(library.styles.first()) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale), content = content)
            }
        }

    private fun widths(items: List<DSTabBarItem>): List<Dp> {
        rule.waitForIdle()
        return items.map { rule.onNodeWithContentDescription(it.accessibilityLabel).getUnclippedBoundsInRoot().width }
    }

    @Test
    fun aTabBarWhoseLabelsDoNotFitKeepsOnlyTheSelectedOne() {
        val items =
            listOf(
                DSTabBarItem(DSGlyph.home, "Today"),
                DSTabBarItem(DSGlyph.inbox, "Messages", badge = 12),
                DSTabBarItem(DSGlyph.users, "Neighbours"),
                DSTabBarItem(DSGlyph.settings, "Settings"),
            )
        var selected by mutableIntStateOf(0)
        val touch =
            library.styles
                .first()
                .size.touch
        show { Box(Modifier.width(360.dp)) { DSTabBar(items, selected, { selected = it }) } }
        val even = widths(items)
        assertTrue("they share the bar while the labels fit: $even", even.all { it > touch * 1.5f && it - even.first() < 1.dp })
        scale = 2f
        val first = widths(items)
        val expected = listOf(touch * 1.5f, touch, touch)
        assertTrue(
            "the others are as small as a touch: $first",
            first.drop(1).zip(expected).all { (it, wide) ->
                it - wide in (-1).dp..1.dp
            },
        )
        assertTrue("the selected one takes the rest: $first", first[0] > touch * 2)
        selected = 2
        val third = widths(items)
        assertTrue("and so does the next one: $third", third[2] > touch * 2 && third[0] < touch * 1.1f)
    }

    @Test
    fun theCornersOfAnItemStayClearOfItsLabelInATabBarWithTheLargestText() {
        val items = listOf("Home", "Inbox", "Plans", "Profile").map { DSTabBarItem(DSGlyph.home, it) }
        scale = 2f
        rule.setContent {
            DSTheme(library.style("linear"), dark = false) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                    Box(Modifier.width(360.dp)) { DSTabBar(items, 0, {}) }
                }
            }
        }
        rule.waitForIdle()
        val item = rule.onNodeWithContentDescription("Home").captureToImage().toPixelMap()

        fun at(units: Int) = (units * rule.density.density).toInt()
        val height = library.style("linear").size.row
        assertTrue("the item is taller than the style's: ${item.height}", item.height > with(rule.density) { (height + 10.dp).toPx() })
        // Inside corners of half the usual height, and outside those of half its own.
        assertEquals("its corner", item[at(4), item.height / 2], item[at(8), at(8)])
    }

    @Test
    fun aCountStaysInsideATabBarWithTheLargestText() {
        val items = listOf(DSTabBarItem(DSGlyph.home, "Home"), DSTabBarItem(DSGlyph.inbox, "Post", badge = 120))
        var style by mutableStateOf(library.styles.first())
        rule.setContent {
            DSTheme(style) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                    Box(
                        Modifier
                            .testTag("room")
                            .background(Color.Magenta)
                            .padding(top = 40.dp)
                            .width(360.dp),
                    ) { DSTabBar(items, 0, {}) }
                }
            }
        }
        listOf("opencode", "hex", "wise", "spotify").forEach { id ->
            style = library.style(id)
            listOf(1f, 2f).forEach {
                scale = it
                rule.waitForIdle()
                val pixels = rule.onNodeWithTag("room").captureToImage().toPixelMap()
                val end = with(rule.density) { 40.dp.roundToPx() } - 1
                val drawn = (0 until end).count { y -> (0 until pixels.width).any { x -> pixels[x, y] != Color.Magenta } }
                assertEquals("$id at $it: rows drawn above the bar", 0, drawn)
            }
        }
    }

    @Test
    fun anAvatarKeepsItsSizeAndItsLettersStandClearOfItsEdge() {
        var letters by mutableStateOf("M")
        show {
            Box(Modifier.padding(8.dp)) { DSAvatar(letters, size = DSAvatarSize.small, accessibilityLabel = "Someone") }
        }
        val before = rule.onNodeWithContentDescription("Someone").getUnclippedBoundsInRoot().width
        scale = 2f
        listOf("M", "MW", "+99").forEach {
            letters = it
            rule.waitForIdle()
            val avatar = rule.onNodeWithContentDescription("Someone")
            assertEquals(before, avatar.getUnclippedBoundsInRoot().width)
            val pixels = avatar.captureToImage().toPixelMap()
            val middle = pixels.height / 2
            val ground = pixels[pixels.width / 2, pixels.height / 8]
            // The outer eighth on either side, past the line round it, shows nothing but the fill.
            val clear = (pixels.width / 16..pixels.width / 8).flatMap { x -> listOf(x, pixels.width - 1 - x) }
            assertTrue("$it is not cut", clear.all { x -> pixels[x, middle] == ground })
        }
    }

    @Test
    fun aSunkenSurfaceInARaisedOneHasTheColourItHasOnThePage() {
        var style by mutableStateOf(library.styles.first())
        var theme by mutableStateOf<String?>(null)
        rule.setContent {
            DSTheme(style, theme, dark = true) {
                Box(Modifier.background(DSTheme.colors.bg)) {
                    DSSurface(Modifier.testTag("page"), level = DSSurfaceLevel.sunken) { Box(Modifier.padding(24.dp)) }
                }
                DSSurface(Modifier.padding(top = 100.dp), level = DSSurfaceLevel.raised) {
                    DSSurface(Modifier.testTag("deep"), level = DSSurfaceLevel.sunken) { Box(Modifier.padding(24.dp)) }
                }
            }
        }
        listOf("linear" to null, "wise" to "green").forEach { (id, themeId) ->
            style = library.style(id)
            theme = themeId
            rule.waitForIdle()
            val (page, deep) =
                listOf("page", "deep").map { tag ->
                    rule
                        .onNodeWithTag(tag)
                        .captureToImage()
                        .toPixelMap()
                        .let { it[it.width / 2, it.height / 2] }
                }
            assertEquals(id, page, deep)
        }
    }
}
