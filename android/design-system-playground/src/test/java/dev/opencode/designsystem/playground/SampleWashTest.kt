package dev.opencode.designsystem.playground

import androidx.compose.ui.graphics.luminance
import dev.opencode.designsystem.playground.pages.sampleWash
import org.junit.Assert.assertEquals
import org.junit.Test

class SampleWashTest {
    @Test
    fun `text can be read on the sample wash in every theme, light and dark`() {
        val faint =
            bundledLibrary().styles.flatMap { style ->
                style.themes.flatMap { theme ->
                    listOf(false to theme.light, true to theme.dark).mapNotNull { (dark, colors) ->
                        val (low, high) = listOf(colors.text, sampleWash(dark)).map { it.luminance() + 0.05f }.sorted()
                        "${style.id} ${theme.id} ${if (dark) "dark" else "light"}: ${high / low}".takeIf { high / low < 4.5f }
                    }
                }
            }
        assertEquals(emptyList<String>(), faint)
    }
}
