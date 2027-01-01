package dev.opencode.mobile.ui.components

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import dev.opencode.mobile.R
import dev.opencode.mobile.theme.OpenCodeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.Locale

/** The answers of a permission prompt: how they share the line, and which of them shows that it is being sent. */
class PermissionAnswersTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var language by mutableStateOf("en")
    private var wide by mutableStateOf(340.dp)
    private var scale by mutableStateOf(1f)
    private var submitting by mutableStateOf(false)
    private val heard = mutableListOf<OpenCodeSessionComposerAction>()

    private fun resources() =
        rule.activity
            .createConfigurationContext(Configuration(rule.activity.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) })

    private fun show() =
        rule.setContent {
            val context = resources()
            CompositionLocalProvider(
                LocalContext provides context,
                LocalConfiguration provides context.resources.configuration,
                LocalResources provides context.resources,
                LocalDensity provides Density(LocalDensity.current.density, scale),
            ) {
                OpenCodeTheme {
                    Box(Modifier.width(wide)) {
                        OpenCodeSessionComposer(
                            state =
                                OpenCodeSessionComposerState.Permission(
                                    requestId = "request",
                                    sessionId = "session",
                                    permission = "bash",
                                    patterns = listOf("npm test"),
                                    alwaysPatterns = listOf("npm *"),
                                    submitting = submitting,
                                ),
                            onAction = { heard += it },
                        )
                    }
                }
            }
        }

    private val labels: List<String>
        get() =
            listOf(R.string.component_composer_deny, R.string.component_composer_always, R.string.component_composer_allow_once)
                .map { resources().getString(it) }

    private fun bounds(label: String): DpRect = rule.onNodeWithText(label).getUnclippedBoundsInRoot()

    private fun words(label: String): TextLayoutResult {
        val found = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(label, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(found) }
        return found.single()
    }

    /** Makes the row of the answers [units] wide, whatever the card round it takes. */
    private fun give(units: Int) {
        repeat(2) {
            rule.waitForIdle()
            val (deny, _, once) = labels
            val now = bounds(once).right - bounds(deny).left
            rule.runOnIdle { wide += units.dp - now }
        }
        rule.waitForIdle()
        assertEquals(units.toFloat(), (bounds(labels[2]).right - bounds(labels[0]).left).value, 0.8f)
    }

    private fun tops() = labels.map { bounds(it).top }.distinct().size

    @Test
    fun englishStaysOnOneLineOnASmallPhone() {
        show()
        listOf(354, 327).forEach { units ->
            give(units)
            assertEquals("in $units", 1, tops())
        }
    }

    /** These did not fit on a small phone. Every answer can be read, on one line or on two, and none leaves the row. */
    @Test
    fun longAnswersAreNeverCut() {
        show()
        listOf("bn", "ne", "si", "tg", "uk", "de", "en").forEach { tag ->
            listOf(1f, 2f).forEach { size ->
                rule.runOnIdle {
                    language = tag
                    scale = size
                }
                give(327)
                val start = bounds(labels[0]).left
                labels.forEach {
                    assertTrue("$tag at $size: $it", !words(it).hasVisualOverflow)
                    assertTrue("$tag at $size: $it", bounds(it).left >= start - 0.5.dp && (bounds(it).right - start).value <= 327.8f)
                }
                assertTrue("$tag at $size", tops() in 1..3)
                if (size == 1f) labels.forEach { assertEquals("$tag: $it", 1, words(it).lineCount) }
            }
        }
    }

    @Test
    fun theAnswerThatIsBeingSentShowsItAndNothingMoves() {
        show()
        give(327)
        val (deny, always, once) = labels
        listOf(deny, always, once).forEach { tapped ->
            heard.clear()
            val before = labels.map { bounds(it) }
            rule.onNodeWithText(tapped).performClick()
            rule.runOnIdle {
                assertEquals(1, heard.size)
                submitting = true
            }
            rule.waitForIdle()
            assertEquals(before, labels.map { bounds(it) })
            assertEquals(listOf(tapped), labels.filter(::spins))
            // It is not dimmed, but takes no second tap; the others are off.
            labels.forEach { rule.onNodeWithText(it).assertIsNotEnabled().performClick() }
            rule.onNodeWithContentDescription(resources().getString(R.string.component_composer_deny_options)).assertIsNotEnabled()
            rule.runOnIdle {
                assertEquals(1, heard.size)
                submitting = false
            }
            rule.waitForIdle()
            assertEquals(emptyList<String>(), labels.filter(::spins))
            labels.forEach { rule.onNodeWithText(it).assertIsEnabled() }
        }
    }

    @Test
    fun anAnswerFromElsewhereShowsNoSpinner() {
        show()
        rule.runOnIdle { submitting = true }
        rule.waitForIdle()
        assertEquals(emptyList<String>(), labels.filter(::spins))
        labels.forEach { rule.onNodeWithText(it).assertIsNotEnabled() }
    }

    private fun spins(label: String): Boolean =
        rule
            .onNodeWithText(label)
            .fetchSemanticsNode()
            .config
            .getOrNull(SemanticsProperties.ProgressBarRangeInfo) != null
}
