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
import dev.opencode.designsystem.components.lists.goesBelow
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

    private fun assertVariant(
        component: String,
        variant: String,
        entries: EnumEntries<*>,
    ) = assertEquals(
        "$component.$variant",
        library.catalog
            .component(component)
            ?.variants
            ?.get(variant),
        entries.map { it.name },
    )
}
