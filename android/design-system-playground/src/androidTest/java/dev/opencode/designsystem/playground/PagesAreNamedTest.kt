package dev.opencode.designsystem.playground

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.AccessibilityAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.playground.pages.sampleFor
import dev.opencode.designsystem.playground.tool.ToolTheme
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Everything a page of the catalogue lets a person press, set or write in has a name, a role and room for a finger. */
class PagesAreNamedTest {
    @get:Rule
    val rule = createComposeRule()

    private val library = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext)
    private val screens = ScreenFile.load(InstrumentationRegistry.getInstrumentation().targetContext, library)

    @Test
    fun everyControlHasANameARoleAndRoom() {
        val ids =
            library.catalog.components
                .filter { sampleFor(it) != null }
                .map { it.id }
        val style = library.style("opencode")
        val look = PlaygroundLook(library, screens, style, ThemeMemory(), false, {}, { _, _ -> }, {})
        var id by mutableStateOf(ids.first())
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                ToolTheme(false) {
                    DSTheme(style, look.theme(style).id, false) {
                        // As tall as the longest page, so that nothing is cut off.
                        Box(Modifier.requiredSize(411.dp, 40000.dp)) {
                            key(id) { ComponentPage(id, look, ScrollState(0)) {} }
                        }
                    }
                }
            }
        }
        val faults =
            (ids - SYSTEM_PICKERS).flatMap { page ->
                rule.runOnUiThread { id = page }
                rule.mainClock.advanceTimeBy(1200)
                val nodes = rule.onAllNodes(isRoot()).fetchSemanticsNodes().flatMap { it.all() }
                nodes.mapNotNull { node -> node.fault()?.let { "$page: $it: ${node.line()}" } }
            }
        assertEquals("", faults.joinToString("\n"))
    }
}

private fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }

private fun SemanticsNode.line() =
    with(touchBoundsInRoot) { "${width.toInt()} x ${height.toInt()} " } +
        config.joinToString { (key, value) -> if (value is AccessibilityAction<*>) key.name else "${key.name}=$value" }.take(300)

/** What a person who cannot see it, or has large fingers, misses in this. Null when it is no control, or has all. */
private fun SemanticsNode.fault(): String? {
    val isField = SemanticsProperties.EditableText in config
    val isDragged = SemanticsActions.SetProgress in config
    val isPressed = !isField && !isDragged && SemanticsActions.OnClick in config
    if (!isField && !isDragged && !isPressed) return null
    // Compose names the links in a text by the text, and marks them for itself. What has no place is folded away or out of view.
    if (config.any { it.key.name == "LinkTestMarker" } || !layoutInfo.isPlaced || boundsInRoot.isEmpty) return null
    val names =
        config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
            config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    val room = touchBoundsInRoot
    val isSmall =
        when {
            // As high as the style's touch size. The line of a Split Pane is thin, as the rules ask.
            isDragged -> room.height < DRAGGED
            // What cannot take the focus is pressed only by a screen reader.
            isPressed && SemanticsActions.RequestFocus !in config && SemanticsProperties.Disabled !in config -> false
            else -> room.minDimension < PRESSED - ROUNDING
        }
    return when {
        names.none { it.isNotBlank() } -> "no name"
        isPressed && SemanticsProperties.Role !in config -> "no role"
        isSmall -> "small"
        else -> null
    }
}

/** The system draws these, and they name themselves. */
private const val SYSTEM_PICKERS = "dateTimePicker"
private const val PRESSED = 48f
private const val DRAGGED = 44f
private const val ROUNDING = 0.6f
