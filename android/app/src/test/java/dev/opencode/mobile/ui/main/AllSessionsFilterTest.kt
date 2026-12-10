package dev.opencode.mobile.ui.main

import dev.opencode.mobile.domain.home.HomeProject
import dev.opencode.mobile.domain.home.HomeScope
import dev.opencode.mobile.domain.home.HomeWorktree
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AllSessionsFilterTest {
    private val app =
        HomeProject(
            key = "proj-app",
            projectId = "proj-app",
            displayName = "app",
            memberPaths = listOf("/Users/example/app"),
            isRepository = true,
            worktrees =
                listOf(
                    HomeWorktree(directory = "/Users/example/app", branch = "main", isMain = true),
                    HomeWorktree(directory = "/Users/example/app-feature", branch = "feature", isMain = false),
                ),
        )
    private val docs =
        HomeProject(
            key = "path:/Users/example/docs",
            projectId = null,
            displayName = "docs",
            memberPaths = listOf("/Users/example/docs"),
            isRepository = false,
            worktrees = emptyList(),
        )
    private val projects = listOf(app, docs)

    @Test
    fun startsOnAllWhenHomeShowsAll() {
        assertEquals(HomeScope.ALL_ID, AllSessionsFilter.initial(HomeScope.ALL_ID, projects))
    }

    @Test
    fun startsOnHomesProject() {
        assertEquals(docs.key, AllSessionsFilter.initial(docs.key, projects))
    }

    @Test
    fun worktreeScopeStartsOnItsProject() {
        val worktree = HomeScope.worktreeId(app.key, "/Users/example/app-feature")
        assertEquals(app.key, AllSessionsFilter.initial(worktree, projects))
    }

    @Test
    fun addedPathStartsOnItsProject() {
        assertEquals(docs.key, AllSessionsFilter.initial("/Users/example/docs", projects))
    }

    @Test
    fun goneProjectStartsOnAll() {
        assertEquals(HomeScope.ALL_ID, AllSessionsFilter.initial("proj-removed", projects))
        assertEquals(HomeScope.ALL_ID, AllSessionsFilter.initial(HomeScope.worktreeId("proj-removed", "/Users/example/gone"), projects))
    }

    @Test
    fun chipFallsBackToAllWhenItsProjectLeaves() {
        assertEquals(app.key, AllSessionsFilter.resolved(app.key, projects))
        assertEquals(HomeScope.ALL_ID, AllSessionsFilter.resolved(app.key, listOf(docs)))
        assertEquals(HomeScope.ALL_ID, AllSessionsFilter.resolved(HomeScope.ALL_ID, emptyList()))
    }

    @Test
    fun pickedChipCommitsToAllWhenItsProjectLeaves_andStaysThereWhenItComesBack() {
        val afterRemoval = AllSessionsFilter.committed(app.key, listOf(docs))
        assertEquals(HomeScope.ALL_ID, afterRemoval)
        // The project is added back: the committed All holds.
        assertEquals(HomeScope.ALL_ID, AllSessionsFilter.committed(afterRemoval, projects))
        assertEquals(app.key, AllSessionsFilter.committed(app.key, projects))
        assertNull(AllSessionsFilter.committed(null, listOf(docs)))
    }

    @Test
    fun chipsShowFromTwoProjects() {
        assertFalse(AllSessionsFilter.showsChips(0))
        assertFalse(AllSessionsFilter.showsChips(1))
        assertTrue(AllSessionsFilter.showsChips(2))
    }
}
