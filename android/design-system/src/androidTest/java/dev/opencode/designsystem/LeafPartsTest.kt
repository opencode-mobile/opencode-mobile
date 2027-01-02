package dev.opencode.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.data.DSPageIndicator
import dev.opencode.designsystem.components.feedback.DSEmptyState
import dev.opencode.designsystem.components.feedback.DSInlineNotice
import dev.opencode.designsystem.components.feedback.DSInlineNoticeEmphasis
import dev.opencode.designsystem.components.feedback.DSInlineNoticeTone
import dev.opencode.designsystem.components.feedback.DSSpinner
import dev.opencode.designsystem.components.feedback.DSSpinnerSize
import dev.opencode.designsystem.components.inputs.DSSegment
import dev.opencode.designsystem.components.inputs.DSSegmentedControl
import dev.opencode.designsystem.components.inputs.DSSegmentedControlWidth
import dev.opencode.designsystem.components.lists.DSKeyValueRow
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The small parts of the OpenCode style, laid out as the app has them. */
class LeafPartsTest {
    @get:Rule
    val rule = createComposeRule()

    private val library = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext)
    private var text by mutableStateOf(1f)

    private fun show(
        style: DSStyle = library.style("opencode"),
        content: @Composable () -> Unit,
    ) = rule.setContent {
        DSTheme(style) {
            CompositionLocalProvider(LocalDensity provides Density(1f, text)) { Box(Modifier.width(320.dp)) { content() } }
        }
    }

    private fun bounds(tag: String) = rule.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()

    private fun assertNear(
        what: String,
        expected: Dp,
        actual: Dp,
    ) = assertEquals(what, expected.value, actual.value, 1f)

    @Test
    fun aSegmentedControlGrowsWithWhatItSays() {
        var label by mutableStateOf("All")
        show {
            DSSegmentedControl(
                listOf(DSSegment(label, identifier = "a"), DSSegment("B", identifier = "b")),
                selected = 0,
                onSelect = {},
                modifier = Modifier.testTag("control"),
                width = DSSegmentedControlWidth.fill,
            )
        }
        rule.waitForIdle()
        assertNear("one line", 36.dp, bounds("control").height)
        label = "Everything there is to see"
        for (scale in listOf(1f, 2f)) {
            text = scale
            rule.waitForIdle()
            assertTrue("more lines at $scale", bounds("control").height > 36.dp)
            assertNear("equally wide at $scale", bounds("a").width, bounds("b").width)
        }
    }

    @Test
    fun aSegmentSaysItsCountAndIsChosen() {
        var chosen by mutableIntStateOf(0)
        show {
            DSSegmentedControl(
                listOf(
                    DSSegment("All", identifier = "a"),
                    DSSegment("Open", count = 3, unseen = true, unseenLabel = "New", identifier = "b"),
                ),
                selected = chosen,
                onSelect = { chosen = it },
            )
        }
        rule.onNodeWithTag("b").assertContentDescriptionEquals("Open, 3, New").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("b").assertIsSelected()
        assertEquals(1, chosen)
    }

    @Test
    fun aLineOverTheRowsTakesNoRoom() {
        show(library.style("opencode").withSettings(mapOf("listGroup" to mapOf("strokePlace" to "over")))) {
            Column {
                DSListGroup(Modifier.testTag("over")) { row { Spacer(Modifier.fillMaxWidth().height(40.dp).testTag("row")) } }
            }
        }
        assertNear("as tall as its row", 40.dp, bounds("over").height)
        assertNear("as wide as its row", bounds("over").width, bounds("row").width)
    }

    @Test
    fun aLineBesideTheRowsTakesRoom() {
        show(library.style("opencode").withSettings(mapOf("listGroup" to mapOf("strokePlace" to "beside")))) {
            DSListGroup(Modifier.testTag("beside")) { row { Spacer(Modifier.fillMaxWidth().height(40.dp).testTag("row")) } }
        }
        assertTrue(bounds("beside").width > bounds("row").width)
    }

    @Test
    fun aRowWithAnIdKeepsWhatItHolds() {
        var ids by mutableStateOf(listOf("a", "b"))
        val made = mutableMapOf<String, Any>()
        show {
            DSListGroup {
                ids.forEach { id ->
                    row(id) {
                        val held = remember { Any() }
                        made[id] = held
                        Spacer(Modifier.size(10.dp))
                    }
                }
            }
        }
        rule.waitForIdle()
        val before = made.toMap()
        ids = listOf("c", "b", "a")
        rule.waitForIdle()
        assertTrue(before.all { (id, held) -> made[id] === held })
    }

    @Test
    fun aLongValueStaysBesideItsKey() {
        show {
            DSKeyValueRow("Directory", "a value of many words that does not fit on one line beside its key", Modifier.testTag("row"))
        }
        val key = rule.onNodeWithText("Directory", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val value = rule.onNodeWithText("a value", substring = true, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue("$value beside $key", value.left >= key.right + 8.dp && value.top == key.top)
    }

    @Test
    fun theActionOfANoticeStandsUnderItsWords() {
        show {
            DSInlineNotice(
                title = null,
                modifier = Modifier.testTag("notice"),
                body = "The connection was lost, and what you wrote is kept until it is back again.",
                tone = DSInlineNoticeTone.danger,
                actionContent = { Spacer(Modifier.size(60.dp, 20.dp).testTag("action")) },
            )
        }
        val notice = bounds("notice")
        val action = bounds("action")
        assertNear("16 from the start", 16.dp, action.left - notice.left)
        assertNear("12 from the bottom", 12.dp, notice.bottom - action.bottom)
        val said = rule.onNodeWithTag("notice").fetchSemanticsNode().config
        assertEquals("It is heard at once", LiveRegionMode.Assertive, said[SemanticsProperties.LiveRegion])
    }

    @Test
    fun aPlainNoticeIsTheWordsAlone() {
        show {
            Column {
                DSInlineNotice(null, Modifier.testTag("plain"), body = "Saved", emphasis = DSInlineNoticeEmphasis.plain)
                DSInlineNotice(null, Modifier.testTag("soft"), body = "Saved")
            }
        }
        assertNear("24 for the padding", bounds("plain").height + 24.dp, bounds("soft").height)
    }

    /** `accent` with and without a ground: where the words begin says whether a picture has its room, and the pixels that it is drawn. */
    @Test
    fun aNoticeHasItsPictureAlsoWithoutAGround() {
        var accent by mutableStateOf("icon")
        var emphasis by mutableStateOf(DSInlineNoticeEmphasis.plain)
        var tone by mutableStateOf(DSInlineNoticeTone.danger)
        var glyph by mutableStateOf<DSGlyph?>(null)
        rule.setContent {
            DSTheme(library.style("opencode").withSettings(mapOf("inlineNotice" to mapOf("accent" to accent)))) {
                CompositionLocalProvider(LocalDensity provides Density(1f)) {
                    Box(Modifier.width(320.dp)) {
                        DSInlineNotice("Words", Modifier.testTag("notice"), tone = tone, glyph = glyph, emphasis = emphasis)
                    }
                }
            }
        }

        fun check(
            picture: Boolean,
            bar: Boolean = false,
        ) {
            rule.waitForIdle()
            val name = "$accent, $emphasis, $tone, $glyph"
            val side = if (emphasis == DSInlineNoticeEmphasis.plain) 0 else 16
            val words = rule.onNodeWithText("Words", useUnmergedTree = true).getUnclippedBoundsInRoot()
            if (!bar) assertNear(name, (side + if (picture) 32 else 0).dp, words.left - bounds("notice").left)
            val pixels = rule.onNodeWithTag("notice").captureToImage().toPixelMap()
            val ground = pixels[side + 24, pixels.height - 3]
            val drawn = (side until side + 20).any { x -> (4 until pixels.height - 4).any { pixels[x, it] != ground } }
            if (picture) assertTrue(name, drawn)
            val said = rule.onNodeWithTag("notice").fetchSemanticsNode().config
            assertTrue("The picture says nothing: $name", SemanticsProperties.ContentDescription !in said)
        }

        val wrong = DSInlineNoticeTone.entries - DSInlineNoticeTone.neutral
        for (ground in listOf(DSInlineNoticeEmphasis.plain, DSInlineNoticeEmphasis.soft)) {
            emphasis = ground
            accent = "icon"
            for (each in DSInlineNoticeTone.entries) {
                tone = each
                check(picture = true)
            }
            accent = "iconUnlessNeutral"
            for (each in wrong) {
                tone = each
                check(picture = true)
            }
            tone = DSInlineNoticeTone.neutral
            check(picture = false)
            glyph = DSGlyph.home
            check(picture = true)
            accent = "none"
            check(picture = false)
            glyph = null
            accent = "bar"
            tone = DSInlineNoticeTone.danger
            check(picture = false, bar = ground != DSInlineNoticeEmphasis.plain)
        }
    }

    @Test
    fun aNoticeThatReportsIsHeardInAnotherStyle() {
        show(library.style("linear")) { DSInlineNotice("Saved", Modifier.testTag("notice")) }
        assertTrue(SemanticsProperties.LiveRegion in rule.onNodeWithTag("notice").fetchSemanticsNode().config)
    }

    @Test
    fun anEmptyStateHasItsRoom() {
        // OpenCode's own has none above and below.
        val roomy = """{ "components": { "emptyState": { "padY": "xl" } } }"""
        show(openCodeOver(InstrumentationRegistry.getInstrumentation().targetContext, roomy)) {
            DSEmptyState(
                title = "Nothing here",
                modifier = Modifier.testTag("state"),
                body = "Add the first one",
                showsGlyph = false,
                actionContent = { Spacer(Modifier.fillMaxWidth().height(30.dp).testTag("first")) },
                secondaryActionContent = { Spacer(Modifier.fillMaxWidth().height(30.dp).testTag("second")) },
            )
        }
        val title = rule.onNodeWithText("Nothing here").getUnclippedBoundsInRoot()
        val body = rule.onNodeWithText("Add the first one").getUnclippedBoundsInRoot()
        assertNear("24 above", bounds("state").top + 24.dp, title.top)
        assertNear("title to body", 8.dp, body.top - title.bottom)
        assertNear("body to action", 20.dp, bounds("first").top - body.bottom)
        assertNear("action to action", 8.dp, bounds("second").top - bounds("first").bottom)
        assertNear("20 at the sides", 320.dp - 40.dp, bounds("first").width)
    }

    @Test
    fun aPagePillAndALoaderHaveTheirSizes() {
        val sizes = """{ "between": { "pageIndicator": { "dot": 7, "gap": 6, "wide": 18 } } }"""
        show(openCodeOver(InstrumentationRegistry.getInstrumentation().targetContext, sizes)) {
            Column {
                DSPageIndicator(3, 2, Modifier.testTag("pages"))
                DSSpinner(Modifier.testTag("loader"), size = DSSpinnerSize.xl)
            }
        }
        assertNear("two dots, a pill and two gaps", 44.dp, bounds("pages").width)
        assertNear("high", 7.dp, bounds("pages").height)
        assertNear("loader", 32.dp, bounds("loader").width)
    }
}
