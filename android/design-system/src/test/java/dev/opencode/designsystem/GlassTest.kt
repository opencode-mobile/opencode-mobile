package dev.opencode.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.iconButtonFill
import dev.opencode.designsystem.components.actions.labelledIconButtonFill
import dev.opencode.designsystem.components.actions.linkUnderline
import dev.opencode.designsystem.components.feedback.noticeFill
import dev.opencode.designsystem.components.inputs.chipFill
import dev.opencode.designsystem.components.inputs.choiceFill
import dev.opencode.designsystem.components.lists.rowFill
import dev.opencode.designsystem.components.lists.treeRowFill
import dev.opencode.designsystem.components.navigation.barFill
import dev.opencode.designsystem.components.navigation.circleFill
import dev.opencode.designsystem.components.navigation.selectedColors
import dev.opencode.designsystem.components.navigation.selectedItemFill
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSFillMaterial
import dev.opencode.designsystem.draw.DSGlassPlace
import dev.opencode.designsystem.draw.DSMark
import dev.opencode.designsystem.draw.DSPress
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.DSTouch
import dev.opencode.designsystem.draw.LocalDSDestructive
import dev.opencode.designsystem.draw.LocalDSGlassPlace
import dev.opencode.designsystem.draw.LocalDSMoreContrast
import dev.opencode.designsystem.draw.OnFill
import dev.opencode.designsystem.draw.asGround
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.forDanger
import dev.opencode.designsystem.draw.groundOrWash
import dev.opencode.designsystem.draw.inkOnGlass
import dev.opencode.designsystem.draw.isMoreContrast
import dev.opencode.designsystem.draw.material
import dev.opencode.designsystem.draw.materialFill
import dev.opencode.designsystem.draw.onGlass
import dev.opencode.designsystem.draw.onOwnGround
import dev.opencode.designsystem.draw.placeInside
import dev.opencode.designsystem.draw.pressOnGlass
import dev.opencode.designsystem.draw.pressOnWords
import dev.opencode.designsystem.draw.roleOnGlass
import dev.opencode.designsystem.draw.selected
import dev.opencode.designsystem.draw.selectedOnGlass
import dev.opencode.designsystem.draw.washOver
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Glass" in the spec's README. */
class GlassTest {
    private val style = sampleStyle()
    private val colors = style.themes.first().light

    private val glass = "material" to "glass"

    private fun made(
        component: String,
        vararg settings: Pair<String, String>,
        place: DSGlassPlace = DSGlassPlace.outside,
        moreContrast: Boolean = false,
        inPage: Boolean = false,
    ) = look(component, *settings) { it.material("material", place, moreContrast, inPage) }

    private fun isGlass(
        component: String,
        vararg settings: Pair<String, String>,
    ) = made(component, *settings) == DSFillMaterial.glass

    // One test for each step of "When it is drawn".

    @Test
    fun `1 - only a setting that says glass draws it, with the values it needs and in the right place`() {
        assertEquals(listOf(true, false), listOf(glass, "material" to "solid").map { isGlass("menu", it) })
        assertEquals(listOf(true, false), listOf("surface", "accent").map { isGlass("fab", glass, "color" to it) })
        assertEquals(listOf(true, true, false), listOf("surface", "bg", "fade").map { isGlass("tabBar", glass, "fill" to it) })
        assertEquals(listOf(true, false), listOf("raised", "inverse").map { isGlass("miniPlayer", glass, "fill" to it) })
        assertEquals(DSFillMaterial.glass, made("toolbar", glass))
        assertEquals(DSFillMaterial.solid, made("toolbar", glass, inPage = true))
    }

    @Test
    fun `2 and 3 - inside glass it is a wash, whatever its own material says`() {
        val inside = listOf(DSGlassPlace.onGlass, DSGlassPlace.onOwnFill)
        inside.forEach { place ->
            assertEquals(DSFillMaterial.wash, made("menu", glass, place = place))
            assertEquals(DSFillMaterial.wash, made("toolbar", "material" to "solid", place = place, inPage = true, moreContrast = true))
        }
    }

    @Test
    fun `4 - it is the fallback where it cannot be read`() {
        val wise =
            bundledLibrary().style("wise").withSettings(
                mapOf(
                    "menu" to mapOf(glass),
                    "floatingDock" to mapOf(glass, "fill" to "surface", "labels" to "none"),
                ),
            )

        fun made(
            component: String,
            theme: String,
            dark: Boolean,
        ): DSFillMaterial {
            var result = DSFillMaterial.wash
            compose {
                DSTheme(wise, theme, dark) { result = DSTheme.component(component).material("material", DSGlassPlace.outside, false) }
            }
            return result
        }
        assertEquals(DSFillMaterial.solid, made("menu", "green", dark = true))
        assertEquals(DSFillMaterial.glass, made("menu", "green", dark = false))
        assertEquals(DSFillMaterial.glass, made("menu", wise.themes.first { it.id != "green" }.id, dark = true))
        // Refused on the other platforms only.
        assertEquals(DSFillMaterial.glass, made("floatingDock", "green", dark = true))
    }

    @Test
    fun `5 - it is the fallback for someone who asks for more contrast`() {
        assertEquals(DSFillMaterial.solid, made("menu", glass, moreContrast = true))
        assertEquals(listOf(false, false, true, true), listOf(-1f, 0f, 0.5f, 1f).map { isMoreContrast(it) })
    }

    @Test
    fun `on glass every word and every glyph is text, except the glyph of a destructive item`() {
        listOf("text", "textMuted", "textSubtle", "accentText", "dangerText").forEach { role ->
            DSMark.entries.forEach { assertEquals("text", roleOnGlass(role, it)) }
        }
        assertEquals("text", roleOnGlass("dangerText", DSMark.word, destructive = true))
        assertEquals("dangerText", roleOnGlass("dangerText", DSMark.glyph, destructive = true))
    }

    @Test
    fun `only what stands on the glass itself or on a wash changes its colour`() {
        val muted = colors.textMuted
        assertEquals(muted, look("menu") { inkOnGlass(muted, DSMark.word) })
        assertEquals(colors.text, inside { inkOnGlass(muted, DSMark.word) })
        assertEquals(colors.text, onFill { dsFill("tonal") })
        assertEquals(colors.text, onFill { dsFill("ghost") })
        assertEquals(colors.text, onFill { DSFill(onGlass(colors.surfaceSunken, selected = true), muted) })
        listOf("solid", "soft", "inverse").forEach { word -> assertEquals(word, muted, onFill { dsFill(word) }) }
        assertEquals(muted, onFill { dsFill("tonal", DSTone.danger) })
        // The fallback is the component's own again.
        val fallback = material("menu", "raised").copy(material = DSFillMaterial.solid)
        assertEquals(DSGlassPlace.outside, fallback.placeInside(DSGlassPlace.outside, colors))
    }

    @Test
    fun `a destructive item keeps its red glyph on glass`() {
        val red =
            inside {
                var result = Color.Unspecified
                OnFill(dsFill("ghost").forDanger().copy(destructive = true)) {
                    check(LocalDSDestructive.current)
                    result = inkOnGlass(colors.dangerText, DSMark.glyph)
                }
                result
            }
        assertEquals(colors.dangerText, red)
    }

    @Test
    fun `a danger icon button is text on glass, by itself, in a dock and in a top bar, and red with its label below`() {
        fun glyph(fill: @Composable () -> DSFill): Color =
            inside("iconButton", "dangerFill" to "ghost") {
                var result = Color.Unspecified
                OnFill(fill()) { result = inkOnGlass(LocalDSContentColor.current, DSMark.glyph) }
                result
            }
        val danger = DSIconButtonEmphasis.danger
        assertEquals(colors.text, glyph { DSTheme.component("iconButton").iconButtonFill(danger) })
        assertEquals(colors.text, glyph { dsFill("ghost").forDanger() })
        assertEquals(colors.text, glyph { circleFill(danger, 1.dp) })
        assertEquals(colors.dangerText, glyph { DSTheme.component("iconButton").labelledIconButtonFill(danger) })
        assertEquals(colors.text, glyph { DSTheme.component("iconButton").labelledIconButtonFill(DSIconButtonEmphasis.tertiary) })
        // Off glass both are red.
        val plain = look("iconButton", "dangerFill" to "ghost") { listOf(it.iconButtonFill(danger), it.labelledIconButtonFill(danger)) }
        assertEquals(listOf(colors.dangerText, colors.dangerText), plain.map { it.content })
        val solid = look("iconButton", "dangerFill" to "solid") { it.iconButtonFill(danger) }
        assertEquals(listOf(colors.danger, colors.onDanger), listOf(solid.background, solid.content))
    }

    @Test
    fun `a danger button without a fill of its own keeps its red glyph on glass, and its word is text`() {
        val (word, glyph) =
            inside {
                var marks = Color.Unspecified to Color.Unspecified
                OnFill(dsFill("ghost", DSTone.danger).copy(destructive = true)) {
                    val content = LocalDSContentColor.current
                    marks = inkOnGlass(content, DSMark.word) to inkOnGlass(content, DSMark.glyph)
                }
                marks
            }
        assertEquals(listOf(colors.text, colors.dangerText), listOf(word, glyph))
    }

    @Test
    fun `a field inside glass keeps a solid ground`() {
        assertEquals(colors.surface, inside { onOwnGround(colors.surface) })
        assertEquals(colors.bg, inside { onOwnGround(Color.Transparent) })
        assertEquals(Color.Transparent, look("textInput") { onOwnGround(Color.Transparent) })
    }

    /** What a muted word is drawn in on [fill], which is itself on glass. */
    private fun onFill(fill: @Composable () -> DSFill): Color =
        inside {
            var result = Color.Unspecified
            OnFill(fill()) { result = inkOnGlass(colors.textMuted, DSMark.word) }
            result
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

    // Review 18.

    @Test
    fun `M18-1 - a see-through ground is the same on the page and in another ground`() {
        listOf("linear" to null, "wise" to "green").forEach { (id, theme) ->
            val seen = mutableListOf<DSFill>()
            compose {
                DSTheme(bundledLibrary().style(id), theme, dark = true) {
                    seen += dsFill("sunken").asGround()
                    OnFill(dsFill("raised").asGround()) { seen += dsFill("sunken").asGround() }
                    seen += dsFill("sunken")
                    assertEquals(DSTheme.colors.surfaceSunken.compositeOver(DSTheme.colors.bg), groundOrWash(DSTheme.colors.surfaceSunken))
                }
            }
            val (page, deep, control) = seen
            assertEquals(id, page.background, deep.background)
            assertEquals(id, 1f, page.background.alpha)
            // A control's own fill stays see-through.
            assertTrue(id, control.background.alpha < 1f)
        }
    }

    @Test
    fun `M18-1 - a notice and a solid bar are opaque in a style with see-through surfaces`() {
        val linear = bundledLibrary().style("linear")
        compose {
            DSTheme(linear, dark = true) {
                val notice = DSTheme.component("inlineNotice").noticeFill(DSTone.neutral, solid = false)
                val bar = withContrast(true) { DSTheme.component("tabBar").barFill(0.dp) }
                assertEquals(listOf(1f, 1f), listOf(notice, bar).map { it.background.alpha })
            }
        }
    }

    @Test
    fun `M18-2 - a toolbar of Wise Green dark is refused with the other fill too`() {
        val wise = bundledLibrary().style("wise")
        listOf("surface", "bg").forEach { fill ->
            compose {
                DSTheme(wise.withSettings(mapOf("toolbar" to mapOf(glass, "fill" to fill))), "green", dark = true) {
                    assertEquals(fill, DSFillMaterial.solid, DSTheme.component("toolbar").material("material", DSGlassPlace.outside, false))
                }
            }
        }
    }

    /** What the washes come to under a word that stands on all of the [fills], one in the other. */
    private fun together(vararg fills: @Composable () -> Color): Float {
        var clear = 1f

        @Composable
        fun next(at: Int) {
            if (at == fills.size) return
            val color = fills[at]()
            assertEquals(colors.text, color.copy(alpha = 1f))
            clear *= 1 - color.alpha
            OnFill(DSFill(color, colors.text)) { next(at + 1) }
        }
        inside { next(0) }
        return 1 - clear
    }

    @Test
    fun `M18-2 - a selected pill on a neutral surface on glass comes to 12 percent`() {
        assertEquals(0.12f, together({ dsFill("surface").background }, { selectedColors("text").soft }), ROUNDING)
        assertEquals(0.12f, together({ dsFill("sunken").background }, { dsFill("raised").selected().background }), ROUNDING)
        // The one that lies on a track drawn by the same control.
        val segment = inside { dsFill("raised").selected(ground = dsFill("sunken")).background.alpha }
        assertEquals(1 - 0.88f / 0.94f, segment, ROUNDING)
    }

    @Test
    fun `M18-2 - neutral fills in each other come to 6 percent, and what is in a selected one draws none`() {
        val neutral: @Composable () -> Color = { dsFill("tonal").background }
        assertEquals(0.06f, together(neutral, neutral, neutral), ROUNDING)
        assertEquals(0.12f, together({ selectedColors("text").soft }, neutral, neutral), ROUNDING)
        assertEquals(listOf(0f, 0f), listOf(washOver(0.06f, 0.06f), washOver(0.06f, 0.12f)))
    }

    @Test
    fun `M18-2 - a pressed menu item gets the 12 percent wash, whatever the style's overlay is`() {
        assertEquals(0.12f, inside { dsFill("ghost").pressOnGlass() }!!, ROUNDING)
        assertEquals(1 - 0.88f / 0.94f, inside { dsFill("tonal").pressOnGlass() }!!, ROUNDING)
        // What is selected already has it.
        assertEquals(0f, inside { selectedOnGlass().pressOnGlass() }!!, ROUNDING)
        // The style's own where there is no glass or a fill of its own.
        assertEquals(null, look("menu") { dsFill("ghost").pressOnGlass() })
        assertEquals(null, inside { dsFill("solid").pressOnGlass() })
        assertEquals(0.12f, inside { pressOnWords(0.3f) }, ROUNDING)
        assertEquals(0.3f, look("menu") { pressOnWords(0.3f) })
    }

    @Test
    fun `M18-2 - what is inside a pressed item draws no wash of its own`() {
        val alphas =
            inside {
                val seen = mutableListOf<Float>()
                listOf(0f, 1f).forEach { fraction ->
                    val none = mutableFloatStateOf(0f)
                    val press =
                        DSPress(
                            listOf(DSTouch()),
                            enabled = true,
                            busy = false,
                            loading = false,
                            pressed = fraction > 0f,
                            hovered = false,
                            focused = false,
                            progress = mutableFloatStateOf(fraction),
                            standing = none,
                            mouse = none,
                            motion = none,
                        )
                    OnFill(dsFill("ghost"), press) { seen += dsFill("tonal").background.alpha }
                }
                seen
            }
        assertEquals(0.06f, alphas[0], ROUNDING)
        assertEquals(0f, alphas[1])
    }

    @Test
    fun `M18-2 - on a fill of its own inside glass all is drawn as on the page`() {
        val neutral = inside { onOwn { dsFill("sunken") } }
        assertEquals(look("menu") { dsFill("sunken") }, neutral)
    }

    @Composable
    private fun <T> onOwn(read: @Composable () -> T): T {
        val results = mutableListOf<T>()
        OnFill(dsFill("soft")) { results += read() }
        return results.single()
    }

    @Test
    fun `M18-3 - on glass what is selected only by its ink gets the selected wash`() {
        val strong = colors.text.copy(alpha = 0.12f)
        val inked = "selected" to "text"
        assertEquals(strong, look("listItem", inked) { row -> inside { row.rowFill("text") } }.background)
        assertEquals(0f, look("listItem", inked) { it.rowFill("text") }.background.alpha)
        assertEquals(strong, inside { treeRowFill(selected = true, tonal = false) }.background)
        assertEquals(0f, inside { treeRowFill(selected = false, tonal = false) }.background.alpha)
        assertEquals(strong, look("tabBar", "indicator" to "none") { bar -> inside { bar.selectedItemFill() } })
        assertEquals(Color.Transparent, look("tabBar", "indicator" to "none") { it.selectedItemFill() })
        assertEquals(Color.Transparent, look("tabBar", "indicator" to "bar") { bar -> inside { bar.selectedItemFill() } })
        val chip = look("chips", "selectedFill" to "outline") { chips -> inside { chips.chipFill(selected = true) } }
        assertEquals(listOf(strong, colors.accent), listOf(chip.background, chip.border))
        assertEquals(DSGlassPlace.onGlass, chip.placeInside(DSGlassPlace.onGlass, colors))
    }

    @Test
    fun `M18-3 - a link on glass is always underlined`() {
        listOf("none", "pressed", "always").forEach { asked ->
            val link = "underline" to asked
            assertEquals(asked, look("link", link) { it.linkUnderline() })
            assertEquals("none", look("link", link) { it.linkUnderline(quiet = true) })
            listOf(false, true).forEach { quiet ->
                assertEquals("always", look("link", link) { own -> inside { own.linkUnderline(quiet) } })
            }
        }
    }

    @Test
    fun `only glass keeps its strength when it is disabled`() {
        assertTrue(material("menu", "raised").staysWhenDisabled)
        val fallback = look("menu", "material" to "glass") { it.on(contrast = true, own = dsFill("raised")) }
        assertEquals(listOf(false, false), listOf(fallback, inside { dsFill("raised") }).map { it.staysWhenDisabled })
    }

    @Test
    fun `inside glass an empty checkbox or radio keeps its solid fill and its line`() {
        val own = DSFill(colors.surface, colors.text, colors.borderControl, 2.dp)
        assertEquals(own, inside { choiceFill(on = false, solid = true, tone = DSTone.accent, line = 2.dp) })
        assertEquals(own, look("checkbox") { choiceFill(on = false, solid = true, tone = DSTone.accent, line = 2.dp) })
        // One that only shows a mark when it is on does not lose its ground with that.
        assertEquals(colors.surface, inside { choiceFill(on = true, solid = false, tone = DSTone.accent, line = 2.dp) }.background)
    }

    @Test
    fun `a see-through ground is laid over the page's colour inside glass`() {
        val faint = colors.text.copy(alpha = 0.04f)
        assertEquals(faint.compositeOver(colors.bg), inside { onOwnGround(faint) })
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
        val expected = listOf(DSFillMaterial.solid, DSFillMaterial.glass, DSFillMaterial.glass, DSFillMaterial.glass, DSFillMaterial.solid)
        assertEquals(expected, fills.map { it.material })
        assertEquals(colors.dangerText, fills[DSIconButtonEmphasis.danger.ordinal].content)
        val ghost = look("topBar", "actionFill" to "ghost", "actionMaterial" to "glass") { it.asksForGlass("actionMaterial") }
        assertFalse(ghost)
    }

    private companion object {
        /** A colour holds its alpha in 255 steps. */
        const val ROUNDING = 0.004f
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
    private fun <T> inside(
        component: String = "surface",
        vararg settings: Pair<String, String>,
        read: @Composable () -> T,
    ): T {
        val results = mutableListOf<T>()
        look(component, *settings) {
            CompositionLocalProvider(LocalDSGlassPlace provides DSGlassPlace.onGlass, LocalDSMoreContrast provides false) {
                results +=
                    read()
            }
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
