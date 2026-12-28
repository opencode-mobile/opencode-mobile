package dev.opencode.designsystem.playground

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import dev.opencode.designsystem.playground.tool.ToolColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** "The tool's own look" in shared/design-system/playground.md. */
class ToolLookTest {
    private val library = bundledLibrary()

    private fun contrast(
        color: Color,
        ground: Color,
    ): Double {
        val pair = listOf(color.compositeOver(ground).luminance(), ground.luminance()).sorted()
        return (pair[1] + 0.05) / (pair[0] + 0.05)
    }

    /** Every theme's `bg` in a mode, by the names of its style and theme. */
    private fun stages(dark: Boolean) =
        library.styles.flatMap { style -> style.themes.map { "${style.name} ${it.name} dark=$dark" to it.colors(dark).bg } }

    @Test
    fun `a caption reads on the stage of every theme`() {
        listOf(false, true).forEach { dark ->
            val tool = ToolColors.of(dark)
            stages(dark).forEach { (name, bg) -> assertTrue("$name ${contrast(tool.muted, bg)}", contrast(tool.muted, bg) >= 4.5) }
        }
    }

    @Test
    fun `the edge of a stage is seen against the page and the stage`() {
        listOf(false, true).forEach { dark ->
            val tool = ToolColors.of(dark)
            (stages(dark) + ("page" to tool.page)).forEach { (name, bg) ->
                assertTrue("$name ${contrast(tool.edge, bg)}", contrast(tool.edge, bg) >= 1.3)
            }
        }
    }

    @Test
    fun `the tool's parts read nothing of the selected style`() {
        val files = File("src/main/java/dev/opencode/designsystem/playground/tool").listFiles().orEmpty()
        assertTrue(files.isNotEmpty())
        val hooks = setOf("DSHostedPart", "DSPlainGlyph", "dsFocusShape", "dsPageScroll", "dsReadable")
        files.forEach { file ->
            val used = file.readLines().filter { it.startsWith("import dev.opencode.designsystem.") }.map { it.substringAfterLast('.') }
            assertEquals(file.name, emptyList<String>(), used - hooks - "DSGlyph")
        }
    }

    @Test
    fun `each style remembers its theme`() {
        val hex = library.style("hex")
        val linear = library.style("linear")
        val memory = ThemeMemory().with("hex", "indigo")
        assertEquals("indigo", memory.of(hex).id)
        assertEquals(linear.themes.first(), memory.of(linear))
        assertEquals(
            "indigo",
            memory
                .with(
                    "opencode",
                    library
                        .style("opencode")
                        .themes
                        .last()
                        .id,
                ).of(hex)
                .id,
        )
    }

    @Test
    fun `a theme that a style does not have gives its first`() {
        val hex = library.style("hex")
        assertEquals(hex.themes.first(), ThemeMemory().with("hex", "nothing").of(hex))
        assertEquals(hex.themes.first(), ThemeMemory().with("hex", null).of(hex))
    }
}
