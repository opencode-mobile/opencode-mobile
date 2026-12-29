package dev.opencode.designsystem

import dev.opencode.designsystem.components.lists.DSAccordionGroup
import dev.opencode.designsystem.components.lists.DSFeatureItemLayout
import dev.opencode.designsystem.components.lists.DSKeyValueRowLayout
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.lists.DSSectionHeaderAction
import dev.opencode.designsystem.components.lists.DSStepListAxis
import dev.opencode.designsystem.components.lists.DSStepState
import dev.opencode.designsystem.components.lists.RowPlaces
import dev.opencode.designsystem.components.lists.breakingAddresses
import dev.opencode.designsystem.components.lists.goesBelow
import dev.opencode.designsystem.components.lists.keyRoom
import dev.opencode.designsystem.components.lists.rowPlaces
import dev.opencode.designsystem.components.lists.toggled
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.enums.EnumEntries

class ListsVariantsTest {
    private val library = bundledLibrary()

    @Test
    fun `variant enums match the catalogue`() {
        assertVariant("listItem", "lines", DSListItemLines.entries)
        assertVariant("listItem", "leading", DSListItemLeading.entries)
        assertVariant("listItem", "trailing", DSListItemTrailing.entries)
        assertVariant("sectionHeader", "action", DSSectionHeaderAction.entries)
        assertVariant("keyValueRow", "layout", DSKeyValueRowLayout.entries)
        assertVariant("accordion", "group", DSAccordionGroup.entries)
        assertVariant("featureItem", "layout", DSFeatureItemLayout.entries)
        assertVariant("stepList", "axis", DSStepListAxis.entries)
    }

    @Test
    fun `the longest words of a key and its value have room first`() {
        assertEquals(150, keyRoom(row = 300, gap = 20, key = 100, value = 100))
        assertEquals(200, keyRoom(row = 300, gap = 20, key = 200, value = 60))
        assertEquals(110, keyRoom(row = 300, gap = 20, key = 80, value = 170))
        assertEquals("they go under each other", null, keyRoom(row = 300, gap = 20, key = 200, value = 81))
    }

    @Test
    fun `step states match the catalogue`() =
        assertEquals(library.catalog.component("stepList")?.states, DSStepState.entries.map { it.name })

    @Test
    fun `a single accordion keeps at most one section open`() {
        assertEquals(setOf("b"), setOf("a").toggled("b", DSAccordionGroup.single))
        assertEquals(emptySet<String>(), setOf("a").toggled("a", DSAccordionGroup.single))
    }

    @Test
    fun `a multiple accordion opens and closes each section alone`() {
        assertEquals(setOf("a", "b"), setOf("a").toggled("b", DSAccordionGroup.multiple))
        assertEquals(setOf("b"), setOf("a", "b").toggled("a", DSAccordionGroup.multiple))
    }

    @Test
    fun `a row's button goes below when it would leave the text less than its least width`() {
        assertEquals(listOf(false, true), listOf(192, 193).map { goesBelow(width = 300, button = it, gap = 12, least = 96) })
    }

    @Test
    fun `what stands round a title gives way in order until its longest word fits`() {
        fun chevron(word: Int) = rowPlaces(width = 300, before = 40, end = 20, gap = 12, word = word)
        assertEquals(RowPlaces(), chevron(216))
        assertEquals(RowPlaces(beforeIsAbove = true), chevron(217))
        assertEquals(RowPlaces(beforeIsAbove = true), chevron(268))
        assertEquals(RowPlaces(beforeIsAbove = true, endIsBelow = true), chevron(269))
    }

    @Test
    fun `a button with a label gives way first`() {
        fun button(
            wide: Int,
            word: Int,
        ) = rowPlaces(width = 300, before = 40, end = wide, gap = 12, word = word, leastBesideButton = 96)
        assertEquals(RowPlaces(), button(140, 0))
        assertEquals(RowPlaces(endIsBelow = true), button(141, 0))
        assertEquals(RowPlaces(endIsBelow = true), button(100, 200))
        assertEquals(RowPlaces(beforeIsAbove = true, endIsBelow = true), button(100, 260))
    }

    @Test
    fun `a button below a title stays on one line, and what is before the text makes room for it`() {
        fun link(wide: Int) = rowPlaces(300, before = 40, end = wide, gap = 12, word = 200, leastBesideButton = 0, buttonBelow = wide)
        assertEquals(RowPlaces(), link(36))
        assertEquals(RowPlaces(endIsBelow = true), link(248))
        assertEquals(RowPlaces(beforeIsAbove = true, endIsBelow = true), link(249))
    }

    @Test
    fun `an address breaks after its marks, and a number does not`() {
        assertEquals("sam@\u200Bexample.\u200Bcom", "sam@example.com".breakingAddresses())
        assertEquals("trail:/\u200Broute_\u200Bone", "trail:/route_one".breakingAddresses())
        assertEquals("4.2 km. Then home.", "4.2 km. Then home.".breakingAddresses())
    }

    @Test
    fun `nothing beside a title leaves nothing to move`() {
        assertEquals(RowPlaces(), rowPlaces(width = 300, before = 0, end = 0, gap = 12, word = 400))
    }

    private fun assertVariant(
        component: String,
        variant: String,
        entries: EnumEntries<*>,
    ) = assertEquals(
        "$component.$variant",
        CatalogPending.drawn(
            library.catalog
                .component(component)
                ?.variants
                ?.get(variant),
            "$component.$variant",
        ),
        entries.map { it.name },
    )
}
