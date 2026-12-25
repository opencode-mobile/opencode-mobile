package dev.opencode.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSButtonWidth
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.feedback.DSSpinnerSize
import dev.opencode.designsystem.components.feedback.DSSpinnerTone
import dev.opencode.designsystem.components.primitives.DSDividerAxis
import dev.opencode.designsystem.components.primitives.DSDividerInset
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.components.primitives.DSSurfaceLevel
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.draw.cased
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSPressStyle
import dev.opencode.designsystem.spec.parseColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import kotlin.enums.EnumEntries

class DSLibraryTest {
    private val library = bundledLibrary()

    @Test
    fun `every bundled style loads with its themes`() {
        assertTrue(library.styles.size >= 2)
        assertEquals("opencode", library.defaultStyle.id)
        library.styles.forEach { style -> assertTrue(style.id, style.themes.isNotEmpty()) }
    }

    @Test
    fun `tokens keep the values of the style file`() {
        val slab = library.style("slab")
        assertEquals(0.dp, slab.shape.full)
        assertEquals(3.dp, slab.stroke.thick)
        assertEquals(DSPressStyle.sink, slab.state.press)
        assertEquals(5.dp, slab.elevation.mid.x)
        assertTrue(slab.elevation.none.isNone)
        assertFalse(slab.elevation.low.isNone)
        val label = slab.type.label
        assertEquals(FontFamily.Monospace, label.text.fontFamily)
        assertEquals(FontWeight(700), label.text.fontWeight)
        assertEquals(13.sp, label.text.fontSize)
        assertEquals(0.06f.em, label.text.letterSpacing)
        assertTrue(label.uppercase)
        assertEquals(Color(0xFFFFE600), slab.theme("signal").light.accent)
    }

    @Test
    fun `an unknown theme id gives the first theme`() {
        val slab = library.style("slab")
        assertEquals("riso", slab.theme("riso").id)
        assertEquals(slab.themes.first().id, slab.theme("nope").id)
    }

    @Test
    fun `colours read alpha from the end`() {
        assertEquals(Color(0xFF102030), parseColor("#102030"))
        assertEquals(Color(0x99102030), parseColor("#10203099"))
        assertThrows(IllegalArgumentException::class.java) { parseColor("#123") }
    }

    @Test
    fun `upper case follows the locale`() {
        val label = library.style("slab").type.label
        assertEquals("TITLE", label.cased("title", Locale.ENGLISH))
        assertEquals("TİTLE", label.cased("title", Locale.forLanguageTag("tr")))
        assertEquals(
            "title",
            library
                .style("opencode")
                .type.label
                .cased("title", Locale.ENGLISH),
        )
    }

    @Test
    fun `glyphs match the icon file`() {
        assertEquals(
            library.defaultStyle.icons.keys
                .toList(),
            DSGlyph.entries.map { it.name },
        )
    }

    /** Add a line for every variant enum: the names are the catalogue's. */
    @Test
    fun `variant enums match the catalogue`() {
        assertVariant("text", "role", DSTextRole.entries)
        assertVariant("text", "tone", DSTextTone.entries)
        assertVariant("icon", "size", DSIconSize.entries)
        assertVariant("icon", "tone", DSIconTone.entries)
        assertVariant("surface", "level", DSSurfaceLevel.entries)
        assertVariant("divider", "axis", DSDividerAxis.entries)
        assertVariant("divider", "inset", DSDividerInset.entries)
        assertVariant("button", "emphasis", DSButtonEmphasis.entries)
        assertVariant("button", "size", DSButtonSize.entries)
        assertVariant("button", "width", DSButtonWidth.entries)
        assertVariant("iconButton", "emphasis", DSIconButtonEmphasis.entries)
        assertVariant("iconButton", "size", DSIconButtonSize.entries)
        assertVariant("spinner", "size", DSSpinnerSize.entries)
        assertVariant("spinner", "tone", DSSpinnerTone.entries)
    }

    private fun assertVariant(
        component: String,
        variant: String,
        entries: EnumEntries<*>,
    ) = assertEquals(
        "$component.$variant",
        library.catalog
            .component(component)
            ?.variants
            ?.get(variant),
        entries.map { it.name },
    )
}
