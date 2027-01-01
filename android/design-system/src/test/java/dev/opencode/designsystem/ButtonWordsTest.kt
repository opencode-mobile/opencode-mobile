package dev.opencode.designsystem

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SnapSpec
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.enableMove
import dev.opencode.designsystem.components.actions.glassGround
import dev.opencode.designsystem.components.inputs.letterSize
import dev.opencode.designsystem.components.inputs.letterWeight
import dev.opencode.designsystem.spec.DSChipsLook
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a style says of the letter on a chip, of how a button comes back from disabled, and of a disabled floating one on glass. */
class ButtonWordsTest {
    private val library = bundledLibrary()
    private val openCode = library.style("opencode")

    private fun <T> read(
        component: String,
        style: DSStyle = openCode,
        look: DSChipsLook? = null,
        value: @Composable (DSComponentStyle) -> T,
    ): T {
        val results = mutableListOf<T>()
        compose { DSTheme(style, dark = false) { results += value(DSTheme.component(component, look)) } }
        return results.single()
    }

    private fun styled(
        component: String,
        between: String,
        said: String,
    ): DSComponentStyle {
        val library =
            libraryWith(
                """{ "groups": [], "components": [{ "id": "$component", "title": "X", "group": "x", "between": { $between } }] }""",
                """{}, "between": { "$component": { $said } }""",
            )
        val style = library.defaultStyle
        return DSComponentStyle(component, style, style.themes.first().light)
    }

    @Test
    fun `an emoji on a chip has a size of its own, and a letter the weight a style gives it`() {
        val menu = DSChipsLook.own("opencode.menu")
        assertEquals(listOf(10.dp, 12.5.dp), read("chips", look = menu) { chips -> listOf("A", ROCKET).map(chips::letterSize) })
        val bold = openCode.withSettings(mapOf("chips" to mapOf("letterWeight" to "bold")))
        assertEquals(FontWeight.Bold, read("chips", bold) { it.letterWeight() })
        library.styles.forEach { style ->
            assertEquals(style.id, FontWeight.SemiBold, read("chips", style) { it.letterWeight() })
            val (letter, emoji) = read("chips", style) { chips -> listOf("A", ROCKET).map(chips::letterSize) }
            assertEquals(style.id, letter, emoji)
        }
    }

    @Test
    fun `an icon button comes back from disabled as the style says, else as a button does`() {
        fun move(
            component: String,
            style: DSStyle = openCode,
        ) = read<FiniteAnimationSpec<Float>>(component, style) { it.enableMove() }
        val moving =
            libraryWith(
                """{ "groups": [], "components": [{ "id": "button", "title": "B", "group": "x" },
                  { "id": "iconButton", "title": "I", "group": "x", "extends": "button" }] }""",
                """{}, "moves": { "button": { "enable": { "ms": 200, "curve": "out" } } }""",
            ).defaultStyle
        assertFalse("An Icon Button does as a button", move("iconButton", moving) is SnapSpec<*>)
        assertEquals("A Split Button has none of its own", move("button"), move("splitButton"))
        library.styles.forEach { assertTrue(it.id, move("iconButton", it) is SnapSpec<*>) }
    }

    @Test
    fun `a disabled floating button on glass can have a ground of its own`() {
        val sizes = """"glassGround": [0, 1], "glassGroundDisabled": [0, 1]"""
        val both = styled("fab", sizes, """"glassGround": 0.92, "glassGroundDisabled": 0.7""")
        assertEquals(0.92f to 0.7f, both.glassGround(enabled = true) to both.glassGround(enabled = false))
        val one = styled("fab", sizes, """"glassGround": 0.92""")
        assertEquals(0.92f, one.glassGround(enabled = false))
        assertNull(read("fab", openCode) { it.glassGround(enabled = false) })
    }

    private companion object {
        const val ROCKET = "\ud83d\ude80"
    }
}
