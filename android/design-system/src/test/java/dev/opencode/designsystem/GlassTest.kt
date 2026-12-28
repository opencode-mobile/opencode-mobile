package dev.opencode.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.inputs.choiceFill
import dev.opencode.designsystem.components.navigation.circleFill
import dev.opencode.designsystem.components.navigation.selectedColors
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSFillMaterial
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.LocalDSInGlass
import dev.opencode.designsystem.draw.LocalDSMoreContrast
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.isGlass
import dev.opencode.designsystem.draw.isMoreContrast
import dev.opencode.designsystem.draw.materialFill
import dev.opencode.designsystem.draw.onGlass
import dev.opencode.designsystem.draw.selected
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Glass" in the spec's README. */
class GlassTest {
    private val style = sampleStyle()
    private val colors = style.themes.first().light

    private fun isGlass(
        component: String,
        vararg settings: Pair<String, String>,
        inGlass: Boolean = false,
        moreContrast: Boolean = false,
    ) = look(component, *settings) { it.isGlass("material", inGlass, moreContrast) }

    // One test for each line of "When it is drawn". The fifth, that the platform can draw it, always holds on Android.

    @Test
    fun `1 - only a setting that says glass draws it`() {
        assertTrue(isGlass("menu", "material" to "glass"))
        assertFalse(isGlass("menu", "material" to "solid"))
    }

    @Test
    fun `2 - the settings the catalogue names have a value that it works with`() {
        val glass = "material" to "glass"
        assertEquals(listOf(true, false), listOf("surface", "accent").map { isGlass("fab", glass, "color" to it) })
        assertEquals(listOf(true, true, false), listOf("surface", "bg", "fade").map { isGlass("tabBar", glass, "fill" to it) })
        assertEquals(listOf(true, false), listOf("raised", "inverse").map { isGlass("miniPlayer", glass, "fill" to it) })
    }

    @Test
    fun `3 - it is not drawn inside another glass surface`() = assertFalse(isGlass("menu", "material" to "glass", inGlass = true))

    @Test
    fun `4 - it is not drawn for someone who asks for more contrast`() {
        assertFalse(isGlass("menu", "material" to "glass", moreContrast = true))
        assertEquals(listOf(false, false, true, true), listOf(-1f, 0f, 0.5f, 1f).map { isMoreContrast(it) })
    }

    @Test
    fun `a context menu takes the menu's material`() {
        val both = style.withSettings(mapOf("menu" to mapOf("material" to "glass")))
        var glass = false
        compose { DSTheme(both, dark = false) { glass = DSTheme.component("contextMenu").asksForGlass("material") } }
        assertTrue(glass)
    }

    @Test
    fun `glass is the own fill over the page, see-through, with a rim for its line and no shadow`() {
        val fill = material("menu", "raised")
        assertEquals(colors.surfaceRaised.copy(alpha = 0.92f), fill.background)
        assertEquals(listOf(colors.text, colors.text.copy(alpha = 0.1f)), listOf(fill.content, fill.border))
        assertEquals(style.stroke.hairline, fill.borderWidth)
        assertTrue(look("menu") { fill.shadow(DSTheme.elevation.mid).isNone })
        assertFalse(look("menu") { dsFill("raised").shadow(DSTheme.elevation.mid).isNone })
        // One that is see-through itself does not get clearer.
        val clear =
            look("menu", "material" to "glass") {
                DSFill(Color.Black.copy(alpha = 0.1f), colors.text).let { own ->
                    it.on(false, own)
                }
            }
        assertEquals(
            Color.Black
                .copy(alpha = 0.1f)
                .compositeOver(colors.bg)
                .copy(alpha = 0.92f),
            clear.background,
        )
    }

    @Test
    fun `with more contrast it is exactly the solid one`() {
        val solid = look("menu") { dsFill("raised", stroke = 2.dp) }
        assertEquals(solid, look("menu", "material" to "glass") { it.on(contrast = true, own = dsFill("raised", stroke = 2.dp)) })
    }

    @Test
    fun `inside glass a surface is a wash and what has a colour of its own stays`() {
        val wash = colors.text.copy(alpha = 0.06f)
        listOf("tonal", "surface", "raised", "sunken").forEach { word ->
            val fill = inside { dsFill(word, stroke = 2.dp) }
            assertEquals(word, listOf(wash, 0.dp, DSFillMaterial.wash), listOf(fill.background, fill.borderWidth, fill.material))
        }
        assertEquals(colors.accent, inside { dsFill("solid", DSTone.accent) }.background)
        assertEquals(colors.accentSoft, inside { dsFill("soft") }.background)
        assertEquals(colors.accentSoft, inside { dsFill("tonal", DSTone.accent) }.background)
        assertEquals(colors.dangerSoft, inside { dsFill("tonal", DSTone.danger) }.background)
        assertEquals(wash, inside { onGlass(colors.surfaceSunken) })
    }

    @Test
    fun `inside glass what is selected is a stronger wash`() {
        val strong = colors.text.copy(alpha = 0.12f)
        assertEquals(strong, inside { selectedColors("text") }.soft)
        assertEquals(colors.accentSoft, inside { selectedColors("accent") }.soft)
        assertEquals(strong, inside { dsFill("raised").selected() }.background)
        assertEquals(colors.surfaceSunken, look("tabBar") { selectedColors("text") }.soft)
    }

    @Test
    fun `only glass keeps its strength when it is disabled`() {
        assertTrue(material("menu", "raised").staysWhenDisabled)
        val fallback = look("menu", "material" to "glass") { it.on(contrast = true, own = dsFill("raised")) }
        assertEquals(listOf(false, false), listOf(fallback, inside { dsFill("raised") }).map { it.staysWhenDisabled })
    }

    @Test
    fun `inside glass an empty checkbox or radio keeps its line`() {
        val empty = inside { choiceFill(on = false, solid = true, tone = DSTone.accent, line = 2.dp) }
        assertEquals(DSFill(colors.text.copy(alpha = 0.06f), colors.text, colors.borderStrong, 2.dp), empty)
    }

    @Test
    fun `an own material inside glass is a wash too`() {
        val fill =
            look("fab", "material" to "glass", "color" to "surface") { fab -> inside { fab.materialFill("material", dsFill("raised")) } }
        assertEquals(DSFillMaterial.wash, fill.material)
    }

    @Test
    fun `a top bar's shapes can be glass, but not the primary one`() {
        val settings = arrayOf("actionFill" to "tonal", "actionMaterial" to "glass")
        val fills =
            look("topBar", *settings) {
                DSIconButtonEmphasis.entries.map { emphasis -> withContrast(false) { circleFill(emphasis, 2.dp) } }
            }
        val expected = listOf(DSFillMaterial.solid, DSFillMaterial.glass, DSFillMaterial.glass, DSFillMaterial.glass)
        assertEquals(expected, fills.map { it.material })
        assertEquals(colors.danger, fills.last().content)
        val ghost = look("topBar", "actionFill" to "ghost", "actionMaterial" to "glass") { it.asksForGlass("actionMaterial") }
        assertFalse(ghost)
    }

    private fun material(
        component: String,
        word: String,
    ) = look(component, "material" to "glass") { it.on(contrast = false, own = dsFill(word, stroke = 2.dp)) }

    @Composable
    private fun DSComponentStyle.on(
        contrast: Boolean,
        own: DSFill,
    ): DSFill = withContrast(contrast) { materialFill("material", own) }

    @Composable
    private fun <T> withContrast(
        more: Boolean,
        read: @Composable () -> T,
    ): T {
        val results = mutableListOf<T>()
        CompositionLocalProvider(LocalDSMoreContrast provides more) { results += read() }
        return results.single()
    }

    /** What [read] gives inside a glass surface. */
    private fun <T> inside(read: @Composable () -> T): T {
        val results = mutableListOf<T>()
        look("surface") {
            CompositionLocalProvider(LocalDSInGlass provides true, LocalDSMoreContrast provides false) { results += read() }
        }
        return results.single()
    }

    private fun <T> look(
        component: String,
        vararg settings: Pair<String, String>,
        read: @Composable (DSComponentStyle) -> T,
    ): T {
        val results = mutableListOf<T>()
        compose {
            DSTheme(
                style.withSettings(mapOf(component to settings.toMap())),
                dark = false,
            ) { results += read(DSTheme.component(component)) }
        }
        return results.single()
    }
}
