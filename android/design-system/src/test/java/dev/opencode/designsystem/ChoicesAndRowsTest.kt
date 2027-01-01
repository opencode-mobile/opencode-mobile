package dev.opencode.designsystem

import androidx.compose.animation.core.SpringSpec
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.data.DSCodeRun
import dev.opencode.designsystem.components.data.cardFill
import dev.opencode.designsystem.components.data.cardTitle
import dev.opencode.designsystem.components.data.inColours
import dev.opencode.designsystem.components.data.linesTaken
import dev.opencode.designsystem.components.data.pressedSize
import dev.opencode.designsystem.components.lists.ChevronPlace
import dev.opencode.designsystem.components.lists.DSFeatureItemTone
import dev.opencode.designsystem.components.lists.featureFill
import dev.opencode.designsystem.components.lists.featureTitle
import dev.opencode.designsystem.components.lists.firstStrongDirection
import dev.opencode.designsystem.components.lists.leastHeight
import dev.opencode.designsystem.components.lists.treeRowFill
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.spec.DSCodeSnippetLook
import dev.opencode.designsystem.spec.DSLook
import dev.opencode.designsystem.spec.DSSelectableCardLook
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Feature Item, Selectable Card, Code Snippet and Tree Row as the app has them, and that the other styles keep theirs. */
class ChoicesAndRowsTest {
    private val library = bundledLibrary()

    /** OpenCode with choices and a snippet as an app may have them. No shipped style says these. */
    private val openCode =
        openCodeOver(
            """
            {
              "platforms": { "android": {
                "moves": {
                  "selectableCard": { "press": { "spring": 162, "damping": 0.62 } }
                },
                "looks": {
                  "selectableCard": { "opencode.option": { "titleText": "body", "titleWeight": "semibold", "tagGap": "xxs" } }
                },
                "between": {
                  "selectableCard": { "opencode.option": { "pressScale": 0.98 } }
                },
                "components": {
                  "featureItem": { "titleText": "body", "titleWeight": "semibold", "bodyColor": "textSubtle" }
                }
              } },
              "tint": {
                "featureItem": { "success": 0.14 }
              },
              "between": {
                "codeSnippet": { "radius": 10 },
                "featureItem": { "gap": 14 },
                "selectableCard": { "previewGap": 10, "opencode.option": { "radius": 14, "minHeight": 72, "disabled": 0.5 } }
              },
              "looks": {
                "codeSnippet": { "opencode.quiet": { "fill": "quiet" } },
                "selectableCard": { "opencode.option": { "stroke": "hairline", "selected": "wash", "ringColor": "glyphFaint", "bodyColor": "textSubtle", "gap": "md" } }
              },
              "components": {
                "featureItem": { "iconContainer": "surface", "radius": "md", "titleText": "bodyStrong" },
                "selectableCard": { "stroke": "none", "gap": "sm" },
                "codeSnippet": { "fill": "surface" }
              }
            }
            """,
        )
    private val linear = library.style("linear")
    private val colors = openCode.themes.first().light

    private fun <T> look(
        component: String,
        style: DSStyle = openCode,
        look: DSLook? = null,
        read: @Composable (DSComponentStyle) -> T,
    ): T {
        val results = mutableListOf<T>()
        compose { DSTheme(style, dark = false) { results += read(DSTheme.component(component, look)) } }
        return results.single()
    }

    // Feature Item

    @Test
    fun `the box of a success is a tint of it on a surface, and elsewhere only the icon is green`() {
        val neutral = look("featureItem") { it.featureFill() }
        assertEquals(colors.surface to colors.text, neutral.background to neutral.content)
        val success = look("featureItem") { it.featureFill(DSFeatureItemTone.success) }
        assertEquals(colors.success.copy(alpha = 0.14f) to colors.success, success.background to success.content)
        assertEquals(0.dp, success.borderWidth)

        val soft = openCode.withSettings(mapOf("featureItem" to mapOf("iconContainer" to "tonal")))
        val (rest, green) = look("featureItem", soft) { it.featureFill() to it.featureFill(DSFeatureItemTone.success) }
        assertEquals(rest.background to colors.success, green.background to green.content)
    }

    @Test
    fun `title and body read from the side that the first letter of the two asks for`() {
        assertEquals(TextDirection.Ltr, firstStrongDirection("Start a session", "\u05E9\u05DC\u05D5\u05DD"))
        assertEquals(TextDirection.Rtl, firstStrongDirection("12: ", "\u05E9\u05DC\u05D5\u05DD, hello"))
        assertEquals(TextDirection.Content, firstStrongDirection("12 %", ""))
    }

    @Test
    fun `a title has the size of its role and the weight that the style asks for`() {
        val body = openCode.type.body.text
        val feature = look("featureItem") { it.featureTitle() }.text
        val card = look("selectableCard", look = option) { it.cardTitle() }.text
        val strong = body.copy(fontWeight = FontWeight.SemiBold)
        assertEquals(strong to strong, feature to card)
        val usual = look("featureItem", linear) { it.featureTitle().text to it.text("titleText").text }
        assertEquals(usual.second, usual.first)
        val plain = look("selectableCard") { it.cardTitle().text to it.text("titleText").text }
        assertEquals(plain.second, plain.first)
    }

    // Selectable Card

    private val option = DSSelectableCardLook.own("opencode.option")

    @Test
    fun `a chosen card in a wash keeps the colour of its words`() {
        val chosen = look("selectableCard", look = option) { it.cardFill(selected = true) }
        assertEquals(listOf(colors.accentSoft, colors.text, colors.accentText), listOf(chosen.background, chosen.content, chosen.border))
        assertEquals(2.dp, chosen.borderWidth)
        val rest = look("selectableCard", look = option) { it.cardFill(selected = false) }
        assertEquals(listOf(colors.surface, colors.text, colors.border), listOf(rest.background, rest.content, rest.border))
        assertEquals(1.dp, rest.borderWidth)
    }

    @Test
    fun `an option has sizes of its own, and the usual card has not`() {
        fun sizes(look: DSLook?) =
            look("selectableCard", look = look) { style -> listOf("radius", "minHeight", "disabled").map { style.sizeBetween(it) } }
        assertEquals(listOf(14.dp, 72.dp, 0.5f.dp), sizes(option))
        assertEquals(listOf(null, null, null), sizes(null))
        assertEquals(colors["glyphFaint"], look("selectableCard", look = option) { it.color("ringColor") })
        assertEquals("radio" to "end", look("selectableCard", look = option) { it.option("mark") to it.option("previewPlace") })
        assertEquals("check" to "below", look("selectableCard") { it.option("mark") to it.option("previewPlace") })
    }

    @Test
    fun `a pressed card moves on a spring of its style, and otherwise as every control does`() {
        val own = look("selectableCard") { it.move("press", DSTheme.motion.quickSpec<Float>()) } as SpringSpec
        assertEquals(0.62f, own.dampingRatio)
        val usual = linear.motion.quickSpec<Float>()
        assertEquals(usual, look("selectableCard", linear) { it.move("press", usual) })
    }

    @Test
    fun `only an option shrinks by a size of its own, and not with the press of the system`() {
        assertEquals(0.98f, look("selectableCard", look = option) { it.pressedSize() })
        assertNull(look("selectableCard") { it.pressedSize() })
        assertNull(look("selectableCard", linear) { it.pressedSize() })
        val system = openCode.withSettings(mapOf("selectableCard" to mapOf("press" to "system")))
        assertNull(look("selectableCard", system, option) { it.pressedSize() })
    }

    // Code Snippet

    @Test
    fun `runs keep their colours, and one without a colour has none of its own`() {
        val text = listOf(DSCodeRun("val", Color.Red), DSCodeRun(" a = "), DSCodeRun("1", Color.Blue)).inColours()
        assertEquals("val a = 1", text.text)
        assertEquals(
            listOf(Triple(0, 3, Color.Red), Triple(8, 9, Color.Blue)),
            text.spanStyles.map { Triple(it.start, it.end, it.item.color) },
        )
    }

    @Test
    fun `a line that wraps takes the ground of all its lines`() {
        // Ten letters fit one drawn line.
        val drawn = { offset: Int -> if (offset <= 10) offset / 11 else 1 + (offset - 11) / 10 }
        assertEquals(listOf(1, 2), "0123456789\n0123456789abc".linesTaken(drawn))
        assertEquals(listOf(1), "".linesTaken { 0 })
    }

    @Test
    fun `the quiet look of a snippet changes its ground alone`() {
        val quiet = DSCodeSnippetLook.own("opencode.quiet")
        assertEquals(colors.surfaceQuiet, look("codeSnippet", look = quiet) { dsFill(it.option("fill")) }.background)
        assertEquals(colors.surface, look("codeSnippet") { dsFill(it.option("fill")) }.background)
        listOf(quiet, null).forEach { look ->
            assertEquals(12.dp to 10.dp, look("codeSnippet", look = look) { it.sizeBetween("padX") to it.sizeBetween("padY") })
        }
        assertNull(look("codeSnippet", linear) { it.sizeBetween("padX") })
    }

    // Tree Row

    @Test
    fun `a row is as low as its style says, and otherwise a target`() {
        assertEquals(36.dp to 48.dp, look("treeRow", ownTreeRow) { it.leastHeight(two = false) to it.leastHeight(two = true) })
        assertEquals(36.dp to 36.dp, look("treeRow") { it.leastHeight(two = false) to it.leastHeight(two = true) })
        val usual = look("treeRow", linear) { it.leastHeight(two = false) to it.leastHeight(two = true) }
        assertEquals(linear.size.row to linear.size.row, usual)
    }

    @Test
    fun `a chevron with as much room on both sides is in the middle of its place`() {
        val app = ChevronPlace(before = 2.dp, chevron = 16.dp, after = 2.dp)
        assertEquals(20.dp to 0f, app.width to app.bias)
        val atEnd = ChevronPlace(before = 12.dp, chevron = 16.dp, after = 0.dp)
        assertEquals(28.dp to 1f, atEnd.width to atEnd.bias)
        assertEquals(0f, ChevronPlace(0.dp, 16.dp, 0.dp).bias)
    }

    @Test
    fun `a selected row on a surface keeps the colour of its words`() {
        val chosen = look("treeRow") { treeRowFill(selected = true, tonal = false, surface = true) }
        assertEquals(colors.surface to colors.text, chosen.background to chosen.content)
        assertEquals(0f, look("treeRow") { treeRowFill(selected = false, tonal = false, surface = true) }.background.alpha)
        assertEquals(colors["glyphMuted"], look("treeRow", ownTreeRow) { it.color("chevronColor") })
        assertEquals(colors.textFaint, look("treeRow", ownTreeRow) { it.color("subtitleColor") })
        assertEquals(colors.textMuted, look("treeRow") { it.color("subtitleColor") })
    }

    /** A style that says of a Tree Row what no shipped one does. */
    private val ownTreeRow =
        libraryWith(
            """{ "groups": [], "components": [ { "id": "treeRow", "title": "Tree Row", "group": "g", "wave": 1, "summary": "",
            "style": { "chevronColor": { "options": ["textMuted", "glyphMuted"], "default": "textMuted" },
            "subtitleColor": { "options": ["textMuted", "textFaint"], "default": "textMuted" } },
            "between": { "height": [28, 64], "heightTwo": [28, 80] } } ] }""",
            """{ "treeRow": { "chevronColor": "glyphMuted", "subtitleColor": "textFaint" } },
            "between": { "treeRow": { "height": 36, "heightTwo": 48 } }""",
        ).defaultStyle
}
