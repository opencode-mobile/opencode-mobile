package dev.opencode.mobile.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import dev.opencode.mobile.domain.session.SessionSummary
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** All sessions as Search sessions opens it (#1336): the focused field and Include archived. */
class AllSessionsScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val loaded =
        MainScreenUiState.Loaded(
            sections =
                listOf(
                    ProjectSectionUi(
                        worktree = "/Users/example/project",
                        displayName = "project",
                        pathSubtitle = "/Users/example/project",
                        allSessions =
                            listOf(
                                SessionSummary(
                                    id = "ses-1",
                                    title = "Fix the invoice export",
                                    directory = "/Users/example/project",
                                    updatedAtEpochMs = 10L,
                                ),
                            ),
                    ),
                ),
        )

    private var search by mutableStateOf(SessionSearchUiState(open = true, archive = SessionSearchArchive(count = 2)))
    private var toggles = 0

    private fun setUp(focusSearch: Boolean) {
        rule.setContent {
            AllSessionsScreen(
                homeFilterId = "all",
                state = AllSessionsScreenState(uiState = loaded, search = search),
                callbacks = AllSessionsScreenCallbacks(onToggleIncludeArchived = { toggles++ }),
                focusSearch = focusSearch,
            )
        }
    }

    private fun field(): SemanticsNodeInteraction =
        rule.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag(HomeAllSessionsTags.SEARCH_FIELD)))

    @Test
    fun searchSessions_focusesTheField() {
        setUp(focusSearch = true)

        field().assertIsFocused()
    }

    @Test
    fun allSessionsLink_leavesTheFieldUnfocused() {
        setUp(focusSearch = false)

        field().assertIsNotFocused()
    }

    @Test
    fun includeArchived_showsOnlyWhileTheFieldHasAQuery() {
        setUp(focusSearch = false)
        rule.onNodeWithTag(HomeAllSessionsTags.INCLUDE_ARCHIVED).assertDoesNotExist()

        rule.runOnIdle {
            search = search.copy(query = "invoice", content = SessionSearchContent.NoMatch(offerAllProjects = false))
        }
        rule.onNodeWithTag(HomeAllSessionsTags.INCLUDE_ARCHIVED).performClick()

        rule.runOnIdle { assertEquals(1, toggles) }
    }

    @Test
    fun includeArchived_hidesOnServersWithoutArchive() {
        search = SessionSearchUiState(open = true, query = "invoice", content = SessionSearchContent.NoMatch(offerAllProjects = false))
        setUp(focusSearch = false)

        rule.onNodeWithTag(HomeAllSessionsTags.INCLUDE_ARCHIVED).assertDoesNotExist()
    }
}
