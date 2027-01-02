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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasParent
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasText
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

/** The answers of a prompt: how they share the line, and which of them shows that it is being sent. */
class PromptAnswersTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var language by mutableStateOf("en")
    private var wide by mutableStateOf(340.dp)
    private var scale by mutableStateOf(1f)
    private var submitting by mutableStateOf(false)
    private var question by mutableStateOf<Int?>(null)
    private var note by mutableStateOf<String?>(null)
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
                OpenCodeTheme(darkTheme = false) {
                    Box(Modifier.width(wide)) {
                        OpenCodeSessionComposer(
                            state =
                                when (val at = question) {
                                    null -> permission()
                                    else -> question(at)
                                },
                            onAction = { heard += it },
                        )
                    }
                }
            }
        }

    private fun permission() =
        OpenCodeSessionComposerState.Permission(
            requestId = "request",
            sessionId = "session",
            permission = "bash",
            patterns = listOf("npm test"),
            alwaysPatterns = listOf("npm *"),
            submitting = submitting,
            note = note,
        )

    private fun question(at: Int) =
        OpenCodeSessionComposerState.Question(
            requestId = "request",
            sessionId = "session",
            questionIndex = at,
            questionCount = 3,
            header = "Tests",
            question = "Which tests should run?",
            options = listOf(OpenCodeSessionComposerState.QuestionOption("All of them", "")),
            selectedLabels = listOf("All of them"),
            backEnabled = true,
            nextEnabled = true,
            submitEnabled = true,
            submitting = submitting,
        )

    private val labels: List<String>
        get() =
            when {
                question == 0 -> listOf(R.string.component_composer_dismiss, R.string.component_composer_next)
                question == 1 -> listOf(R.string.component_composer_dismiss, R.string.top_bar_back, R.string.component_composer_next)
                question == 2 -> listOf(R.string.component_composer_dismiss, R.string.top_bar_back, R.string.component_composer_submit)
                note != null -> listOf(R.string.common_cancel, R.string.component_composer_send)
                else -> listOf(R.string.component_composer_deny, R.string.component_composer_always, R.string.component_composer_allow_once)
            }.map { resources().getString(it) }

    private fun bounds(label: String): DpRect = rule.onNodeWithText(label).getUnclippedBoundsInRoot()

    private fun words(label: String): TextLayoutResult {
        val found = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(label, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(found) }
        return found.single()
    }

    /** Every letter is on a line that fits. `hasVisualOverflow` says so of any label in the middle, whose paragraph is wider than its words. */
    private fun isWhole(label: String): Boolean =
        words(label).run {
            getLineEnd(lineCount - 1) == label.length &&
                (0 until lineCount).all { !isLineEllipsized(it) && getLineRight(it) - getLineLeft(it) <= size.width + 1 }
        }

    /** Makes the row of the answers [units] wide, whatever the card round it takes. */
    private fun give(units: Int) {
        repeat(2) {
            rule.waitForIdle()
            val now = bounds(labels.last()).right - bounds(labels.first()).left
            rule.runOnIdle { wide += units.dp - now }
        }
        rule.waitForIdle()
        assertEquals(units.toFloat(), (bounds(labels.last()).right - bounds(labels.first()).left).value, 0.8f)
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
                    assertTrue("$tag at $size: $it", isWhole(it))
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
            // All of them are off, this one too.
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

    /** Dismiss, Back and Next or Submit are a row of the same kind, and so are Cancel and Send of a note. */
    @Test
    fun aQuestionAndANoteAnswerInTheSameWay() {
        show()
        listOf<Pair<Int?, String?>>(0 to null, 1 to null, 2 to null, null to "Use the other branch").forEach { (at, draft) ->
            rule.runOnIdle {
                question = at
                note = draft
            }
            give(327)
            val sends = if (draft == null) labels else labels.drop(1)
            sends.forEach { tapped ->
                val before = labels.map { bounds(it) }
                heard.clear()
                rule.onNodeWithText(tapped).performClick()
                rule.runOnIdle {
                    assertEquals(tapped, 1, heard.size)
                    submitting = true
                }
                rule.waitForIdle()
                assertEquals(before, labels.map { bounds(it) })
                assertEquals(listOf(tapped), labels.filter(::spins))
                labels.forEach { rule.onNodeWithText(it).assertIsNotEnabled() }
                rule.runOnIdle { submitting = false }
                rule.waitForIdle()
                assertEquals(emptyList<String>(), labels.filter(::spins))
            }
        }
    }

    /** The next question starts afresh, also when the reply to the one before it is still on its way. */
    @Test
    fun theNextQuestionShowsNoSpinnerOfTheLastOne() {
        question = 0
        show()
        rule.onNodeWithText(labels[1]).performClick()
        rule.runOnIdle { submitting = true }
        rule.waitForIdle()
        assertEquals(listOf(labels[1]), labels.filter(::spins))
        rule.runOnIdle { question = 1 }
        rule.waitForIdle()
        assertEquals(emptyList<String>(), labels.filter(::spins))
    }

    @Test
    fun aQuestionWithBackIsNeverCut() {
        question = 1
        show()
        listOf("de", "ru", "hu", "en").forEach { tag ->
            listOf(1f, 2f).forEach { size ->
                rule.runOnIdle {
                    language = tag
                    scale = size
                }
                give(327)
                val start = bounds(labels[0]).left
                labels.forEach {
                    assertTrue("$tag at $size: $it", isWhole(it))
                    assertTrue("$tag at $size: $it", bounds(it).left >= start - 0.5.dp && (bounds(it).right - start).value <= 327.8f)
                }
            }
        }
    }

    /** As on iPhone: the button with the spinner is as faint as the others, both halves of Deny alike. */
    @Test
    fun theWholeOfDenyIsFaintWhileItIsSent() {
        show()
        give(327)
        val arrow = resources().getString(R.string.component_composer_deny_options)

        /** How dark the darkest part of the arrow is, from 0 to 1. */
        fun ink(): Float {
            val map = rule.onNodeWithContentDescription(arrow).captureToImage().toPixelMap()
            return 1f - (map.width / 4 until map.width * 3 / 4).minOf { x -> (map.height / 4 until map.height * 3 / 4).minOf { y -> map[x, y].luminance() } }
        }
        val usual = ink()
        rule.onNodeWithText(labels[0]).performClick()
        rule.waitForIdle()
        assertEquals("the tap alone", usual, ink(), 0.05f)
        rule.runOnIdle { submitting = true }
        rule.waitForIdle()
        assertEquals(listOf(labels[0]), labels.filter(::spins))
        assertTrue("$usual, and while it is sent ${ink()}", usual > 0.9f && ink() < 0.8f)
        heard.clear()
        rule.onNodeWithContentDescription(arrow).performClick()
        rule.waitForIdle()
        rule.onNodeWithText(resources().getString(R.string.component_composer_deny_with_note_menu)).assertDoesNotExist()
        rule.runOnIdle { submitting = false }
        rule.waitForIdle()
        assertEquals("when it is through", usual, ink(), 0.05f)
    }

    @Test
    fun anAnswerFromElsewhereShowsNoSpinner() {
        show()
        rule.runOnIdle { submitting = true }
        rule.waitForIdle()
        assertEquals(emptyList<String>(), labels.filter(::spins))
        labels.forEach { rule.onNodeWithText(it).assertIsNotEnabled() }
    }

    /** The spinner is a part of its own in the button. */
    private fun spins(label: String): Boolean =
        rule
            .onAllNodes(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate) and hasParent(hasText(label)))
            .fetchSemanticsNodes()
            .isNotEmpty()
}
