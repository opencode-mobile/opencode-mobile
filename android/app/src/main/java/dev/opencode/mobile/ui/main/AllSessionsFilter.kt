package dev.opencode.mobile.ui.main

import dev.opencode.mobile.domain.home.HomeProject
import dev.opencode.mobile.domain.home.HomeScope

/**
 * The project chips of All sessions (#1217): All, then one per Home project. The chip is the
 * screen's own filter and search scope; it starts on Home's scope and never changes it, since
 * Home's scope also decides where New session starts.
 */
internal object AllSessionsFilter {
    /**
     * The chip All sessions opens on for Home's scope [homeFilterId]: its project, the project of
     * a worktree scope, or All when that project is gone.
     */
    fun initial(
        homeFilterId: String,
        projects: List<HomeProject>,
    ): String =
        when (val scope = HomeScope.resolve(homeFilterId, projects)) {
            is HomeScope.Project -> scope.key
            is HomeScope.Worktree -> scope.projectKey
            HomeScope.All, null -> HomeScope.ALL_ID
        }

    /** [chipId] while it is still All or a Home project; All once its project leaves Home. */
    fun resolved(
        chipId: String,
        projects: List<HomeProject>,
    ): String = if (chipId == HomeScope.ALL_ID || projects.any { it.key == chipId }) chipId else HomeScope.ALL_ID

    /**
     * The picked chip to keep: [pickedChipId], or All for good once its project leaves Home, so
     * adding the project back does not pick it again. Null (nothing picked) stays null.
     */
    fun committed(
        pickedChipId: String?,
        projects: List<HomeProject>,
    ): String? = pickedChipId?.let { resolved(it, projects) }

    /** One project needs no choice: the chips show from two projects on, like the dock's All. */
    fun showsChips(projectCount: Int): Boolean = projectCount > 1
}
