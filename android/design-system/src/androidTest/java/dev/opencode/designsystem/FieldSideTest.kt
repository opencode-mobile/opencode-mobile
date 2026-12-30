package dev.opencode.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.inputs.DSFieldGroup
import dev.opencode.designsystem.components.inputs.DSGroupField
import dev.opencode.designsystem.components.inputs.DSInputChips
import dev.opencode.designsystem.components.inputs.DSSearchField
import dev.opencode.designsystem.components.inputs.DSTextArea
import dev.opencode.designsystem.components.inputs.DSTextInput
import dev.opencode.designsystem.components.inputs.DSTextInputKind
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** What is in a field begins where the app's text does, whatever language it is in. */
class FieldSideTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var words by mutableStateOf("")

    @Test
    fun typedLatinTextBeginsAtTheRight() {
        val style = DSLibrary.load(context).style("opencode")
        rule.setContent {
            DSTheme(style) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Column(
                        Modifier
                            .width(360.dp)
                            .background(DSTheme.colors.bg)
                            .padding(16.dp),
                        Arrangement.spacedBy(12.dp),
                    ) {
                        DSTextInputKind.entries.forEach { DSTextInput(words, {}, placeholder = "Name", kind = it) }
                        DSTextArea(words, {}, placeholder = "Note")
                        DSSearchField(words, {}, "Clear", placeholder = "Search")
                        DSInputChips(emptyList(), {}, words, {}, { it }, placeholder = "To")
                        DSFieldGroup(listOf(DSGroupField { DSTextInput(words, {}, placeholder = "Street") }))
                    }
                }
            }
        }
        for (sample in listOf("", "Hello!", "1250", "\u05e9\u05dc\u05d5\u05dd")) {
            words = sample
            rule.waitForIdle()
            val fields = rule.onAllNodes(hasSetTextAction(), useUnmergedTree = true)
            repeat(fields.fetchSemanticsNodes().size) { at ->
                val lines = mutableListOf<TextLayoutResult>()
                fields[at].performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(lines) }
                assertEquals("'$sample' in field $at", ResolvedTextDirection.Rtl, lines.single().getParagraphDirection(0))
            }
        }
    }
}
