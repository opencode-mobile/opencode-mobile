package dev.opencode.designsystem

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.inputs.DSInputWrap
import dev.opencode.designsystem.components.inputs.DSTextArea
import dev.opencode.designsystem.components.inputs.DSTextInput
import dev.opencode.designsystem.components.inputs.DSTextInputKind
import dev.opencode.designsystem.components.inputs.DSTextInputSubmit
import dev.opencode.designsystem.components.inputs.LocalDSInputWrap
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** What a field does with its keys, its focus, a text that is too long and a host that stands round it. */
@OptIn(ExperimentalTestApi::class)
class FieldKeysTest {
    @get:Rule
    val rule = createComposeRule()

    private val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")
    private var words by mutableStateOf("")
    private val heard = mutableListOf<String>()

    private fun show(content: @Composable () -> Unit) = rule.setContent { DSTheme(style) { Column { content() } } }

    @Composable
    private fun Field(
        tag: String,
        submit: DSTextInputSubmit,
    ) = DSTextInput(
        words,
        { words = it },
        Modifier.testTag(tag),
        submit = submit,
        onSubmit = { heard += tag },
        onFocusChange = { heard += "$tag $it" },
    )

    @Test
    fun returnGoesOnStaysOrLeaves() {
        show {
            Field("first", DSTextInputSubmit.next)
            Field("second", DSTextInputSubmit.go)
            Field("third", DSTextInputSubmit.done)
        }
        rule.onNodeWithTag("first").performClick().performImeAction()
        rule.onNodeWithTag("second").assertIsFocused().performImeAction()
        rule.onNodeWithTag("second").assertIsFocused()
        rule.onNodeWithTag("third").performClick().performImeAction()
        rule.onNodeWithTag("third").assertIsNotFocused()
        rule.runOnIdle { assertEquals(listOf("first", "second", "third"), heard.filter { ' ' !in it }) }
        rule.runOnIdle { assertEquals("a field at rest says nothing at first", "first true", heard.first()) }
    }

    @Test
    fun escapeAndReturnOfAKeyboardGoToTheCaller() {
        show {
            DSTextArea(
                words,
                { words = it },
                Modifier.testTag("area"),
                minLines = 1,
                maxLines = 4,
                onReturn = { heard += "return" },
                onEscape = { heard += "escape" },
            )
        }
        rule.onNodeWithTag("area").performClick().performKeyInput {
            pressKey(Key.Enter)
            pressKey(Key.Escape)
        }
        rule.runOnIdle { assertEquals(listOf("return", "escape"), heard) }
        rule.runOnIdle { assertEquals("", words) }
        rule.onNodeWithTag("area").assertIsFocused()
    }

    @Test
    fun whatIsTooLongIsCut() {
        show { DSTextInput(words, { words = it }, Modifier.testTag("field"), maxLength = 5) }
        rule.onNodeWithTag("field").performTextInput("abcdefgh")
        rule.runOnIdle { assertEquals("abcde", words) }
        rule.onNodeWithTag("field").performTextInput("x")
        rule.runOnIdle { assertEquals("abcde", words) }
    }

    @Test
    fun aHostSeesEachChangeAndCanPutTheTextBack() {
        val wrap = Undoes()
        show { CompositionLocalProvider(LocalDSInputWrap provides wrap) { DSTextInput(words, { words = it }, Modifier.testTag("field")) } }
        rule.onNodeWithTag("field").performTextInput("kept")
        rule.onNodeWithTag("field").performTextInputSelection(TextRange(0, 4))
        rule.onNodeWithTag("field").performTextInput("gone")
        rule.runOnIdle { assertEquals("kept", words) }
    }

    @Test
    fun aFieldThatKeepsItsTextDoesNotWaitForTheCaller() {
        val wrap = Undoes(undoes = false, keepsText = true)
        show { CompositionLocalProvider(LocalDSInputWrap provides wrap) { DSTextInput(words, { heard += it }, Modifier.testTag("field")) } }
        rule.onNodeWithTag("field").performTextInput("late")
        rule.onNodeWithTag("field").assertTextEquals("late")
        words = "set"
        rule.onNodeWithTag("field").assertTextEquals("set")
        rule.onNodeWithTag("field").assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(3)))
    }

    @Test
    fun aUsernameOffersWhatIsSaved() {
        show { DSTextInput(words, {}, Modifier.testTag("field"), kind = DSTextInputKind.username) }
        rule.onNodeWithTag("field").assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentType, ContentType.Username))
    }

    /** Puts back a text when "gone" takes its place. */
    private class Undoes(
        private val undoes: Boolean = true,
        override val keepsText: Boolean = false,
    ) : DSInputWrap {
        @Composable
        override fun Wrap(
            value: TextFieldValue,
            onValueChange: (TextFieldValue) -> Unit,
            input: @Composable (onValueChange: (TextFieldValue) -> Unit) -> Unit,
        ) = input { typed -> onValueChange(if (undoes && typed.text == "gone") value else typed) }
    }
}
