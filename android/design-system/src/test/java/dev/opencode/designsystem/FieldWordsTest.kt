package dev.opencode.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.inputs.DSSearchFieldTone
import dev.opencode.designsystem.components.inputs.DSTextAreaGrowth
import dev.opencode.designsystem.components.inputs.DSTextInputSubmit
import dev.opencode.designsystem.components.inputs.areaLines
import dev.opencode.designsystem.components.inputs.cutTo
import dev.opencode.designsystem.components.inputs.formGap
import dev.opencode.designsystem.components.inputs.ink
import dev.opencode.designsystem.components.inputs.inputLook
import dev.opencode.designsystem.components.inputs.isCutOf
import dev.opencode.designsystem.components.inputs.restingWidth
import dev.opencode.designsystem.components.inputs.searchLook
import dev.opencode.designsystem.components.inputs.searchParts
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The words of Text Input, Text Area, Search Field and Form Field that stand in no other test. */
class FieldWordsTest {
    private val library = bundledLibrary()
    private val openCode = library.style("opencode")
    private val others = library.styles.filter { it.id != "opencode" }

    private fun <T> read(
        component: String,
        style: DSStyle = openCode,
        read: @Composable (DSComponentStyle) -> T,
    ): T {
        val results = mutableListOf<T>()
        compose { DSTheme(style, dark = false) { results += read(DSTheme.component(component)) } }
        return results.single()
    }

    @Test
    fun `submit is the catalogue's`() {
        val words =
            library.catalog
                .component("textInput")
                ?.variants
                ?.get("submit")
        assertEquals(words, DSTextInputSubmit.entries.map { it.name })
    }

    @Test
    fun `a field of an app can have a thick line in error, a cursor of its own and no movement`() {
        val style =
            openCodeOver(
                """
                {
                  "between": { "textInput": { "disabled": 0.6 } },
                  "moves": { "textInput": { "focus": { "ms": 0 } } },
                  "components": { "textInput": { "errorStroke": "thick", "caretColor": "onAccentSoft" } }
                }
                """,
            )
        listOf("textInput", "textArea").forEach { id ->
            val look = read(id, style) { it.inputLook() }
            assertEquals(id, listOf(1.dp, 2.dp), listOf(false, true).map { look.restingWidth(1.dp, isError = it, readOnly = false) })
            assertEquals(id, 0.6f, look.disabled)
            assertNull(id, look.focusMove)
            assertEquals(id, read(id, style) { DSTheme.colors.onAccentSoft }, read(id, style) { look.ink(DSTheme.colors).caret })
        }
    }

    @Test
    fun `the parts of a search field can have sizes of their own`() {
        val style =
            openCodeWith(
                """"searchField": { "radius": "sm",""" to
                    """"searchField": { "markColor": "textSubtle", "clearColor": "textSubtle", "clearRoom": "give", "radius": "sm",""",
                """"searchField": { "clearPlace": 32 }""" to
                    """"searchField": { "clearPlace": 32, "mark": 18, "clearGlyph": 18, "clearGap": 0, "spinner": 18 }""",
            )
        val parts = read("searchField", style) { it.searchParts(it.searchLook(DSSearchFieldTone.default)) }
        assertEquals(listOf(18.dp, 32.dp, 18.dp, 0.dp), listOf(parts.mark, parts.clear.place, parts.clear.glyph, parts.clearGap))
        assertEquals(listOf(18.dp, 18.dp), listOf(parts.spinner, parts.spinnerPlace))
        val subtle = read("searchField") { DSTheme.colors.textSubtle }
        assertEquals(listOf(subtle, subtle), listOf(parts.markColor, parts.clear.color))
        assertTrue(parts.givesRoom)
        val form = openCodeOver("""{ "between": { "formField": { "gap": 6 } } }""")
        assertEquals(6.dp, read("formField", form) { it.formGap() })
    }

    @Test
    fun `the other styles keep the field that they had`() {
        others.forEach { style ->
            val look = read("textInput", style) { it.inputLook() }
            val thin = style.stroke.thin
            assertEquals(style.id, maxOf(look.stroke, thin), look.restingWidth(thin, isError = true, readOnly = false))
            assertFalse(style.id, look.onEdge)
            assertNull(style.id, look.disabled)
            assertNull(style.id, look.focusMove)
            val ink = read("textInput", style) { look.ink(DSTheme.colors) }
            assertEquals(style.id, ink.text, ink.caret)
            assertEquals(style.id, read("formField", style) { it.space("gap") }, read("formField", style) { it.formGap() })
        }
    }

    @Test
    fun `the other styles keep what stands round the text of a search field`() {
        others.forEach { style ->
            val (parts, usual) =
                read("searchField", style) {
                    val look = it.searchLook(DSSearchFieldTone.default)
                    it.searchParts(look) to look.ink(DSTheme.colors)
                }
            val size = style.size
            assertEquals(style.id, listOf(size.iconMd, size.iconLg, size.iconSm), listOf(parts.mark, parts.clear.place, parts.clear.glyph))
            assertEquals(style.id, style.space.sm, parts.clearGap)
            assertEquals(style.id, usual.glyph, parts.markColor)
            assertNull(style.id, parts.clear.cross)
            assertFalse(style.id, parts.givesRoom)
            assertEquals(style.id, parts.clear.disc != null, parts.endsAtDisc)
            if (parts.clear.disc == null) assertEquals(style.id, usual.glyph, parts.clear.color)
        }
    }

    @Test
    fun `the lines of a text area come before its growth`() {
        val (fixed, auto) = DSTextAreaGrowth.fixed to DSTextAreaGrowth.auto
        assertEquals(listOf(3..3, 3..Int.MAX_VALUE), listOf(fixed, auto).map { areaLines(it, minLines = null, maxLines = null) })
        assertEquals(1..5, areaLines(fixed, minLines = 1, maxLines = 5))
        assertEquals(2..2, areaLines(auto, minLines = null, maxLines = 2))
        assertEquals(6..6, areaLines(fixed, minLines = 6, maxLines = null))
    }

    @Test
    fun `a text is cut to what fits, with the cursor inside`() {
        val pasted = TextFieldValue("abcdefgh", TextRange(2, 8))
        assertEquals(TextFieldValue("abcde", TextRange(2, 5)), pasted.cutTo(5))
        assertEquals(pasted, pasted.cutTo(8))
        assertEquals(pasted, pasted.cutTo(null))
    }

    @Test
    fun `a word that is being composed is not cut, and the caller hears what fits`() {
        val typing = TextFieldValue("abcdef", TextRange(6), composition = TextRange(3, 6))
        assertEquals(typing, typing.cutTo(5))
        assertEquals("abcde", typing.text.cutTo(5))
        assertTrue(isCutOf("abcde", typing, 5))
        assertFalse("the caller set another text", isCutOf("xyz", typing, 5))
        assertFalse("it is done", isCutOf("abcde", typing.copy(composition = null), 5))
    }
}
