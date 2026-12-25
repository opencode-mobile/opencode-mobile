package dev.opencode.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.feedback.DSSpinnerConfig
import dev.opencode.designsystem.draw.DSRenderers
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.fill
import dev.opencode.designsystem.spec.DSSettingSource
import dev.opencode.designsystem.spec.DSSolidBorder
import dev.opencode.designsystem.theme.DSComponentStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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

    @Test
    fun `an unknown renderer key falls back to the default drawing`() {
        val spinner = DSSpinnerConfig(20.dp, Color.Black, "ring", 2.dp)
        assertNotNull(DSRenderers.find("slab.spinner", spinner))
        assertNull(DSRenderers.find("future.spinner", spinner))
        assertNull(DSRenderers.find(null, spinner))
        assertNull(DSRenderers.find("slab.spinner", "another component's configuration"))
    }
}
