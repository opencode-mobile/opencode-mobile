package dev.opencode.designsystem.playground

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.playground.pages.lookSpecimens
import dev.opencode.designsystem.playground.pages.sampleFor
import dev.opencode.designsystem.playground.tool.ToolTheme
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Every component is drawn in every style with each of its variants, states and looks, without a device. A word that a style sets and
 * Android does not draw stops a debug build where it is read, for example an unknown fill, so it fails here with the style, the component
 * and the word. Draw the word first, or do not set it for Android yet. `CatalogPending` does not excuse it: that list says what is not
 * drawn, and this what a style may not ask for.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EveryPageIsDrawnTest {
    private val library = bundledLibrary()
    private val screens = ScreenFile(emptyList(), library)
    private val pages =
        library.catalog.components
            .filter { sampleFor(it) != null }
            .map { it.id }

    @Test
    fun `no style asks for a word that stops a debug build`() {
        val faults =
            library.styles.flatMap { style ->
                val hosts = style.themes.flatMap { theme -> listOf(theme.id to false, theme.id to true) }
                hosts.flatMap { (theme, dark) -> faults(style, theme, dark) }.distinct()
            }
        assertEquals("draw it first, or do not set it for Android yet:", "", faults.joinToString("\n"))
    }

    @Test
    fun `every look of a style is on its page`() {
        val missing =
            library.styles.flatMap { style ->
                (pages - WITHOUT_LOOK).filter { style.looks(it).isNotEmpty() && it !in lookSpecimens }.map { "${style.id}, $it" }
            }
        assertEquals("has a look and no specimen in LookSpecimens.kt:", "", missing.joinToString("\n"))
    }

    /** Without it a page that is no longer drawn would pass as one without a fault. */
    @Test
    fun `a word that nothing draws is found`() {
        val wrong = mapOf("chips" to mapOf("fill" to "nonsense"), "dialog" to mapOf("fill" to "nonsense"))
        val style = library.style("opencode").withSettings(wrong)
        val found = faults(style, style.themes.first().id, false, listOf("chips", "tag", "dialog"))
        assertEquals(listOf("opencode, chips", "opencode, dialog"), found.map { it.substringBefore(":") })
        assertTrue(found.toString(), found.all { "\"nonsense\"" in it })
    }

    /** What stops each of the [pages], one line for each: style, component, and what the renderer says of the word. */
    private fun faults(
        style: DSStyle,
        theme: String,
        dark: Boolean,
        pages: List<String> = this.pages,
    ): List<String> {
        val look = PlaygroundLook(library, screens, style, ThemeMemory(), dark, {}, { _, _ -> }, {})
        val found = mutableListOf<String>()
        val drawn = mutableSetOf<String>()
        var left = pages
        // A page that throws ends the composition, so the next one starts a new one.
        while (left.isNotEmpty()) {
            var id by mutableStateOf(left.first())
            try {
                runComposeUiTest {
                    mainClock.autoAdvance = false
                    setContent {
                        CompositionLocalProvider(LocalDensity provides Density(1f)) {
                            ToolTheme(dark) {
                                DSTheme(style, theme, dark) {
                                    // As tall as the longest page, so that nothing is left out.
                                    Box(Modifier.requiredSize(411.dp, 40000.dp)) {
                                        key(id) { ComponentPage(id, look, ScrollState(0)) {} }
                                    }
                                }
                            }
                        }
                        val page = id
                        SideEffect { drawn += page }
                    }
                    left.forEach { page ->
                        runOnUiThread { id = page }
                        mainClock.advanceTimeByFrame()
                        waitForIdle()
                    }
                }
                left = emptyList()
            } catch (fault: RuntimeException) {
                found += "${style.id}, $id: ${fault.message}"
                drawn += id
                left = left.drop(left.indexOf(id) + 1)
            }
        }
        assertEquals("not drawn in ${style.id}:", emptyList<String>(), pages - drawn)
        return found
    }
}

/** They take no look on Android, so a style's look cannot reach them. One that gets the parameter goes from here to `LookSpecimens.kt`. */
private val WITHOUT_LOOK = setOf("swipeActions", "selectableCard", "statTile", "codeSnippet", "textArea", "fieldGroup", "select")
