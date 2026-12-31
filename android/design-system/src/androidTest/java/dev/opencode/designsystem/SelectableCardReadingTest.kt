package dev.opencode.designsystem

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.data.DSSelectableCard
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** What a screen reader hears of a Selectable Card: a radio button, unless its caller says otherwise. */
class SelectableCardReadingTest {
    @get:Rule
    val rule = createComposeRule()

    private fun heard(tag: String) =
        rule.onNodeWithTag(tag).fetchSemanticsNode().config.let {
            it.getOrNull(SemanticsProperties.Role) to it.getOrNull(SemanticsProperties.ContentDescription)
        }

    @Test
    fun aCallerCanSayWhatACardAndItsMarkAreHeardAs() {
        val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")
        rule.setContent {
            DSTheme(style) {
                Column {
                    DSSelectableCard("One", true, {}, Modifier.testTag("usual")) { Text("Preview") }
                    DSSelectableCard("Two", true, {}, Modifier.testTag("own"), role = Role.Button, markLabel = "Selected") { Text("Preview") }
                    DSSelectableCard("Three", false, {}, Modifier.testTag("other"), role = Role.Button, markLabel = "Selected") { Text("Preview") }
                }
            }
        }
        assertEquals(Role.RadioButton to null, heard("usual"))
        assertEquals(Role.Button to listOf("Selected"), heard("own"))
        assertEquals(Role.Button to null, heard("other"))
    }
}
