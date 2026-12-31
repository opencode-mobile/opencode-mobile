package dev.opencode.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSButtonWidth
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.feedback.DSSpinnerSize
import dev.opencode.designsystem.components.feedback.DSSpinnerTone
import dev.opencode.designsystem.components.layout.darkReadsOn
import dev.opencode.designsystem.components.primitives.DSDividerAxis
import dev.opencode.designsystem.components.primitives.DSDividerInset
import dev.opencode.designsystem.components.primitives.DSIconFill
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.components.primitives.DSSamplePicture
import dev.opencode.designsystem.components.primitives.DSSurfaceCorner
import dev.opencode.designsystem.components.primitives.DSSurfaceLevel
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.components.primitives.SampleDrawing
import dev.opencode.designsystem.components.primitives.SampleRole
import dev.opencode.designsystem.draw.cased
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSPressStyle
import dev.opencode.designsystem.spec.parseColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
        val style = sampleStyle()
        assertEquals(0.dp, style.shape.full)
        assertEquals(3.dp, style.stroke.thick)
        assertEquals(DSPressStyle.sink, style.state.press)
        assertEquals(5.dp, style.elevation.mid.x)
        assertTrue(style.elevation.none.isNone)
        assertFalse(style.elevation.low.isNone)
        val label = style.type.label
        assertEquals(FontFamily.Monospace, label.text.fontFamily)
        assertEquals(FontWeight(700), label.text.fontWeight)
        assertEquals(13.sp, label.text.fontSize)
        // `lines: trimmed` is Compose's own text, which has it in `sp`. The others have it in `em`, as the file does.
        assertEquals((0.06f * 13f).sp, label.text.letterSpacing)
        assertTrue(library.style("linear").type.title.text.letterSpacing.isEm)
        assertTrue(label.uppercase)
        assertEquals(Color(0xFFFFE600), style.theme("second").light.accent)
    }

    @Test
    fun `an unknown theme id gives the first theme`() {
        val style = sampleStyle()
        assertEquals("second", style.theme("second").id)
        assertEquals("first", style.theme("nope").id)
    }

    @Test
    fun `colours read alpha from the end`() {
        assertEquals(Color(0xFF102030), parseColor("#102030"))
        assertEquals(Color(0x99102030), parseColor("#10203099"))
        assertThrows(IllegalArgumentException::class.java) { parseColor("#123") }
    }

    @Test
    fun `upper case follows the locale`() {
        val type = sampleStyle().type
        val label = type.label
        assertEquals("TITLE", label.cased("title", Locale.ENGLISH))
        assertEquals("TİTLE", label.cased("title", Locale.forLanguageTag("tr")))
        assertEquals("title", type.body.cased("title", Locale.ENGLISH))
    }

    @Test
    fun `glyphs match the icon file`() {
        assertEquals(
            library.defaultStyle.icons.keys
                .toList(),
            DSGlyph.entries.map { it.name },
        )
    }

    @Test
    fun `every path of a glyph can be read`() {
        library.defaultStyle.icons.values.forEach { icon ->
            icon.paths.forEach { assertTrue(icon.id, PathParser().parsePathString(it).toNodes().size > 1) }
        }
    }

    @Test
    fun `an app's own glyph is found by its name once it is registered`() {
        assertThrows(IllegalArgumentException::class.java) { DSGlyph.register("scooter", listOf("M4 18h16")) }
        assertThrows(
            IllegalArgumentException::class.java,
        ) { DSGlyph.register("app.scooter", listOf("M4 18h16"), solid = true, filled = listOf(1)) }
        assertNull(DSGlyph.registered("app.scooter", emptyMap()))
        DSGlyph.register("app.scooter", listOf("M4 18h16", "M6 6h4v4H6Z"), solid = true)
        assertEquals(DSGlyph.own("app.scooter"), DSGlyph.own("app.scooter"))
        assertEquals(listOf(0, 1), DSGlyph.registered("app.scooter", emptyMap())?.filled)
        assertFalse(DSGlyph.own("app.scooter") in DSGlyph.entries)
        DSGlyph.register("app.scooter", listOf("M4 4h16v16H4Z"), shape = true)
        assertTrue(DSGlyph.registered("app.scooter", emptyMap())?.shape == true)
    }

    @Test
    fun `every look of a style is one of the catalogue's names or its own`() {
        library.styles.forEach { style ->
            library.catalog.components.forEach { component ->
                style.looks(component.id).keys.filter { it !in component.looks }.forEach { name ->
                    val inherited =
                        component.extends
                            ?.let { library.catalog.component(it) }
                            ?.looks
                            .orEmpty()
                    assertTrue("${style.id} ${component.id} $name", name in inherited || name.startsWith("${style.id}."))
                }
            }
        }
    }

    @Test
    fun `only glyphs that read filled in have a solid form`() {
        val icons = library.defaultStyle.icons
        listOf("home", "bell", "play", "bookmark").forEach { assertTrue(it, icons.getValue(it).solid) }
        listOf("check", "search", "chevronDown").forEach { assertFalse(it, icons.getValue(it).solid) }
        icons.forEach { (name, icon) ->
            assertEquals(name, icon.solid, icon.filled.isNotEmpty())
            assertTrue(name, icon.filled.all { it in icon.paths.indices })
        }
    }

    @Test
    fun `sample pictures go by the names in the spec`() {
        assertEquals((1..6).map { "sample:$it" }, DSSamplePicture.all.map { it.source })
        assertEquals(DSSamplePicture.all[1], DSSamplePicture.named("sample:2"))
        assertNull(DSSamplePicture.named("sample:7"))
        assertEquals(Color(0xFF2B2D5B), DSSamplePicture.all[1].sky)
        assertEquals(listOf(2, 4, 6), DSSamplePicture.all.filter { it.mirrored }.map { it.number })
    }

    @Test
    fun `two sample pictures share each drawing, and the windows light up over the blocks`() {
        val drawings = listOf(SampleDrawing.Hills, SampleDrawing.Shore, SampleDrawing.Blocks)
        assertEquals(drawings.flatMap { listOf(it, it) }, DSSamplePicture.all.map { it.drawing })
        assertEquals(
            SampleRole.Light,
            SampleDrawing.Blocks.parts
                .last()
                .first,
        )
    }

    @Test
    fun `status bar icons follow the lightness of what is behind them`() {
        val navy = DSSamplePicture.all[5].sky
        val sand = DSSamplePicture.all[4].sky
        assertEquals(listOf(false, true, true, false), listOf(navy, sand, Color.White, Color.Black).map { darkReadsOn(it) })
    }

    /** Add a line for every variant enum: the names are the catalogue's. */
    @Test
    fun `variant enums match the catalogue`() {
        assertVariant("text", "role", DSTextRole.entries)
        assertVariant("text", "tone", DSTextTone.entries)
        assertVariant("icon", "size", DSIconSize.entries)
        assertVariant("icon", "tone", DSIconTone.entries)
        assertVariant("icon", "fill", DSIconFill.entries)
        assertVariant("surface", "corner", DSSurfaceCorner.entries)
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
        CatalogPending.drawn(
            library.catalog
                .component(component)
                ?.variants
                ?.get(variant),
            "$component.$variant",
        ),
        entries.map { it.name },
    )
}
