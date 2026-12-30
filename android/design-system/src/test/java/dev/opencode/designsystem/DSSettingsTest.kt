package dev.opencode.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.fill
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSLook
import dev.opencode.designsystem.spec.DSSettingSource
import dev.opencode.designsystem.spec.DSSolidBorder
import dev.opencode.designsystem.theme.DSComponentStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DSSettingsTest {
    private val catalog =
        """
        {
          "groups": [{ "id": "inputs", "title": "Inputs" }],
          "components": [
            { "id": "field", "title": "Field", "group": "inputs", "style": {
              "radius": { "type": "radius", "default": "sm" },
              "stroke": { "type": "stroke", "default": "thin" },
              "height": { "type": "size", "default": "controlMd" },
              "text": { "type": "text", "default": "body" },
              "kind": { "options": ["filled", "outlined"], "default": "filled" },
              "ink": { "options": ["primary", "accent"], "default": "primary" } } },
            { "id": "area", "title": "Area", "group": "inputs", "extends": "field", "future": true, "style": {
              "height": { "type": "size", "default": "row" },
              "stroke": { "type": "stroke", "default": "none" },
              "pad": { "type": "space", "default": "md" } } }
          ]
        }
        """.trimIndent()

    private val style =
        libraryWith(
            catalog,
            """{ "field": { "radius": "lg", "stroke": "thick", "renderer": "x.field" }, "area": { "radius": "xl" } }""",
        ).defaultStyle

    private fun component(id: String) = DSComponentStyle(id, style, style.themes.first().light)

    private fun source(
        id: String,
        key: String,
    ) = style.settings(id).first { it.key == key }.source

    @Test
    fun `the component's own override comes first`() {
        assertEquals(style.shape.xl, component("area").radius("radius"))
        assertEquals(DSSettingSource.Style, source("area", "radius"))
    }

    @Test
    fun `the parent's override beats the component's own catalogue default`() {
        assertEquals(style.stroke.thick, component("area").stroke("stroke"))
        assertEquals(DSSettingSource.ParentStyle, source("area", "stroke"))
    }

    @Test
    fun `the component's catalogue default beats the parent's`() {
        assertEquals(style.size.row, component("area").size("height"))
        assertEquals(DSSettingSource.CatalogDefault, source("area", "height"))
    }

    @Test
    fun `the parent's catalogue default comes last`() {
        assertEquals("filled", component("area").option("kind"))
        assertEquals(style.type.body, component("area").text("text"))
        assertEquals(DSSettingSource.ParentDefault, source("area", "kind"))
    }

    @Test
    fun `a component does not see its child's override`() {
        assertEquals(style.shape.lg, component("field").radius("radius"))
        assertEquals(style.size.controlMd, component("field").size("height"))
    }

    @Test
    fun `a look comes before everything the style and its parent say`() {
        val looked =
            libraryWith(
                catalog,
                """{ "field": { "radius": "lg", "stroke": "thick" }, "area": { "radius": "xl" } },
                "looks": { "field": { "quiet": { "stroke": "none", "height": "touch" }, "x.own": { "ink": "accent" } },
                "area": { "quiet": { "height": "row" } } }""",
            ).defaultStyle

        fun value(
            id: String,
            key: String,
            look: String?,
        ) = looked.settings(id, look).first { it.key == key }.let { it.value to it.source }
        assertEquals("none" to DSSettingSource.Look, value("field", "stroke", "quiet"))
        assertEquals("lg" to DSSettingSource.Style, value("field", "radius", "quiet"))
        // The component's own look, then its parent's of the same name.
        assertEquals("row" to DSSettingSource.Look, value("area", "height", "quiet"))
        assertEquals("none" to DSSettingSource.Look, value("area", "stroke", "quiet"))
        assertEquals("xl" to DSSettingSource.Style, value("area", "radius", "quiet"))
        assertEquals("accent", value("area", "ink", "x.own").first)
        // A name the style does not define is no mistake.
        listOf("field", "area").forEach { id ->
            assertEquals(looked.settings(id).map { it.value }, looked.settings(id, "strong").map { it.value })
        }
        assertEquals(listOf("quiet", "x.own"), looked.looks("area").keys.toList())
        assertEquals(mapOf("height" to "row", "stroke" to "none"), looked.looks("area").getValue("quiet"))
        assertEquals(looked.looks("area"), looked.withSettings(mapOf("area" to mapOf("pad" to "sm"))).looks("area"))
    }

    @Test
    fun `a style may give a control a size between two steps, and a look one of its own`() {
        val looked =
            libraryWith(
                """
                { "groups": [], "components": [
                  { "id": "field", "title": "Field", "group": "inputs", "between": { "height": ["controlSm", 64], "words": ["labelSmall", "label"] } },
                  { "id": "area", "title": "Area", "group": "inputs", "extends": "field", "between": { "height": ["controlSm", 64] } } ] }
                """.trimIndent(),
                """{}, "looks": { "field": { "low": {} } },
                "between": { "field": { "height": 47, "words": 13, "low": { "height": 35.5 }, "undefined": { "height": 40 } } }""",
            ).defaultStyle

        fun component(
            id: String,
            look: DSLook? = null,
        ) = DSComponentStyle(id, looked, looked.themes.first().light, look = look)
        assertEquals(47.dp, component("field").sizeBetween("height"))
        assertEquals(35.5.dp, component("field", DSButtonLook.own("low")).sizeBetween("height"))
        // A look the style does not define changes nothing, and neither does a parent's size.
        assertEquals(47.dp, component("field", DSButtonLook.own("undefined")).sizeBetween("height"))
        assertNull(component("area").sizeBetween("height"))
        val (small, large) = looked.type.labelSmall to looked.type.label
        val words = requireNotNull(component("field").textBetween("words"))
        val part = (13f - small.text.fontSize.value) / (large.text.fontSize.value - small.text.fontSize.value)
        assertEquals(13f, words.text.fontSize.value)
        assertEquals(small.text.fontWeight to small.family, words.text.fontWeight to words.family)
        val line = small.text.lineHeight.value + (large.text.lineHeight.value - small.text.lineHeight.value) * part
        assertEquals(line, words.text.lineHeight.value, 0.001f)
        assertThrows(IllegalStateException::class.java) { component("field").sizeBetween("width") }
    }

    @Test
    fun `an option that names a colour role reads as a colour`() {
        assertEquals(
            style.themes
                .first()
                .light.primary,
            component("field").color("ink"),
        )
    }

    @Test
    fun `a renderer is not inherited`() {
        assertEquals("x.field", component("field").renderer)
        assertNull(component("area").renderer)
    }

    @Test
    fun `a wrong key, type or component throws with a clear message`() {
        val unknown = assertThrows(IllegalStateException::class.java) { component("field").radius("corner") }
        assertTrue(unknown.message.orEmpty().contains("field has no setting \"corner\""))
        assertThrows(IllegalStateException::class.java) { component("field").stroke("radius") }
        assertThrows(IllegalStateException::class.java) { component("field").option("radius") }
        assertThrows(IllegalStateException::class.java) { component("nope") }
    }

    @Test
    fun `fills follow the spec's table`() {
        val colors = style.themes.first().light
        val thick = style.stroke.thick
        val solid = colors.fill("solid", DSTone.accent, thick, style.stroke, DSSolidBorder.fill)
        assertEquals(listOf(colors.accent, colors.onAccent, colors.accent), listOf(solid.background, solid.content, solid.border))
        assertEquals(thick, solid.borderWidth)
        assertEquals(colors.borderStrong, colors.fill("solid", DSTone.accent, thick, style.stroke, DSSolidBorder.border).border)
        assertEquals(colors.primary, colors.fill("solid", DSTone.neutral, thick, style.stroke, DSSolidBorder.fill).background)
        assertEquals(colors.surfaceRaised, colors.fill("raised", DSTone.neutral, thick, style.stroke, DSSolidBorder.fill).background)
        val outline = colors.fill("outline", DSTone.neutral, 0.dp, style.stroke, DSSolidBorder.fill)
        assertEquals(
            listOf(Color.Transparent, colors.text, colors.borderStrong),
            listOf(outline.background, outline.content, outline.border),
        )
        assertEquals(style.stroke.thin, outline.borderWidth)
        assertEquals(colors.danger, colors.fill("outline", DSTone.danger, thick, style.stroke, DSSolidBorder.fill).border)
        assertEquals(colors.accentText, colors.fill("outline", DSTone.accent, thick, style.stroke, DSSolidBorder.fill).content)
        assertEquals(colors.accentText, colors.fill("ghost", DSTone.accent, thick, style.stroke, DSSolidBorder.fill).content)
        assertEquals(colors.onAccentSoft, colors.fill("tonal", DSTone.accent, 0.dp, style.stroke, DSSolidBorder.fill).content)
        assertEquals(0.dp, colors.fill("ghost", DSTone.neutral, thick, style.stroke, DSSolidBorder.fill).borderWidth)
        assertTrue(colors.fill("underline", DSTone.neutral, thick, style.stroke, DSSolidBorder.fill).underline)
    }
}
