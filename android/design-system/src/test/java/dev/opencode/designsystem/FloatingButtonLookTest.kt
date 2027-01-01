package dev.opencode.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.disabledPlainly
import dev.opencode.designsystem.components.actions.fabElevation
import dev.opencode.designsystem.components.actions.fabFill
import dev.opencode.designsystem.components.actions.labelAlign
import dev.opencode.designsystem.spec.DSFloatingActionButtonLook
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The quiet Floating Action Button of the app, where the lines of a Button start, and that another style keeps its own. */
class FloatingButtonLookTest {
    private val library = bundledLibrary()
    private val openCode = library.style("opencode")

    private fun <T> read(
        component: String,
        style: DSStyle = openCode,
        look: DSFloatingActionButtonLook? = null,
        dark: Boolean = false,
        value: @Composable (DSComponentStyle) -> T,
    ): T {
        val results = mutableListOf<T>()
        compose { DSTheme(style, dark = dark) { results += value(DSTheme.component(component, look)) } }
        return results.single()
    }

    @Test
    fun `the quiet one has the floating ground, a line of the text and the system's shadow`() {
        val quiet = DSFloatingActionButtonLook.quiet
        listOf(false, true).forEach { dark ->
            val colors = openCode.themes.first().let { if (dark) it.dark else it.light }
            val fill = read("fab", look = quiet, dark = dark) { it.fabFill() }
            assertEquals(colors["surfaceFloating"], fill.background)
            assertEquals(colors.text.copy(alpha = 0.1f), fill.border)
        }
        assertEquals("system", read("fab", look = quiet) { it.option("shadowForm") })
        val shadow = read("fab", look = quiet) { it.fabElevation() }
        assertEquals(Triple(8.dp, 2.dp, 0.12f), Triple(shadow.blur, shadow.y, shadow.opacity))
        assertEquals(
            listOf(36.dp, 14.dp, 6.dp, 16.dp),
            read("fab", look = quiet) { style -> listOf("sizeSmall", "padX", "gap", "glyph").map { style.sizeBetween(it) } },
        )
    }

    @Test
    fun `a disabled one that keeps its strength has a weaker ground and its line`() {
        val fill = read("fab", look = DSFloatingActionButtonLook.quiet) { it.fabFill() }
        val muted = openCode.themes.first().light.textMuted
        val off = fill.disabledPlainly(muted)
        assertEquals(fill.background.copy(alpha = 0.7f), off.background)
        assertEquals(muted to fill.border, off.content to off.border)
    }

    @Test
    fun `without a look every style keeps its shadow and its sizes`() {
        library.styles.forEach { style ->
            assertEquals(style.id, read("fab", style) { it.elevation("elevation") }, read("fab", style) { it.fabElevation() })
            assertEquals(style.id, "auto", read("fab", style) { it.option("shadowForm") })
            assertNull(style.id, read("fab", style) { it.sizeBetween("sizeSmall") })
        }
    }

    @Test
    fun `a style can start the lines of a label at the start, and never those of a pill`() {
        library.styles.forEach { style -> assertEquals(style.id, TextAlign.Center, read("button", style) { it.labelAlign() }) }
        val start = openCode.withSettings(mapOf("button" to mapOf("labelAlign" to "start")))
        assertEquals(TextAlign.Start, read("button", start) { it.labelAlign() })
        assertEquals(TextAlign.Center, read("button", start) { it.labelAlign(pill = true) })
    }
}
