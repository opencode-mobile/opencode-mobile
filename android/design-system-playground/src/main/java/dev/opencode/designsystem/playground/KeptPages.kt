package dev.opencode.designsystem.playground

/**
 * The pages of a comparison by style, each with a state of its own. One that shows a single page and one that shows them
 * all take from the same place, so the page a person used goes along when the window changes from one to the other.
 */
internal class KeptPages<T>(
    private val new: () -> T,
) {
    private var pages = emptyMap<String, T>()

    /** The only page, now drawn in the [shown] style. After [all] it is that style's own. */
    fun one(shown: String): T {
        val page = pages[shown] ?: pages.values.singleOrNull() ?: new()
        pages = mapOf(shown to page)
        return page
    }

    /** A page for every one of the [styles]. After [one] that page is in its style's place, and the others are new. */
    fun all(styles: List<String>): Map<String, T> {
        pages = styles.associateWith { pages[it] ?: new() }
        return pages
    }
}
