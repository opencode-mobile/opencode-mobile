package dev.opencode.designsystem

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.actions.DSActionTile
import dev.opencode.designsystem.components.data.DSSelectableCard
import dev.opencode.designsystem.components.feedback.DSEmptyState
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChipRole
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSSegment
import dev.opencode.designsystem.components.inputs.DSSegmentedControl
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSTreeRow
import dev.opencode.designsystem.components.lists.DSTreeRowKind
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** What a screen reader hears of a part, and what a caller can say in its place. */
class CallerReadingTest {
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

    @Test
    fun aCallerCanSayLessThanTheLibraryDoes() {
        val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")
        rule.setContent {
            DSTheme(style) {
                Column {
                    for (own in listOf(false, true)) {
                        val tag = if (own) "own" else "usual"
                        DSActionTile(DSGlyph.plus, "Tile", {}, Modifier.testTag("$tag tile"), role = if (own) null else Role.Button)
                        DSTreeRow("Folder", {}, Modifier.testTag("$tag tree"), kind = DSTreeRowKind.branch, offersExpand = !own)
                        DSSegmentedControl(
                            listOf(DSSegment("A", identifier = "$tag segment"), DSSegment("B")),
                            0,
                            {},
                            segmentRole = if (own) Role.Button else Role.RadioButton,
                        )
                        DSChips(listOf(DSChip("$tag chip", role = if (own) DSChipRole.none else DSChipRole.auto)))
                        DSEmptyState("$tag title", titleIsHeading = !own)
                        DSListGroup(Modifier.testTag("$tag list"), countsRows = !own) { row { Text("$tag row") } }
                    }
                }
            }
        }

        fun <T> SemanticsNodeInteraction.said(key: SemanticsPropertyKey<T>) = fetchSemanticsNode().config.getOrNull(key)
        assertEquals(Role.Button, rule.onNodeWithTag("usual tile").said(SemanticsProperties.Role))
        assertEquals(null, rule.onNodeWithTag("own tile").said(SemanticsProperties.Role))
        assertEquals(true, rule.onNodeWithTag("usual tree").said(SemanticsActions.Expand) != null)
        assertEquals(null, rule.onNodeWithTag("own tree").said(SemanticsActions.Expand))
        assertEquals(Role.RadioButton, rule.onNodeWithTag("usual segment").said(SemanticsProperties.Role))
        assertEquals(Role.Button, rule.onNodeWithTag("own segment").said(SemanticsProperties.Role))
        assertEquals(Role.RadioButton, rule.onNodeWithText("usual chip").said(SemanticsProperties.Role))
        assertEquals(null, rule.onNodeWithText("own chip").said(SemanticsProperties.Role))
        assertEquals(true, rule.onNodeWithText("usual title").said(SemanticsProperties.Heading) != null)
        assertEquals(null, rule.onNodeWithText("own title").said(SemanticsProperties.Heading))
        rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionInfo) and hasAnyDescendant(hasText("usual row"))).assertCountEquals(1)
        rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionInfo) and hasAnyDescendant(hasText("own row"))).assertCountEquals(0)
    }
}
