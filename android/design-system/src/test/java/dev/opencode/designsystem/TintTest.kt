package dev.opencode.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.style.Hyphens
import dev.opencode.designsystem.components.navigation.breaksInside
import dev.opencode.designsystem.components.navigation.headerTint
import dev.opencode.designsystem.components.navigation.showsAccent
import dev.opencode.designsystem.components.navigation.stripFill
import dev.opencode.designsystem.components.navigation.tintSpan
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.DSFillMaterial
import dev.opencode.designsystem.draw.DSOnTint
import dev.opencode.designsystem.draw.contrast
import dev.opencode.designsystem.draw.shade
import dev.opencode.designsystem.draw.tinted
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** "A tint from a picture" and what a Mini Player and a Media Header do with one. */
class TintTest {
    private val style = bundledLibrary().style("spotify")
    private val dark = style.themes.first().dark
    private val tints = listOf(0xFF476B67, 0xFF501F19, 0xFFE8D44D, 0xFFFFFFFF, 0xFF000000, 0xFF7A7A7A).map { Color(it) }

    @Test
    fun `contrast is the one of the web's guidelines`() {
        assertEquals(21f, contrast(Color.White, Color.Black), 0.01f)
        assertEquals(4.54f, contrast(Color(0xFF767676), Color.White), 0.01f)
    }

    @Test
    fun `a tint that can be read on is the ground as it is, and any other gives way to the page in tenths`() {
        val words = listOf(DSOnTint(Color.White))
        assertEquals(Color(0xFF501F19), dark.tinted(Color(0xFF501F19), words))
        val pale = Color(0xFFE8D44D)
        val ground = dark.tinted(pale, words)
        assertTrue(contrast(Color.White, ground) >= 4.5f)
        val steps = (10 downTo 1).map { pale.copy(alpha = it / 10f).compositeOver(dark.bg) }
        assertEquals(steps.first { contrast(Color.White, it) >= 4.5f }, ground)
        assertEquals("nothing reads", dark.bg, dark.tinted(pale, listOf(DSOnTint(Color.White, least = 22f))))
    }

    @Test
    fun `every word of a header is read on its tint, and the title on its shade over any picture`() {
        bundledLibrary().styles.flatMap { it.themes }.flatMap { listOf(it.light, it.dark) }.forEach { colors ->
            tints.forEach { tint ->
                val ground = colors.headerTint(tint)
                if (ground == colors.bg) return@forEach
                listOf(colors.text, colors.textMuted).forEach { assertTrue(contrast(it.compositeOver(ground), ground) >= 4.5f) }
                listOf(Color.White, Color.Black).map { ground.shade().compositeOver(it) }.forEach {
                    assertTrue(contrast(colors.text.compositeOver(it), it) >= 4.5f)
                }
            }
        }
    }

    @Test
    fun `a tinted strip is solid, and more of the page comes through for an accent glyph that needs it`() {
        val subtitle = dark.text.copy(alpha = 0.8f)
        tints.forEach { tint ->
            val plain = strip { DSTheme.component("miniPlayer").stripFill(tint, hasAccent = false) }
            assertEquals(DSFillMaterial.solid, plain.material)
            assertEquals(dark.tinted(tint, listOf(DSOnTint(subtitle))), plain.background)
            val lit = strip { DSTheme.component("miniPlayer").stripFill(tint, hasAccent = true) }.background
            assertTrue(contrast(dark.accentText, lit) >= 3f)
        }
        assertNotEquals(
            strip { DSTheme.component("miniPlayer").stripFill(Color(0xFF7A7A7A), false) },
            strip { DSTheme.component("miniPlayer").stripFill(null, false) },
        )
    }

    @Test
    fun `an action that is on is in the accent only where the colour is vouched for`() {
        val solid = DSFill(dark.surface, dark.text)
        assertEquals(listOf(true, false), listOf(false, true).map { solid.showsAccent(isInverse = it) })
        assertEquals(false, solid.copy(material = DSFillMaterial.glass).showsAccent(isInverse = false))
    }

    @Test
    fun `a tint starts at the picture's lower edge, not under words that have moved out`() = assertEquals(400f..544f, tintSpan(400f, 144f))

    @Test
    fun `a long word of a header breaks at any letter without a hyphen`() {
        val display = style.type.display.let { DSTypeRole(it.text.copy(hyphens = Hyphens.Auto), it.family, it.uppercase) }
        assertEquals(Hyphens.None, display.breaksInside().text.hyphens)
    }

    private fun strip(read: @Composable () -> DSFill): DSFill {
        val fills = mutableListOf<DSFill>()
        compose { DSTheme(style, dark = true) { fills += read() } }
        return fills.single()
    }
}
