package dev.opencode.designsystem

import dev.opencode.designsystem.draw.DSRendered
import dev.opencode.designsystem.draw.DSRenderers
import dev.opencode.designsystem.theme.DSComponentStyle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** Custom drawing, with a renderer of the test's own: it has to work also while no shipped style names one. */
class DSRenderersTest {
    private class Config(
        val word: String,
    )

    private val drawings = mutableListOf<String>()

    private val style =
        libraryWith(
            catalog =
                """
                {
                  "groups": [{ "id": "inputs", "title": "Inputs" }],
                  "components": [
                    { "id": "known", "title": "Known", "group": "inputs", "style": {} },
                    { "id": "future", "title": "Future", "group": "inputs", "style": {} },
                    { "id": "plain", "title": "Plain", "group": "inputs", "style": {} }
                  ]
                }
                """.trimIndent(),
            components = """{ "known": { "renderer": "$KEY" }, "future": { "renderer": "test.future" } }""",
        ).defaultStyle

    @Before
    fun register() = DSRenderers.register<Config>(KEY) { config, _ -> drawings += "custom ${config.word}" }

    @After
    fun unregister() {
        DSRenderers.entries.remove(KEY)
    }

    @Test
    fun `a style's renderer draws the component from its configuration`() {
        assertEquals(listOf("custom on"), draw("known", Config("on")))
    }

    @Test
    fun `a key this build does not know falls back to the default drawing`() {
        assertEquals(listOf("default"), draw("future", Config("on")))
    }

    @Test
    fun `a component without a renderer gets the default drawing`() {
        assertEquals(listOf("default"), draw("plain", Config("on")))
    }

    @Test
    fun `a renderer for another configuration falls back to the default drawing`() {
        assertEquals(listOf("default"), draw("known", "another component's configuration"))
    }

    @Test
    fun `every renderer a shipped style names has a drawing`() {
        bundledLibrary().styles.forEach { style ->
            style.catalog.components.mapNotNull { style.renderer(it.id) }.forEach { key ->
                assertEquals("${style.id} names $key", true, DSRenderers.entries.containsKey(key))
            }
        }
    }

    /** Composes [component] once and returns what drew it. */
    private fun <C : Any> draw(
        component: String,
        config: C,
    ): List<String> {
        val settings = DSComponentStyle(component, style, style.themes.first().light)
        compose { DSRendered(settings, config) { _, _ -> drawings += "default" } }
        return drawings
    }

    private companion object {
        const val KEY = "test.known"
    }
}
