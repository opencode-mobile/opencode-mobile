package dev.opencode.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.opencode.designsystem.components.inputs.FieldLook
import dev.opencode.designsystem.components.inputs.background
import dev.opencode.designsystem.components.inputs.ink
import dev.opencode.designsystem.components.inputs.restingLineColor
import dev.opencode.designsystem.components.overlays.ground
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.fill
import dev.opencode.designsystem.draw.isTrimmed
import dev.opencode.designsystem.draw.tint
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSSolidBorder
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTextSize
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.DSThemeChoice
import dev.opencode.designsystem.theme.LocalDSContentColor
import dev.opencode.designsystem.theme.with
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the library draws for an app that it follows: `platforms`, the text size of the host, and the quiet grounds and lines. */
class PlatformTest {
    private val library = bundledLibrary()
    private val openCode = library.style("opencode")
    private val catalog =
        """
        { "groups": [], "components": [
          { "id": "switch", "title": "Switch", "group": "inputs", "looks": ["quiet"], "style": {
            "onColor": { "options": ["accent", "primary", "success"], "default": "accent" },
            "stroke": { "type": "stroke", "default": "none" } } } ] }
        """.trimIndent()

    private fun DSStyle.roles() =
        library.catalog.settingTypes
            .getValue("text")
            .mapNotNull { type[it] }

    private fun DSStyle.component(id: String) = DSComponentStyle(id, this, themes.first().light)

    @Test
    fun `what a style says for Android comes after a look and before the style's own`() {
        fun value(
            platform: String,
            look: String? = null,
        ) = libraryWith(
            catalog,
            """{ "switch": { "onColor": "primary", "stroke": "thin" } }, "looks": { "switch": { "quiet": { "onColor": "success" } } },
            "platforms": { "$platform": { "components": { "switch": { "onColor": "accent" } } } }""",
        ).defaultStyle.settings("switch", look).associate { it.key to it.value }

        assertEquals(mapOf("onColor" to "accent", "stroke" to "thin"), value("android"))
        assertEquals("success", value("android", "quiet")["onColor"])
        assertEquals("What it says for another platform is nothing here", "primary", value("ios")["onColor"])
    }

    @Test
    fun `sizes, looks and the press of a platform come before the style's own, one by one`() {
        val sizes =
            """{}, "between": { "switch": { "width": 40, "height": 20, "quiet": { "width": 44, "height": 24 } } },
            "looks": { "switch": { "quiet": { "onColor": "success", "stroke": "thin" } } },
            "platforms": { "android": {
              "between": { "switch": { "width": 42, "quiet": { "height": 26 } } },
              "looks": { "switch": { "quiet": { "stroke": "thick" } } },
              "state": { "pressedOverlay": 0.1, "pressScale": 0.9 }, "haptics": ["switch"] } }"""
        val style = libraryWith(catalog, sizes).defaultStyle

        fun size(
            key: String,
            look: String? = null,
        ) = style.between("switch", key, look)
        assertEquals(listOf(42f, 20f), listOf(size("width"), size("height")))
        assertEquals(listOf(44f, 26f), listOf(size("width", "quiet"), size("height", "quiet")))
        assertEquals(mapOf("onColor" to "success", "stroke" to "thick"), style.looks("switch")["quiet"])
        assertEquals(0.1f to 0.9f, style.state.pressedOverlay to style.motion.pressScale)
        assertEquals(setOf("switch"), style.state.haptics)
    }

    @Test
    fun `every style ticks, and OpenCode has one strength of a press`() {
        library.styles.forEach { assertNull(it.id, it.state.haptics) }
        assertEquals(0.16f, openCode.state.pressedOverlay)
    }

    @Test
    fun `only the OpenCode style trims its lines, and every style has a line height`() {
        library.styles.forEach { style ->
            style.roles().forEach { role ->
                assertEquals(style.id, style.id == "opencode", role.text.isTrimmed)
                assertTrue(style.id, role.text.lineHeight.isSp)
            }
        }
        // What Compose does when it is told nothing, which is how the app's own text is drawn.
        assertEquals(LineHeightStyle.Default, openCode.type.body.text.lineHeightStyle)
    }

    @Test
    fun `the small line of a row is the caption, and a style may have one of its own here`() {
        library.styles.forEach { assertEquals(it.id, it.type.caption.text, it.type.supporting.text) }
        val small =
            libraryWith(
                catalog,
                """{}, "platforms": { "android": { "lines": "trimmed", "typography": { "supporting": { "family": "sans",
                "size": 12, "weight": 500, "lineHeight": 16, "tracking": 0.04166667, "case": "none", "lines": "whole" } } } }""",
            ).defaultStyle.type.supporting.text
        assertEquals(12.sp to 16.sp, small.fontSize to small.lineHeight)
        assertEquals(0.5f, small.letterSpacing.value, 0.001f)
        assertEquals(FontWeight.Medium, small.fontWeight)
        assertTrue("in sp, as the system's own text", small.letterSpacing.isSp)
        assertEquals("every line is whole", LineHeightStyle.Trim.None, small.lineHeightStyle?.trim)
        assertEquals(LineHeightStyle.Alignment.Center, small.lineHeightStyle?.alignment)
    }

    @Test
    fun `a role of the platform is trimmed as the others, unless it asks for whole lines`() {
        fun small(own: String) =
            libraryWith(
                catalog,
                """{}, "platforms": { "android": { "lines": "trimmed", "typography": { "supporting":
                { "family": "sans", "size": 10, "weight": 500, "lineHeight": 14$own } } } }""",
            ).defaultStyle.type.supporting.text
        assertTrue(small("").isTrimmed)
        assertFalse(small(""", "lines": "whole"""").isTrimmed)
        assertThrows(IllegalArgumentException::class.java) { small(""", "lines": "font"""") }
    }

    @Test
    fun `lines that Android does not draw stop the style from loading`() {
        assertThrows(IllegalArgumentException::class.java) {
            libraryWith(catalog, """{}, "platforms": { "android": { "lines": "font" } }""")
        }
    }

    @Test
    fun `outside every host the app's own choice counts, and without one it throws`() {
        val linen = openCode.theme("linen")
        try {
            assertThrows(IllegalStateException::class.java) { compose { DSTheme.colors } }
            DSTheme.setFallback { DSThemeChoice(openCode, "linen", dark = true) }
            val seen = mutableListOf<Color>()
            compose {
                seen += DSTheme.colors.bg
                seen += LocalDSContentColor.current
                DSTheme(openCode, "signal", dark = false) { seen += DSTheme.colors.bg }
            }
            assertEquals(listOf(linen.dark.bg, linen.dark.text, openCode.theme("signal").light.bg), seen)
        } finally {
            DSTheme.setFallback(null)
        }
    }

    @Test
    fun `the innermost text size counts, and two are not multiplied`() {
        val phone = Density(2f, fontScale = 1.5f)
        assertEquals(phone, phone.with(null))
        assertEquals(phone, phone.with(DSTextSize.System))
        val given = phone.with(DSTextSize.Given(1.2f))
        assertEquals(2f to 1.2f, given.density to given.fontScale)
        assertEquals(1.1f, given.with(DSTextSize.Given(1.1f)).fontScale)
        assertEquals("A component that changes a setting keeps it", given, given.with(null))
        assertEquals("The phone's again", phone, given.with(DSTextSize.System))
        assertThrows(IllegalArgumentException::class.java) { DSTextSize.Given(0f) }
    }

    @Test
    fun `a glyph of the library's can turn another way under a name of the app's`() {
        val icons = openCode.icons
        val file = icons.getValue("file")
        assertFalse(file.mirror)
        DSGlyph.register("app.test.turned", like = DSGlyph.file, mirror = true)
        val turned = requireNotNull(DSGlyph.registered("app.test.turned", icons))
        assertTrue(turned.mirror)
        assertEquals(file.paths to file.filled, turned.paths to turned.filled)
        assertNull(DSGlyph.registered("app.test.nobody", icons))
        assertThrows(IllegalArgumentException::class.java) { DSGlyph.register("file", like = DSGlyph.file, mirror = true) }
        assertThrows(IllegalArgumentException::class.java) {
            DSGlyph.register("app.test.other", like = DSGlyph.own("app.test.turned"), mirror = true)
        }
    }

    @Test
    fun `a quiet ground and a soft line are roles of their own, and the usual ones in a style without them`() {
        val colors = openCode.themes.first().light
        assertEquals(colors.surfaceQuiet, colors.fill("quiet", DSTone.neutral, 1.dp, openCode.stroke, DSSolidBorder.fill).background)
        assertEquals(colors.surfaceQuiet, openCode.component("modal").ground(colors))
        library.styles.filter { it.id != "opencode" }.flatMap { it.themes }.flatMap { listOf(it.light, it.dark) }.forEach {
            assertEquals(it.surface to it.border, it.surfaceQuiet to it.borderSoft)
        }
    }

    @Test
    fun `a field takes its line, its placeholder and its ground from the style, but not an inverse one`() {
        val colors = openCode.themes.first().light

        fun look(field: String) =
            FieldLook(field, 8.dp, 1.dp, 2.dp, 48.dp, 12.dp, "surface", line = "borderSoft", placeholder = "textFaint")
        assertEquals(colors.borderSoft, look("filled").restingLineColor(colors))
        assertEquals("An outlined field is known by its line", colors.borderControl, look("outlined").restingLineColor(colors))
        assertEquals(colors.textFaint, look("filled").ink(colors).placeholder)
        assertEquals(colors.surface, look("filled").background(colors))
        assertEquals(colors.surfaceInverse, look("inverse").background(colors))
        assertEquals(Color.Transparent, look("underlined").background(colors))
        val changed = look("filled").with(padX = 0.dp)
        assertEquals(listOf(colors.borderSoft, colors.textFaint), listOf(changed.restingLineColor(colors), changed.ink(colors).placeholder))
    }

    @Test
    fun `corners and heights between two steps`() {
        val own =
            openCodeOver(
                """{ "between": { "actionTile": { "radius": 14 }, "segmentedControl": { "radius": 10, "height": 36 }, "codeSnippet": { "radius": 10 } } }""",
            )

        fun size(
            id: String,
            key: String,
        ) = own.component(id).sizeBetween(key)
        assertEquals(
            listOf(14.dp, 10.dp, 36.dp, 10.dp),
            listOf(
                size("actionTile", "radius"),
                size("segmentedControl", "radius"),
                size("segmentedControl", "height"),
                size("codeSnippet", "radius"),
            ),
        )
        assertNull(library.style("linear").component("dialog").sizeBetween("radius"))
    }

    @Test
    fun `a tint is the tone's colour as strong as the style says, or 12 percent`() {
        val colors = openCode.themes.first().light
        val own = openCodeOver("""{ "tint": { "tag": { "success": 0.14 }, "inlineNotice": { "danger": 0.1 } } }""")
        val tag = own.component("tag")
        assertEquals(listOf(0.14f, 0.12f), listOf("success", "danger").map(tag::tint))
        assertEquals(0.1f, own.component("inlineNotice").tint("danger"))

        val danger = colors.tint(DSTone.danger, tag.tint("danger"), 0.dp)
        assertEquals(colors.danger.copy(alpha = 0.12f), danger.background)
        assertEquals(colors.dangerText, danger.content)
        assertEquals(colors.onAccentSoft, colors.tint(DSTone.accent, 0.12f, 0.dp).content)
    }
}
