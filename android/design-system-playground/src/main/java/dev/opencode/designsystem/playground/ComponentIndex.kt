package dev.opencode.designsystem.playground

import dev.opencode.designsystem.spec.DSCatalog
import dev.opencode.designsystem.spec.DSCatalogGroup
import dev.opencode.designsystem.spec.DSComponentSpec

/** What the list of components shows: built ones in their groups, and the ones still to build. */
internal class ComponentIndex(
    val groups: List<Pair<DSCatalogGroup, List<DSComponentSpec>>>,
    val planned: List<DSComponentSpec>,
)

/**
 * The built components whose title holds [query], in the catalogue's groups. Case and spaces at the ends do not count.
 * Planned ones are listed only while nothing is typed.
 */
internal fun componentIndex(
    catalog: DSCatalog,
    query: String,
    isBuilt: (DSComponentSpec) -> Boolean,
): ComponentIndex {
    val wanted = query.trim()
    val (built, planned) = catalog.components.partition(isBuilt)
    val found = built.filter { it.title.contains(wanted, ignoreCase = true) }
    return ComponentIndex(
        groups = catalog.groups.map { group -> group to found.filter { it.group == group.id } }.filter { it.second.isNotEmpty() },
        planned = if (wanted.isEmpty()) planned else emptyList(),
    )
}
