package dev.opencode.mobile.ui.components

import dev.opencode.designsystem.components.overlays.DSMenuItemKind
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import org.junit.Assert.assertEquals
import org.junit.Test

class OverflowMenuSectionsTest {
    private fun entry(
        title: String,
        dividerAbove: Boolean = false,
        heading: String? = null,
    ) = OpenCodeOverflowMenuEntry(title = title, icon = null, onClick = {}, dividerAbove = dividerAbove, heading = heading)

    private fun shape(vararg entries: OpenCodeOverflowMenuEntry) =
        entries.toList().menuSections().map { section -> Triple(section.items.map { it.label }, section.heading, section.divider) }

    @Test
    fun `a divider and a heading each start a section`() {
        assertEquals(
            listOf(
                Triple(listOf("New", "Fork"), "Session", false),
                Triple(listOf("Review"), "Inspect", false),
                Triple(listOf("Archive", "Delete"), null, true),
            ),
            shape(
                entry("New", heading = "Session"),
                entry("Fork"),
                entry("Review", heading = "Inspect"),
                entry("Archive", dividerAbove = true),
                entry("Delete"),
            ),
        )
    }

    @Test
    fun `a divider above the first entry stays`() {
        assertEquals(listOf(emptyList(), listOf("New")), shape(entry("New", dividerAbove = true)).map { it.first })
        assertEquals(emptyList<Any>(), shape())
    }

    @Test
    fun `an entry keeps all it says`() {
        val runs = mutableListOf<String>()
        val item =
            listOf(
                OpenCodeOverflowMenuEntry(
                    title = "Review changes",
                    icon = OpenCodeIcons.Check,
                    onClick = { runs += "review" },
                    enabled = false,
                    destructive = true,
                    contentDescription = "Selected",
                    accessibilityLabel = "Review, selected",
                    subtitle = "On main",
                    testTag = "review",
                    trailing = OpenCodeOverflowMenuEntryTrailing.Count(3, "3 files"),
                ),
            ).menuSections().single().single()
        item.onClick()
        assertEquals(listOf("review"), runs)
        assertEquals(DSMenuItemKind.danger to false, item.item to item.enabled)
        assertEquals(listOf("Review changes", "On main", "review"), listOf(item.label, item.subtitle, item.id))
        assertEquals(listOf("Selected", "Review, selected", "3 files"), listOf(item.glyphLabel, item.accessibilityLabel, item.countLabel))
        assertEquals(3 to null, item.count to item.shortcut)
    }
}
