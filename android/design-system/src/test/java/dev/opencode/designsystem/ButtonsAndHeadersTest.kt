package dev.opencode.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.ButtonKind
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonGroupItem
import dev.opencode.designsystem.components.actions.DSButtonShape
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonShape
import dev.opencode.designsystem.components.actions.DSSplitButtonSize
import dev.opencode.designsystem.components.actions.buttonFill
import dev.opencode.designsystem.components.actions.buttonSides
import dev.opencode.designsystem.components.actions.corner
import dev.opencode.designsystem.components.actions.disabledPlainly
import dev.opencode.designsystem.components.actions.iconButtonFill
import dev.opencode.designsystem.components.actions.linkText
import dev.opencode.designsystem.components.actions.pillInk
import dev.opencode.designsystem.components.actions.pillWidth
import dev.opencode.designsystem.components.inputs.chipFill
import dev.opencode.designsystem.components.inputs.chipGlyph
import dev.opencode.designsystem.components.inputs.isPicture
import dev.opencode.designsystem.components.lists.DSSectionHeaderEmphasis
import dev.opencode.designsystem.components.lists.DSSectionHeaderInset
import dev.opencode.designsystem.components.lists.titleText
import dev.opencode.designsystem.components.lists.titleWithValue
import dev.opencode.designsystem.draw.longPressOf
import dev.opencode.designsystem.spec.DSChipsLook
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.spec.DSLinkLook
import dev.opencode.designsystem.spec.DSLook
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.enums.EnumEntries

/** Button and its relatives, Section Header and the chip that opens a menu as the app has them, and that another style keeps its own. */
class ButtonsAndHeadersTest {
    private val library = bundledLibrary()
    private val openCode = library.style("opencode")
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

    @Test
    fun `the new names are the catalogue's`() {
        assertVariant("button", "shape", DSButtonShape.entries)
        assertVariant("iconButton", "shape", DSIconButtonShape.entries)
        assertVariant("splitButton", "size", DSSplitButtonSize.entries)
        assertVariant("sectionHeader", "emphasis", DSSectionHeaderEmphasis.entries)
        assertVariant("sectionHeader", "inset", DSSectionHeaderInset.entries)
    }

    @Test
    fun `a disabled button that keeps its strength has colours of its own`() {
        val any = look("button") { it.buttonFill(DSButtonEmphasis.primary) }
        val filled = any.disabledPlainly(ButtonKind.filled, 1.dp, colors, lineOver = false, inOklab = true)
        assertEquals(listOf(colors.surface, colors.textMuted, colors.borderSoft), listOf(filled.background, filled.content, filled.border))

        val accent = any.disabledPlainly(ButtonKind.accent, 1.dp, colors, lineOver = false, inOklab = true)
        val ground = lerp(colors.surface, colors.accent, 0.1f)
        assertEquals(listOf(ground, colors.textSubtle, ground), listOf(accent.background, accent.content, accent.border))
        val over = any.disabledPlainly(ButtonKind.accent, 1.dp, colors, lineOver = true, inOklab = true)
        assertEquals(ground to colors.accent.copy(alpha = 0.1f), over.background to over.border)
        val usual = any.disabledPlainly(ButtonKind.accent, 1.dp, colors, lineOver = false, inOklab = false).background
        assertEquals("Without the word it is mixed in sRGB", colors.surface.red * 0.9f + colors.accent.red * 0.1f, usual.red, 0.005f)

        val bare = look("button") { it.buttonFill(DSButtonEmphasis.tertiary) }
        assertEquals(
            bare.background to colors.textSubtle,
            bare.disabledPlainly(ButtonKind.bare, 1.dp, colors, lineOver = false, inOklab = true).let { it.background to it.content },
        )
    }

    @Test
    fun `a filled button has the soft line and a red icon button is filled where the style says so`() {
        val own = openCode.withSettings(mapOf("button" to mapOf("lineColor" to "borderSoft"), "iconButton" to mapOf("dangerFill" to "solid")))

        fun secondary(style: DSStyle) = look("button", style) { it.buttonFill(DSButtonEmphasis.secondary) }.let { it.background to it.border }
        assertEquals(colors.surface to colors.borderSoft, secondary(own))
        assertEquals(colors.surface to colors.border, secondary(openCode))
        assertEquals(colors.accent, look("button") { it.buttonFill(DSButtonEmphasis.accent) }.background)
        assertEquals(colors.danger, look("iconButton", own) { it.iconButtonFill(DSIconButtonEmphasis.danger) }.background)
        assertEquals(0f, look("iconButton", linear) { it.iconButtonFill(DSIconButtonEmphasis.danger) }.background.alpha)
    }

    @Test
    fun `sizes between two steps reach only the style that has them`() {
        fun sizes(style: DSStyle) = look("button", style) { listOf(it.buttonSides(), it.buttonSides(pill = true), it.pillWidth()) }
        val own =
            DSLibrary.parse {
                val text = File("src/main/assets/design-system/$it").readText()
                if (it != "styles/opencode.json") return@parse text
                val here = "\"between\": { \"splitPane\": {"
                check(text.split(here).size == 2)
                text.replace(here, here.replace("{ ", "{ \"button\": { \"padX\": 14, \"pillPadX\": 18, \"pillWidth\": 96 }, "))
            }.style("opencode")
        assertEquals(listOf(14.dp, 18.dp, 96.dp), sizes(own))
        val usual = look("button", linear) { it.space("padX") }
        assertEquals(listOf(usual, usual, 0.dp), sizes(linear))
        assertEquals(8.dp, look("iconButton") { it.corner(DSIconButtonShape.square) })
    }

    @Test
    fun `a part of a pill is in the colour of its state`() {
        fun ink(
            enabled: Boolean = true,
            active: Boolean = false,
        ) = colors.pillInk(DSButtonGroupItem("Edit", {}, enabled = enabled, active = active))
        assertEquals(listOf(colors.text, colors.onAccentSoft), listOf(ink(), ink(active = true)))
        assertEquals(colors.textSubtle, ink(enabled = false, active = true))
    }

    @Test
    fun `a long press is there only with something to do`() {
        var runs = 0
        assertNull(longPressOf(null, "More"))
        val held = longPressOf({ runs += 1 }, "More")
        held?.run?.invoke()
        assertEquals("More" to 1, held?.label to runs)
    }

    @Test
    fun `the strong look of a link is semibold`() {
        assertEquals(FontWeight.SemiBold, look("link", look = DSLinkLook.strong) { it.linkText() }.text.fontWeight)
        assertEquals(look("link", linear) { it.text("text") }.text, look("link", linear) { it.linkText() }.text)
    }

    @Test
    fun `a header's value keeps its case and has the colour of what can be pressed`() {
        val words = titleWithValue("RECENT", "24h", Color.Red)
        assertEquals("RECENT \u00b7 24h", words.text)
        val value = words.spanStyles.single()
        assertEquals("24h" to Color.Red, words.text.substring(value.start, value.end) to value.item.color)
    }

    @Test
    fun `a quiet header is never in capitals`() {
        assertTrue(look("sectionHeader") { it.titleText(DSSectionHeaderEmphasis.default) }.uppercase)
        assertFalse(look("sectionHeader") { it.titleText(DSSectionHeaderEmphasis.quiet) }.uppercase)
    }

    @Test
    fun `a chip that opens a menu has a look and a widest label of its own, and other chips keep theirs`() {
        val menu = DSChipsLook.own("opencode.menu")
        val (rest, chosen) = look("chips", look = menu) { it.chipFill(false) to it.chipFill(true) }
        assertEquals(listOf(colors.surface, colors.textMuted, colors.border), listOf(rest.background, rest.content, rest.border))
        assertEquals(colors.accent.copy(alpha = 0.12f) to colors.accent.copy(alpha = 0.3f), chosen.background to chosen.border)
        assertEquals(16.dp, look("chips", look = menu) { it.chipGlyph() })
        assertEquals(240.dp, look("chips", look = menu) { it.sizeBetween("labelWidth") })
        assertNull(look("chips") { it.sizeBetween("labelWidth") })
    }

    @Test
    fun `an emoji on a chip is told from a letter`() {
        assertEquals(listOf(false, false, false, false, false), listOf("A", "\u00c4", "7", "?", "").map { it.isPicture() })
        assertEquals(listOf(true, true, true), listOf("\ud83d\ude80", "\u2764\ufe0f", "1\ufe0f\u20e3").map { it.isPicture() })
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
