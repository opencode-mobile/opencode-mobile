package dev.opencode.designsystem

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.overlays.DSModal
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.lineHeight
import dev.opencode.designsystem.draw.lineHeights
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.theme.DSTextSize
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** How tall text is, which only a device with its fonts can say. */
class TrimmedLinesTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val library = DSLibrary.load(context)

    private fun show(
        style: DSStyle,
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) = rule.setContent {
        CompositionLocalProvider(LocalDensity provides Density(DENSITY, fontScale)) { DSTheme(style, content = content) }
    }

    /** Size, line height and weight of the app's roles, and the height of one and of two lines of them that was measured in the app. */
    private val app =
        mapOf(
            "body" to Triple(16, 26, 400) to (18.7f to 45.0f),
            "bodyTight" to Triple(14, 20, 400) to (16.4f to 36.6f),
            "caption" to Triple(13, 18, 400) to (15.2f to 33.5f),
            "label" to Triple(14, 18, 500) to (16.4f to 34.7f),
            "labelSmall" to Triple(12, 16, 400) to (14.1f to 30.1f),
            "title" to Triple(20, 28, 500) to (23.6f to 51.8f),
            "heading" to Triple(16, 22, 500) to (18.7f to 40.8f),
        )

    @Test
    fun oneAndTwoLinesAreAsTallAsTheAppDrawsThem() {
        val style = library.style("opencode")
        val drawn = mutableMapOf<String, Int>()
        val asked = mutableMapOf<String, Float>()
        show(style) {
            Column {
                app.keys.forEach { (name, font) ->
                    val role = requireNotNull(style.type[name])
                    for (lines in 1..2) {
                        val words = List(lines) { "Hxg" }.joinToString("\n")
                        DSLabel(words, role, Modifier.onSizeChanged { drawn["$name $lines"] = it.height })
                        // The app's text style, which says nothing of how its lines are trimmed.
                        BasicText(
                            words,
                            Modifier.onSizeChanged { drawn["$name $lines app"] = it.height },
                            TextStyle(fontSize = font.first.sp, lineHeight = font.second.sp, fontWeight = FontWeight(font.third)),
                        )
                    }
                    asked["$name 1"] = with(LocalDensity.current) { role.lineHeight().toPx() }
                    asked["$name 2"] = with(LocalDensity.current) { role.lineHeights(2).toPx() }
                }
            }
        }
        rule.waitForIdle()
        app.forEach { (key, heights) ->
            val name = key.first
            assertEquals(name, heights.first, drawn.getValue("$name 1") / DENSITY, 0.1f)
            assertEquals(name, heights.second, drawn.getValue("$name 2") / DENSITY, 0.1f)
            for (lines in 1..2) {
                assertEquals("$name $lines", drawn.getValue("$name $lines app"), drawn.getValue("$name $lines"))
                assertEquals(
                    "$name $lines, as a glyph beside it hears",
                    drawn.getValue("$name $lines").toFloat(),
                    asked.getValue("$name $lines"),
                    1f,
                )
            }
        }
    }

    @Test
    fun everyOtherStyleKeepsTheWholeLine() {
        val drawn = mutableMapOf<String, Pair<Int, Float>>()
        val others = library.styles.filter { it.id != "opencode" }
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(DENSITY, 1f)) {
                Column {
                    others.forEach { style ->
                        DSTheme(style) {
                            listOf("title", "body", "caption").forEach { name ->
                                val role = requireNotNull(style.type[name])
                                val line = with(LocalDensity.current) { role.text.lineHeight.toPx() }
                                DSLabel("Hxg", role, Modifier.onSizeChanged { drawn["${style.id} $name"] = it.height to line })
                            }
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        assertEquals(others.size * 3, drawn.size)
        drawn.forEach { (name, sizes) -> assertEquals(name, sizes.second, sizes.first.toFloat(), 1f) }
    }

    @Test
    fun whatOpensOverThePageHasTheTextSizeOfThePlaceThatOpenedIt() {
        var inside = 0f
        rule.setContent {
            DSTheme(library.style("opencode"), textSize = DSTextSize.Given(1.7f)) {
                DSModal(true, {}, "Title", "Close") { inside = LocalDensity.current.fontScale }
            }
        }
        rule.waitForIdle()
        assertEquals(1.7f, inside, 0f)
    }

    @Test
    fun oneStyleByItselfIsTheSameAsAmongAll() {
        val one = DSLibrary.loadStyle(context, "opencode")
        assertEquals(
            library
                .style("opencode")
                .type.body.text,
            one.type.body.text,
        )
        assertTrue(one === DSLibrary.loadStyle(context, "opencode"))
    }

    private companion object {
        /** That of the emulator the app was measured on. */
        const val DENSITY = 2.625f
    }
}
